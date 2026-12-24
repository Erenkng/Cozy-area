package com.eren.muzik.ui.library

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
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.IOException

data class ScanState(val progress: ScanProgress? = null, val failed: Boolean = false)

/** [letters] harf çubuğu için; harfe göre sıralı değilse boş. */
data class SortedSongs(val songs: List<SongListItem>, val sort: SongSort, val letters: List<Pair<String, Int>>)

data class BenchmarkState(val running: Boolean = false, val result: BenchmarkResult? = null)

@OptIn(ExperimentalCoroutinesApi::class)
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
    val songs: StateFlow<SortedSongs?> = combine(container.libraryRepo.songs(""), container.settings.songSort) { songs, sort ->
        val sorted = sort.apply(songs)
        SortedSongs(sorted, sort, sort.letters(sorted))
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val results: StateFlow<List<SongListItem>?> = _query.flatMapLatest { text ->
        if (text.isBlank()) flowOf(emptyList()) else container.libraryRepo.songs(text)
    }.shared()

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

    val livingCover: StateFlow<Boolean> = container.settings.livingCover.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    fun setLivingCover(value: Boolean) {
        viewModelScope.launch { container.settings.setLivingCover(value) }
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

    private val _languages = MutableStateFlow<List<String>>(emptyList())

    /** İnen dil paketleri; ayarlar açılınca sorulur. */
    val languages: StateFlow<List<String>> = _languages

    fun loadLanguages() {
        viewModelScope.launch { _languages.value = languagesOrEmpty() }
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
        viewModelScope.launch { container.settings.setSongSort(sort) }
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
