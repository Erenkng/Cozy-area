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

/** Sıradaki geçişi önceden hazırlar. Hazır değilse ya da uygun değilse şarkılar her zamanki gibi art arda çalar. */
class MixDirector(private val songs: SongDao, private val sound: SongSound) {
    /**
     * Bu iki şarkının karışımı; olmuyorsa null. [gains] eşit sesin kazançları, desibel. Gidenin sonu ile gelenin başı
     * açılıp dinlenir, geçişin yeri ona göre seçilir ([Scout]); aynı parça sonra karıştırılır, dosya ikinci kez açılmaz.
     */
    suspend fun prepare(pair: MixPair, gains: (String) -> Double): ReadyMix? {
        val shapes = songs.shapes(listOf(pair.fromSong, pair.toSong)).first().associate { it.songId to it.shape() }
        val a = shapes[pair.fromSong] ?: return null
        val b = shapes[pair.toSong] ?: return null
        val files = songs.files(listOf(pair.fromSong, pair.toSong)).associate { it.id to it.mediaUri }
        return try {
            var going = sound.read(files[pair.fromSong] ?: return null, a.bodyEnd - Scout.TAIL - LEAD, minOf(a.end, a.bodyEnd + Scout.OUTRO) + SPARE) ?: return null
            var coming = sound.read(files[pair.toSong] ?: return null, b.start - LEAD, minOf(b.end, b.bodyStart + Scout.HEAD) + SPARE) ?: return null
            withContext(Dispatchers.Default) {
                val turn = Random(pair.fromSong * 31 + pair.toSong).nextInt(MixStyle.TURNS)
                val plan = Scout.plan(heard(a, going), heard(b, coming), going, coming, turn) ?: return@withContext null
                // Dinlenen iki dakikadan yalnız karışacak saniyeler kalır.
                going = going.part(plan.from - LEAD, plan.from + maxOf(plan.length, plan.beats * plan.periodA) + 2 * SPARE)
                coming = coming.part(plan.join - maxOf(plan.length, plan.beats * plan.periodB) - LEAD, plan.join + 2 * SPARE)
                ReadyMix(pair.from, pair.to, MixRender.render(plan, going, coming, gains(pair.from), gains(pair.to)))
            }
        } catch (_: FileNotFoundException) {
            null
        }
    }

    private fun heard(shape: SongShape, pcm: Pcm) = Heard(shape, Ear.of(pcm), pcm.start / Pcm.RATE.toDouble())

    companion object {
        /** Yerin aranması için önden okunan bölüm. */
        private const val LEAD = 0.6
        private const val SPARE = 0.2

        /** Bu sırada karışma var mı? Albüm sırayla çalınıyorsa hiç yok: sanatçının dizdiği gibi kalır. */
        fun wanted(mode: MixMode, state: QueueState): Boolean = when (mode) {
            MixMode.OFF -> false
            MixMode.DJ -> state.context == DJ || state.context?.type == Radio.TYPE
            MixMode.ALWAYS -> state.context?.type != "album" || state.shuffle
        }

        /** Çalan ile sıradaki. Tek şarkı tekrarında ve son şarkıda null. */
        fun next(mode: MixMode, state: QueueState): MixPair? {
            if (!wanted(mode, state) || state.repeat == RepeatMode.ONE) return null
            val now = state.current ?: return null
            val next = state.items.getOrNull(state.currentIndex + 1)?.takeIf { it.songId != now.songId } ?: return null
            return MixPair(now.id.toString(), now.songId, next.id.toString(), next.songId)
        }
    }
}
