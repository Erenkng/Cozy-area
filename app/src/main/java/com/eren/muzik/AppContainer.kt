package com.eren.muzik

import com.eren.muzik.catalog.FreeMusic
import com.eren.muzik.download.SourceSong

import com.eren.muzik.transfer.TransferTrack
import com.eren.muzik.share.ShareSong
import com.eren.muzik.stream.TransferWork
import com.eren.muzik.stream.SpotifyImport
import com.eren.muzik.transfer.SpotifyAccount
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flatMapLatest
import com.eren.muzik.ui.motion.chargingFlow
import com.eren.muzik.settings.BatterySaver
import com.eren.muzik.net.CoverSize
import com.eren.muzik.net.DataSaver
import com.eren.muzik.link.LinkMe
import com.eren.muzik.link.LinkNotice
import com.eren.muzik.link.PcLink
import com.eren.muzik.link.PhoneLinkShelf
import com.eren.muzik.together.TogetherFriends
import com.eren.muzik.share.ShareMessage
import com.eren.muzik.friends.NearFriends
import com.eren.muzik.friends.FriendBook
import com.eren.muzik.together.TogetherDeck
import com.eren.muzik.together.Together
import com.eren.muzik.together.PhoneTogetherShelf
import com.eren.muzik.together.Head
import com.eren.muzik.together.GuestPlayer
import com.eren.muzik.share.TogetherKey
import com.eren.muzik.quick.QuickAsk
import com.eren.muzik.mix.MixOrder
import com.eren.muzik.ui.FrameReport
import kotlinx.coroutines.flow.StateFlow
import com.eren.muzik.radio.GenreTaste
import com.eren.muzik.catalog.genreTaste
import com.eren.muzik.dj.VoicePack
import com.eren.muzik.catalog.Suggester
import com.eren.muzik.car.CarSources
import com.eren.muzik.car.CarLibrary
import com.eren.muzik.car.CarArt
import com.eren.muzik.player.PlayContext
import com.eren.muzik.radio.RadioLibrary
import com.eren.muzik.radio.RadioDeck
import com.eren.muzik.radio.Radio
import com.eren.muzik.mix.Mixing
import com.eren.muzik.mix.MixStatus
import com.eren.muzik.mix.MixDirector
import com.eren.muzik.library.SongDecoder
import com.eren.muzik.library.SongPeaks
import com.eren.muzik.library.SongSound
import com.eren.muzik.library.SoundScan
import com.eren.muzik.dj.DjDeck
import com.eren.muzik.dj.DjVoice
import com.eren.muzik.dj.DjLines
import com.eren.muzik.dj.DjLibrary
import com.eren.muzik.dj.Dj
import com.eren.muzik.player.StepMeter
import com.eren.muzik.dj.DjEars
import com.eren.muzik.mix.played
import com.eren.muzik.story.SongStories
import com.eren.muzik.story.WikiStorySource
import com.eren.muzik.download.OwnSources
import kotlinx.coroutines.delay
import com.eren.muzik.lyrics.LyricsFolder
import com.eren.muzik.data.OnlineUri
import com.eren.muzik.download.LosslessWanted
import com.eren.muzik.download.ArchiveLossless
import com.eren.muzik.data.CareRepo
import com.eren.muzik.backup.BackupRepo
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted
import com.eren.muzik.update.Updater
import com.eren.muzik.share.WifiDirectLink
import com.eren.muzik.share.ShareRadar
import com.eren.muzik.share.ShareMeeting
import com.eren.muzik.share.Peer
import com.eren.muzik.share.PhoneShareLibrary
import android.provider.Settings
import android.os.Build
import kotlinx.coroutines.launch
import com.eren.muzik.widget.PlayerWidget
import com.eren.muzik.data.PlayableSong
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import com.eren.muzik.transfer.PlaylistReader
import com.eren.muzik.translate.DeepL
import com.eren.muzik.player.BeatMeter
import com.eren.muzik.player.DeviceSounds
import com.eren.muzik.artist.CatalogArtist
import com.eren.muzik.data.ReleaseInfo
import android.content.Context
import android.net.ConnectivityManager
import android.os.SystemClock
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.room.Room
import com.eren.muzik.artist.ArtistInfoRepo
import com.eren.muzik.artist.WebArtistSource
import com.eren.muzik.artist.onlineFlow
import com.eren.muzik.catalog.AppleCharts
import com.eren.muzik.catalog.CatalogRepo
import com.eren.muzik.catalog.CoverFinder
import com.eren.muzik.catalog.DeezerCatalog
import com.eren.muzik.core.CalmWork
import com.eren.muzik.core.Clock
import com.eren.muzik.data.CollectionRepo
import com.eren.muzik.data.DownloadRepo
import com.eren.muzik.data.LibraryRepo
import com.eren.muzik.data.QueueRepo
import com.eren.muzik.data.db.MuzikDatabase
import com.eren.muzik.download.AndroidYtDlpRunner
import com.eren.muzik.download.DownloadEngine
import com.eren.muzik.download.DownloadWorker
import com.eren.muzik.download.FastModeMemory
import com.eren.muzik.download.LocateException
import com.eren.muzik.download.MeasurementLog
import com.eren.muzik.download.MediaStoreImporter
import com.eren.muzik.download.Motor
import com.eren.muzik.download.PaceMemory
import com.eren.muzik.download.RunJournal
import com.eren.muzik.download.YtDlpRunner
import com.eren.muzik.library.CoverStore
import com.eren.muzik.library.LibraryScanner
import com.eren.muzik.library.MediaStoreAudioSource
import com.eren.muzik.player.MediaItems
import com.eren.muzik.player.PlaybackQueue
import com.eren.muzik.player.PlayerConnection
import com.eren.muzik.player.SleepTimer
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import com.eren.muzik.lyrics.LrcLib
import com.eren.muzik.lyrics.LyricsRepo
import com.eren.muzik.net.Http
import com.eren.muzik.settings.SettingsStore
import com.eren.muzik.settings.settingsFile
import com.eren.muzik.stream.AudioResolver
import com.eren.muzik.stream.OnlineSongs
import com.eren.muzik.stream.PlaybackSources
import com.eren.muzik.stream.SearchException
import com.eren.muzik.stream.VideoLocator
import com.eren.muzik.stream.YouTubeSearch
import com.eren.muzik.tags.SongTagger
import com.eren.muzik.translate.LyricsTranslation
import com.eren.muzik.translate.MlKitTranslator
import com.eren.muzik.translate.Translator
import com.eren.muzik.youtube.ApiKeyStore
import com.eren.muzik.youtube.KeystoreApiKeyStore
import com.eren.muzik.youtube.QuotaTracker
import com.eren.muzik.youtube.Thumbnails
import com.eren.muzik.youtube.YouTubeApi
import com.eren.muzik.youtube.YouTubeRepo
import java.io.File
import java.io.IOException

