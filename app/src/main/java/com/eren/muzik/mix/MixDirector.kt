package com.eren.muzik.mix

import kotlin.random.Random
import com.eren.muzik.radio.Radio
import com.eren.muzik.data.db.SongDao
import com.eren.muzik.library.SongSound
import com.eren.muzik.player.DJ
import com.eren.muzik.player.QueueState
import com.eren.muzik.player.RepeatMode
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException

/** Şarkılar ne zaman birbirine karışsın? */
enum class MixMode { OFF, DJ, ALWAYS }

/** Karışacak iki sıra öğesi. */
data class MixPair(val from: String, val fromSong: Long, val to: String, val toSong: Long)

/** Karışacak iki şarkının okunmuş bölümleri. [turn] kendiliğinden seçilen geçişlerin çeşidi. */
class MixSides(val a: SongShape, val b: SongShape, val going: Pcm, val coming: Pcm, private val turn: Int, private val hands: Hands = Hands()) {
    private fun heard(shape: SongShape, pcm: Pcm) = Heard(shape, Ear.of(pcm), pcm.start / Pcm.RATE.toDouble())

    /** Uygulamanın kendi seçimi. */
    fun auto(): MixPlan? = Scout.plan(heard(a, going), heard(b, coming), going, coming, turn, hands)

    /**
     * [after] saniyeden sonra kalan yerde: sığıyorsa yine dinleyerek, sığmıyorsa kalan kadarına sade geçiş. Üç saniyeden az
     * kaldıysa null. [quick] dinlemekle vakit geçirmez, hemen sade geçer.
     */
    fun late(after: Double, quick: Boolean = false): MixPlan? {
        val left = minOf(a.end, going.end / Pcm.RATE.toDouble()) - after
        if (left >= ROOMY && !quick) {
            val near = going.part(after, going.end / Pcm.RATE.toDouble())
            Scout.plan(heard(a, near), heard(b, coming), near, coming, turn, hands)?.takeIf { it.from >= after }?.let { return it }
        }
        val length = minOf(MixPlan.FADE, left - 0.6)
        return if (length < SHORTEST) null else MixPlan(after + 0.3, maxOf(b.start, 0.0), 0, 0.0, 0.0, fade = length, clash = !MixPlan.fits(a.key, b.key))
    }

    /** Elle kurulan; davullar yine ses üstünde oturtulur. */
    fun plan(choice: MixChoice): MixPlan? = MixHand.plan(choice, a, b)?.let { Align.of(it, going, coming) }?.let { it.copy(ride = Ride.of(it, heard(a, going), heard(b, coming))) }

    fun around(plan: MixPlan) = MixSides(
        a, b, going.part(plan.from - MixDirector.LEAD, plan.from + maxOf(plan.length, plan.beats * plan.periodA) + 2 * MixDirector.SPARE),
        coming.part(plan.join - maxOf(plan.length, plan.beats * plan.periodB) - MixDirector.LEAD, plan.join + 2 * MixDirector.SPARE), turn, hands,
    )

    companion object {
        /** Bundan kısa yerde dinlemeye değmez, sade geçilir; saniye. */
        private const val ROOMY = 14.0
        const val SHORTEST = 3.0
    }
}

