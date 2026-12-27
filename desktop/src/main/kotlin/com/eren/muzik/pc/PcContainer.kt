package com.eren.muzik.pc

import com.eren.muzik.mix.MixOrder
import com.eren.muzik.catalog.genreTaste
import com.eren.muzik.catalog.Suggester
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.Job
import java.util.concurrent.atomic.AtomicInteger
import android.content.res.Resources
import android.util.Log
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.eren.muzik.link.LinkFinder
import com.eren.muzik.pc.link.PhoneDoor
import com.eren.muzik.youtube.YouTubeRepo
import com.eren.muzik.youtube.YouTubeApi
import com.eren.muzik.youtube.QuotaTracker
import com.eren.muzik.stream.OnlineSearch
import com.eren.muzik.catalog.FreshFinder
import com.eren.muzik.artist.ArtistInfoRepo
import com.eren.muzik.artist.CatalogArtist
import com.eren.muzik.artist.WebArtistSource
import com.eren.muzik.backup.BackupRepo
import com.eren.muzik.catalog.AppleCharts
import com.eren.muzik.catalog.CatalogRepo
import com.eren.muzik.catalog.DeezerCatalog
import com.eren.muzik.data.CollectionRepo
import com.eren.muzik.data.DownloadRepo
import com.eren.muzik.data.LibraryRepo
import com.eren.muzik.data.OnlineUri
import com.eren.muzik.data.QueueRepo
import com.eren.muzik.data.ReleaseInfo
import com.eren.muzik.data.SongRef
import com.eren.muzik.data.db.MuzikDatabase
import com.eren.muzik.dj.Dj
import com.eren.muzik.dj.DjDeck
import com.eren.muzik.dj.DjLibrary
import com.eren.muzik.dj.DjLines
import com.eren.muzik.download.ArchiveLossless
import com.eren.muzik.download.DownloadEngine
import com.eren.muzik.download.DrainResult
import com.eren.muzik.download.FastModeMemory
import com.eren.muzik.download.LocateException
import com.eren.muzik.download.LosslessWanted
import com.eren.muzik.download.Motor
import com.eren.muzik.download.OwnSources
import com.eren.muzik.download.PaceMemory
import com.eren.muzik.library.CoverStore
import com.eren.muzik.library.LibraryScanner
import com.eren.muzik.library.ScanProgress
import com.eren.muzik.library.SoundScan
import com.eren.muzik.lyrics.LrcLib
import com.eren.muzik.lyrics.LyricsRepo
import com.eren.muzik.mix.MixDirector
import com.eren.muzik.net.Http
import com.eren.muzik.pc.audio.BufferedPcm
import com.eren.muzik.pc.audio.OnlineFiles
import com.eren.muzik.pc.audio.PcSound
import com.eren.muzik.pc.audio.SoundOut
import com.eren.muzik.pc.audio.SpeakerOut
import com.eren.muzik.pc.audio.Tools
import com.eren.muzik.pc.audio.fileOf
import com.eren.muzik.pc.download.PcImporter
import com.eren.muzik.pc.download.PcYtDlp
import com.eren.muzik.pc.library.FolderSource
import com.eren.muzik.pc.library.coverOf
import com.eren.muzik.pc.player.PcPlayer
import com.eren.muzik.pc.player.SoundCare
import com.eren.muzik.player.BeatMeter
import com.eren.muzik.player.PlayContext
import com.eren.muzik.player.PlaybackQueue
import com.eren.muzik.player.SleepTimer
import com.eren.muzik.radio.Radio
import com.eren.muzik.radio.RadioDeck
import com.eren.muzik.radio.RadioLibrary
import com.eren.muzik.settings.SettingsStore
import com.eren.muzik.stream.AudioResolver
import com.eren.muzik.stream.OnlineSongs
import com.eren.muzik.stream.SearchException
import com.eren.muzik.stream.VideoLocator
import com.eren.muzik.stream.YouTubeSearch
import com.eren.muzik.tags.SongTagger
import com.eren.muzik.transfer.PlaylistReader
import com.eren.muzik.translate.DeepL
import com.eren.muzik.translate.LyricsTranslation
import com.eren.muzik.youtube.ApiKeyStore
import com.eren.muzik.youtube.Thumbnails
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.net.NetworkInterface
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext

