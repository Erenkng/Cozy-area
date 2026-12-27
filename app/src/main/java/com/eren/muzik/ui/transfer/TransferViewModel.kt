package com.eren.muzik.ui.transfer

import com.eren.muzik.stream.TransferRow
import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.eren.muzik.MuzikApp
import com.eren.muzik.data.SongListItem
import com.eren.muzik.stream.toVideo
import com.eren.muzik.transfer.TransferException
import com.eren.muzik.transfer.TransferList
import com.eren.muzik.transfer.TransferMatcher
import com.eren.muzik.transfer.TransferProblem
import com.eren.muzik.transfer.TransferTrack
import com.eren.muzik.youtube.YouTubeVideo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

sealed interface TransferState {
    data object Idle : TransferState
    /** [total] sıfırsa ne kadar süreceği belli değil. */
    data class Reading(val done: Int = 0, val total: Int = 0) : TransferState
    data class Matching(val done: Int, val total: Int) : TransferState
    data class Failed(val problem: TransferProblem) : TransferState
    data class Ready(val name: String, val rows: List<TransferRow>, val partial: Boolean, val saving: Boolean = false) : TransferState
}

/** Sayfa kapansa da ekran yeniden kurulsa da süren aktarma. */
class TransferViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as MuzikApp).container
    private val _state = MutableStateFlow<TransferState>(TransferState.Idle)
    val state: StateFlow<TransferState> = _state
    private var job: Job? = null

    fun read(text: String) = start { container.playlistReader.read(text, ::reading) }

    /** Seçilen CSV ya da metin dosyası; adı listenin adı olur. */
    fun readFile(uri: Uri, name: String) = start {
        val text = withContext(Dispatchers.IO) {
            try {
                getApplication<Application>().contentResolver.openInputStream(uri)?.use { it.readNBytes(MOST_BYTES).decodeToString() }
            } catch (_: SecurityException) {
                null
            }
        }
        val list = container.playlistReader.read(text ?: throw TransferException(TransferProblem.EMPTY), ::reading)
        list.copy(name = list.name.ifEmpty { name.substringBeforeLast('.').replace('_', ' ') })
    }

    private fun reading(done: Int, total: Int) {
        _state.value = TransferState.Reading(done, total)
    }

    fun reset() {
        job?.cancel()
        _state.value = TransferState.Idle
    }

    private fun start(load: suspend () -> TransferList) {
        job?.cancel()
        job = viewModelScope.launch {
            _state.value = TransferState.Reading()
            _state.value = try {
                val list = load()
                TransferState.Ready(list.name, container.transferWork.match(list.tracks) { done, total -> _state.value = TransferState.Matching(done, total) }, list.partial)
            } catch (e: TransferException) {
                TransferState.Failed(e.problem)
            } catch (_: IOException) {
                TransferState.Failed(TransferProblem.OFFLINE)
            }
        }
    }

    fun save(name: String, onDone: (Long) -> Unit) {
        val ready = _state.value as? TransferState.Ready ?: return
        if (ready.saving) return
        _state.value = ready.copy(saving = true)
        viewModelScope.launch {
            container.transferWork.save(name, ready.rows) { list ->
                _state.value = TransferState.Idle
                onDone(list)
            }
        }
    }

    suspend fun thumbnail(url: String): File? = container.thumbnails.file(url)

    private companion object {
        const val MOST_BYTES = 6_000_000
    }
}
