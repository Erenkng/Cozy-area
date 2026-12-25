package com.eren.muzik.pc.player

import com.eren.muzik.core.Clock
import com.eren.muzik.data.LibraryRepo
import com.eren.muzik.data.OnlineUri
import com.eren.muzik.data.PlayableSong
import com.eren.muzik.data.ShuffleMode
import com.eren.muzik.pc.audio.Engine
import com.eren.muzik.pc.audio.EngineListener
import com.eren.muzik.pc.audio.OnlineProblem
import com.eren.muzik.pc.audio.PcmStream
import com.eren.muzik.pc.audio.SoundOut
import com.eren.muzik.pc.audio.Track
import com.eren.muzik.player.BeatMeter
import com.eren.muzik.player.DJ
import com.eren.muzik.player.PlayContext
import com.eren.muzik.player.PlayTracker
import com.eren.muzik.player.PlaybackProblem
import com.eren.muzik.player.PlaybackQueue
import com.eren.muzik.player.ProblemKind
import com.eren.muzik.player.QueueEngine
import com.eren.muzik.player.QueueSong
import com.eren.muzik.player.QueueState
import com.eren.muzik.player.RepeatMode
import com.eren.muzik.player.SleepPlan
import com.eren.muzik.player.SleepTimer
import java.io.FileNotFoundException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Dokununca başka listeye geçildiyse geri dönülecek yer. */
class UndoPoint(val state: QueueState, val positionMs: Long)

/**
 * Bilgisayarın oynatıcısı. Sıranın kuralları telefondakiyle aynıdır ([QueueEngine], [PlaybackQueue]); burada yalnız ses
 * motoruna bağlanırlar. [scope] arayüzün iş parçacığıdır, komutlar sırayla işlenir.
 */
