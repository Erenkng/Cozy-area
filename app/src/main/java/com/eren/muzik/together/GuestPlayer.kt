package com.eren.muzik.together

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingSimpleBasePlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.eren.muzik.MainActivity
import com.eren.muzik.MuzikApp
import com.eren.muzik.R
import com.eren.muzik.quick.QuickAsk
import com.eren.muzik.share.TogetherKey
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Konuk telefonun çaları. Kendi sesi ve bildirimi vardır; kitaplığın oynatıcısı ses odağını bırakıp susar. */
@OptIn(UnstableApi::class)
class GuestPlayer(private val context: Context, sources: DataSource.Factory, private val onKey: (TogetherKey) -> Unit) : TogetherSpeaker {
    private val player = ExoPlayer.Builder(context, DefaultMediaSourceFactory(sources))
        .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), /* handleAudioFocus= */ true)
        .setHandleAudioBecomingNoisy(true)
        .setWakeMode(C.WAKE_MODE_NETWORK)
        .build()

    private val _held = MutableStateFlow(false)
    override val held: StateFlow<Boolean> = _held

    /** Bildirimin ve kulaklığın gördüğü: düğmeler çaları değil önderi yönetir, yoksa iki telefon ayrılırdı. */
    private val shown = object : ForwardingSimpleBasePlayer(player) {
        override fun getState(): State = super.getState().buildUpon()
            .setAvailableCommands(
                Player.Commands.Builder().addAll(
                    COMMAND_PLAY_PAUSE, COMMAND_SEEK_TO_NEXT, COMMAND_SEEK_TO_PREVIOUS, COMMAND_GET_CURRENT_MEDIA_ITEM, COMMAND_GET_TIMELINE, COMMAND_GET_METADATA, COMMAND_GET_AUDIO_ATTRIBUTES,
                ).build(),
            ).build()

        override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> {
            if (_held.value) resume() else onKey(TogetherKey.TOGGLE)
            return Futures.immediateVoidFuture()
        }

        override fun handleSeek(mediaItemIndex: Int, positionMs: Long, seekCommand: Int): ListenableFuture<*> {
            if (seekCommand == COMMAND_SEEK_TO_NEXT) onKey(TogetherKey.NEXT) else if (seekCommand == COMMAND_SEEK_TO_PREVIOUS) onKey(TogetherKey.PREVIOUS)
            return Futures.immediateVoidFuture()
        }
    }
    internal val session = MediaSession.Builder(context, shown).setId("birlikte")
        .setSessionActivity(PendingIntent.getActivity(context, 9, Intent(context, MainActivity::class.java).setAction(QuickAsk.TOGETHER.action), PendingIntent.FLAG_IMMUTABLE)).build()

    init {
        player.addListener(object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (playWhenReady) _held.value = false
                else if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS || reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY) _held.value = true
            }
        })
        current = this
        context.startService(Intent(context, GuestService::class.java))
    }

    override fun line(tracks: List<SpeakerTrack>) {
        val ids = tracks.map { it.number.toString() }
        // Çalan öğeye dokunulmaz, ses kesilmesin.
        for (i in player.mediaItemCount - 1 downTo 0) if (player.getMediaItemAt(i).mediaId !in ids) player.removeMediaItem(i)
        tracks.forEachIndexed { at, track ->
            if (at < player.mediaItemCount && player.getMediaItemAt(at).mediaId == ids[at]) return@forEachIndexed
            for (i in player.mediaItemCount - 1 downTo 0) if (player.getMediaItemAt(i).mediaId == ids[at]) player.removeMediaItem(i)
            player.addMediaItem(at, item(track))
        }
        if (player.mediaItemCount > 0 && player.playbackState == Player.STATE_IDLE) player.prepare()
    }

    private fun item(track: SpeakerTrack): MediaItem {
        val uri = track.uri.toUri()
        val about = MediaMetadata.Builder().setTitle(track.song.title).setArtist(track.song.artist).setAlbumTitle(track.song.album)
        track.cover?.let { about.setArtworkData(it, MediaMetadata.PICTURE_TYPE_FRONT_COVER) }
        return MediaItem.Builder().setMediaId(track.number.toString()).setUri(uri).setMediaMetadata(about.build()).build()
    }

    override val track: Int? get() = player.currentMediaItem?.mediaId?.toIntOrNull()
    override val positionMs: Long get() = player.currentPosition
    override val running: Boolean get() = player.isPlaying
    override val wanted: Boolean get() = player.playWhenReady && player.playbackState != Player.STATE_ENDED

    override fun seek(track: Int, positionMs: Long) {
        val at = (0 until player.mediaItemCount).firstOrNull { player.getMediaItemAt(it).mediaId == track.toString() } ?: return
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
        player.seekTo(at, positionMs)
    }

    override fun play() = player.play()
    override fun pause() = player.pause()

    override fun speed(value: Float) {
        if (player.playbackParameters.speed != value) player.playbackParameters = PlaybackParameters(value)
    }

    override fun resume() {
        _held.value = false
    }

    override fun close() {
        if (current === this) current = null
        context.stopService(Intent(context, GuestService::class.java))
        session.release()
        player.release()
    }

    companion object {
        /** Servisin göstereceği çalar. */
        internal var current: GuestPlayer? = null
    }
}

/** Ekran kapalıyken de konuğun sesi sürsün diye. Çalar [Together]'ındır; servis yalnız bildirimi gösterir. */
@OptIn(UnstableApi::class)
class GuestService : MediaSessionService() {
    override fun onCreate() {
        super.onCreate()
        setMediaNotificationProvider(DefaultMediaNotificationProvider.Builder(this).setNotificationId(47).build().apply { setSmallIcon(R.drawable.ic_notification) })
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val guest = GuestPlayer.current
        if (guest == null) stopSelf() else addSession(guest.session)
        super.onStartCommand(intent, flags, startId)
        return START_NOT_STICKY
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = GuestPlayer.current?.session

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Uygulama son kullanılanlardan silindi: birlikte dinleme de biter.
        (application as MuzikApp).container.shareMeeting.end()
        stopSelf()
    }
}