/**
 * Bilgisayar uygulamasının parçaları; telefondaki AppContainer'ın karşılığı. Aynı veritabanı, aynı kurallar; yalnız
 * dosyalar, ses ve motor bilgisayarınkidir. [ui] arayüzün iş parçacığıdır.
 */
class PcContainer(val dir: File, val tools: Tools, ui: kotlinx.coroutines.CoroutineDispatcher = Dispatchers.Main.immediate, out: SoundOut = SpeakerOut(), finderPort: Int = LinkFinder.PORT) {
    val clock = PcClock
    val scope = CoroutineScope(SupervisorJob() + ui + CoroutineExceptionHandler { _, error -> Log.e("Uygulama", "Beklenmeyen hata", error) })
    private val cacheDir = File(dir, "onbellek").apply { mkdirs() }
    val resources = Resources()

    private fun store(name: String) = PreferenceDataStoreFactory.create { File(dir, "$name.preferences_pb") }
    val settings = SettingsStore(store("ayarlar"))
    val pc = PcSettings(store("bilgisayar"))

    private val database = Room.databaseBuilder<MuzikDatabase>(File(dir, "muzik.db").path).setDriver(BundledSQLiteDriver()).setQueryCoroutineContext(Dispatchers.IO).build()
    val songDao = database.songDao()
    val library = LibraryRepo(songDao)
    val collections = CollectionRepo(database.collectionDao(), clock)
    val coverStore = CoverStore(File(dir, "kapaklar")) { uri -> withContext(Dispatchers.IO) { coverOf(tools, uri) } }
    val http = Http()
    val sleep = SleepTimer(clock)

    /** Bilgisayarın bir ağa bağlı olup olmadığı; internete hiç istek atmadan bakılır. */
    val online: StateFlow<Boolean> = flow {
        while (currentCoroutineContext().isActive) {
            emit(NetworkInterface.networkInterfaces().anyMatch { net -> net.isUp && !net.isLoopback && !net.isVirtual && net.inetAddresses().anyMatch { !it.isLinkLocalAddress && !it.isLoopbackAddress } })
            delay(4_000)
        }
    }.flowOn(Dispatchers.IO).stateIn(scope, SharingStarted.Eagerly, true)

    private val deezer = DeezerCatalog(http)
    val catalog = CatalogRepo(deezer, AppleCharts(http), database.youTubeDao(), clock)
    val thumbnails = Thumbnails(File(cacheDir, "kucuk-resim"), http)
    val artistInfo = ArtistInfoRepo(
        database.artistInfoDao(), WebArtistSource(clock, http),
        images = { bytes -> withContext(Dispatchers.IO) { coverStore.makeFrom(bytes)?.let { it.key to it.color } } }, clock,
        catalog = { name -> deezer.profile(name)?.let { (photo, albums) -> CatalogArtist(photo, albums.map { (year, title) -> ReleaseInfo(year, title) }) } },
    )
    val follows = database.followedArtistDao()
    val lyrics = LyricsRepo(database.lyricsDao(), LrcLib(http), clock) { settings.findLyrics.first() }
    val deepLKeys: ApiKeyStore = PcSecrets(dir, "deepl")
    val deepL = DeepL(http, { deepLKeys.get() }, clock::wallMs)
    val translation = LyricsTranslation(database.lyricsDao(), PcTranslator, deepL, { settings.translationModel.first() })
    val playlistReader = PlaylistReader(http, deezer)

    val runner = PcYtDlp(tools, File(dir, "motor"), http, scope)
    val motor = Motor(runner, clock, { settings.motorUpdatedAt.first() }, settings::setMotorUpdatedAt)
    val youTube = YouTubeSearch(motor, cacheDir)
    val locator = VideoLocator(library, youTube)
    val tagger: SongTagger = SongTagger(
        library, catalog, clock,
        loadCover = { url ->
            try {
                http.get(url, limit = 3_000_000).takeIf { it.code == 200 }?.let { answer -> withContext(Dispatchers.IO) { coverStore.makeFrom(answer.body) } }
            } catch (_: IOException) {
                null
            }
        },
        allowed = { settings.completeTags.first() }, isPoor = { key -> withContext(Dispatchers.IO) { coverStore.isPoor(key) } },
    )
    val onlineSongs = OnlineSongs(library, coverStore, thumbnails, http, deezer, clock) { tagger.coverUrl(it) }
    private val resolver = AudioResolver(motor, clock, cacheDir)
    val onlineFiles = OnlineFiles(File(cacheDir, "cevrimici"), { settings.wifiQuality.first() }, { locator.videoId(it) }, { locator.known(it) }) { resolver }