/** Elle bağımlılık enjeksiyonu. */
class AppContainer(private val context: Context) {
    val clock: Clock = object : Clock {
        override fun elapsedMs() = SystemClock.elapsedRealtime()
        override fun wallMs() = System.currentTimeMillis()
    }

    private val database by lazy { Room.databaseBuilder(context, MuzikDatabase::class.java, "muzik.db").build() }
    val songDao by lazy { database.songDao() }
    val libraryRepo by lazy { LibraryRepo(songDao, appScope) }
    val songSound: SongSound by lazy { SongDecoder(context) { playbackSources } }
    val songPeaks by lazy { SongPeaks(songSound, File(context.cacheDir, "dalga")) }
    /** Son beş saniyede çizilen kareler; Performans sayfasında görünür. */
    val frames = MutableStateFlow(FrameReport())
    private val _genres = MutableStateFlow<GenreTaste?>(null)

    /** Türlerin sana göre sırası; hesaplanana dek null. */
    val genres: StateFlow<GenreTaste?> = _genres
    /** Sanatçıların bilinen türleri; telefonda duran bilgiden, internete çıkmaz. */
    suspend fun artistTraits() = database.artistInfoDao().traits()

    suspend fun weighGenres() { _genres.value = genreTaste(libraryRepo, database.playbackDao(), database.artistInfoDao(), followedArtists, clock.wallMs()) }

    private val _searchTaste = MutableStateFlow(com.eren.muzik.stream.SearchTaste())
    val searchTaste: StateFlow<com.eren.muzik.stream.SearchTaste> = _searchTaste
    suspend fun weighSearch() { _searchTaste.value = com.eren.muzik.catalog.searchTaste(libraryRepo, database.playbackDao(), followedArtists, clock.wallMs()) }

