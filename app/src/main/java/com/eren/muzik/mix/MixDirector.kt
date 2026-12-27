package com.eren.muzik.mix

import kotlin.random.Random
import com.eren.muzik.radio.Radio
import com.eren.muzik.data.db.SongDao
import com.eren.muzik.library.SongSound
import com.eren.muzik.player.DJ
import com.eren.muzik.player.QueueState
import com.eren.muzik.player.RepeatMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException

/** Şarkılar ne zaman birbirine karışsın? */
enum class MixMode { OFF, DJ, ALWAYS }

/** Karışacak iki sıra öğesi. */
data class MixPair(val from: String, val fromSong: Long, val to: String, val toSong: Long)

/** Karışacak iki şarkının okunmuş bölümleri. [turn] kendiliğinden seçilen geçişlerin çeşidi. */
class MixSides(val a: SongShape, val b: SongShape, val going: Pcm, val coming: Pcm, private val turn: Int) {
    private fun heard(shape: SongShape, pcm: Pcm) = Heard(shape, Ear.of(pcm), pcm.start / Pcm.RATE.toDouble())

    /** Uygulamanın kendi seçimi. */
    fun auto(): MixPlan? = Scout.plan(heard(a, going), heard(b, coming), going, coming, turn)

    /** Elle kurulan; davullar yine ses üstünde oturtulur. */
    fun plan(choice: MixChoice): MixPlan? = MixHand.plan(choice, a, b)?.let { Align.of(it, going, coming) }

    fun around(plan: MixPlan) = MixSides(
        a, b, going.part(plan.from - MixDirector.LEAD, plan.from + maxOf(plan.length, plan.beats * plan.periodA) + 2 * MixDirector.SPARE),
        coming.part(plan.join - maxOf(plan.length, plan.beats * plan.periodB) - MixDirector.LEAD, plan.join + 2 * MixDirector.SPARE), turn,
    )
}

/** Sıradaki geçişi önceden hazırlar. Hazır değilse ya da uygun değilse şarkılar her zamanki gibi art arda çalar. */
class MixDirector(private val songs: SongDao, private val sound: SongSound) {
    /**
     * Bu iki şarkının karışımı; olmuyorsa null. [gains] eşit sesin kazançları, desibel. Gidenin sonu ile gelenin başı
     * açılıp dinlenir, geçişin yeri ona göre seçilir ([Scout]); aynı parça sonra karıştırılır, dosya ikinci kez açılmaz.
     */
    suspend fun prepare(pair: MixPair, choice: MixChoice? = null, gains: (String) -> Double): ReadyMix? {
        if (choice != null && choice.style == null) return null
        var sides = sides(pair.fromSong, pair.toSong) ?: return null
        return withContext(Dispatchers.Default) {
            val plan = (if (choice == null) sides.auto() else sides.plan(choice)) ?: return@withContext null
            // Dinlenen iki dakikadan yalnız karışacak saniyeler kalır.
            sides = sides.around(plan)
            ReadyMix(pair.from, pair.to, MixRender.render(plan, sides.going, sides.coming, gains(pair.from), gains(pair.to)))
        }
    }

    /** Gidenin sonu ile gelenin başı; ölçülmemişlerse ya da dosyalarına ulaşılamıyorsa null. */
    suspend fun sides(from: Long, to: Long): MixSides? {
        val shapes = songs.shapes(listOf(from, to)).first().associate { it.songId to it.shape() }
        val a = shapes[from] ?: return null
        val b = shapes[to] ?: return null
        val files = songs.files(listOf(from, to)).associate { it.id to it.mediaUri }
        return try {
            val going = sound.read(files[from] ?: return null, a.bodyEnd - Scout.TAIL - LEAD, minOf(a.end, a.bodyEnd + Scout.OUTRO) + SPARE) ?: return null
            val coming = sound.read(files[to] ?: return null, b.start - LEAD, minOf(b.end, b.bodyStart + Scout.HEAD) + SPARE) ?: return null
            MixSides(a, b, going, coming, Random(from * 31 + to).nextInt(MixStyle.TURNS))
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