    val apiKeys: ApiKeyStore = PcSecrets(dir, "youtube")
    private val quota = QuotaTracker(database.youTubeDao(), clock)
    val youTubeRepo = YouTubeRepo(YouTubeApi(http, apiKeys, quota), database.youTubeDao(), http, clock)
    val search = OnlineSearch(catalog, youTube, youTubeRepo, scope)

    val sound = PcSound(tools, onlineFiles)
    val soundScan = SoundScan(songDao, sound, scope)
    val queueRepo = QueueRepo(database.playbackDao(), clock)
    val queue = PlaybackQueue(queueRepo, scope)
    val meter = BeatMeter()
    val player = PcPlayer(library, queue, scope, clock, sleep, { settings.shuffleMode.first() }, settings::setShuffleMode, out, meter) { track, from ->
        BufferedPcm(from) {
            if (OnlineUri.key(track.uri) != null) onlineFiles.open(tools, track.uri, from)
            else tools.decode(fileOf(track.uri)?.takeIf { it.isFile } ?: throw FileNotFoundException(), from)
        }
    }
    val care = SoundCare(player, sleep, songDao, settings, soundScan, sound, onlineFiles, MixDirector(songDao, sound), scope)

    val speaker = PcVoice()
    private val lines = DjLines(resources, File(dir, "dj-soylenen.txt"))
    val dj = Dj(
        DjLibrary(library, database.playbackDao(), catalog, onlineSongs, artistInfo, follows, { online.value }, clock), settings,
        object : DjDeck {
            override val queue = player.state
            override fun start(songs: List<Long>) = player.startDj(songs)
            override fun extend(songs: List<Long>, now: Boolean) = player.extendDj(songs, now)
        },
        speaker, { block, cue -> lines.of(block, cue) to lines.title(block) }, player.playing, clock,
        mixed = { player.engine.mixing.first { it == null } },
        order = { ids -> MixOrder.arrange(ids, songDao.shapes(ids).first().mapNotNull { one -> one.shape()?.let { one.songId to it } }.toMap()) }, settled = {},
    )
    val radio = Radio(
        RadioLibrary(library, { youTube }, { locator }, onlineSongs, { online.value }, scope),
        object : RadioDeck {
            override val queue = player.state
            override fun start(songs: List<Long>, from: PlayContext) = player.startDj(songs, from)
            override fun steer(from: PlayContext) = player.steer(from)
            override fun extend(songs: List<Long>, from: PlayContext) = player.extendDj(songs, now = false, from)
        },
        scope,
        made = settings::addPastMix,
    )

    val fresh = FreshFinder(library, { queueRepo.plays().first() }, catalog, follows, clock)
    suspend fun weighGenres() = genreTaste(library, database.playbackDao(), database.artistInfoDao(), follows, clock.wallMs())
    val suggester = Suggester(library, database.playbackDao(), catalog, follows, clock)
    val downloads = DownloadRepo(database.downloadDao(), clock)
    val ownSources = OwnSources(http, { settings.ownSources.first() }) { PcSecrets(dir, "kaynak-$it").get() }
    val downloader = DownloadEngine(
        downloads, motor, PcImporter(tools, library, coverStore) { File(pc.folders.first().firstOrNull() ?: PcSettings.DEFAULT, "Muzik") },
        FastModeMemory(clock, { settings.fastFailures.first() to settings.compatDay.first() }, settings::setFastState),
        clock, cacheDir,
        quality = { settings.downloadQuality.first() }, isPaused = { settings.downloadsPaused.first() },
        locate = {
            try {
                locator.videoId(it)
            } catch (e: SearchException) {
                throw LocateException(e.error)
            }
        },
        pace = object : PaceMemory {
            override suspend fun careful() = clock.wallMs() < settings.slowUntil.first()
            override suspend fun slowDown() = settings.setSlowUntil(clock.wallMs() + 24L * 60 * 60 * 1000)
        },
        lossless = ArchiveLossless(http), own = ownSources::find,
        wanted = { key -> library.onlineRow(OnlineUri.of(key))?.let { row -> row.artist?.let { LosslessWanted(row.title, it, row.album, row.durationMs) } } },
    )

    val backup = BackupRepo(database.careDao(), library, collections, follows, settings, clock::wallMs)