    /** Şarkının internetteki sözü, satır satır; söz arama kapalıysa boş. */
    suspend fun wordsOf(artist: String, title: String): List<String> {
        if (!settings.findLyrics.first()) return emptyList()
        val source = LrcLib(http)
        return source.search(artist, title).ifEmpty { source.search("$artist $title") }.firstNotNullOfOrNull { one -> one.lyrics?.rows()?.takeIf { it.isNotEmpty() } }.orEmpty()
    }

    /** Ana sayfanın günlük önerileri. */
    val suggester by lazy { Suggester(libraryRepo, database.playbackDao(), catalogRepo, followedArtists, clock) }
    val mixDirector by lazy { MixDirector(songDao, songSound, { settings.mash.first() }, { libraryRepo.moods()[it] }, CalmWork) }
    val soundScan by lazy { SoundScan(songDao, songSound, appScope) }
    val collectionRepo by lazy { CollectionRepo(database.collectionDao(), clock, settings.listOrders) }
    val artistInfoRepo by lazy {
        ArtistInfoRepo(
            database.artistInfoDao(),
            WebArtistSource(clock, http),
            images = { bytes -> withContext(Dispatchers.IO) { coverStore.makeFrom(bytes)?.let { it.key to it.color } } },
            clock,
            catalog = { name -> deezer.profile(name)?.let { (photo, albums) -> CatalogArtist(photo, albums.map { (year, title) -> ReleaseInfo(year, title) }) } },
        )
    }
    private val http = Http()
    val apiKeys: ApiKeyStore = KeystoreApiKeyStore(context)
    val quota by lazy { QuotaTracker(database.youTubeDao(), clock) }
    val youTubeApi by lazy { YouTubeApi(http, apiKeys, quota) }
    val youTubeRepo by lazy { YouTubeRepo(youTubeApi, database.youTubeDao(), http, clock) }
    val downloadRepo by lazy { DownloadRepo(database.downloadDao(), clock) }
    val thumbnails = Thumbnails(File(context.cacheDir, "kucuk-resim"), http, ::saving)

    val online: Flow<Boolean> = onlineFlow(context)

    /**
     * Uygulama her öne geldiğinde: çevrimiçiyse ya da olunca, kütüphane dolduktan sonra sanatçı bilgilerini tazeler, eksik sözleri toplar.
     * Mobil veride daha az.
     */
    suspend fun keepFresh() = combine(online, collectionRepo.artists.map { it.isNotEmpty() }) { on, any -> on && any }
        .distinctUntilChanged()
        .collectLatest { ready ->
            if (!ready || !saving().fillsGaps || !power.value.fillsGaps) return@collectLatest
            // Önce etiket: sanatçısı düzelen şarkının sözü ve fotoğrafı da bulunabilsin.
            settings.onNewIdentity { libraryRepo.forgetTagged() }
            songTagger.complete(if (isMetered()) 15 else 250)
            songTagger.refreshCovers(if (isMetered()) 5 else 60, all = false, ::isPoorCover)
            // Listeye eklenip hiç çalınmamış çevrimiçi şarkıların kapağı da netleşsin.
            if (!isMetered()) onlineSongs.sharpen(40)
            artistInfoRepo.refreshStale(if (isMetered()) 5 else 25)
            lyricsRepo.fill(if (isMetered()) 5 else 40)
        }

    /** Kitaplıkta çevrimiçi şarkı varsa motor uygulama açılınca hazırlanır; ilk dokunuş beklemez. */
    suspend fun keepEngineWarm() = combine(online, libraryRepo.playsOnline(clock.wallMs() - 7L * 24 * 60 * 60 * 1000)) { on, plays -> on && plays }
        .distinctUntilChanged()
        .collectLatest {
            if (!it) return@collectLatest
            // Açılışın ilk saniyeleri ekranındır.
            delay(4_000)
            audioResolver.warmUp()
        }

