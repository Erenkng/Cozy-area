package com.eren.muzik.ui.mix

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.eren.muzik.MuzikApp
import com.eren.muzik.data.PlayableSong
import com.eren.muzik.mix.Mix
import com.eren.muzik.mix.MixChoice
import com.eren.muzik.mix.MixHand
import com.eren.muzik.mix.MixRender
import com.eren.muzik.mix.MixSides
import com.eren.muzik.mix.Pcm
import com.eren.muzik.mix.Wave
import com.eren.muzik.player.SideSpeaker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Düzenlenen iki şarkı. */
class MixPairView(val from: PlayableSong, val to: PlayableSong)

/** Dinlenmiş bölümler. [auto] uygulamanın seçtiği geçiş; hiçbiri uymuyorsa null. */
class MixStage(val sides: MixSides, val going: Wave, val coming: Wave, val auto: MixChoice?)

enum class MixTrouble { AWAY, UNREADABLE }

/** [line] çizginin el değiştirme anına göre yeri, saniye. */
data class MixTrial(val line: Float)

class MixEditViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as MuzikApp).container
    private var key: Triple<Long, Long, Long>? = null
    private var loading: Job? = null
    private var trying: Job? = null
    private var speaker: SideSpeaker? = null

    private val _pair = MutableStateFlow<MixPairView?>(null)
    val pair: StateFlow<MixPairView?> = _pair
    private val _stage = MutableStateFlow<MixStage?>(null)
    val stage: StateFlow<MixStage?> = _stage
    private val _trouble = MutableStateFlow<MixTrouble?>(null)
    val trouble: StateFlow<MixTrouble?> = _trouble

    /** Elle seçilen; null iken uygulama seçer. */
    private val _choice = MutableStateFlow<MixChoice?>(null)
    val choice: StateFlow<MixChoice?> = _choice
    private val _trial = MutableStateFlow<MixTrial?>(null)
    val trial: StateFlow<MixTrial?> = _trial

    fun open(list: Long, from: Long, to: Long) {
        if (key == Triple(list, from, to)) return
        key = Triple(list, from, to)
        quiet()
        _pair.value = null
        _stage.value = null
        _trouble.value = null
        loading?.cancel()
        loading = viewModelScope.launch {
            _choice.value = container.collectionRepo.mix(list).first().choices[from to to]
            val songs = container.libraryRepo.playable(listOf(from, to)).associateBy { it.id }
            val a = songs[from]
            val b = songs[to]
            if (a == null || b == null) return@launch
            _pair.value = MixPairView(a, b)
            val files = container.songDao.files(listOf(from, to))
            // Dosyası silinmiş şarkı bu listede yoktur.
            if (files.size < 2 || files.any { !container.songSound.ready(it.mediaUri) }) {
                _trouble.value = MixTrouble.AWAY
                return@launch
            }
            container.soundScan.measure(listOf(from, to))
            val sides = container.mixDirector.sides(from, to)
            if (sides == null) {
                _trouble.value = MixTrouble.UNREADABLE
                return@launch
            }
            _stage.value = withContext(Dispatchers.Default) { MixStage(sides, Wave.of(sides.going), Wave.of(sides.coming), sides.auto()?.let(MixHand::of)) }
        }
    }

    /** null: yine uygulama seçsin. */
    fun set(value: MixChoice?) {
        val (list, from, to) = key ?: return
        val sides = _stage.value?.sides ?: return
        quiet()
        val fitted = value?.let { MixHand.fit(it, sides.a, sides.b) }
        _choice.value = fitted
        viewModelScope.launch { container.collectionRepo.setMixChoice(list, from, to, fitted) }
    }

    /** Geçişi, öncesi ve sonrasıyla birkaç saniye çalar. Çalan müzik duraklar. */
    fun tryOut() {
        if (_trial.value != null) return quiet()
        val stage = _stage.value ?: return
        val chosen = _choice.value ?: stage.auto
        _trial.value = MixTrial(-BEFORE.toFloat())
        trying = viewModelScope.launch {
            val (sound, middle) = withContext(Dispatchers.Default) { trial(stage.sides, chosen) }
            if (container.playing.value) container.playerConnection.togglePlay()
            // Oynatıcı ses odağını bıraksın ki bizimkini geri almasın.
            container.playing.first { !it }
            var at = 0
            val out = SideSpeaker(getApplication(), quick = false, onEnd = { viewModelScope.launch { quiet() } }) { part ->
                if (at >= sound.size) false else {
                    val count = minOf(part.size, sound.size - at)
                    sound.copyInto(part, 0, at, at + count)
                    part.fill(0, count)
                    at += count
                    true
                }
            }
            speaker = out
            if (!out.start()) return@launch quiet()
            while (true) {
                _trial.value = MixTrial((out.heard - middle) / Pcm.RATE.toFloat())
                kotlinx.coroutines.delay(16)
            }
        }
    }

    fun quiet() {
        trying?.cancel()
        trying = null
        speaker?.stop()
        speaker = null
        _trial.value = null
    }

    override fun onCleared() = quiet()

    companion object {
        private const val BEFORE = 5
        private const val AFTER = 5

        /** Denenecek ses ve el değiştirme anının içindeki karesi. [choice] null ya da geçişsizse biri biter, öteki başlar. */
        internal fun trial(sides: MixSides, choice: MixChoice?): Pair<ShortArray, Int> {
            fun piece(pcm: Pcm, from: Double, seconds: Int) = pcm.part(from, from + seconds).samples
            val plan = choice?.let(sides::plan)
            if (plan == null) {
                val before = piece(sides.going, sides.a.end - BEFORE, BEFORE)
                return before + piece(sides.coming, sides.b.start, 2 * AFTER) to before.size / 2
            }
            val near = sides.around(plan)
            val mix: Mix = MixRender.render(plan, near.going, near.coming, 0.0, 0.0)
            val before = piece(sides.going, plan.from - BEFORE, BEFORE)
            val middle = before.size / 2 + mix.length / 2
            return before + mix.sound.copyOf(mix.length * 2) + piece(sides.coming, plan.join, AFTER) to middle
        }
    }
}