    val phone = PhoneDoor(this, PcSecrets(dir, "telefon"), scope, finderPort)

    private val scanner = LibraryScanner(FolderSource(tools, { pc.folders.first() }, { songDao.known() }), library, coverStore)
    private val _scan = MutableStateFlow<ScanProgress?>(null)

    /** Süren tarama; bitince null. */
    val scan: StateFlow<ScanProgress?> = _scan
    private val scanning = Mutex()

    private val asked = AtomicInteger()

    /** Klasörleri yeniden tarar. Taranırken istenirse bittikten sonra bir kez daha: araya eklenen klasör kaçmaz. */
    fun rescan(): Job {
        val turn = asked.incrementAndGet()
        return scope.launch {
            scanning.withLock {
                if (turn != asked.get()) return@launch
                try {
                    scanner.scan().collect { _scan.value = it }
                } catch (_: IOException) {
                    Log.w("Kitaplık", "Taranamadı")
                } finally {
                    _scan.value = null
                }
            }
        }
    }

    private val more = MutableStateFlow(0)

    /** Kuyruğa eklenince ya da yeniden denenince. */
    fun startDownloads() = more.let { it.value++ }

    /** Uygulama açık olduğu sürece süren işler. */
    fun start() {
        onlineFiles.clean()
        phone.start()
        scope.launch { player.restore() }
        rescan()
        scope.launch { combine(settings.sound, player.playing) { tuning, _ -> tuning }.distinctUntilChanged().collect { player.engine.tuning = it } }
        scope.launch { player.volume.value = pc.volume.first(); player.volume.collectLatest { delay(400); pc.setVolume(it) } }
        scope.launch { dj.talking.collect { player.ducked.value = it } }
        scope.launch {
            // İndirmeler: ağ varken, duraklatılmamışken ve yapacak iş oldukça.
            combine(more, online, settings.downloadsPaused) { turn, on, paused -> Triple(turn, on, paused) }.collectLatest { (_, on, paused) ->
                while (on && !paused && downloads.unfinishedIds().isNotEmpty()) {
                    val result = downloader.drain()
                    delay((result as? DrainResult.Again)?.afterMs ?: break)
                }
            }
        }
        scope.launch { dj.watch() }
        scope.launch { radio.watch() }
        scope.launch { keepFresh() }
        scope.launch { if (online.value) resolver.warmUp() }
        scope.launch {
            // Çalan çevrimiçi şarkının büyük kapağı; dosyanın yanındaki ya da içindeki söz.
            player.state.map { it.current?.songId }.distinctUntilChanged().collectLatest { id ->
                val song = id?.let { library.playable(listOf(it)).firstOrNull() } ?: return@collectLatest
                if (OnlineUri.key(song.mediaUri) != null) {
                    delay(600)
                    if (online.value) onlineSongs.largeCover(id)
                } else withContext(Dispatchers.IO) { fileOf(song.mediaUri)?.let { besideLyrics(it) } }?.let { lyrics.saveEmbedded(id, it) }
            }
        }
    }

    private fun besideLyrics(file: File): String? {
        val beside = File(file.parentFile, file.nameWithoutExtension + ".lrc")
        return try {
            if (beside.isFile && beside.length() < 500_000) beside.readText() else null
        } catch (_: IOException) {
            null
        }
    }

    /** Çevrimiçiyken eksik etiketleri, kapakları, sanatçı bilgilerini ve sözleri azar azar tamamlar. */
    private suspend fun keepFresh() = combine(online, collections.artists.map { it.isNotEmpty() }) { on, any -> on && any }.distinctUntilChanged().collectLatest { ready ->
        if (!ready) return@collectLatest
        delay(3_000)
        try {
            settings.onNewIdentity { library.forgetTagged() }
            tagger.complete(250)
            tagger.refreshCovers(60, all = false, isPoor = { key -> withContext(Dispatchers.IO) { coverStore.isPoor(key) } })
            artistInfo.refreshStale(25)
            lyrics.fill(40)
        } catch (_: IOException) {
            // Bağlantı gelince yeniden.
        }
    }

    /** Eksik kapaklı satırların kimlikleri; testte. */
    suspend fun missingCovers(): List<SongRef> = library.withoutCover()

    suspend fun close() {
        phone.close()
        player.close()
        runner.close()
        speaker.close()
        delay(150)
        database.close()
    }
}