    /**
     * Uygulama gözden kaybolunca: kapakların çoğu ve çevrimiçi motor (ayrı bir süreç, yüz megabaytı aşar) bellekten çıkar.
     * Sırada çevrimiçi şarkı çalıyorsa motor kalır; geri gelince ikisi de kendiliğinden kurulur.
     */
    fun rest() {
        appScope.launch {
            delay(REST_AFTER_MS)
            if (screenOpen) return@launch
            coil3.SingletonImageLoader.get(context).memoryCache?.let { it.trimToSize(it.maxSize / 4) }
            if (!runner.isInitialized()) return@launch
            val state = playbackQueue.state.value
            val next = state.items.drop(state.currentIndex.coerceAtLeast(0)).take(30).map { it.songId }
            if (!playing.value || libraryRepo.playable(next).none { OnlineUri.key(it.mediaUri) != null }) ytDlpRunner.rest()
        }
    }

    private val lyricsFolder by lazy { LyricsFolder(context, database.careDao()) { settings.lyricsFiles.first() } }

    /** Uygulama açıkken; art arda bulunan sözler tek seferde yazılsın diye biraz bekler. */
    suspend fun keepLyricsFiles() = combine(database.careDao().onPhoneMark(), settings.lyricsFiles) { mark, on -> mark.takeIf { on } }.distinctUntilChanged().collectLatest {
        if (it == null) return@collectLatest
        delay(4_000)
        lyricsFolder.sync()
    }

    /** Uygulama her öne geldiğinde; kütüphane boşken de. */
    suspend fun findUpdate() = online.distinctUntilChanged().collectLatest { on -> if (on) updater.checkQuietly(isMetered()) }

    /** "İndir ve kur": sayfa değişse de sürer. */
    fun getUpdate() { appScope.launch { updater.get { screenOpen } } }

    /** Kurulum izni verilip ya da indirme sürerken çıkılıp dönülünce. */
    fun resumeUpdate() { appScope.launch { updater.resume(screenOpen) } }

    /** Şu anki bağlantıda geçerli veri tasarrufu. */
    suspend fun saving(): DataSaver = if (isMetered() || settings.dataSaverEverywhere.first()) settings.dataSaver.first() else DataSaver.OFF

    private fun isMetered() = context.getSystemService(ConnectivityManager::class.java).isActiveNetworkMetered

    /** Şu an geçerli pil tasarrufu: şarja takılıyken, ayrıca istenmediyse kapalıdır. */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val power: StateFlow<BatterySaver> by lazy {
        combine(settings.batterySaver, settings.batterySaverCharging) { level, always -> level to always }.distinctUntilChanged()
            .flatMapLatest { (level, always) -> if (level == BatterySaver.OFF || always) flowOf(level) else chargingFlow(context).map { if (it) BatterySaver.OFF else level } }
            .stateIn(appScope, SharingStarted.Eagerly, BatterySaver.OFF)
    }

    val sleepTimer = SleepTimer(clock)
    val settings = SettingsStore(context.settingsFile)
    val coverStore = CoverStore(context)
    val libraryScanner by lazy {
        LibraryScanner(MediaStoreAudioSource(context.contentResolver), libraryRepo, coverStore)
    }

    /** Ekranlardan ve servisten uzun yaşayan işler. */
    private val appScope = CoroutineScope(
        SupervisorJob() + Dispatchers.Main.immediate +
            CoroutineExceptionHandler { _, error -> Log.e("Uygulama", "Beklenmeyen hata", error) },
    )
    val queueRepo by lazy { QueueRepo(database.playbackDao(), clock) }
    val playbackQueue by lazy { PlaybackQueue(queueRepo, appScope) }
    val mediaItems by lazy { MediaItems(libraryRepo, context) }
    val playerConnection by lazy { 
        PlayerConnection(context, libraryRepo, playbackQueue, mediaItems, appScope, { settings.shuffleMode.first() }, settings::setShuffleMode, clock, heard = { item, raw -> mixing.value?.heard(item, raw, mixAheadMs()) ?: raw })
    }

    /** Servis çalıyor mu? Widget okur. */
    val playing = MutableStateFlow(false)

    /** Tizleri şu an kaç hertzden sonra tamamlanıyor? Gerek yoksa null. */
    val trebleFrom = MutableStateFlow<Int?>(null)

    /** Süren ya da az önce biten şarkı karışımı; oynatma servisi yazar. */
    val mixing = MutableStateFlow<Mixing?>(null)

