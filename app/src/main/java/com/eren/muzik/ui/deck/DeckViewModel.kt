package com.eren.muzik.ui.deck

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.eren.muzik.MuzikApp
import com.eren.muzik.data.PlayableSong
import com.eren.muzik.deck.DeckEngine
import com.eren.muzik.mix.BeatGrid
import com.eren.muzik.mix.Pcm
import com.eren.muzik.mix.Wave
import com.eren.muzik.player.SideSpeaker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException

/** [beat] vuruşun süresi, saniye; bilinmiyorsa null. */
class DeckView(val song: PlayableSong, val engine: DeckEngine, val beat: BeatGrid?)

enum class DeckTrouble { NOTHING, AWAY, UNREADABLE, /** Oynatıcıdan ya da başka uygulamadan ses başladı; plak bırakıldı. */ GIVEN }

/** Çalan şarkıyı elle çevrilen plağa alır; sayfa kapanınca oynatıcı plağın kaldığı yerden sürer. */
class DeckViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as MuzikApp).container
    private var speaker: SideSpeaker? = null
    private var job: Job? = null

    private val _deck = MutableStateFlow<DeckView?>(null)
    val deck: StateFlow<DeckView?> = _deck
    private val _wave = MutableStateFlow<Wave?>(null)
    val wave: StateFlow<Wave?> = _wave
    private val _trouble = MutableStateFlow<DeckTrouble?>(null)
    val trouble: StateFlow<DeckTrouble?> = _trouble
    val touch: StateFlow<Boolean> = container.settings.deckTouch.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    fun open() {
        if (job?.isActive == true || _deck.value != null) return
        _trouble.value = null
        job = viewModelScope.launch {
            val item = container.playerConnection.queueState.value.current
            val song = item?.let { container.libraryRepo.playable(listOf(it.songId)).firstOrNull() }
            if (song == null) {
                _trouble.value = DeckTrouble.NOTHING
                return@launch
            }
            val uri = container.songDao.files(listOf(song.id)).firstOrNull()?.mediaUri
            if (uri == null || !container.songSound.ready(uri)) {
                _trouble.value = DeckTrouble.AWAY
                return@launch
            }
            val whole = song.durationMs / 1_000.0
            val first = container.playhead()?.takeIf { it.item == item.id }?.positionMs?.div(1_000.0) ?: 0.0
            val part = piece(uri, first, whole)
            if (part == null) {
                _trouble.value = DeckTrouble.UNREADABLE
                return@launch
            }
            val shape = container.songDao.shapes(listOf(song.id)).first().firstOrNull()?.shape()
            val beat = shape?.let { if (first < whole / 2) it.head ?: it.tail else it.tail ?: it.head }?.takeIf { it.trust >= 0.6 }
            // Okurken müzik sürdü: plak, oynatıcının şimdiki yerinden devralır.
            val head = container.playhead()?.takeIf { it.item == item.id }
            val at = (head?.positionMs?.div(1_000.0) ?: first).coerceIn(part.start / RATE, part.end / RATE - 1)
            if (head?.playing == true) {
                container.playerConnection.togglePlay()
                container.playing.first { !it }
            }
            val engine = DeckEngine(part, at * RATE, (beat?.period ?: 0.5) * RATE, (beat?.first ?: 0.0) * RATE, (whole * RATE).toLong(), container.levelGain())
            val out = SideSpeaker(getApplication(), quick = true, onEnd = { viewModelScope.launch { leave(play = false); _trouble.value = DeckTrouble.GIVEN } }) { engine.render(it); true }
            _wave.value = withContext(Dispatchers.Default) { Wave.of(part) }
            _deck.value = DeckView(song, engine, beat)
            speaker = out
            out.start()
            follow(uri, whole, engine, part)
        }
    }

    /** Bölümün ucuna yaklaşınca sonraki bölümü okur; plak duymadan ona geçer. */
    private suspend fun follow(uri: String, whole: Double, engine: DeckEngine, first: Pcm) {
        var part = first
        while (true) {
            delay(400)
            val at = engine.place / RATE
            val short = at > part.end / RATE - 22 && part.end / RATE < whole - 0.5
            val early = at < part.start / RATE + 6 && part.start > 0
            if (!short && !early) continue
            val next = piece(uri, at, whole) ?: continue
            engine.swap(next)
            _wave.value = withContext(Dispatchers.Default) { Wave.of(next) }
            part = next
        }
    }

    private suspend fun piece(uri: String, at: Double, whole: Double): Pcm? = try {
        container.songSound.read(uri, (at - BEHIND).coerceAtLeast(0.0), minOf(at + AHEAD, whole))
    } catch (_: FileNotFoundException) {
        null
    }

    /** Plağı bırakır; oynatıcı aynı yerden sürer. [play] false ise duraklamış kalır. */
    fun leave(play: Boolean = true) {
        job?.cancel()
        job = null
        val now = _deck.value ?: return
        _deck.value = null
        speaker?.stop()
        speaker = null
        _wave.value = null
        // Sayfa açıkken şarkı değiştiyse yeri taşınmaz.
        if (container.playerConnection.queueState.value.current?.songId != now.song.id) return
        container.playerConnection.seekTo((now.engine.place / RATE * 1_000).toLong())
        if (play && now.engine.motor && !container.playing.value) container.playerConnection.togglePlay()
    }

    override fun onCleared() = leave(play = false)

    private companion object {
        const val RATE = Pcm.RATE.toDouble()

        /** Bellekte duran bölüm: geriye çevirmek ve önden okumak için. */
        const val BEHIND = 20.0
        const val AHEAD = 70.0
    }
}
