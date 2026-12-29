package com.eren.muzik.ui.library

import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.runningFold
import kotlinx.coroutines.flow.shareIn
import com.eren.muzik.ui.theme.AppTheme
import com.eren.muzik.ui.player.PhoneLook
import com.eren.muzik.settings.BatterySaver
import com.eren.muzik.net.DataSaver
import com.eren.muzik.player.RoomShelf
import com.eren.muzik.player.RoomTuning
import com.eren.muzik.player.SceneTuning
import com.eren.muzik.ui.tablet.LargeLook
import com.eren.muzik.ui.components.WinterLook
import com.eren.muzik.ui.FrameReport
import com.eren.muzik.settings.EffectsMode
import com.eren.muzik.ui.components.SnowMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.mapLatest
import com.eren.muzik.translate.TranslationModel
import com.eren.muzik.translate.DeepLException
import com.eren.muzik.translate.DeepLProblem
import com.eren.muzik.translate.DeepLUsage
import com.eren.muzik.youtube.ApiKeyStore
import android.os.storage.StorageManager
import kotlinx.coroutines.withContext
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.eren.muzik.MuzikApp
import com.eren.muzik.data.DownloadQuality
import com.eren.muzik.data.OnlineQuality
import com.eren.muzik.data.SongListItem
import com.eren.muzik.data.SongSort
import com.eren.muzik.library.ScanProgress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException

data class ScanState(val progress: ScanProgress? = null, val failed: Boolean = false)

/** [letters] harf çubuğu için; harfe göre sıralı değilse boş. */
/** Ada ya da sanatçıya göre dizilmiş son hal; adlar değişmedikçe yeniden kullanılır. */
internal class KeptOrder(private val before: List<SongListItem>, private val sort: SongSort, sorted: List<SongListItem>, val letters: List<Pair<String, Int>>) {
    private val places: IntArray

    init {
        val at = HashMap<Long, Int>(before.size * 2)
        before.forEachIndexed { i, song -> at[song.id] = i }
        places = IntArray(sorted.size) { at.getValue(sorted[it].id) }
    }

    fun fits(songs: List<SongListItem>, sort: SongSort) = sort == this.sort && (sort == SongSort.TITLE || sort == SongSort.ARTIST) && sameNames(before, songs)
    fun again(songs: List<SongListItem>): List<SongListItem> = places.map { songs[it] }
}

/** İki liste aynı şarkılar, aynı sırada ve aynı adlarla mı? */
internal fun sameNames(a: List<SongListItem>, b: List<SongListItem>) =
    a.size == b.size && a.indices.all { i -> val x = a[i]; val y = b[i]; x.id == y.id && x.title == y.title && x.artist == y.artist && x.album == y.album }

data class SortedSongs(val songs: List<SongListItem>, val sort: SongSort, val letters: List<Pair<String, Int>>)

/** [changed] bitince değişen kapak sayısı. */
data class CoverRefresh(val running: Boolean = false, val looked: Int = 0, val changed: Int? = null)

data class LanguageDownload(val running: Boolean = false, val done: Int = 0, val total: Int = 0, val failed: Boolean = false, val noSpace: Boolean = false)

/** Bir dil paketi yaklaşık 30 MB; telefonda ayrıca yer kalsın. */
const val LANGUAGE_MEGABYTES = 30
private const val LANGUAGE_BYTES = LANGUAGE_MEGABYTES * 1_000_000L
private const val SPARE_BYTES = 1_000_000_000L

data class BenchmarkState(val running: Boolean = false, val result: BenchmarkResult? = null)

@OptIn(ExperimentalCoroutinesApi::class)
/** Sözünde aranan geçen şarkı. [sure] söz neredeyse olduğu gibi orada. */
data class LyricRowItem(val song: SongListItem, val line: String, val sure: Boolean)

