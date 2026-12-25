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
    /** Bu iki şarkının karışımı; olmuyorsa null. [gains] eşit sesin kazançları, desibel. */
    suspend fun prepare(pair: MixPair, gains: (String) -> Double): ReadyMix? {
        val shapes = songs.shapes(listOf(pair.fromSong, pair.toSong)).first().associate { it.songId to it.shape() }
        val plan = MixPlan.of(shapes[pair.fromSong] ?: return null, shapes[pair.toSong] ?: return null, turn = Random(pair.fromSong * 31 + pair.toSong).nextInt(MixStyle.TURNS)) ?: return null
        val files = songs.files(listOf(pair.fromSong, pair.toSong)).associate { it.id to it.mediaUri }
        return try {
            val a = sound.read(files[pair.fromSong] ?: return null, plan.from - LEAD, plan.from + (if (plan.beats == 0) plan.fade else plan.beats * plan.periodA) + SPARE) ?: return null
            val b = sound.read(files[pair.toSong] ?: return null, plan.join - plan.length.coerceAtLeast(plan.join - plan.cue) - LEAD, plan.join + SPARE) ?: return null
            withContext(Dispatchers.Default) { ReadyMix(pair.from, pair.to, MixRender.render(plan, a, b, gains(pair.from), gains(pair.to))) }
        } catch (_: FileNotFoundException) {
            null
        }
    }

    companion object {
        /** Süzgecin oturması ve yerin aranması için önden okunan bölüm. */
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
