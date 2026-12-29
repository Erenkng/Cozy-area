package com.eren.muzik.player

import androidx.media3.common.MediaItem
import android.content.ComponentName
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.eren.muzik.data.LibraryRepo
import com.eren.muzik.core.Clock
import com.eren.muzik.data.PlayableSong
import com.eren.muzik.data.ShuffleMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Ekranın bildiği her şey. [song] oynatıcının çaldığını söylediği şarkıdır, ekranın tahmini değil. */
data class NowPlaying(
    val song: PlayableSong? = null,
    val isPlaying: Boolean = false,
    /** Başka uygulama sesi vermediği için çalamadı: "Çalmak için dokun". */
    val waitingForTap: Boolean = false,
    val shuffle: Boolean = false,
    val repeat: RepeatMode = RepeatMode.OFF,
    val quality: AudioQuality? = null,
    /** Çevrimiçi şarkının sesi bekleniyor. */
    val connecting: Boolean = false,
)

/** Liste değişince eskiye dönmek için. */
data class UndoPoint(val state: QueueState, val positionMs: Long)

/** Ekran ile PlaybackService arasındaki tek kapı. Ana iş parçacığında kullanılır. */
class PlayerConnection(
    private val context: Context,
    private val library: LibraryRepo,
    private val queue: PlaybackQueue,
    private val mediaItems: MediaItems,
    private val scope: CoroutineScope,
    /** Karıştırmanın biçimi; ayarlarda saklanır. */
    private val shuffleMode: suspend () -> ShuffleMode,
    private val saveShuffleMode: suspend (ShuffleMode) -> Unit,
    private val clock: Clock,
    /** Karışım sürerken oynatıcının konumundan duyulan yer. */
    private val heard: (itemId: Long?, rawMs: Long) -> Long = { _, raw -> raw },
    private val engine: QueueEngine = QueueEngine(),
) {
    private data class PlayerStatus(
        val itemId: Long? = null, val isPlaying: Boolean = false, val waiting: Boolean = false, val quality: AudioQuality? = null,
        val buffering: Boolean = false,
    )

    private val status = MutableStateFlow(PlayerStatus())
    private var controller: MediaController? = null

    /** Bağlanma ve sıra değişiklikleri üst üste binmesin. */
    private val lock = Mutex()

    private val _undo = MutableStateFlow<UndoPoint?>(null)
    val undo: StateFlow<UndoPoint?> = _undo

    val queueState: StateFlow<QueueState> = queue.state

    val problems: SharedFlow<PlaybackProblem> = queue.problems

    @OptIn(ExperimentalCoroutinesApi::class)
    val nowPlaying: Flow<NowPlaying> = combine(
        combine(status, queue.state) { player, state ->
            state.items.find { it.id == player.itemId }?.songId ?: state.current?.songId
        }.distinctUntilChanged().flatMapLatest { id -> if (id == null) flowOf(null) else library.song(id) },
        status,
        queue.state.map { it.shuffle to it.repeat }.distinctUntilChanged(),
    ) { song, player, (shuffle, repeat) -> 
        NowPlaying(song, player.isPlaying, player.waiting, shuffle, repeat, player.quality, player.buffering && song?.online == true)
    }

    private val _speed = MutableStateFlow(1f)

    /** Çalma hızı; sesin tonu değişmez. Uygulama kapanınca 1'e döner. */
    val speed: StateFlow<Float> = _speed

    fun setSpeed(value: Float) = command { it.setPlaybackSpeed(value) }

    val positionMs: Long
        get() = controller?.takeIf { it.mediaItemCount > 0 }?.currentPosition?.let { heard(queue.state.value.current?.id, it) } ?: queue.positionMs

    /** Uygulama açılınca çağrılır; son sıra ve konum geri gelir ama çalmaya başlamaz. */
    fun connect() = command {}

    /** Ekran kapanınca bırakılır; çalma servisin işidir, sürer. */
    fun release() {
        scope.launch {
            lock.withLock {
                controller?.release()
                controller = null
            }
        }
    }

    fun play(songs: List<Long>, tapped: Long, from: PlayContext) =
        start(songs, tapped, from, shuffle = queue.state.value.shuffle)

    /** Sesle istenen: ne olduğunu servis bulur (car/CarLibrary); araçta söylenenle aynı yol. */
    fun ask(words: String) = command { player ->
        player.setMediaItem(MediaItem.Builder().setRequestMetadata(MediaItem.RequestMetadata.Builder().setSearchQuery(words).build()).build())
        player.prepare()
        player.play()
    }

    /** Listenin başındaki "Çal": karıştırma açık kalmış olsa da baştan, sırayla. */
    fun playInOrder(songs: List<Long>, from: PlayContext) {
        songs.firstOrNull()?.let { start(songs, it, from, shuffle = false) }
    }

    /** DJ'in ilk bölümü: sırayla, tekrar kapalı. */
    fun startDj(songs: List<Long>, from: PlayContext = DJ) = command { player ->
        val playable = library.playable(songs)
        val before = UndoPoint(queue.state.value, positionMs)
        val state = engine.playList(before.state.copy(repeat = RepeatMode.OFF), playable.map { it.toQueueSong(clock.wallMs()) }, playable.firstOrNull()?.id, from, shuffle = false)
        if (playable.isEmpty()) return@command
        load(player, state, 0, playable)
        player.play()
        if (before.state.items.isNotEmpty() && before.state.context != from) _undo.value = before
    }

    /** Çalan şarkı kesilmeden listenin kalanı bırakılır; sıra bundan böyle [from]'undur. Elle eklenenler kalır. */
    fun steer(from: PlayContext) = command { player ->
        val state = queue.state.value
        if (state.items.isEmpty()) return@command
        val before = UndoPoint(state, positionMs)
        player.repeatMode = RepeatMode.OFF.toPlayer()
        rearrange(player, engine.extend(state, emptyList(), replace = true).copy(context = from, shuffle = false, repeat = RepeatMode.OFF))
        player.play()
        if (state.context != from) _undo.value = before
    }

    /** DJ'in sıradaki bölümü. [now] ise bekleyenlerin yerine geçer ve hemen çalar. Bu sırada başka liste açıldıysa eklenmez. */
    fun extendDj(songs: List<Long>, now: Boolean, from: PlayContext = DJ) = command { player ->
        val state = queue.state.value
        if (state.context != from || state.items.isEmpty()) return@command
        val next = engine.extend(state, songs, replace = now)
        rearrange(player, next)
        if (now) {
            val first = next.items.indexOfFirst { it.id > (state.items.maxOf { item -> item.id }) }
            if (first >= 0) player.seekTo(first, 0)
            player.play()
        }
    }

    /** Çalan kesilmeden, listeden gelip bekleyenlerin yerine bunlar geçer. */
    fun swapDj(songs: List<Long>, from: PlayContext = DJ) = command { player ->
        val state = queue.state.value
        if (state.context == from && state.items.isNotEmpty()) rearrange(player, engine.extend(state, songs, replace = true))
    }

    fun shuffleAll(songs: List<Long>, from: PlayContext) = start(songs, null, from, shuffle = true)

    private fun start(songs: List<Long>, tapped: Long?, from: PlayContext, shuffle: Boolean) = command { player ->
        val playable = library.playable(songs)
        val before = UndoPoint(queue.state.value, positionMs)
        val state = engine.playList(before.state, playable.map { it.toQueueSong(clock.wallMs()) }, tapped, from, shuffle, shuffleMode())
        if (state === before.state) return@command
        load(player, state, 0, playable)
        player.play()
        if (before.state.items.isNotEmpty() && before.state.context != from) _undo.value = before
    }

    fun undoListChange() = command { player ->
        val point = _undo.value ?: return@command
        _undo.value = null
        val playing = player.isPlaying
        // Kimlikler eski sıranınkiler; geç gelen bildirimler yeni sıraya ait olduğu için yok sayılır.
        load(player, point.state, point.positionMs, library.playable(point.state.items.map { it.songId }))
        if (playing) player.play()
    }

    fun dismissUndo() {
        _undo.value = null
    }

    fun togglePlay() = command { player ->
        if (player.isPlaying || (player.playWhenReady && player.playbackState == Player.STATE_BUFFERING)) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_ENDED) player.seekToDefaultPosition(0)
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
            player.play()
        }
    }

    fun next() = command { it.seekToNextMediaItem() }

    /** Şarkı ilerlediyse başa sarar, başındaysa önceki şarkı. */
    fun previous() = command { it.seekToPrevious() }

    fun seekTo(positionMs: Long) = command { it.seekTo(positionMs) }

    /** [play] false ise çalıyorsa çalmaya, duruyorsa durmaya devam eder. */
    fun jumpTo(itemId: Long, play: Boolean = true) = command { player ->
        val index = queue.state.value.items.indexOfFirst { it.id == itemId }
        if (index >= 0) {
            player.seekTo(index, 0)
            if (play) player.play()
        }
    }

    fun addToQueue(songId: Long) = command { player ->
        if (queue.state.value.items.isEmpty()) {
            val song = library.playable(listOf(songId))
            load(player, engine.addToQueue(QueueState(), songId), 0, song)
        } else {
            rearrange(player, engine.addToQueue(queue.state.value, songId))
        }
    }

    /** Geçmişten: şarkı hemen çalar, sıra bozulmaz, ondan sonra kaldığı yerden sürer. */
    fun playAgain(songId: Long) = command { player ->
        val state = queue.state.value
        when {
            state.items.isEmpty() -> load(player, engine.insertNext(QueueState(), songId), 0, library.playable(listOf(songId)))
            state.current?.songId == songId -> player.seekTo(0)
            else -> {
                val next = engine.insertNext(state, songId)
                val index = next.currentIndex + 1
                val item = mediaItems.of(listOf(next.items[index])).firstOrNull() ?: return@command
                queue.update(next, player.currentPosition)
                player.addMediaItem(index, item)
                player.seekTo(index, 0)
            }
        }
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
        player.play()
    }

    fun addAllToQueue(songIds: List<Long>) = command { player ->
        val state = songIds.fold(queue.state.value, engine::addToQueue)
        if (queue.state.value.items.isEmpty()) load(player, state, 0, library.playable(songIds)) else rearrange(player, state)
    }

    fun removeFromQueue(itemId: Long) = command { player ->
        val state = queue.state.value
        val index = state.items.indexOfFirst { it.id == itemId }
        if (index < 0) return@command
        queue.update(engine.remove(state, itemId), player.currentPosition)
        player.removeMediaItem(index)
    }

    fun moveInQueue(from: Int, to: Int) = command { player ->
        queue.update(engine.move(queue.state.value, from, to), player.currentPosition)
        player.moveMediaItem(from, to)
    }

    fun toggleShuffle() = command { player ->
        val state = queue.state.value
        val songs = library.playable(state.items.map { it.songId }).map { it.toQueueSong(clock.wallMs()) }
        rearrange(player, engine.setShuffle(state, !state.shuffle, songs, shuffleMode()))
    }

    /** Biçimi değiştirir ve sıradakileri hemen yeniden karar; null ise karıştırma kapanır. Aynı biçim yeniden karar. */
    fun shuffleAs(mode: ShuffleMode?) = command { player ->
        if (mode != null) saveShuffleMode(mode)
        val state = queue.state.value
        val songs = library.playable(state.items.map { it.songId }).map { it.toQueueSong(clock.wallMs()) }
        rearrange(player, engine.setShuffle(state, mode != null, songs, mode ?: ShuffleMode.SMART))
    }

    fun cycleRepeat() = command { player ->
        val state = queue.state.value
        val next = RepeatMode.entries[(state.repeat.ordinal + 1) % RepeatMode.entries.size]
        queue.update(state.copy(repeat = next), player.currentPosition)
        player.repeatMode = next.toPlayer()
    }

    /** Sırayı baştan yükler. Önce çalacak şarkı verilir ki ses bin şarkılık listeyi beklemesin. */
    private fun load(player: MediaController, state: QueueState, positionMs: Long, songs: List<PlayableSong>) {
        val (all, index) = settle(state, positionMs, songs) ?: return
        player.setMediaItem(all[index], positionMs)
        player.repeatMode = state.repeat.toPlayer()
        player.prepare()
        player.addMediaItems(all.drop(index + 1))
        player.addMediaItems(0, all.take(index))
    }

    /** Sırayı kaydeder; oynatıcıya verilecek öğeler ve çalacak olanın yeri. Çalınacak bir şey yoksa null. */
    private fun settle(state: QueueState, positionMs: Long, songs: List<PlayableSong>): Pair<List<MediaItem>, Int>? {
        val byId = songs.associateBy { it.id }
        // Sıradaki yer ile oynatıcıdaki yer aynı kalsın diye silinmiş şarkılar baştan atılır.
        val kept = state.items.filter { it.songId in byId }
        val current = state.current?.takeIf { it in kept } ?: kept.firstOrNull() ?: return null
        val index = kept.indexOf(current)
        queue.update(state.copy(items = kept, currentIndex = index), positionMs)
        return kept.map { mediaItems.of(it, byId.getValue(it.songId)) } to index
    }

    /**
     * Araç ekranı: listeyi oynatıcıya servisin kendisi yükler, burada yalnız sıra kurulur. [tapped] null ise karışık
     * çalar. Çalınacak bir şey yoksa null.
     */
    suspend fun arrange(songs: List<Long>, tapped: Long?, from: PlayContext, shuffle: Boolean): Pair<List<MediaItem>, Int>? = lock.withLock {
        val playable = library.playable(songs)
        val before = queue.state.value
        val state = engine.playList(before, playable.map { it.toQueueSong(clock.wallMs()) }, tapped, from, shuffle, shuffleMode())
        if (state === before) null else settle(state, 0, playable)
    }

    /** Çalan şarkıyı kesmeden çevresini değiştirir. */
    private suspend fun rearrange(player: MediaController, state: QueueState) {
        val items = mediaItems.of(state.items)
        val position = player.currentPosition
        queue.update(state, position)
        val playing = player.currentMediaItemIndex
        if (playing + 1 < player.mediaItemCount) player.removeMediaItems(playing + 1, player.mediaItemCount)
        if (playing > 0) player.removeMediaItems(0, playing)
        player.addMediaItems(items.drop(state.currentIndex + 1))
        player.addMediaItems(0, items.take(state.currentIndex))
    }

    private fun command(action: suspend (MediaController) -> Unit) {
        scope.launch { lock.withLock { action(connected()) } }
    }

    private suspend fun connected(): MediaController {
        controller?.takeIf { it.isConnected }?.let { return it }
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        val player = suspendCancellableCoroutine { waiting ->
            future.addListener(
                {
                    try {
                        waiting.resume(future.get())
                    } catch (e: Exception) {
                        waiting.resumeWithException(e)
                    }
                },
                ContextCompat.getMainExecutor(context),
            )
        }
        controller = player
        player.addListener(object : Player.Listener {
            override fun onEvents(source: Player, events: Player.Events) = publish(player)
        })
        val state = queue.restore()
        if (player.mediaItemCount == 0 && state.items.isNotEmpty()) {
            load(player, state, queue.positionMs, library.playable(state.items.map { it.songId }))
        }
        publish(player)
        return player
    }

    private fun publish(player: Player) {
        _speed.value = player.playbackParameters.speed
        status.value = PlayerStatus(
            itemId = player.currentMediaItem?.mediaId?.toLongOrNull(),
            isPlaying = player.isPlaying,
            waiting = player.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE,
            buffering = player.playWhenReady && player.playbackState == Player.STATE_BUFFERING,
            quality = player.currentTracks.groups.firstOrNull { it.type == C.TRACK_TYPE_AUDIO }?.getTrackFormat(0)?.toQuality(),
        )
    }

    private fun Format.toQuality() = AudioQuality(
        sampleRate = sampleRate.takeIf { it > 0 },
        bits = when (pcmEncoding) {
            C.ENCODING_PCM_16BIT -> 16
            C.ENCODING_PCM_24BIT -> 24
            C.ENCODING_PCM_32BIT, C.ENCODING_PCM_FLOAT -> 32
            else -> null
        },
        codec = sampleMimeType?.substringAfter('/'),
    )
}

private fun PlayableSong.toQueueSong(now: Long) = QueueSong(
    id, artistId, neverPlay, missing, liked, playCount,
    justPlayed = now - (lastPlayedAt ?: 0) < JUST_PLAYED_MS,
    addedAt,
)


private const val JUST_PLAYED_MS = 6L * 60 * 60 * 1000
