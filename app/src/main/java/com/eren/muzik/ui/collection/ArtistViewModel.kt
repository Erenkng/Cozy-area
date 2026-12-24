package com.eren.muzik.ui.collection

import com.eren.muzik.R
import com.eren.muzik.artist.TooManyRequests
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.eren.muzik.MuzikApp
import com.eren.muzik.data.ArtistInfo
import com.eren.muzik.data.CollectionRow
import com.eren.muzik.data.SongListItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.IOException

class ArtistViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as MuzikApp).container
    private val repo = container.artistInfoRepo
    private val _loading = MutableStateFlow(false)

    val loading: StateFlow<Boolean> = _loading
    private val _problem = MutableStateFlow<Int?>(null)

    /** Son denemenin neden olmadığı; başarılıysa null. */
    val problem: StateFlow<Int?> = _problem
    val online: StateFlow<Boolean> = container.online.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun info(artistId: Long): Flow<ArtistInfo?> = repo.info(artistId)

    fun mostPlayed(artistId: Long): Flow<List<SongListItem>> = repo.mostPlayed(artistId)

    fun albums(artistId: Long): Flow<List<CollectionRow>> = container.collectionRepo.albumsOf(artistId)

    /** Bağlantıyı önceden sormaz, dener. Olmazsa eldeki bilgi ekranda kalır, nedeni altta yazar. */
    suspend fun refresh(artistId: Long, force: Boolean = false) {
        _loading.value = true
        try {
            repo.refresh(artistId, force)
            _problem.value = null
        } catch (_: TooManyRequests) {
            _problem.value = R.string.artist_busy
        } catch (_: IOException) {
            _problem.value = if (online.value) R.string.artist_failed else R.string.artist_offline
        } finally {
            _loading.value = false
        }
    }

    fun refreshNow(artistId: Long) {
        viewModelScope.launch { refresh(artistId, force = true) }
    }

    fun hide(artistId: Long) {
        viewModelScope.launch { repo.hide(artistId) }
    }
}