/** Sıradaki geçişi önceden hazırlar. Hazır değilse ya da uygun değilse şarkılar her zamanki gibi art arda çalar. */
class MixDirector(
    private val songs: SongDao, private val sound: SongSound, private val mash: suspend () -> Boolean = { false },
    /** Şarkının hareketliliği; bilinmiyorsa null. DJ geçişin niyetini bundan çıkarır. */
    private val energy: suspend (Long) -> Double? = { null },
    /** Hesabın yapıldığı iplikler. */
    private val work: CoroutineDispatcher = Dispatchers.Default,
) {
    /** Son geçişlerin biçimi: DJ aynı numarayı üst üste yapmaz. */
    private val recent = ArrayDeque<MixStyle>()

    /** Son hazırlananlar, elle düzenlenebilir haliyle: saklanan set duyulduğu gibi çalsın. */
    private val made = LinkedHashMap<Pair<Long, Long>, MixChoice>()
    fun made(from: Long, to: Long): MixChoice? = synchronized(made) { made[from to to] }

    /** Geçiş gerçekten duyuldu. */
    fun heard(style: MixStyle) = synchronized(recent) { recent += style; while (recent.size > 6) recent.removeFirst() }

    /**
     * Bu iki şarkının karışımı; olmuyorsa null. [gains] eşit sesin kazançları, desibel. Gidenin sonu ile gelenin başı
     * açılıp dinlenir, geçişin yeri ona göre seçilir ([Scout]); aynı parça sonra karıştırılır, dosya ikinci kez açılmaz.
     * [hooks] iki şarkının yalnız nakaratları varmış gibi. [after] saniye: kullanıcı geçişin yerini geçecek kadar ileri sardıysa bundan sonraki en iyi yer aranır.
     */
    suspend fun prepare(pair: MixPair, choice: MixChoice? = null, after: Double? = null, quick: Boolean = false, hooks: Boolean = false, /** DJ usta gibi çalıyorsa geçiş ayarları; değilse null. */ mixing: DjMixing? = null, gains: (String) -> Double): ReadyMix? {
        if (choice != null && choice.style == null) return null
        var sides = sides(pair.fromSong, pair.toSong, after, hooks, mixing) ?: return null
        return withContext(work) {
            val plan = (if (after != null) sides.late(after, quick) else if (choice == null) sides.auto() else sides.plan(choice)) ?: return@withContext null
            // Dinlenen iki dakikadan yalnız karışacak saniyeler kalır.
            sides = sides.around(plan)
            synchronized(made) { made[pair.fromSong to pair.toSong] = MixHand.of(plan); while (made.size > 200) made.remove(made.keys.first()) }
            ReadyMix(pair.from, pair.to, MixRender.render(plan, sides.going, sides.coming, gains(pair.from), gains(pair.to)), MixPlot.of(plan))
        }
    }

    /** Gidenin sonu ile gelenin başı; ölçülmemişlerse ya da dosyalarına ulaşılamıyorsa null. */
    suspend fun sides(from: Long, to: Long, after: Double? = null, hooks: Boolean = false, mixing: DjMixing? = null): MixSides? {
        val pro = mixing != null
        val shapes = songs.shapes(listOf(from, to)).first().associate { it.songId to it.shape()?.let { shape -> if (hooks) shape.onlyHook() else shape } }
        var a = shapes[from] ?: return null
        // Usta DJ şarkının kapanışını beklemez: seçilen nakaratın ardından bırakır. Kullanıcı orayı geçtiyse sıradaki yer beklenir.
        val leave = if (mixing != null && !hooks) listOfNotNull(a.leaves(mixing), a.leaves().takeIf { mixing.leave != DjMixing.Leave.END }).sorted().firstOrNull { after == null || after < it - 20 } else null
        if (leave != null) a = a.leaving(leave)
        val b = (shapes[to] ?: return null).let { if (mixing != null && !hooks) it.entering(mixing) else it }
        val files = songs.files(listOf(from, to)).associate { it.id to it.mediaUri }
        return try {
            if (after != null && after + MixSides.SHORTEST > a.end) return null
            val first = maxOf(a.bodyEnd - Scout.TAIL, after ?: 0.0) - LEAD
            val going = sound.read(files[from] ?: return null, first, minOf(a.end, maxOf(a.bodyEnd + Scout.OUTRO, (after ?: 0.0) + Scout.OUTRO)) + SPARE) ?: return null
            if (leave != null) a = a.copy(tail = withContext(work) { beatsIn(going) })
            val coming = sound.read(files[to] ?: return null, b.start - LEAD, minOf(b.end, b.bodyStart + Scout.HEAD) + SPARE) ?: return null
            val turn = Random(from * 31 + to).nextInt(MixStyle.TURNS)
            val flow = if (pro) energy(to)?.let { later -> energy(from)?.let { later - it } } ?: 0.0 else 0.0
            // Bir arada çalmak her uyan ikilide yapılsa özelliği kalmazdı.
            MixSides(a, b, going, coming, turn, Hands(pro, flow, synchronized(recent) { recent.toList() }, mash = (turn % 2 == 0 || pro && MixStyle.MASH !in recent) && mash(), mixing = mixing ?: DjMixing()))
        } catch (_: FileNotFoundException) {
            null
        }
    }

    companion object {
        /** Yerin aranması için önden okunan bölüm. */
        internal const val LEAD = 0.6
        internal const val SPARE = 0.2

        /** Bu sırada karışma var mı? Albüm sırayla çalınıyorsa hiç yok: sanatçının dizdiği gibi kalır. */
        fun wanted(mode: MixMode, state: QueueState): Boolean = when (mode) {
            MixMode.OFF -> false
            MixMode.DJ -> state.context == DJ || state.context?.type == Radio.TYPE
            MixMode.ALWAYS -> state.context?.type != "album" || state.shuffle
        }

        /** Çalan ile sıradaki. Tek şarkı tekrarında ve son şarkıda null. */
        fun next(mode: MixMode, state: QueueState): MixPair? = if (wanted(mode, state)) next(state) else null

        fun next(state: QueueState): MixPair? {
            if (state.repeat == RepeatMode.ONE) return null
            val now = state.current ?: return null
            val next = state.items.getOrNull(state.currentIndex + 1)?.takeIf { it.songId != now.songId } ?: return null
            return MixPair(now.id.toString(), now.songId, next.id.toString(), next.songId)
        }
    }
}
