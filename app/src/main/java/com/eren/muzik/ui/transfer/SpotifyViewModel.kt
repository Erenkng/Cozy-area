package com.eren.muzik.ui.transfer

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.eren.muzik.MuzikApp
import com.eren.muzik.R
import com.eren.muzik.transfer.SpotifyException
import com.eren.muzik.transfer.SpotifyList
import com.eren.muzik.transfer.SpotifyProblem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

class SpotifyViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as MuzikApp).container
    private val spotify = container.spotify

    /** null: daha bilinmiyor. */
    val connected: StateFlow<Boolean?> = spotify.connected.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val progress = container.spotifyImport.progress
    private val _lists = MutableStateFlow<List<SpotifyList>?>(null)
    val lists: StateFlow<List<SpotifyList>?> = _lists
    private val _problem = MutableStateFlow<SpotifyProblem?>(null)
    val problem: StateFlow<SpotifyProblem?> = _problem

    /** İzin alınırken ya da listeler okunurken. */
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy

    init {
        viewModelScope.launch {
            container.spotifyAnswer.filterNotNull().collect { address ->
                container.spotifyAnswer.value = null
                run { if (spotify.finish(address)) _lists.value = spotify.lists(liked()) }
            }
        }
    }

    suspend fun clientId(): String = spotify.clientId().orEmpty()

    /** [onPage] tarayıcıda açılacak adresi alır. */
    fun connect(client: String, onPage: (String) -> Unit) = launch { onPage(spotify.begin(client)) }

    fun load() { if (_lists.value == null && !_busy.value) launch { _lists.value = spotify.lists(liked()) } }

    fun start(chosen: List<SpotifyList>) = container.spotifyImport.start(chosen)
    fun stop() = container.spotifyImport.stop()
    fun clear() = container.spotifyImport.clear()

    fun forget() = launch {
        spotify.forget()
        _lists.value = null
    }

    suspend fun thumbnail(url: String): File? = container.thumbnails.file(url)

    private fun liked() = getApplication<Application>().getString(R.string.spotify_liked)

    private fun launch(action: suspend () -> Unit) {
        viewModelScope.launch { run(action) }
    }

    private suspend fun run(action: suspend () -> Unit) {
        _busy.value = true
        _problem.value = null
        try {
            action()
        } catch (e: SpotifyException) {
            _problem.value = e.problem
        } finally {
            _busy.value = false
        }
    }
}