class PcPlayer(
    private val library: LibraryRepo,
    private val queue: PlaybackQueue,
    private val scope: CoroutineScope,
    private val clock: Clock,
    private val sleep: SleepTimer,
    private val shuffleMode: suspend () -> ShuffleMode,
    private val saveShuffleMode: suspend (ShuffleMode) -> Unit,
    out: SoundOut,
    val meter: BeatMeter,
    open: (Track, Long) -> PcmStream,
) {
    private val rules = QueueEngine()
    private val lock = Mutex()
    private val tracker = PlayTracker(clock)

    val engine: Engine = Engine(
        out, clock, meter,
        object : EngineListener {
            override fun moved(item: Long) { scope.launch { onMoved(item) } }
            override fun ended() { scope.launch { onEnded() } }
            override fun failed(item: Long, problem: Throwable?) { scope.launch { onFailed(item, problem) } }
        },
        open,
    )

    val state: StateFlow<QueueState> = queue.state
    val problems = queue.problems
    val playing: StateFlow<Boolean> = engine.heard.map { it.playing }.distinctUntilChanged().stateIn(scope, SharingStarted.Eagerly, false)
    val buffering: StateFlow<Boolean> = engine.heard.map { it.buffering && it.playing }.distinctUntilChanged().stateIn(scope, SharingStarted.Eagerly, false)

    private val _undo = MutableStateFlow<UndoPoint?>(null)
    val undo: StateFlow<UndoPoint?> = _undo

    val positionMs: Long get() = if (engine.heard.value.item == null) queue.positionMs else engine.position()

    /** Kullanıcının seçtiği ses, 0-1. DJ konuşurken ve uyku yaklaşırken üstüne kısılır. */
    val volume = MutableStateFlow(1f)
    val ducked = MutableStateFlow(false)

    init {
        scope.launch { volume.collect { applyVolume() } }
        scope.launch { ducked.collect { applyVolume() } }
        scope.launch { combine(queue.state, sleep.plan) { state, plan -> state to plan }.collect { (state, plan) -> engine.setNext(following(state, plan)) } }
        scope.launch {
            playing.collect { on ->
                tracker.setPlaying(on)
                if (on && !tracker.active) begin(queue.state.value.current?.songId)
                if (!on) queue.savePosition(positionMs)
            }
        }
        scope.launch { playing.collectLatest { on -> while (on) { delay(5_000); queue.savePosition(positionMs) } } }
        scope.launch {
            sleep.plan.collectLatest { plan ->
                applyVolume()
                if (plan !is SleepPlan.At) return@collectLatest
                while (true) {
                    delay(200)
                    applyVolume()
                    if (sleep.remainingMs() == 0L) break
                }
                engine.pause()
                sleep.cancel()
            }
        }
    }

    /** Kulak düz azalmayı ani duyar; düğme karesiyle işler. */
    private fun applyVolume() {
        engine.volume = volume.value.let { it * it } * sleep.volume() * if (ducked.value) 0.28f else 1f
    }

    /** Kaldığı yerden, duraklatılmış olarak açılır. */
    suspend fun restore() {
        val state = queue.restore()
        lock.withLock { if (engine.heard.value.item == null && state.items.isNotEmpty()) load(state, queue.positionMs, play = false) }
    }

    private suspend fun following(state: QueueState, plan: SleepPlan?): Track? {
        val now = state.current ?: return null
        if (plan == SleepPlan.EndOfSong) return null
        val next = when (state.repeat) {
            RepeatMode.ONE -> now
            RepeatMode.ALL -> state.items.getOrNull(state.currentIndex + 1) ?: state.items.first()
            RepeatMode.OFF -> state.items.getOrNull(state.currentIndex + 1)
        } ?: return null
        return library.playable(listOf(next.songId)).firstOrNull()?.let { Track(next.id, it.mediaUri) }
    }

    private suspend fun begin(songId: Long?) {
        val song = songId?.let { library.playable(listOf(it)).firstOrNull() } ?: return
        tracker.start(song.id, song.durationMs, playing.value)
    }

    private suspend fun onMoved(item: Long): Unit = lock.withLock {
        tracker.finish(completed = true)?.let(queue::record)
        queue.onCurrentChanged(item)
        engine.setNext(following(queue.state.value, sleep.plan.value))
        begin(queue.state.value.current?.songId)
    }

    private suspend fun onEnded(): Unit = lock.withLock {
        tracker.finish(completed = true)?.let(queue::record)
        val state = queue.state.value
        val slept = sleep.plan.value == SleepPlan.EndOfSong
        if (slept) sleep.cancel()
        // Uyuyunca sıradakinin, liste bitince ilk şarkının başında bekler.
        val at = if (slept) state.items.getOrNull(state.currentIndex + 1) else state.items.firstOrNull()
        if (at != null) load(rules.setCurrent(state, at.id), 0, play = false)
    }

    private suspend fun onFailed(item: Long, problem: Throwable?): Unit = lock.withLock {
        val state = queue.state.value
        val at = state.items.indexOfFirst { it.id == item }
        val song = state.items.getOrNull(at)?.let { library.playable(listOf(it.songId)).firstOrNull() } ?: return@withLock
        val kind = when (problem) {
            is OnlineProblem -> problem.kind
            is FileNotFoundException -> ProblemKind.MISSING
            else -> ProblemKind.BROKEN
        }
        queue.report(PlaybackProblem(song.title, kind))
        tracker.finish(completed = false)
        // İnternet yoksa sıradaki de çalmaz; listeyi baştan sona tüketme.
        if (kind == ProblemKind.OFFLINE || kind == ProblemKind.ONLINE_BUSY || kind == ProblemKind.ONLINE_ENGINE || ++failures > 3) return@withLock
        state.items.getOrNull(at + 1)?.let { load(rules.setCurrent(state, it.id), 0, play = true) }
    }

    private var failures = 0

    private fun command(action: suspend () -> Unit) {
        scope.launch { lock.withLock { action() } }
    }

    private suspend fun load(state: QueueState, positionMs: Long, play: Boolean) {
        val songs = library.playable(state.items.map { it.songId }).associateBy { it.id }
        val kept = state.items.filter { it.songId in songs }
        val current = state.current?.takeIf { it in kept } ?: kept.firstOrNull() ?: return
        val next = state.copy(items = kept, currentIndex = kept.indexOf(current))
        queue.update(next, positionMs)
        start(next, positionMs, play)
    }

    private suspend fun start(state: QueueState, positionMs: Long, play: Boolean) {
        val item = state.current ?: return
        val song = library.playable(listOf(item.songId)).firstOrNull() ?: return
        tracker.finish(completed = false)?.let(queue::record)
        engine.load(Track(item.id, song.mediaUri), positionMs, play)
        engine.setNext(following(state, sleep.plan.value))
        tracker.start(song.id, song.durationMs, play)
    }

    fun play(songs: List<Long>, tapped: Long, from: PlayContext) = begin(songs, tapped, from, queue.state.value.shuffle)

    /** "Çal" düğmesi: karıştırma açık kalmış olsa da baştan, sırayla. */
    fun playInOrder(songs: List<Long>, from: PlayContext) {
        songs.firstOrNull()?.let { begin(songs, it, from, shuffle = false) }
    }

    fun shuffleAll(songs: List<Long>, from: PlayContext) = begin(songs, null, from, shuffle = true)

    private fun begin(songs: List<Long>, tapped: Long?, from: PlayContext, shuffle: Boolean) = command {
        failures = 0
        val playable = library.playable(songs)
        val before = UndoPoint(queue.state.value, positionMs)
        val state = rules.playList(before.state, playable.map { it.toQueueSong() }, tapped, from, shuffle, shuffleMode())
        if (state === before.state) return@command
        load(state, 0, play = true)
        if (before.state.items.isNotEmpty() && before.state.context != from) _undo.value = before
    }

    /** DJ'in ve mix'in ilk bölümü: sırayla, tekrar kapalı. */
    fun startDj(songs: List<Long>, from: PlayContext = DJ) = command {
        failures = 0
        val playable = library.playable(songs)
        if (playable.isEmpty()) return@command
        val before = UndoPoint(queue.state.value, positionMs)
        load(rules.playList(before.state.copy(repeat = RepeatMode.OFF), playable.map { it.toQueueSong() }, playable.first().id, from, shuffle = false), 0, play = true)
        if (before.state.items.isNotEmpty() && before.state.context != from) _undo.value = before
    }

    /** Çalan şarkı kesilmeden listenin kalanı bırakılır; sıra bundan böyle [from]'undur. */
    fun steer(from: PlayContext) = command {
        val state = queue.state.value
        if (state.items.isEmpty()) return@command
        val before = UndoPoint(state, positionMs)
        queue.update(rules.extend(state, emptyList(), replace = true).copy(context = from, shuffle = false, repeat = RepeatMode.OFF), positionMs)
        engine.play()
        if (state.context != from) _undo.value = before
    }

    /** Sıradaki bölüm. [now] ise bekleyenlerin yerine geçer ve hemen çalar. Bu arada başka liste açıldıysa eklenmez. */
    fun extendDj(songs: List<Long>, now: Boolean, from: PlayContext = DJ) = command {
        val state = queue.state.value
        if (state.context != from || state.items.isEmpty()) return@command
        val next = rules.extend(state, songs, replace = now)
        val first = if (now) next.items.firstOrNull { it.id > state.items.maxOf { item -> item.id } } else null
        if (first != null) load(rules.setCurrent(next, first.id), 0, play = true) else queue.update(next, positionMs)
    }

    fun undoListChange() = command {
        val point = _undo.value ?: return@command
        _undo.value = null
        load(point.state, point.positionMs, playing.value)
    }

    fun dismissUndo() {
        _undo.value = null
    }

    fun togglePlay() = command {
        if (engine.heard.value.playing) engine.pause() else resume()
    }

    fun setPlaying(on: Boolean) = command { if (on) resume() else engine.pause() }

    private suspend fun resume() {
        failures = 0
        // Çalınamayan ya da biten şarkı baştan açılır.
        if (engine.idle) start(queue.state.value, positionMs, play = true) else engine.play()
    }

    fun next() = command {
        val state = queue.state.value
        val next = state.items.getOrNull(state.currentIndex + 1) ?: state.items.firstOrNull()?.takeIf { state.repeat == RepeatMode.ALL } ?: return@command
        go(next.id, engine.heard.value.playing)
    }

    /** Şarkı ilerlediyse başa sarar, başındaysa önceki şarkı. */
    fun previous() = command {
        val state = queue.state.value
        val before = state.items.getOrNull(state.currentIndex - 1)
        if (positionMs > 3_000 || before == null) engine.seek(0) else go(before.id, engine.heard.value.playing)
    }

    fun seekTo(positionMs: Long) = command {
        engine.seek(positionMs)
        queue.savePosition(positionMs)
    }

    fun jumpTo(itemId: Long, play: Boolean = true) = command { go(itemId, play || engine.heard.value.playing) }

    private suspend fun go(itemId: Long, play: Boolean) {
        failures = 0
        val state = rules.setCurrent(queue.state.value, itemId)
        queue.update(state, 0)
        start(state, 0, play)
    }

    fun addToQueue(songIds: List<Long>) = command {
        val empty = queue.state.value.items.isEmpty()
        val state = songIds.fold(queue.state.value, rules::addToQueue)
        if (empty) load(state, 0, play = false) else queue.update(state, positionMs)
    }

    fun removeFromQueue(itemId: Long) = command {
        val state = queue.state.value
        val current = state.current?.id == itemId
        val next = rules.remove(state, itemId)
        if (next.items.isEmpty()) engine.stop()
        queue.update(next, if (current) 0 else positionMs)
        if (current && next.items.isNotEmpty()) start(next, 0, engine.heard.value.playing)
    }

    fun moveInQueue(from: Int, to: Int) = command { queue.update(rules.move(queue.state.value, from, to), positionMs) }

    /** Biçimi değiştirir ve sıradakileri hemen yeniden karar; null ise karıştırma kapanır. */
    fun shuffleAs(mode: ShuffleMode?) = command {
        if (mode != null) saveShuffleMode(mode)
        val state = queue.state.value
        val songs = library.playable(state.items.map { it.songId }).map { it.toQueueSong() }
        queue.update(rules.setShuffle(state, mode != null, songs, mode ?: ShuffleMode.SMART), positionMs)
    }

    fun toggleShuffle() = command {
        val state = queue.state.value
        val songs = library.playable(state.items.map { it.songId }).map { it.toQueueSong() }
        queue.update(rules.setShuffle(state, !state.shuffle, songs, shuffleMode()), positionMs)
    }

    fun cycleRepeat() = command {
        val state = queue.state.value
        queue.update(state.copy(repeat = RepeatMode.entries[(state.repeat.ordinal + 1) % RepeatMode.entries.size]), positionMs)
    }

    /** Pencere kapanırken; kaldığı yer kaydedilir. */
    suspend fun close() = lock.withLock {
        tracker.finish(completed = false)?.let(queue::record)
        queue.savePosition(positionMs)
        engine.close()
    }

    private fun PlayableSong.toQueueSong() = QueueSong(id, artistId, neverPlay, missing, liked, playCount, justPlayed = clock.wallMs() - (lastPlayedAt ?: 0) < JUST_PLAYED_MS, addedAt)

    private companion object {
        const val JUST_PLAYED_MS = 6L * 60 * 60 * 1000
    }
}

val PlayableSong.online: Boolean get() = OnlineUri.key(mediaUri) != null
