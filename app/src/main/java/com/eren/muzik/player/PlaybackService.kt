package com.eren.muzik.player

import androidx.media3.exoplayer.audio.DefaultAudioSink
import kotlinx.coroutines.flow.combine
import android.content.Context
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSession.MediaItemsWithStartPosition
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.eren.muzik.MainActivity
import com.eren.muzik.MuzikApp
import com.eren.muzik.R
import com.eren.muzik.data.OnlineUri
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Müziği arka planda çalan servis. Sıranın kuralları burada değil, QueueEngine'dedir. */
@OptIn(UnstableApi::class)
class PlaybackService : MediaLibraryService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val container by lazy { (application as MuzikApp).container }
    private val queue get() = container.playbackQueue
    private val equalizer = EqualizerProcessor()
    private val treble by lazy { TrebleProcessor { container.trebleFrom.value = it } }
    private val tracker by lazy { PlayTracker(container.clock) }

    private lateinit var player: ExoPlayer
    private lateinit var session: MediaLibrarySession

    /** Üst üste açılamayan şarkı sayısı; hepsi bozuksa sonsuza dek atlamasın. */
    private var failures = 0

    override fun onCreate() {
        super.onCreate()
        val music = AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build()
        val sources = DefaultMediaSourceFactory(container.playbackSources).setLoadErrorHandlingPolicy(
            object : DefaultLoadErrorHandlingPolicy() {
                override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long =
                    if (loadErrorInfo.exception is OnlineAudioException) C.TIME_UNSET else super.getRetryDelayMsFor(loadErrorInfo)
            },
        )
        val renderers = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioOutputPlaybackParams: Boolean): AudioSink? =
                DefaultAudioSink.Builder(context).setEnableFloatOutput(enableFloatOutput).setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParams)
                    .setAudioProcessors(arrayOf(treble, equalizer)).build().let { BeatSink(it, container.beatMeter, container.clock) }
        }
        player = ExoPlayer.Builder(this, renderers, sources)
            .setAudioAttributes(music, /* handleAudioFocus= */ true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
        player.preloadConfiguration = ExoPlayer.PreloadConfiguration(PRELOAD_US)
        player.addListener(PlayerEvents())

        val openApp = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        session = MediaLibrarySession.Builder(this, player, SessionCallback())
            .setSessionActivity(openApp)
            .setMediaButtonPreferences(listOf(likeButton(false)))
            .build()
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this).build().apply { setSmallIcon(R.drawable.ic_notification) },
        )

        scope.launch { container.settings.sound.collect { equalizer.tuning = it } }
        scope.launch { container.settings.treble.collect { treble.enabled = it } }
        watchLiked()
        watchSleepTimer()
        watchDj()
        watchOnlineSong()
        watchWidget()
        scope.launch {
            while (isActive) {
                delay(SAVE_EVERY_MS)
                if (player.isPlaying) queue.savePosition(player.currentPosition)
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        queue.savePosition(player.currentPosition)
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        container.playing.value = false
        container.refreshWidget()
        if (player.mediaItemCount > 0) queue.savePosition(player.currentPosition)
        tracker.finish(completed = false)?.let(queue::record)
        scope.cancel()
        session.release()
        player.release()
        super.onDestroy()
    }

    private inner class PlayerEvents : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val finishedItself = reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
                reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT
            tracker.finish(finishedItself)?.let(queue::record)
            val itemId = mediaItem?.mediaId?.toLongOrNull() ?: return
            queue.onCurrentChanged(itemId)
            track()
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                if (player.currentTracks.isTypeSupported(C.TRACK_TYPE_AUDIO)) failures = 0
                // Son şarkı bitip yeniden başlatıldıysa yeni bir dinlemedir.
                if (!tracker.active) track()
            } else if (player.mediaItemCount > 0) {
                queue.savePosition(player.currentPosition)
            }
            tracker.setPlaying(isPlaying)
            container.playing.value = isPlaying
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val duration = player.duration
            val song = queue.state.value.current?.songId
            if (playbackState == Player.STATE_READY && duration > 0 && song != null && onlineItem) {
                scope.launch { container.libraryRepo.fillDuration(song, duration) }
            }
            if (playbackState == Player.STATE_ENDED) tracker.finish(completed = true)?.let(queue::record)
        }

        override fun onPlayerError(error: PlaybackException) {
            Log.w("Oynatma", "Şarkı açılamadı: ${error.errorCodeName}")
            val songId = queue.state.value.current?.songId
            if (error.errorCode == PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND && songId != null) {
                scope.launch { container.libraryRepo.setMissing(listOf(songId), true) }
            }
            skipBroken(ProblemKind.of(error.errorCode, error.cause))
        }

        override fun onTracksChanged(tracks: Tracks) {
            skipIfSilent()
            val song = queue.state.value.current?.songId ?: return
            val text = EmbeddedLyrics.of(tracks) ?: return
            scope.launch { container.lyricsRepo.saveEmbedded(song, text) }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) container.sleepTimer.cancel()
            skipIfSilent()
        }
    }

    /** Telefonda çözücüsü olmayan biçimde ExoPlayer hata vermez, süre işler ama ses çıkmaz. */
    private fun skipIfSilent() {
        val tracks = player.currentTracks
        if (!tracks.isEmpty && !tracks.isTypeSupported(C.TRACK_TYPE_AUDIO)) skipBroken(ProblemKind.UNSUPPORTED)
    }

    /** Sorunlu şarkıda takılıp kalma. Çalmıyorken dokunma: açılışta ses kendiliğinden başlamasın. */
    private fun skipBroken(kind: ProblemKind) {
        if (!player.playWhenReady) return
        val title = player.currentMediaItem?.mediaMetadata?.title ?: getString(R.string.unknown_song)
        queue.report(PlaybackProblem(title.toString(), kind))
        if (++failures <= MAX_FAILURES && player.hasNextMediaItem()) {
            player.seekToNextMediaItem()
            player.prepare()
        } else {
            failures = 0
            player.pause()
        }
    }

    private fun track() {
        val current = queue.state.value.current ?: return
        tracker.start(current.songId, player.duration.takeIf { it != C.TIME_UNSET } ?: 0, player.isPlaying)
    }

    /** Bildirimdeki kalp, çalan şarkının beğenisini göstersin; uygulamadan değişse de. */
    @kotlin.OptIn(ExperimentalCoroutinesApi::class)
    private fun watchLiked() = scope.launch {
        queue.state.map { it.current?.songId }.distinctUntilChanged()
            .flatMapLatest { id -> if (id == null) flowOf(null) else container.libraryRepo.song(id) }
            .map { it?.liked == true }
            .distinctUntilChanged()
            .collect { liked -> session.setMediaButtonPreferences(listOf(likeButton(liked))) }
    }

    private val onlineItem get() = player.currentMediaItem?.requestMetadata?.mediaUri?.scheme == OnlineUri.SCHEME

    /** Çevrimiçi çalarken Wi-Fi uyumasın; büyük kapak gelince bildirim de yenilensin. */
    private fun watchOnlineSong() = scope.launch {
        queue.state.map { it.current }.distinctUntilChanged().collectLatest { item ->
            val song = item?.let { container.libraryRepo.playable(listOf(it.songId)).firstOrNull() }
            player.setWakeMode(if (song?.online == true) C.WAKE_MODE_NETWORK else C.WAKE_MODE_LOCAL)
            if (song?.online != true || !container.onlineSongs.largeCover(song.id)) return@collectLatest
            val fresh = container.libraryRepo.playable(listOf(song.id)).firstOrNull() ?: return@collectLatest
            if (player.currentMediaItem?.mediaId == item.id.toString()) {
                player.replaceMediaItem(player.currentMediaItemIndex, container.mediaItems.of(item, fresh))
            }
        }
    }

    @kotlin.OptIn(ExperimentalCoroutinesApi::class)
    private fun watchWidget() = scope.launch {
        queue.state.map { it.current?.songId }.distinctUntilChanged().flatMapLatest { id -> if (id == null) flowOf(null) else container.libraryRepo.song(id) }
            .combine(container.playing) { song, playing -> song to playing }.distinctUntilChanged()
            .collectLatest { (song, playing) -> container.showWidget(song, playing) }
    }

    private fun watchSleepTimer() = scope.launch {
        val timer = container.sleepTimer
        timer.plan.collectLatest { plan ->
            player.pauseAtEndOfMediaItems = plan == SleepPlan.EndOfSong
            sleepVolume = 1f
            if (plan !is SleepPlan.At) return@collectLatest
            while (checkNotNull(timer.remainingMs()) > 0) {
                sleepVolume = timer.volume()
                delay(200)
            }
            player.pause()
            // Sesi geri aç ki sonraki çalma sessiz başlamasın.
            sleepVolume = 1f
            timer.cancel()
        }
    }

    /** Uyku zamanlayıcının kıstığı ile DJ konuşurken kısılan çarpılır; biri ötekini ezmez. */
    private var sleepVolume = 1f
        set(value) {
            field = value
            player.volume = value * talkVolume
        }
    private var talkVolume = 1f
        set(value) {
            field = value
            player.volume = sleepVolume * value
        }

    /** DJ konuşurken müzik yumuşakça alçalır, bitince geri gelir. */
    private fun watchDj() {
        scope.launch { container.dj.watch() }
        scope.launch {
            container.dj.talking.collectLatest { talking ->
                val from = talkVolume
                val to = if (talking) 0.22f else 1f
                val steps = if (talking) 18 else 45
                repeat(steps) {
                    talkVolume = from + (to - from) * (it + 1) / steps
                    delay(20)
                }
            }
        }
    }

    private fun likeButton(liked: Boolean) =
        CommandButton.Builder(if (liked) CommandButton.ICON_HEART_FILLED else CommandButton.ICON_HEART_UNFILLED)
            .setDisplayName(getString(if (liked) R.string.unlike else R.string.like))
            .setSessionCommand(LIKE)
            .build()

    private inner class SessionCallback : MediaLibrarySession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult {
            val result = MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(
                    MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS.buildUpon().add(LIKE).build(),
                )
            // Bildirim sırayı göstermez. Kapatılmazsa Media3 her şarkı geçişinde bütün sırayı ana iş parçacığında baştan kurar.
            if (session.isMediaNotificationController(controller)) {
                result.setAvailablePlayerCommands(
                    MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS.buildUpon().remove(Player.COMMAND_GET_TIMELINE).build(),
                )
            }
            return result.build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            val songId = queue.state.value.current?.songId
            if (customCommand.customAction != LIKE.customAction || songId == null) {
                return super.onCustomCommand(session, controller, customCommand, args)
            }
            scope.launch { container.libraryRepo.toggleLiked(songId) }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        /** Başka uygulama yalnız telefondaki müzik dosyalarını verebilir; YouTube şarkısını yalnız Müzik'in kendisi. */
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: List<MediaItem>,
        ): ListenableFuture<List<MediaItem>> = Futures.immediateFuture(
            mediaItems.mapNotNull { item ->
                val uri = item.requestMetadata.mediaUri?.takeIf {
                    it.scheme == "content" && it.authority == "media" || it.scheme == OnlineUri.SCHEME && controller.packageName == packageName
                }
                uri?.let { item.buildUpon().setUri(it).build() }
            },
        )

        /** Uygulama kapalıyken kulaklık ya da sistem düğmesine basıldı: kaldığı yerden sür [Q27]. */
        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            isForPlayback: Boolean,
        ): ListenableFuture<MediaItemsWithStartPosition> {
            val result = SettableFuture.create<MediaItemsWithStartPosition>()
            scope.launch {
                try {
                    val state = queue.restore()
                    val current = checkNotNull(state.current) { "Kayıtlı sıra yok" }
                    val items = container.mediaItems.of(state.items)
                    val index = items.indexOfFirst { it.mediaId == current.id.toString() }
                    check(index >= 0) { "Kaldığı şarkı kütüphanede yok" }
                    player.repeatMode = state.repeat.toPlayer()
                    result.set(MediaItemsWithStartPosition(items, index, queue.positionMs))
                } catch (e: Exception) {
                    result.setException(e)
                }
            }
            return result
        }
    }

    private companion object {
        val LIKE = SessionCommand("com.eren.muzik.LIKE", Bundle.EMPTY)
        const val SAVE_EVERY_MS = 5_000L
        const val PRELOAD_US = 10_000_000L
        const val MAX_FAILURES = 5
    }
}

fun RepeatMode.toPlayer(): Int = when (this) {
    RepeatMode.OFF -> Player.REPEAT_MODE_OFF
    RepeatMode.ALL -> Player.REPEAT_MODE_ALL
    RepeatMode.ONE -> Player.REPEAT_MODE_ONE
}