    /** Çalan şarkı hakkında ekrandan gelen küçük işaretler; [com.eren.muzik.dj.DjSignal]. */
    val signals = MutableSharedFlow<Int>(extraBufferCapacity = 4)

    /** Sıradaki geçiş ne durumda. */
    val mixStatus = MutableStateFlow(MixStatus())

    /** Karışımda konumun ne kadar ileri alındığı; oynatma servisi verir. */
    @Volatile var mixAheadMs: () -> Long = { 0 }

    /** Player paketi widget'ı tanımaz; çizimi buradan geçer. */
    suspend fun showWidget(song: PlayableSong?, playing: Boolean) = PlayerWidget.show(context, song, playing)

    /** Servis kapanırken: duraklatılmış halini çiz. */
    fun refreshWidget() {
        appScope.launch { showWidget(playbackQueue.state.value.current?.let { libraryRepo.song(it.songId).first() }, playing.value) }
    }

    /** Ekran görünürken oynatıcı bağlantısını widget bırakmasın. */
    var screenOpen = false

    /** Her kulaklığın kendi sesi. */
    val deviceSounds by lazy { DeviceSounds(context, settings, clock, appScope) }

    /** Çalan sesin vuruşları; söz ekranının zemini bununla kabarır. */
    val beatMeter = BeatMeter()

    val audioResolver by lazy { AudioResolver(motor, clock, context.cacheDir) }

    /** Oynatıcının okuduğu yer. */
    @get:OptIn(UnstableApi::class)
    val playbackSources: PlaybackSources by lazy { PlaybackSources(context, { saving().quality((if (isMetered()) settings.mobileQuality else settings.wifiQuality).first()) }, { videoLocator.videoId(it) }, { videoLocator.known(it) }, freeMusic::audio, ::elsewhere) { audioResolver } }

    /** Hesapsız dinlenen iki servis: Audius ve Jamendo. */
    val jamendoClient: ApiKeyStore = KeystoreApiKeyStore(context, "jamendo")
    val freeMusic by lazy { FreeMusic(http, { settings.audius.first() }, { jamendoClient.get() }) }

    /** Sanatçı izin veriyorsa inecek dosya. */
    private suspend fun freeFile(key: String): SourceSong? =
        freeMusic.audio(key)?.takeIf { it.downloadable }?.let { audio -> SourceSong("mp3", 0) { to, _ -> http.download(audio.url, to, 0) {} } }

    private suspend fun elsewhere(key: String): String? = libraryRepo.onlineRow(OnlineUri.of(key))?.let { row -> row.artist?.let { freeMusic.match(row.title, it, row.durationMs) } }
    val coverFinder by lazy { CoverFinder(deezer, LrcLib(http)) }
    val lyricsRepo by lazy { LyricsRepo(database.lyricsDao(), LrcLib(http), clock) { settings.findLyrics.first() } }
    private val deezer = DeezerCatalog(http)
    val catalogRepo by lazy { CatalogRepo(deezer, AppleCharts(http), database.youTubeDao(), clock) }
    val youTubeSearch by lazy { YouTubeSearch(motor, context.cacheDir) }
    val videoLocator by lazy { VideoLocator(libraryRepo, youTubeSearch) }
    val songTagger by lazy {
        SongTagger(
            libraryRepo, catalogRepo, clock,
            loadCover = { url ->
                // Kapakları yenile kullanıcının isteğidir; tasarruf açıkken de görünür bir boyda iner.
                CoverSize.tries(url, saving().coverSide.coerceAtLeast(500)).firstNotNullOfOrNull { one ->
                    try {
                        http.get(one, limit = 3_000_000).takeIf { it.code == 200 }?.let { answer -> withContext(Dispatchers.IO) { coverStore.makeFrom(answer.body) } }
                    } catch (_: IOException) {
                        null
                    }
                }
            },
            allowed = { settings.completeTags.first() }, isPoor = ::isPoorCover,
        )
    }
    /** Kapak küçük ya da kare değil mi? */
    suspend fun isPoorCover(key: String) = withContext(Dispatchers.IO) { coverStore.isPoor(key) }

