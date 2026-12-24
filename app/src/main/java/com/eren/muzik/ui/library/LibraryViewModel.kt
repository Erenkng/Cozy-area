package com.eren.muzik.ui.library

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.eren.muzik.MuzikApp
import com.eren.muzik.data.SongListItem
import com.eren.muzik.library.ScanProgress
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ScanState(val progress: ScanProgress? = null, val failed: Boolean = false)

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
    val songs: StateFlow<List<SongListItem>?> = container.libraryRepo.songs("").shared()

    val results: StateFlow<List<SongListItem>?> = _query.flatMapLatest { text ->
        if (text.isBlank()) flowOf(emptyList()) else container.libraryRepo.songs(text)
    }.shared()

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