class LibraryViewModel(private val app: Application) : AndroidViewModel(app) {
    private val container = (app as MuzikApp).container
    private val _scan = MutableStateFlow(ScanState())
    private val _query = MutableStateFlow("")
    private val _benchmark = MutableStateFlow(BenchmarkState())
    private var scanJob: Job? = null

    val scan: StateFlow<ScanState> = _scan
    val query: StateFlow<String> = _query
    val benchmark: StateFlow<BenchmarkState> = _benchmark

    /** null: veritabanı henüz okunmadı. */
    private var kept: KeptOrder? = null
    val songs: StateFlow<SortedSongs?> = combine(container.libraryRepo.all, container.settings.songSort, container.settings.songOwn) { songs, sort, own ->
        // Şarkı çalınca yalnız sayacı değişir; ada göre dizilmiş beş bin şarkı bunun için yeniden dizilmez.
        kept?.takeIf { it.fits(songs, sort) }?.let { return@combine SortedSongs(it.again(songs), sort, it.letters) }
        val sorted = sort.apply(songs, own)
        val letters = sort.letters(sorted)
        kept = KeptOrder(songs, sort, sorted, letters)
        SortedSongs(sorted, sort, letters)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Telefondaki şarkıların arama dizini; kitaplık değişince baştan kurulur. */
    private val index = container.libraryRepo.all.runningFold<List<SongListItem>, LibraryIndex?>(null) { before, songs -> before?.renewed(songs) ?: LibraryIndex(songs) }.filterNotNull().flowOn(Dispatchers.Default).shareIn(viewModelScope, SharingStarted.WhileSubscribed(60_000), 1)

    val results: StateFlow<List<SongListItem>?> = combine(_query, index) { text, songs -> songs.find(text) }.flowOn(Dispatchers.Default).shared()

    /** Kitaplığın kendi araması; Ara sekmesindekine karışmaz. */
    private val _find = MutableStateFlow("")
    val find: StateFlow<String> = _find
    fun setFind(text: String) { _find.value = text }

    /** Yazım hatasını hoş görür; en iyi tutan, eşitse çok dinlenen önce. */
    val found: StateFlow<List<SongListItem>> = combine(_find, index) { text, songs -> songs.find(text) }
        .flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Sözünde aranan geçen şarkılar; yazarken bekler. */
    val lyricHits: StateFlow<List<LyricRowItem>> = _query.mapLatest { text ->
        if (text.trim().length < 4) return@mapLatest emptyList()
        delay(250)
        val hits = container.careRepo.lyrics(text)
        val mine = container.libraryRepo.all.first().associateBy { it.id }
        hits.mapNotNull { hit -> mine[hit.songId]?.let { LyricRowItem(it, hit.line, hit.sure) } }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val wifiQuality: StateFlow<OnlineQuality> = container.settings.wifiQuality.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), OnlineQuality.HIGH)
    val mobileQuality: StateFlow<OnlineQuality> = container.settings.mobileQuality.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), OnlineQuality.HIGH)
    val completeTags: StateFlow<Boolean> = container.settings.completeTags.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)
    val untagged: StateFlow<Int> = container.libraryRepo.untaggedCount().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    private val _tagging = MutableStateFlow(false)
    val tagging: StateFlow<Boolean> = _tagging

    fun setCompleteTags(value: Boolean) {
        viewModelScope.launch { container.settings.setCompleteTags(value) }
    }

    /** Eksiklerin hepsini şimdi arar; kalan sayısı ekranda azalır. */
    fun tagAll() {
        if (_tagging.value) return
        _tagging.value = true
        viewModelScope.launch {
            try {
                container.songTagger.cleanNames()
                container.songTagger.complete(Int.MAX_VALUE)
            } finally {
                _tagging.value = false
            }
        }
    }

    val grid: StateFlow<Boolean> = container.settings.libraryGrid.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
    val byName: StateFlow<Boolean> = container.settings.libraryByName.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /** null: henüz okunmadı. */
    val beatPercent: StateFlow<Int?> = container.settings.beatPercent.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setBeatPercent(value: Int) {
        viewModelScope.launch { container.settings.setBeatPercent(value) }
    }

    val swipeRows: StateFlow<Boolean> = container.settings.swipeRows.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val swipeMini: StateFlow<Boolean> = container.settings.swipeMini.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)
    val pullPlayer: StateFlow<Boolean> = container.settings.pullPlayer.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val scene: StateFlow<SceneTuning> = container.settings.scene.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SceneTuning())
    fun setScene(value: SceneTuning) { viewModelScope.launch { container.settings.setScene(value) } }
    val room: StateFlow<RoomTuning> = container.settings.room.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RoomTuning())
    val roomShelf: StateFlow<RoomShelf> = container.settings.roomShelf.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RoomShelf())
    fun setRoom(value: RoomTuning) { viewModelScope.launch { container.settings.setRoom(value) } }

    fun setPullPlayer(value: Boolean) { viewModelScope.launch { container.settings.setPullPlayer(value) } }

    val pullSearch: StateFlow<Boolean> = container.settings.pullSearch.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)
    fun setPullSearch(value: Boolean) { viewModelScope.launch { container.settings.setPullSearch(value) } }

    fun setSwipeMini(value: Boolean) {
        viewModelScope.launch { container.settings.setSwipeMini(value) }
    }

    val lyricsFiles: StateFlow<Boolean> = container.settings.lyricsFiles.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    fun setLyricsFiles(value: Boolean) {
        viewModelScope.launch { container.settings.setLyricsFiles(value) }
    }

    val nearShare: StateFlow<Boolean> = container.settings.nearShare.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    fun setNearShare(value: Boolean) {
        viewModelScope.launch { container.settings.setNearShare(value) }
    }

    val sleepMelts: StateFlow<Boolean> = container.settings.sleepMelts.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    fun setSleepMelts(value: Boolean) {
        viewModelScope.launch { container.settings.setSleepMelts(value) }
    }

    /** Tarayıcıdan dönen Spotify izni bekliyor: sayfası açılsın. */
    val spotifyAnswer: StateFlow<String?> = container.spotifyAnswer

    val plugResumes: StateFlow<Boolean> = container.settings.plugResumes.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)
    val totalTime: StateFlow<Boolean> = container.settings.totalTime.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun setPlugResumes(value: Boolean) {
        viewModelScope.launch { container.settings.setPlugResumes(value) }
    }

    fun toggleTotalTime() {
        viewModelScope.launch { container.settings.setTotalTime(!totalTime.value) }
    }

    /** Kapağı telefonun galerisine koyar. */
    fun keepCover(key: String, name: String, onDone: (Boolean) -> Unit) {
        viewModelScope.launch { onDone(container.coverStore.keepInGallery(key, name)) }
    }

    val batterySaver: StateFlow<BatterySaver> = container.settings.batterySaver.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BatterySaver.OFF)
    val batterySaverCharging: StateFlow<Boolean> = container.settings.batterySaverCharging.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
    val power: StateFlow<BatterySaver> = container.power

    fun setBatterySaver(value: BatterySaver) {
        viewModelScope.launch { container.settings.setBatterySaver(value) }
    }

    fun setBatterySaverCharging(value: Boolean) {
        viewModelScope.launch { container.settings.setBatterySaverCharging(value) }
    }

    val dataSaver: StateFlow<DataSaver> = container.settings.dataSaver.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DataSaver.OFF)
    val dataSaverEverywhere: StateFlow<Boolean> = container.settings.dataSaverEverywhere.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun setDataSaver(value: DataSaver) {
        viewModelScope.launch {
            container.settings.setDataSaver(value)
            // Bekleyen indirmeler yeni kurala göre yeniden sıraya girer.
            container.startDownloads()
        }
    }

    fun setDataSaverEverywhere(value: Boolean) {
        viewModelScope.launch { container.settings.setDataSaverEverywhere(value) }
    }

    val deckTouch: StateFlow<Boolean> = container.settings.deckTouch.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    fun setDeckTouch(value: Boolean) {
        viewModelScope.launch { container.settings.setDeckTouch(value) }
    }

    val mapTouch: StateFlow<Boolean> = container.settings.mapTouch.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    fun setMapTouch(value: Boolean) {
        viewModelScope.launch { container.settings.setMapTouch(value) }
    }

    val coverTouch: StateFlow<Boolean> = container.settings.coverTouch.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    fun setCoverTouch(value: Boolean) {
        viewModelScope.launch { container.settings.setCoverTouch(value) }
    }

    fun setSwipeRows(value: Boolean) {
        viewModelScope.launch { container.settings.setSwipeRows(value) }
    }

    fun toggleLiked(songId: Long) {
        viewModelScope.launch { container.libraryRepo.toggleLiked(songId) }
    }

    fun toggleNeverPlay(songId: Long) {
        viewModelScope.launch { container.libraryRepo.toggleNeverPlay(songId) }
    }

    fun setGrid(value: Boolean) {
        viewModelScope.launch { container.settings.setLibraryGrid(value) }
    }

    fun setByName(value: Boolean) {
        viewModelScope.launch { container.settings.setLibraryByName(value) }
    }

    private val _covers = MutableStateFlow(CoverRefresh())
    val covers: StateFlow<CoverRefresh> = _covers

    /** Küçük, bulanık ya da eksik kapakları şimdi yeniler. */
    fun refreshCovers() {
        if (_covers.value.running) return
        _covers.value = CoverRefresh(running = true)
        viewModelScope.launch {
            var changed: Int? = null
            try {
                changed = container.songTagger.refreshCovers(Int.MAX_VALUE, all = true, container::isPoorCover) { _covers.update { it.copy(looked = it.looked + 1) } }
            } finally {
                _covers.update { it.copy(running = false, changed = changed) }
            }
        }
    }

    /** Ayar okunana dek yağmaz; kapalıysa bir an bile görünmesin. */
    val snow: StateFlow<SnowMode> = container.settings.snow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SnowMode.NEVER)
    val newYearSeen: StateFlow<Int?> = container.settings.newYearSeen.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    fun setNewYearSeen(year: Int) { viewModelScope.launch { container.settings.setNewYearSeen(year) } }
    val effects: StateFlow<EffectsMode> = container.settings.effects.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EffectsMode.AUTO)
    fun setEffects(mode: EffectsMode) { viewModelScope.launch { container.settings.setEffects(mode) } }
    val frames: StateFlow<FrameReport> = container.frames
    val seekStep: StateFlow<Int> = container.settings.seekStep.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 10)
    fun setSeekStep(seconds: Int) { viewModelScope.launch { container.settings.setSeekStep(seconds) } }
    val winter: StateFlow<WinterLook> = container.settings.winter.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WinterLook())
    fun setWinter(look: WinterLook) { viewModelScope.launch { container.settings.setWinter(look) } }
    fun setSnow(mode: SnowMode) { viewModelScope.launch { container.settings.setSnow(mode) } }

    val lyricLine: StateFlow<Boolean> = container.settings.lyricLine.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    fun setLyricLine(value: Boolean) {
        viewModelScope.launch { container.settings.setLyricLine(value) }
    }

    val findLyrics: StateFlow<Boolean> = container.settings.findLyrics.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    val downloadQuality: StateFlow<DownloadQuality> = container.settings.downloadQuality.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DownloadQuality.COMPATIBLE)
    val downloadWifiOnly: StateFlow<Boolean> = container.settings.downloadWifiOnly.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun setDownloadQuality(quality: DownloadQuality) {
        viewModelScope.launch { container.settings.setDownloadQuality(quality) }
    }

    fun setDownloadWifiOnly(value: Boolean) {
        viewModelScope.launch {
            container.settings.setDownloadWifiOnly(value)
            // Bekleyen iş yeni koşulla kurulsun.
            container.restartDownloads()
        }
    }

    /** Büyük ekranın düzeni; seçilmediyse null. İlk değer gelene dek [LargeLook.USUAL] sayılır. */
    val coverTint: StateFlow<Boolean> = container.settings.coverTint.stateIn(viewModelScope, SharingStarted.Eagerly, true)
    fun setCoverTint(on: Boolean) { viewModelScope.launch { container.settings.setCoverTint(on) } }
    fun setTheme(theme: AppTheme) { viewModelScope.launch { container.settings.setTheme(theme) } }
    val phoneLook: StateFlow<PhoneLook> = container.settings.phoneLook.stateIn(viewModelScope, SharingStarted.Eagerly, PhoneLook.USUAL)
    fun setPhoneLook(value: PhoneLook) { viewModelScope.launch { container.settings.setPhoneLook(value) } }
    val largeLook: StateFlow<LargeLook?> = container.settings.largeLook.stateIn(viewModelScope, SharingStarted.Eagerly, LargeLook.USUAL)
    fun setLargeLook(value: LargeLook) { viewModelScope.launch { container.settings.setLargeLook(value) } }

    val translationModel: StateFlow<TranslationModel> = container.settings.translationModel.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TranslationModel.QUALITY)

    fun setTranslationModel(value: TranslationModel) {
        viewModelScope.launch { container.settings.setTranslationModel(value) }
    }

    val hasDeepL: StateFlow<Boolean?> = container.deepLKeys.hasKey.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Çalışıyorsa kaydeder ve null döner. Hakkı bitmiş anahtar da doğru anahtardır. */
    suspend fun saveDeepL(pasted: String): DeepLProblem? {
        val key = ApiKeyStore.clean(pasted)
        if (key.isEmpty()) return DeepLProblem.NO_KEY
        try {
            container.deepL.usage(testKey = key)
        } catch (e: DeepLException) {
            if (e.problem != DeepLProblem.QUOTA) return e.problem
        } catch (_: IOException) {
            return DeepLProblem.OFFLINE
        }
        container.deepLKeys.save(key)
        container.deepL.wake()
        return null
    }

    /** Bu ayki kullanım; öğrenilemezse null. */
    suspend fun deepLUsage(): DeepLUsage? = try {
        container.deepL.usage()
    } catch (_: IOException) {
        null
    }

    suspend fun maskedDeepL(): String? = container.deepLKeys.get()?.let(ApiKeyStore::mask)

    fun deleteDeepL() {
        viewModelScope.launch { container.deepLKeys.delete() }
    }

    private val _languages = MutableStateFlow<List<String>>(emptyList())

    /** İnen dil paketleri; ayarlar açılınca sorulur. */
    val languages: StateFlow<List<String>> = _languages

    fun loadLanguages() {
        viewModelScope.launch { _languages.value = languagesOrEmpty() }
    }

    /** Kaç dil daha var ve yaklaşık boyutu. */
    fun missingLanguages(): List<String> = container.translator.all() - languages.value.toSet()

    /** Ayarlarda yazan; adlar ve sayım arka planda hazırlanır, ilk soruluşları ekranı takardı. */
    data class LanguageInfo(val names: String = "", val missing: Int = 0)

    val languageInfo: StateFlow<LanguageInfo> = languages.map { have ->
        val turkish = java.util.Locale.forLanguageTag("tr")
        LanguageInfo(have.joinToString { java.util.Locale.forLanguageTag(it).getDisplayLanguage(turkish) }, (container.translator.all() - have.toSet()).size)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LanguageInfo())

    private val _allLanguages = MutableStateFlow(LanguageDownload())
    val allLanguages: StateFlow<LanguageDownload> = _allLanguages
    private var languageJob: Job? = null

    /** Eksik dilleri sırayla indirir. İnenler kalır; yarıda kalırsa yeniden basınca kaldığı yerden sürer. */
    fun downloadAllLanguages() {
        if (languageJob?.isActive == true) return
        val missing = missingLanguages()
        _allLanguages.value = LanguageDownload(running = true, total = missing.size)
        languageJob = viewModelScope.launch {
            if (freeBytes() < missing.size * LANGUAGE_BYTES + SPARE_BYTES) {
                _allLanguages.value = LanguageDownload(noSpace = true)
                return@launch
            }
            var failed = false
            try {
                missing.forEach { language ->
                    container.translator.download(language)
                    _allLanguages.update { it.copy(done = it.done + 1) }
                }
            } catch (_: IOException) {
                failed = true
            } finally {
                _allLanguages.update { it.copy(running = false, failed = failed) }
            }
            _languages.value = languagesOrEmpty()
        }
    }

    private suspend fun freeBytes(): Long = withContext(Dispatchers.IO) {
        val storage = app.getSystemService(StorageManager::class.java)
        try {
            storage.getAllocatableBytes(storage.getUuidForPath(app.filesDir))
        } catch (_: IOException) {
            // Öğrenilemiyorsa engelleme; yer yetmezse indirme kendisi durur.
            Long.MAX_VALUE
        }
    }

    fun stopLanguages() {
        languageJob?.cancel()
        loadLanguages()
    }

    fun deleteLanguages() {
        viewModelScope.launch {
            try {
                _languages.value.forEach { container.translator.delete(it) }
            } catch (_: IOException) {
                // Kalanlar listede görünmeye devam eder.
            }
            _languages.value = languagesOrEmpty()
        }
    }

    private suspend fun languagesOrEmpty() = try {
        container.translator.downloaded()
    } catch (_: IOException) {
        emptyList()
    }

    fun setWifiQuality(quality: OnlineQuality) {
        viewModelScope.launch { container.settings.setWifiQuality(quality) }
    }

    fun setMobileQuality(quality: OnlineQuality) {
        viewModelScope.launch { container.settings.setMobileQuality(quality) }
    }

    fun setFindLyrics(value: Boolean) {
        viewModelScope.launch { container.settings.setFindLyrics(value) }
    }

    fun setSort(sort: SongSort) {
        viewModelScope.launch {
            // İlk kez: o an görünen dizilişten başlanır.
            if (sort == SongSort.OWN && container.settings.songOwn.first().isEmpty()) container.settings.setSongOwn(songs.value?.songs.orEmpty().map { it.id })
            container.settings.setSongSort(sort)
        }
    }

    fun setOwnOrder(ids: List<Long>) {
        viewModelScope.launch { container.settings.setSongOwn(ids) }
    }

    fun setQuery(text: String) {
        _query.value = text
    }

    /** İzin verilince ve elle; süren tarama varsa ikincisi başlamaz. */
    fun startScan() {
        if (scanJob?.isActive == true) return
        _scan.value = ScanState()
        scanJob = viewModelScope.launch {
            container.libraryScanner.scan()
                .catch { _scan.value = ScanState(failed = true) }
                .collect { _scan.value = ScanState(it) }
            container.songTagger.cleanNames()
            // Yeni gelen şarkının sanatçısı ve kapağı uygulamanın bir sonraki açılışını beklemez.
            if (container.online.first()) container.songTagger.complete(30)
        }
    }

    fun runBenchmark() {
        if (_benchmark.value.running) return
        _benchmark.value = BenchmarkState(running = true)
        viewModelScope.launch { _benchmark.value = BenchmarkState(result = SearchBenchmark.run(app)) }
    }

    private fun kotlinx.coroutines.flow.Flow<List<SongListItem>>.shared(): StateFlow<List<SongListItem>?> =
        stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}
