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
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class LibraryState(
    val query: String = "",
    /** null: veritabanı henüz okunmadı. */
    val songs: List<SongListItem>? = null,
    val scan: ScanProgress? = null,
    val scanFailed: Boolean = false,
    val benchmark: BenchmarkResult? = null,
    val benchmarkRunning: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModel(private val app: Application) : AndroidViewModel(app) {
    private val container = (app as MuzikApp).container
    private val local = MutableStateFlow(LibraryState())
    private val query = MutableStateFlow("")
    private var scanJob: Job? = null

    val state: StateFlow<LibraryState> =
        combine(local, query, query.flatMapLatest(container.libraryRepo::songs)) { state, text, songs ->
            state.copy(query = text, songs = songs)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryState())

    /** Yazılan metin; sonuç listesini beklemeden kutuda görünmeli. */
    val queryText: StateFlow<String> = query

    fun setQuery(text: String) {
        query.value = text
    }

    fun coverFile(song: SongListItem): File? = song.coverKey?.let(container.coverStore::small)

    /** İzin verilince ve elle; süren tarama varsa ikincisi başlamaz. */
    fun scan() {
        if (scanJob?.isActive == true) return
        local.update { it.copy(scanFailed = false) }
        scanJob = viewModelScope.launch {
            container.libraryScanner.scan()
                .catch { local.update { it.copy(scan = null, scanFailed = true) } }
                .collect { progress -> local.update { it.copy(scan = progress) } }
        }
    }

    fun runBenchmark() {
        if (local.value.benchmarkRunning) return
        local.update { it.copy(benchmarkRunning = true) }
        viewModelScope.launch {
            val result = SearchBenchmark.run(app)
            local.update { it.copy(benchmark = result, benchmarkRunning = false) }
        }
    }
}