    val translator: Translator by lazy { MlKitTranslator(context) }
    val lyricsTranslation by lazy { LyricsTranslation(database.lyricsDao(), translator, deepL, { settings.translationModel.first() }) }
    val deepLKeys: ApiKeyStore = KeystoreApiKeyStore(context, "deepl")
    val deepL by lazy { DeepL(http, { deepLKeys.get() }, clock::wallMs) }
    val followedArtists by lazy { database.followedArtistDao() }
    val playlistReader by lazy { PlaylistReader(http, deezer) }
    val transferWork by lazy { TransferWork(libraryRepo, catalogRepo, onlineSongs, collectionRepo) }
    val spotify by lazy { SpotifyAccount(http, KeystoreApiKeyStore(context, "spotify-kimlik"), KeystoreApiKeyStore(context, "spotify-izin"), KeystoreApiKeyStore(context, "spotify-bekleyen"), clock::wallMs) }
    val spotifyImport by lazy { SpotifyImport(spotify, { transferWork }, collectionRepo, appScope) }

    /** Tarayıcıdan dönen Spotify izni; sonucu Spotify sayfası gösterir. */
    val spotifyAnswer = MutableStateFlow<String?>(null)
    val onlineSongs by lazy { OnlineSongs(libraryRepo, coverStore, thumbnails, http, deezer, clock, ::saving) { songTagger.coverUrl(it) } }

    private val runner = lazy<YtDlpRunner> { AndroidYtDlpRunner(context, appScope) }
    val ytDlpRunner: YtDlpRunner by runner
    val motor by lazy { Motor(ytDlpRunner, clock, { settings.motorUpdatedAt.first() }, settings::setMotorUpdatedAt) }
    /** Kaynağın parolası, API anahtarları gibi şifreli. */
    fun sourcePassword(id: String): ApiKeyStore = KeystoreApiKeyStore(context, "kaynak-$id")
    val ownSources by lazy { OwnSources(http, { settings.ownSources.first() }) { sourcePassword(it).get() } }
    val downloadEngine by lazy {
        DownloadEngine(
            downloadRepo, motor, MediaStoreImporter(context, libraryRepo, coverStore),
            FastModeMemory(clock, { settings.fastFailures.first() to settings.compatDay.first() }, settings::setFastState),
            clock, context.cacheDir,
            quality = { settings.downloadQuality.first() },
            isPaused = { settings.downloadsPaused.first() },
            locate = {
                try {
                    videoLocator.videoId(it)
                } catch (e: SearchException) {
                    throw LocateException(e.error)
                }
            },
            pace = object : PaceMemory {
                override suspend fun careful() = clock.wallMs() < settings.slowUntil.first()
                override suspend fun slowDown() = settings.setSlowUntil(clock.wallMs() + 24L * 60 * 60 * 1000)
            },
            lossless = ArchiveLossless(http),
            own = ownSources::find,
            free = ::freeFile,
            elsewhere = { wanted -> freeMusic.match(wanted.title, wanted.artist, wanted.durationMs)?.let { freeFile(it) } },
            wanted = { key -> libraryRepo.onlineRow(OnlineUri.of(key))?.let { row -> row.artist?.let { LosslessWanted(row.title, it, row.album, row.durationMs) } } },
        )
    }

    val updater by lazy {
        Updater(context, http, { settings.autoUpdate.first() }, { settings.updateCheckedAt.first() }, settings::setUpdateCheckedAt, clock::wallMs)
    }

    val djLines by lazy { DjLines(context.resources, File(context.filesDir, "dj-soylenen.txt")) }
    val voicePack by lazy { VoicePack(File(context.filesDir, "dj-ses/jessica"), http, appScope) }
    val djVoice by lazy { DjVoice(context, voicePack, settings.djVolume, appScope) }

    /** Ölçülü bağlantıda yüz megabaytlık ses kendiliğinden inmez. */
    fun fetchVoice() { if (!isMetered()) voicePack.fetch() }

    val songStories by lazy { SongStories(database.songStoryDao(), WikiStorySource(http), settings.story, { online.first() }, clock) }
    val djEars by lazy { DjEars(context) }

