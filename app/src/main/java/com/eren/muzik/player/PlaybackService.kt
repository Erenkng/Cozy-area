package com.eren.muzik.player

import android.annotation.SuppressLint
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import android.media.AudioManager
import android.media.AudioDeviceInfo
import android.media.AudioDeviceCallback
import com.eren.muzik.data.CollectionType
import com.eren.muzik.data.ListMix
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import kotlinx.coroutines.coroutineScope
import com.eren.muzik.haptics.outlet
import com.eren.muzik.haptics.PhoneShaker
import com.eren.muzik.haptics.Outlet
import com.eren.muzik.haptics.BassHaptics
import com.eren.muzik.mix.MixMode
import com.eren.muzik.together.Head
import com.eren.muzik.radio.RadioSeed
import com.eren.muzik.car.CarId
import com.eren.muzik.car.CarArt
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.CancellationException
import com.google.common.collect.ImmutableList
import androidx.media3.session.SessionError
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.LibraryResult
import com.eren.muzik.mix.Mixing
import android.os.SystemClock
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.audio.DefaultAudioSink.AudioTrackBufferSizeProvider
import androidx.media3.exoplayer.audio.DefaultAudioTrackBufferSizeProvider
import kotlinx.coroutines.flow.MutableStateFlow
import com.eren.muzik.mix.MixDirector
import com.eren.muzik.mix.MixChoice
import com.eren.muzik.mix.DjMixing
import com.eren.muzik.mix.MixPair
import com.eren.muzik.mix.MixPlot
import com.eren.muzik.mix.MixStage
import com.eren.muzik.mix.MixStatus
import com.eren.muzik.mix.ReadyMix
import kotlinx.coroutines.flow.first
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.Renderer
import android.os.Handler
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
import android.content.IntentFilter
import android.content.BroadcastReceiver
import com.eren.muzik.dj.DjSet
import com.eren.muzik.dj.DjSignal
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
    private val scene = SceneProcessor()
    private val space = SpaceProcessor()
    private val level = LevelProcessor { sound -> scope.launch { keepHeard(sound) } }
    private val rate = RateProcessor()
    private val mix = MixProcessor(SystemClock::elapsedRealtime) { started ->
        started?.plot?.let { container.mixDirector.heard(it.style) }
        val mixing = started?.let { Mixing(it.from.toLong(), it.to.toLong(), it.mix.from / 48, it.mix.length / 48L, it.mix.join / 48) }
        scope.launch { container.mixing.value = mixing }
    }
    private val bounds = SongBounds(level, mix)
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
        // Karışım bitince gelen şarkının çalınmış başı bir çırpıda atlanır; o sırada ses kesilmesin diye pay uzundur.
        val short = DefaultAudioTrackBufferSizeProvider.Builder().build()
        val long = DefaultAudioTrackBufferSizeProvider.Builder().setMinPcmBufferDurationUs(1_000_000).setMaxPcmBufferDurationUs(1_500_000).build()
        val buffers = AudioTrackBufferSizeProvider { least, encoding, mode, frame, hz, bitrate, speed ->
            (if (rate.wanted) long else short).getBufferSizeInBytes(least, encoding, mode, frame, hz, bitrate, speed)
        }
        val renderers = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioOutputPlaybackParams: Boolean): AudioSink? =
                DefaultAudioSink.Builder(context).setEnableFloatOutput(enableFloatOutput).setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParams)
                    .setAudioProcessorChain(MixChain(mix, level, rate, mix, treble, equalizer, scene, space)).setAudioTrackBufferSizeProvider(buffers).build().let { BeatSink(SongSink(it, bounds), container.beatMeter, container.clock) }

            override fun buildAudioRenderers(
                context: Context, extensionRendererMode: Int, mediaCodecSelector: MediaCodecSelector, enableDecoderFallback: Boolean,
                audioSink: AudioSink, eventHandler: Handler, eventListener: AudioRendererEventListener, out: ArrayList<Renderer>,
            ) {
                out += SongRenderer(context, codecAdapterFactory, mediaCodecSelector, enableDecoderFallback, eventHandler, eventListener, audioSink, bounds)
            }
        }
        // Ses küçüktür: yarım saniyelik parça gelince başlar, takılırsa biraz daha biriktirir. Karışım bir anda bir dakikadan
        // çok ileri gidebilir; o kadarı önceden yüklü olmalı, yoksa ses susar.
        val loads = DefaultLoadControl.Builder().setBufferDurationsMs(AHEAD_MS, AHEAD_MS, 500, 1_500).setTargetBufferBytes(AHEAD_BYTES).build()
        player = ExoPlayer.Builder(this, renderers, sources)
            .setLoadControl(loads)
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
        scope.launch { container.settings.scene.collect { scene.tuning = it } }
        scope.launch { container.settings.room.collect { space.room = it } }
        watchHearing()
        scope.launch { container.settings.treble.collect { treble.enabled = it } }
        container.mixAheadMs = { mix.aheadMs }
        container.playhead = { player.currentMediaItem?.mediaId?.toLongOrNull()?.let { Head(it, player.currentPosition, player.isPlaying, player.playbackParameters.speed) } }
        container.levelGain = { levelGains.value[player.currentMediaItem?.mediaId] ?: 0.0 }
        watchLoudness()
        watchMix()
        watchHooks()
        scope.launch {
            combine(queue.state.map { it.context == DJ }.distinctUntilChanged(), container.settings.djPro, container.settings.djMixing, container.settings.room) { dj, pro, mixing, room -> dj && pro && mixing.echo && !room.on }
                .collect { mix.spills = it }
        }
        watchMixing()
        findAhead()
        watchLiked()
        watchSleepTimer()
        watchBass()
        watchPlug()
        watchDj()
        watchOnlineSong()
        watchWidget()
        watchOutsideQueue()
        watchSignals()
        scope.launch {
            while (isActive) {
                delay(SAVE_EVERY_MS)
                if (player.isPlaying) queue.savePosition(player.currentPosition)
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Uygulama son kullanılanlardan silindi: ses de kapanır, kaldığı yer durur.
        queue.savePosition(player.currentPosition)
        pauseAllPlayersAndStopSelf()
    }

    override fun onDestroy() {
        container.playing.value = false
        container.playhead = { null }
        container.levelGain = { 0.0 }
        container.refreshWidget()
        if (player.mediaItemCount > 0) queue.savePosition(player.currentPosition)
        tracker.finish(completed = false)?.let(::record)
        scope.cancel()
        session.release()
        player.release()
        super.onDestroy()
    }

    private inner class PlayerEvents : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val finishedItself = reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
                reason == Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK && !passing) tracker.mark(DjSignal.NEXT)
            tracker.finish(finishedItself)?.let(::record)
            if (finishedItself) container.sleepTimer.songEnded()
            val itemId = mediaItem?.mediaId?.toLongOrNull() ?: return
            // Karışım sürerken "sonraki" dendi: gelen zaten çalıyordu, başa dönmesin.
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK) mix.coming?.takeIf { it.first == mediaItem.mediaId && player.currentPosition < 1_000 }?.let { player.seekTo(it.second) }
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
            if (playbackState == Player.STATE_ENDED) tracker.finish(completed = true)?.let(::record)
        }

        override fun onPlayerError(error: PlaybackException) {
            Log.w("Oynatma", "Şarkı açılamadı: ${error.errorCodeName}")
            val songId = queue.state.value.current?.songId
            if (error.errorCode == PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND && songId != null) {
                scope.launch { container.libraryRepo.setMissing(listOf(songId), true) }
            }
            skipBroken(ProblemKind.of(error.errorCode, error.cause))
        }

        override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
            if (reason != Player.DISCONTINUITY_REASON_SEEK) return
            seeks.value++
            val length = player.duration
            if (oldPosition.mediaItemIndex == newPosition.mediaItemIndex && length > 0 && oldPosition.positionMs > length * 0.4 && newPosition.positionMs < 10_000) tracker.mark(DjSignal.REPLAYED)
        }

        override fun onTracksChanged(tracks: Tracks) {
            skipIfSilent()
            val song = queue.state.value.current?.songId ?: return
            val text = EmbeddedLyrics.of(tracks) ?: return
            scope.launch { container.lyricsRepo.saveEmbedded(song, text) }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) container.sleepTimer.cancel()
            if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY) unplugged.paused() else unplugged.forget()
            // Şarkının ortasından sürerken ses bir anda patlamaz.
            if (playWhenReady && player.currentPosition > 800) scope.launch {
                repeat(16) {
                    startVolume = (it + 1) / 16f
                    delay(20)
                }
            }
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
        queue.report(PlaybackProblem(title.toString(), kind, if (kind == ProblemKind.ONLINE_BUSY) container.playbackSources.restMinutes else null))
        if (++failures <= MAX_FAILURES && player.hasNextMediaItem()) {
            // Çevrimiçi olan hiçbir şey açılmayacaksa sırayla denenmez: müzik susmasın diye inmiş ilk şarkıya geçilir.
            if (kind == ProblemKind.OFFLINE || kind == ProblemKind.ONLINE_BUSY && container.playbackSources.restMinutes != null) skipToReady() else player.seekToNextMediaItem()
            player.prepare()
        } else {
            failures = 0
            player.pause()
        }
    }

    /** Sıradakilerden telefonda duran ilki; hiçbiri değilse sıradaki. */
    private fun skipToReady() {
        val from = player.currentMediaItemIndex + 1
        val ready = (from until player.mediaItemCount).firstOrNull { player.getMediaItemAt(it).localConfiguration?.uri?.toString()?.let(OnlineUri::key) == null }
        player.seekToDefaultPosition(ready ?: from)
    }

    private fun track() {
        val current = queue.state.value.current ?: return
        tracker.start(current.songId, player.duration.takeIf { it != C.TIME_UNSET } ?: 0, player.isPlaying)
        if (hooks.value) tracker.mark(DjSignal.HOOK)
    }

    /** Bildirimdeki kalp, çalan şarkının beğenisini göstersin; uygulamadan değişse de. */
    @kotlin.OptIn(ExperimentalCoroutinesApi::class)
    private fun watchLiked() = scope.launch {
        queue.state.map { it.current?.songId }.distinctUntilChanged()
            .flatMapLatest { id -> if (id == null) flowOf(null) else container.libraryRepo.song(id) }
            .map { it?.liked == true }
            .distinctUntilChanged()
            // Araçta kalbin yanına mix (DJ'de "havayı değiştir") ve karıştırma da gelir.
            .combine(combine(cars, queue.state.map { it.shuffle to (it.context == DJ) }.distinctUntilChanged(), ::Pair)) { liked, (cars, state) -> buttons(liked, cars.isNotEmpty(), state.first, state.second) }
            .collect { session.setMediaButtonPreferences(it) }
    }

    private val onlineItem get() = player.currentMediaItem?.requestMetadata?.mediaUri?.scheme == OnlineUri.SCHEME

    /** Çevrimiçi çalarken Wi-Fi uyumasın; büyük kapak gelince bildirim de yenilensin. */
    /** Sıradaki şarkıların kazancını hazırlar; ölçülmemişse çalanı ve sonraki ikisini hemen ölçer. */
    @kotlin.OptIn(ExperimentalCoroutinesApi::class)
    private fun watchLoudness() {
        val songs = container.songDao
        scope.launch {
            combine(container.settings.levelTarget, queue.state) { target, state -> target to state }.distinctUntilChanged().flatMapLatest { (target, state) ->
                val near = state.items.drop((state.currentIndex - 2).coerceAtLeast(0)).take(NEAR)
                songs.loudness(near.map { it.songId }.distinct()).distinctUntilChanged().map { rows ->
                    val known = rows.mapNotNull { row -> row.lufs?.let { row.id to (Loudness(it, row.peakDb ?: 0.0) to row.durationMs) } }.toMap()
                    // Albüm sırayla çalınıyorsa bütün şarkıları birlikte.
                    val album = if (state.context?.type == "album" && !state.shuffle) wholeAlbum(state) else null
                    val usual = Leveling.usual(songs.allLoudness())
                    val gains = if (target == LevelTarget.OFF) emptyMap() else near.associate { item ->
                        item.id.toString() to Leveling.gain(album?.takeIf { item.origin == Origin.CONTEXT } ?: known[item.songId]?.first ?: usual, target)
                    }
                    gains to near.filter { it.songId !in known }.mapTo(HashSet()) { it.id.toString() }
                }
            }.collect { (gains, unknown) ->
                level.measured = unknown
                level.gains = gains
                levelGains.value = gains
            }
        }
        scope.launch {
            combine(container.settings.levelTarget, queue.state) { target, state -> if (target == LevelTarget.OFF) emptyList() else state.items.drop(state.currentIndex.coerceAtLeast(0)).take(3).map { it.songId } }
                .distinctUntilChanged().collectLatest { songs ->
                    container.mixing.first { it == null }
                    container.soundScan.measure(songs)
                }
        }
    }

    private val levelGains = MutableStateFlow(emptyMap<String, Double>())

    /** Sıradaki iki çevrimiçi şarkının adresi önden bulunur: atlayınca beklenmez. */
    private fun findAhead() = scope.launch {
        queue.state.map { state -> state.items.drop(state.currentIndex + 1).take(2).map { it.songId } }.distinctUntilChanged().collectLatest { next ->
            // Önce çalan şarkı açılsın; art arda atlanırken de yer kaplamasın.
            delay(1_200)
            container.songDao.files(next).sortedBy { next.indexOf(it.id) }.forEach { container.playbackSources.ahead(it.mediaUri) }
        }
    }

    /** Karışım duyulup bitince ya da başka şarkıya geçilince ekrandaki yazı da biter. */
    private fun watchMixing() = scope.launch {
        container.mixing.collectLatest { mixing ->
            if (mixing == null) return@collectLatest
            while (true) {
                delay(150)
                val item = player.currentMediaItem?.mediaId?.toLongOrNull()
                if (item == mixing.to && player.currentPosition >= mixing.joinMs || item != mixing.from && item != mixing.to) break
            }
            container.mixing.value = null
        }
    }

    /** DJ nakarat seti mi çalıyor? */
    private val hooks by lazy { combine(container.dj.state.map { it.set?.kind == DjSet.Kind.HOOKS }, queue.state.map { it.context == DJ }) { on, dj -> on && dj }.stateIn(scope, SharingStarted.Eagerly, false) }

    /** Sıradakine kullanıcı değil nakarat seti geçiyor. */
    private var passing = false

    /**
     * Nakarat seti: her şarkı nakaratına doğru başlar, bölümü bitince sıradakine geçilir. Geçiş hazırsa karışarak geçer; burada
     * yalnız ilk şarkının başı ve karışımın yetişmediği yer vardır. Kullanıcı bölümün dışına sardıysa şarkı olduğu gibi çalar.
     */
    private fun watchHooks() = scope.launch {
        hooks.collectLatest { on ->
            if (!on) return@collectLatest
            queue.state.map { state -> state.current?.let { it.id.toString() to it.songId } }.distinctUntilChanged().collectLatest item@{ now ->
                val (item, song) = now ?: return@item
                container.soundScan.measureHooks(listOf(song))
                val hook = container.songDao.shapes(listOf(song)).first().firstOrNull()?.shape()?.hook ?: return@item
                player.awaitItem(item)
                if (container.mixing.value?.to != item.toLongOrNull() && player.currentPosition < minOf(12_000, (hook.from * 1_000).toLong())) player.seekTo((hook.from * 1_000).toLong())
                val end = (hook.to * 1_000).toLong()
                while (player.currentMediaItem?.mediaId == item) {
                    delay(300)
                    if (container.mixing.value != null || player.currentPosition !in end..end + 2_500 || !player.hasNextMediaItem() || !player.isPlaying) continue
                    passing = true
                    player.seekToNextMediaItem()
                    passing = false
                }
            }
        }
    }

    private suspend fun Player.awaitItem(id: String) { while (currentMediaItem?.mediaId != id) delay(100) }

    /** Sıradaki geçişi hazırlar. Çalan, sıradaki, ayar ya da kazançları değişince baştan; hazır değilken şarkılar art arda çalar. */
    @kotlin.OptIn(ExperimentalCoroutinesApi::class)
    private fun watchMix() {
        val songs = container.songDao
        // Konuk telefon iki şarkıyı üst üste çalamaz; birlikte dinlerken şarkılar art arda gelir.
        // Karışımı hazırlamak iki şarkıyı dinleyip hesaplamak demektir; pil tasarrufunun son derecelerinde yapılmaz.
        // Oda açıkken de karışmaz: iki şarkı üst üste binince yankılar birbirine girer. Ayar değişmez, oda kapanınca geri gelir.
        val blocked = combine(container.together.state, container.power, container.settings.room) { together, power, room ->
            if (room.on) MixStage.ROOM else if (!power.mixes) MixStage.BATTERY else if (together?.leads == true) MixStage.OFF else null
        }.distinctUntilChanged()
        // Nakarat seti geçişsiz olmaz: ayar kapalı olsa da karışır.
        val modes = combine(container.settings.mixMode, blocked, hooks) { mode, blocked, hooks -> if (blocked != null) MixMode.OFF else if (hooks && mode == MixMode.OFF) MixMode.DJ else mode }
        // Mix'i açık bir çalma listesi çalıyorsa ayar ne olursa olsun karışır, elle kurulan geçişler kullanılır.
        val list = queue.state.map { state -> state.context?.takeIf { it.type == CollectionType.PLAYLIST.dbName }?.id?.toLongOrNull() }.distinctUntilChanged()
            .flatMapLatest { id -> if (id == null) flowOf(null to ListMix()) else container.collectionRepo.mix(id).map { id to it } }
            .combine(blocked) { (id, mix), blocked -> Triple(id, mix.takeIf { it.on }, blocked) }
        // Geçiş ayarı değişince hazırlanan geçiş de yenilenir.
        val taste = combine(container.settings.djPro, container.settings.djMixing) { pro, mixing -> mixing.takeIf { pro } }.distinctUntilChanged()
        val pairs = combine(modes, queue.state, container.sleepTimer.plan, list, taste) { mode, state, sleep, (id, own, blocked), taste ->
            val mix = own.takeIf { blocked == null }
            rate.wanted = mix != null || MixDirector.wanted(mode, state)
            // Şarkı bitince uyunacaksa sıradaki başlamaz.
            val pair = (if (mix != null) MixDirector.next(state) else MixDirector.next(mode, state)).takeIf { sleep != SleepPlan.EndOfSong }
            Wanted(id, pair, pair?.let { mix?.choices?.get(it.fromSong to it.toSong) }, blocked.takeIf { own != null }, taste.takeIf { state.context == DJ })
        }.distinctUntilChanged()
        scope.launch {
            combine(pairs, levelGains) { wanted, gains -> wanted to wanted.pair?.let { (gains[it.from] ?: 0.0) to (gains[it.to] ?: 0.0) } }.distinctUntilChanged().collectLatest { (wanted, gains) ->
                mix.ready = null
                fun tell(stage: MixStage, atMs: Long = 0, plot: MixPlot? = null) { container.mixStatus.value = MixStatus(wanted.list, stage, atMs, plot) }
                val pair = wanted.pair ?: return@collectLatest tell(wanted.blocked ?: MixStage.OFF)
                if (gains == null) return@collectLatest
                tell(MixStage.PREPARING)
                // Süren karışım bitsin: hazırlık telefonun bütün gücünü ister.
                container.mixing.first { it == null }
                // Art arda atlanırken boşuna hazırlanmasın.
                delay(if (leftMs() < SOON_MS) 800 else 2_500)
                rejoin()
                val uris = songs.files(listOf(pair.toSong, pair.fromSong)).sortedBy { it.id != pair.toSong }.map { it.mediaUri }
                if (uris.any { !container.songSound.ready(it) }) {
                    // Tasarrufta sıradaki şarkı önden inmez; şarkılar art arda çalar.
                    if (!container.saving().readsAhead) return@collectLatest tell(MixStage.DATA)
                    tell(MixStage.FETCHING)
                    // Çevrimiçi şarkı ancak tamamı inince karışır. Çalan şarkıda kalındığı anlaşılınca sıradaki de baştan sona iner; zaten az sonra çalacak.
                    if (leftMs() > SOON_MS) delay(ONLINE_WAIT_MS)
                    uris.forEach { uri ->
                        for (turn in 1..FETCHES) {
                            if (container.songSound.ready(uri)) break
                            container.playbackSources.fetch(uri)
                            if (container.songSound.ready(uri)) break
                            if (turn == FETCHES) return@collectLatest tell(MixStage.NONE)
                            delay(turn * 5_000L)
                        }
                    }
                    tell(MixStage.PREPARING)
                }
                container.soundScan.measure(listOf(pair.fromSong, pair.toSong))
                val hooks = hooks.value
                val mixing = wanted.mixing.takeIf { !hooks }
                // Son nakaratın yeri eski sürümde ölçülmemiş olabilir.
                if (hooks || mixing != null) container.soundScan.measureHooks(listOf(pair.fromSong, pair.toSong))
                songs.shapes(listOf(pair.fromSong, pair.toSong)).first { it.size == 2 }
                val loud = { id: String -> if (id == pair.from) gains.first else gains.second }
                val usual = container.mixDirector.prepare(pair, wanted.choice, hooks = hooks, mixing = mixing, gains = loud)
                // Elle "geçiş yok" denmişse sarınca da olmaz.
                if (wanted.choice != null && wanted.choice.style == null) return@collectLatest tell(MixStage.NONE)
                seeks.collectLatest { offer(pair, usual, hooks, mixing, loud, ::tell) }
            }
        }
        // Mix, şarkı çalarken açıldıysa ses hattı o şarkı için yeniden kurulur; yoksa ilk geçiş hiç olmazdı.
        scope.launch { pairs.map { it.pair != null }.distinctUntilChanged().collectLatest { if (it) { delay(1_500); rejoin() } } }
    }

    private class Wanted(val list: Long?, val pair: MixPair?, val choice: MixChoice?, val blocked: MixStage?, /** DJ usta gibi çalıyorsa ayarları. */ val mixing: DjMixing?) {
        override fun equals(other: Any?) = other is Wanted && list == other.list && pair == other.pair && choice == other.choice && blocked == other.blocked && mixing == other.mixing
        override fun hashCode() = pair.hashCode()
    }

    /** Kullanıcı kaç kez sardı; geçişin yeri buna göre yeniden bakılır. */
    private val seeks = MutableStateFlow(0)

    private fun leftMs(): Long = if (player.duration == C.TIME_UNSET) Long.MAX_VALUE else player.duration - player.currentPosition

    /**
     * Hazır geçişi verir. Kullanıcı onun yerini geçmişse kalan bölümde yeni bir yer aranır; geri sararsa eskisi yine geçerlidir.
     * Aranırken şarkı da ilerler: yetişilemezse biraz daha ilerisi denenir.
     */
    private suspend fun offer(pair: MixPair, usual: ReadyMix?, hooks: Boolean, mixing: DjMixing?, gains: (String) -> Double, tell: (MixStage, Long, MixPlot?) -> Unit) {
        // Parmak çubukta gezerken her konum için aranmaz.
        if (seeks.value > 0) delay(250)
        for (room in LATE_ROOMS) {
            if (player.currentMediaItem?.mediaId != pair.from || container.mixing.value != null) return
            val at = player.currentPosition
            if (usual == null) return tell(MixStage.NONE, 0, null)
            if (usual.mix.from / 48 > at + PASSED_MS) {
                mix.ready = usual
                return tell(MixStage.READY, usual.mix.from / 48, usual.plot)
            }
            mix.ready = null
            tell(MixStage.PREPARING, 0, null)
            val late = container.mixDirector.prepare(pair, after = at / 1_000.0 + room, quick = room == LATE_ROOMS.last(), hooks = hooks, mixing = mixing, gains = gains) ?: return tell(MixStage.NONE, 0, null)
            if (late.mix.from / 48 > player.currentPosition + PASSED_MS) {
                mix.ready = late
                return tell(MixStage.READY, late.mix.from / 48, late.plot)
            }
        }
        tell(MixStage.NONE, 0, null)
    }

    /** Çalan şarkının ses hattı karışım kapalıyken kurulduysa yeniden kurar; şarkı kaldığı yerden sürer. */
    private fun rejoin() {
        if (!rate.wanted || !rate.missed || player.playbackState != Player.STATE_READY || leftMs() < 12_000) return
        player.stop()
        player.prepare()
    }

    private suspend fun wholeAlbum(state: QueueState): Loudness? = container.songDao.loudness(state.items.filter { it.origin == Origin.CONTEXT }.map { it.songId }).first()
        .mapNotNull { row -> row.lufs?.let { Loudness(it, row.peakDb ?: 0.0) to row.durationMs } }.let(Leveling::album)

    /** Baştan sona çalınan şarkının ölçümü. Yarıda kalan ölçüm yanıltır, saklanmaz. */
    private suspend fun keepHeard(heard: HeardLoudness) {
        val song = queue.state.value.items.find { it.id.toString() == heard.mediaId }?.songId ?: return
        val row = container.songDao.loudness(listOf(song)).first().firstOrNull() ?: return
        if (row.lufs == null && row.durationMs > 0 && heard.seconds * 1_000 > row.durationMs * 0.95) container.songDao.setLoudness(song, heard.sound.lufs, heard.sound.peakDb)
    }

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

    /** Bas vuruşları titreşir; yalnız çalarken ve ayarı açıkken. */
    private fun watchBass() = scope.launch {
        val shaker = PhoneShaker(this@PlaybackService)
        if (!shaker.works) return@launch
        val tuning = container.settings.bass.stateIn(scope)
        // Ses çıkışı sorgusu ucuz değil; saniyede bir yeter.
        var place = Outlet.PHONE
        combine(tuning.map { it.on }.distinctUntilChanged(), container.playing, container.power) { on, playing, power -> on && playing && power.shakes }.distinctUntilChanged().collectLatest { on ->
            if (!on) return@collectLatest
            coroutineScope {
                launch { while (true) { place = outlet(this@PlaybackService); delay(1_000) } }
                withContext(Dispatchers.Default) { BassHaptics(container.beatMeter, shaker, container.clock).run({ tuning.value }, { place }) }
            }
        }
    }

    private fun watchSleepTimer() = scope.launch {
        // Erimenin denenmesi sayaçtan bağımsızdır.
        launch {
            container.sleepTimer.preview.collectLatest { since ->
                if (since == null) return@collectLatest
                while (container.clock.elapsedMs() - since < SleepCurve.PREVIEW_MS) {
                    scene.melt = container.sleepTimer.depth()
                    delay(100)
                }
                container.sleepTimer.endPreview()
                scene.melt = container.sleepTimer.depth()
            }
        }
        val timer = container.sleepTimer
        timer.plan.collectLatest { plan ->
            player.pauseAtEndOfMediaItems = plan == SleepPlan.EndOfSong
            sleepVolume = 1f
            if (timer.preview.value == null) scene.melt = 0f
            if (plan !is SleepPlan.At) return@collectLatest
            while (checkNotNull(timer.remainingMs()) > 0) {
                sleepVolume = timer.volume()
                if (plan.meltMs > 0) scene.melt = timer.depth()
                delay(200)
            }
            player.pause()
            scene.melt = 0f
            // Sesi geri aç ki sonraki çalma sessiz başlamasın.
            sleepVolume = 1f
            timer.cancel()
        }
    }

    /** Uyku zamanlayıcının kıstığı ile DJ konuşurken kısılan çarpılır; biri ötekini ezmez. */
    private var sleepVolume = 1f
        set(value) {
            field = value
            player.volume = value * talkVolume * startVolume
        }
    private var talkVolume = 1f
        set(value) {
            field = value
            player.volume = sleepVolume * value * startVolume
        }

    /** Sürdürünce sesin yumuşak açılması. */
    private var startVolume = 1f
        set(value) {
            field = value
            player.volume = sleepVolume * talkVolume * value
        }

    /** Kulağa göre düzeltme yalnız kulaklıkta: hoparlörde iki kulak aynı sesi duyar. */
    private fun watchHearing() {
        container.deviceSounds.start()
        scope.launch {
            combine(container.settings.hearing, container.deviceSounds.device) { profile, device -> profile.takeIf { it.on && device != null && device.kind != SoundDevice.Kind.PHONE } ?: HearingProfile() }
                .collect { space.hearing = it }
        }
    }

    private val unplugged by lazy { Unplugged(container.clock::elapsedMs) }

    /** Kulaklık takılınca, az önce çıktığı için duran müzik sürer. */
    private fun watchPlug() = scope.launch {
        val audio = getSystemService(AudioManager::class.java)
        val added = callbackFlow {
            val callback = object : AudioDeviceCallback() {
                override fun onAudioDevicesAdded(devices: Array<out AudioDeviceInfo>) { if (devices.any { it.isSink && it.type in HEADSETS }) trySend(Unit) }
            }
            audio.registerAudioDeviceCallback(callback, Handler(mainLooper))
            awaitClose { audio.unregisterAudioDeviceCallback(callback) }
        }
        added.collect {
            if (player.playWhenReady || !unplugged.returned() || !container.settings.plugResumes.first()) return@collect
            // Ses yeni aygıta geçsin; ilk saniye telefondan duyulmasın.
            delay(700)
            player.play()
        }
    }

    /** DJ konuşurken müzik yumuşakça alçalır, bitince geri gelir. */
    private fun watchDj() {
        scope.launch { container.dj.watch() }
        scope.launch { container.radio.watch() }
        scope.launch { container.dj.state.map { it.set?.kind == DjSet.Kind.RUN }.distinctUntilChanged().collectLatest { if (it) container.stepMeter.run() } }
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

    /** Bağlı araç ekranları. */
    private val cars = MutableStateFlow(emptySet<MediaSession.ControllerInfo>())

    private fun buttons(liked: Boolean, car: Boolean, shuffle: Boolean, dj: Boolean): List<CommandButton> {
        if (!car) return listOf(likeButton(liked))
        fun button(icon: Int, name: Int, command: SessionCommand) = CommandButton.Builder(icon).setDisplayName(getString(name)).setSessionCommand(command).build()
        return listOf(
            likeButton(liked),
            if (dj) button(CommandButton.ICON_SYNC, R.string.dj_change, CHANGE) else button(CommandButton.ICON_RADIO, R.string.radio_from_song, MIX),
            button(if (shuffle) CommandButton.ICON_SHUFFLE_ON else CommandButton.ICON_SHUFFLE_OFF, if (shuffle) R.string.shuffle_on else R.string.shuffle_off, SHUFFLE),
        )
    }

    private fun likeButton(liked: Boolean) =
        CommandButton.Builder(if (liked) CommandButton.ICON_HEART_FILLED else CommandButton.ICON_HEART_UNFILLED)
            .setDisplayName(getString(if (liked) R.string.unlike else R.string.like))
            .setSessionCommand(LIKE)
            .build()

    /**
     * Bildirime tanınan yetki, sistemin oturumuna da geçer: saat, araba ve kulaklık sırayı oradan görür. Ama Media3 her şarkı
     * geçişinde bütün sırayı ana iş parçacığında baştan kurar; çok uzun sırada ekran takılmasın diye orada kapatılır.
     */
    private fun outside(queue: Boolean): Player.Commands =
        MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS.buildUpon().removeIf(Player.COMMAND_GET_TIMELINE, !queue).build()

    private fun record(play: PlayResult) = queue.record(play, if (cars.value.isNotEmpty()) SoundDevice.CAR else container.deviceSounds.device.value?.key)

    /** Çalarken sesin açılması ve sözlerin okunması: şarkının sevildiğini gösteren küçük işaretler. */
    private fun watchSignals() = scope.launch {
        launch { container.signals.collect(tracker::mark) }
        callbackFlow {
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    val before = intent.getIntExtra("android.media.EXTRA_PREV_VOLUME_STREAM_VALUE", -1)
                    val now = intent.getIntExtra("android.media.EXTRA_VOLUME_STREAM_VALUE", -1)
                    if (intent.getIntExtra("android.media.EXTRA_VOLUME_STREAM_TYPE", -1) == AudioManager.STREAM_MUSIC && before in 1 until now) trySend(Unit)
                }
            }
            registerReceiver(receiver, IntentFilter("android.media.VOLUME_CHANGED_ACTION"), Context.RECEIVER_NOT_EXPORTED)
            awaitClose { unregisterReceiver(receiver) }
        }.collect { if (player.isPlaying) tracker.mark(DjSignal.LOUDER) }
    }

    private fun watchOutsideQueue() = scope.launch {
        queue.state.map { it.items.size <= SHOWN_QUEUE }.distinctUntilChanged().collect { shows ->
            session.mediaNotificationControllerInfo?.let { session.setAvailableCommands(it, SESSION_COMMANDS, outside(shows)) }
        }
    }

    private inner class SessionCallback : MediaLibrarySession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult {
            val result = MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(
                    SESSION_COMMANDS,
                )
            if (session.isAutoCompanionController(controller) || session.isAutomotiveController(controller)) cars.update { it + controller }
            if (session.isMediaNotificationController(controller)) result.setAvailablePlayerCommands(outside(queue.state.value.items.size <= SHOWN_QUEUE))
            return result.build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            val songId = queue.state.value.current?.songId
            when (customCommand.customAction.takeIf { songId != null }) {
                LIKE.customAction -> scope.launch { container.libraryRepo.toggleLiked(songId!!) }
                MIX.customAction -> scope.launch { container.radio.start(RadioSeed.Song(songId!!, container.libraryRepo.song(songId).first()?.title.orEmpty())) }
                CHANGE.customAction -> scope.launch { container.dj.change(); letGo() }
                SHUFFLE.customAction -> { container.playerConnection.toggleShuffle(); scope.launch { letGo() } }
                else -> return super.onCustomCommand(session, controller, customCommand, args)
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        override fun onDisconnected(session: MediaSession, controller: MediaSession.ControllerInfo) = cars.update { it - controller }

        /** Uygulama kapalıysa sırayı değiştirmek için açılan bağlantı bırakılır. */
        private suspend fun letGo() {
            delay(2_500)
            if (!container.screenOpen) container.playerConnection.release()
        }

        /** Kitaplığın adlarını yalnız araç ekranı, sesli yardımcı ve uygulamanın kendisi okuyabilir. */
        private fun reads(session: MediaSession, controller: MediaSession.ControllerInfo) =
            session.isAutoCompanionController(controller) || session.isAutomotiveController(controller) || controller.packageName in READERS + packageName

        override fun onGetLibraryRoot(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, params: LibraryParams?): ListenableFuture<LibraryResult<MediaItem>> =
            Futures.immediateFuture(if (reads(session, browser)) LibraryResult.ofItem(container.car.root(), params) else LibraryResult.ofError(SessionError.ERROR_PERMISSION_DENIED))

        override fun onGetChildren(
            session: MediaLibrarySession, browser: MediaSession.ControllerInfo, parentId: String, page: Int, pageSize: Int, params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = answer(session, browser) { container.car.children(parentId)?.page(page, pageSize) }

        override fun onSearch(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, query: String, params: LibraryParams?): ListenableFuture<LibraryResult<Void>> {
            if (!reads(session, browser)) return Futures.immediateFuture(LibraryResult.ofError(SessionError.ERROR_PERMISSION_DENIED))
            scope.launch { session.notifySearchResultChanged(browser, query, container.car.search(query).size, params) }
            return Futures.immediateFuture(LibraryResult.ofVoid())
        }

        override fun onGetSearchResult(
            session: MediaLibrarySession, browser: MediaSession.ControllerInfo, query: String, page: Int, pageSize: Int, params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = answer(session, browser) { container.car.search(query).page(page, pageSize) }

        private fun List<MediaItem>.page(page: Int, size: Int): ImmutableList<MediaItem> =
            ImmutableList.copyOf(drop((page.toLong() * size).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()).take(size))

        private fun answer(session: MediaSession, browser: MediaSession.ControllerInfo, load: suspend () -> ImmutableList<MediaItem>?): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            if (!reads(session, browser)) return Futures.immediateFuture(LibraryResult.ofError(SessionError.ERROR_PERMISSION_DENIED))
            val result = SettableFuture.create<LibraryResult<ImmutableList<MediaItem>>>()
            scope.launch {
                try {
                    result.set(load()?.let { LibraryResult.ofItemList(it, null) } ?: LibraryResult.ofError(SessionError.ERROR_BAD_VALUE))
                } catch (e: Exception) {
                    result.setException(e)
                    if (e is CancellationException) throw e
                }
            }
            return result
        }

        /** Araçta dokunulan kart ya da söylenen söz. Liste baştan kurulur; DJ ve mix kendi sırasını kurduğu için burada bir şey yüklenmez. */
        override fun onSetMediaItems(
            mediaSession: MediaSession, controller: MediaSession.ControllerInfo, mediaItems: List<MediaItem>, startIndex: Int, startPositionMs: Long,
        ): ListenableFuture<MediaItemsWithStartPosition> {
            val asked = mediaItems.singleOrNull()?.takeIf { it.requestMetadata.mediaUri == null && (CarId.restore(it.mediaId) != null || it.requestMetadata.searchQuery != null) }
            if (asked == null || !reads(mediaSession, controller)) return super.onSetMediaItems(mediaSession, controller, mediaItems, startIndex, startPositionMs)
            val result = SettableFuture.create<MediaItemsWithStartPosition>()
            scope.launch {
                try {
                    val (items, index) = container.car.open(asked) ?: throw UnsupportedOperationException("Sırayı DJ ya da mix kurar")
                    player.repeatMode = queue.state.value.repeat.toPlayer()
                    result.set(MediaItemsWithStartPosition(items, index, 0))
                } catch (e: Exception) {
                    result.setException(e)
                    if (e is CancellationException) throw e
                }
            }
            return result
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

        // Araç ekranının düğmeleri.
        val MIX = SessionCommand("com.eren.muzik.MIX", Bundle.EMPTY)
        val CHANGE = SessionCommand("com.eren.muzik.CHANGE", Bundle.EMPTY)
        val SHUFFLE = SessionCommand("com.eren.muzik.SHUFFLE", Bundle.EMPTY)
        val SESSION_COMMANDS = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS.buildUpon().add(LIKE).add(MIX).add(CHANGE).add(SHUFFLE).build()

        /** Araç ekranına söz ileten yardımcı. */
        val READERS = CarArt.READERS + "com.google.android.googlequicksearchbox"
        @SuppressLint("InlinedApi")
        val HEADSETS = setOf(
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_HEARING_AID,
        )
        const val SAVE_EVERY_MS = 5_000L

        /** Kazancı hazır tutulan öğe sayısı. */
        const val NEAR = 60
        const val PRELOAD_US = 10_000_000L
        const val AHEAD_MS = 180_000
        const val AHEAD_BYTES = 40 * 1024 * 1024
        const val ONLINE_WAIT_MS = 6_000L
        const val FETCHES = 3

        /** Ses çıkışta bir buçuk saniyeye kadar birikir; bundan yakın geçiş işlemcinin önünden geçmiş olur. */
        const val PASSED_MS = 2_000L

        /** Şarkının bitmesine bu kadar kaldıysa geçiş beklemeden hazırlanır. */
        const val SOON_MS = 100_000L

        /** Sarınca yeni geçişin en erken ne kadar ileride başlayabileceği, saniye; hazırlanması o kadar sürebilir. Sonuncusunda dinlenmez, sade geçilir. */
        val LATE_ROOMS = doubleArrayOf(5.0, 9.0)
        const val MAX_FAILURES = 5

        /** Saate ve arabaya gösterilen en uzun sıra. */
        const val SHOWN_QUEUE = 1_000
    }
}

fun RepeatMode.toPlayer(): Int = when (this) {
    RepeatMode.OFF -> Player.REPEAT_MODE_OFF
    RepeatMode.ALL -> Player.REPEAT_MODE_ALL
    RepeatMode.ONE -> Player.REPEAT_MODE_ONE
}