    /** Koşu setinde adımı ölçer. */
    val stepMeter by lazy { StepMeter(context, appScope) }
    val dj by lazy {
        Dj(
            library = DjLibrary(libraryRepo, database.playbackDao(), catalogRepo, onlineSongs, artistInfoRepo, followedArtists, { online.first() }, { deviceSounds.device.value?.key }, clock, songStories,
                leaves = { if (!settings.djPro.first()) emptyMap() else settings.djMixing.first().let { mixing -> songDao.hooked().mapNotNull { row -> row.shape()?.played(mixing)?.let { row.songId to (it * 1_000).toLong() } }.toMap() } }),
            settings,
            object : DjDeck {
                override val queue = playbackQueue.state
                override fun start(songs: List<Long>) = playerConnection.startDj(songs)
                override fun extend(songs: List<Long>, now: Boolean) = playerConnection.extendDj(songs, now)
                override fun swap(songs: List<Long>) = playerConnection.swapDj(songs)
            },
            djVoice, { block, cue -> djLines.of(block, cue) to djLines.title(block, cue.moods) }, playing, clock,
            mixed = { mixing.first { it == null } },
            order = { ids -> MixOrder.arrange(ids, songDao.shapes(ids).first().mapNotNull { one -> one.shape()?.let { one.songId to it } }.toMap()) },
            steps = stepMeter.pace,
            telling = djLines::story,
            flowed = { item -> mixing.value?.to == item },
            sleep = { minutes -> sleepTimer.start(minutes, melts = true) },
            // Uygulama kapalıyken açılan bağlantı işi bitince bırakılır.
            settled = { if (!screenOpen) playerConnection.release() },
        )
    }

    /** Şarkıdan, türden ya da yazılandan bitmeyen YouTube mix'i. */
    val radio by lazy {
        Radio(
            RadioLibrary(libraryRepo, { youTubeSearch }, { videoLocator }, onlineSongs, { online.first() }, appScope),
            object : RadioDeck {
                override val queue = playbackQueue.state
                override fun start(songs: List<Long>, from: PlayContext) = playerConnection.startDj(songs, from)
                override fun steer(from: PlayContext) = playerConnection.steer(from)
                override fun extend(songs: List<Long>, from: PlayContext) = playerConnection.extendDj(songs, now = false, from)
            },
            appScope,
            settled = { if (!screenOpen) playerConnection.release() },
            made = settings::addPastMix,
        )
    }

    /** Android Auto'nun gördüğü kitaplık. */
    val car by lazy {
        CarLibrary(
            context,
            CarSources(
                libraryRepo, collectionRepo, { queueRepo.plays().first() }, catalogRepo, onlineSongs, playerConnection, { dj }, { radio }, { online.first() }, { genres.value },
                settled = { if (!screenOpen) playerConnection.release() },
            ),
            CarArt(context, coverStore), appScope, clock,
        )
    }

    val backupRepo by lazy { BackupRepo(database.careDao(), libraryRepo, collectionRepo, followedArtists, settings, clock::wallMs) }

    val careRepo by lazy { CareRepo(database.careDao()) }

    private val shareLibrary by lazy {
        PhoneShareLibrary(context, libraryRepo, collectionRepo, coverStore, MediaStoreImporter(context, libraryRepo, coverStore), onlineSongs)
    }
    /** Profil ve bir kez birlikte dinlenen arkadaşlar. */
    val friendBook by lazy { FriendBook(KeystoreApiKeyStore(context, "profil"), KeystoreApiKeyStore(context, "arkadaslar"), File(context.filesDir, "arkadas"), appScope, clock::wallMs, ::phoneName) }
    /** Ev ağındaki bilgisayarla bağ; listeleri ve beğenileri eşitler. */
    val pcLink by lazy {
        val notice = LinkNotice(context)
        val lock by lazy { context.getSystemService(android.net.wifi.WifiManager::class.java)?.createMulticastLock("bilgisayar")?.apply { setReferenceCounted(false) } }
        PcLink(
            appScope, KeystoreApiKeyStore(context, "bilgisayar"), PhoneLinkShelf(database.careDao(), database.collectionDao(), songDao, clock::wallMs), settings::linkId,
            { friendBook.card().let { LinkMe(it.name, phoneName(), it.color, it.photo) } }, clock::wallMs, notice::show,
            listening = { on -> try { if (on) lock?.acquire() else lock?.release() } catch (_: SecurityException) { } },
        ).also { it.start(combine(settings.pcLink, settings.welcomed) { on, welcomed -> on && welcomed }, playing) }
    }
    val nearFriends by lazy { NearFriends(context, friendBook, shareMeeting, appScope, clock::wallMs) }

    /** Çaların o anki yeri; oynatma servisi verir. Birlikte dinlemede ekranın tahmini yetmez. */
    @Volatile var playhead: () -> Head? = { null }

    /** Çalan şarkının eşit ses kazancı, desibel. */
    @Volatile var levelGain: () -> Double = { 0.0 }

    /** Birlikte dinlerken konuk telefonun çaları. */
    var guest: GuestPlayer? = null
        private set

    val together by lazy {
        Together(
            appScope,
            object : TogetherDeck {
                override val queue = playbackQueue.state
                override val playing = this@AppContainer.playing
                override fun head() = playhead()
                override fun press(key: TogetherKey) = when (key) {
                    TogetherKey.TOGGLE -> playerConnection.togglePlay()
                    TogetherKey.NEXT -> playerConnection.next()
                    TogetherKey.PREVIOUS -> playerConnection.previous()
                }

                override suspend fun add(song: ShareSong) =
                    transferWork.one(TransferTrack(song.title, song.artist.orEmpty(), song.durationMs), song.onlineKey)?.also(playerConnection::addToQueue)

                override fun taste(artists: Map<String, Int>) { appScope.launch { dj.welcome(artists) } }
                override suspend fun mine() = dj.favourites(ShareMessage.Taste.MOST)
            },
            PhoneTogetherShelf(libraryRepo, shareLibrary, { playbackSources }, coverStore::small), File(context.cacheDir, "birlikte"), nowUs = { SystemClock.elapsedRealtimeNanos() / 1_000 },
            object : TogetherFriends {
                override suspend fun card() = friendBook.card()
                override suspend fun meet(theirs: ShareMessage.Card, mine: ShareMessage.Card) = friendBook.meet(theirs, mine)
            },
        ) { onKey -> GuestPlayer(context, playbackSources, { guest = it }, onKey) }
    }
    val shareMeeting by lazy { ShareMeeting(appScope, WifiDirectLink(context), shareLibrary, File(context.cacheDir, "paylas"), together, ::shareMe) }

    /** Kısayoldan ya da hızlı ayarlardan istenen; ekran alınca null olur. */
    val quickAsk = MutableStateFlow<QuickAsk?>(null)

    /** Çalan şarkının kapak rengi; dokunan telefon da görür. */
    private val coverColor by lazy {
        playbackQueue.state.map { it.current?.songId }.distinctUntilChanged().map { id -> id?.let { libraryRepo.song(it).first()?.coverColor } }.stateIn(appScope, SharingStarted.Eagerly, null)
    }
    val shareRadar by lazy {
        coverColor
        ShareRadar(context, appScope, shareMeeting, ::shareMe)
    }

    /** Karşıdaki telefonun göreceği ad ve renk. */
    fun shareMe() = Peer(friendBook.shownName(), friendBook.profile.value?.color ?: coverColor.value)

    private fun phoneName() = Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME)?.ifBlank { null } ?: Build.MODEL

    suspend fun wifiOnly(): Boolean = settings.downloadWifiOnly.first() || settings.dataSaver.first().downloadsWait

    /** Kuyrukta iş varsa indirmeyi başlatır; duraklatılmışsa başlatmaz. */
    suspend fun startDownloads() {
        if (!settings.downloadsPaused.first()) DownloadWorker.start(context, wifiOnly())
    }

    /** Uygulama öldürüldüyse kuyruk açılışta sürer. */
    suspend fun resumeDownloads() {
        if (downloadRepo.unfinishedIds().isNotEmpty()) startDownloads()
    }

    suspend fun restartDownloads() {
        DownloadWorker.stop(context)
        startDownloads()
    }

    suspend fun pauseDownloads(paused: Boolean) {
        settings.setDownloadsPaused(paused)
        if (paused) DownloadWorker.stop(context) else startDownloads()
    }

    val measurementLog = MeasurementLog(File(context.filesDir, "olcum/olcumler.csv"))
    val runJournal = RunJournal(File(context.filesDir, "olcum/gunluk.txt"))
}

/** Uygulama gözden kaybolduktan bu kadar sonra bellek boşalır; hemen geri dönen beklemez. */
private const val REST_AFTER_MS = 60_000L
