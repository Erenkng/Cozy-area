package com.eren.muzik.ui.collection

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
    val online: StateFlow<Boolean> = container.online.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun info(artistId: Long): Flow<ArtistInfo?> = repo.info(artistId)

    fun mostPlayed(artistId: Long): Flow<List<SongListItem>> = repo.mostPlayed(artistId)

    fun albums(artistId: Long): Flow<List<CollectionRow>> = container.collectionRepo.albumsOf(artistId)

    /** Olmazsa sessiz kalır: eldeki bilgi ekranda, bağlantı gelince yeniden denenir. */
    suspend fun refresh(artistId: Long, force: Boolean = false) {
        _loading.value = true
        try {
            repo.refresh(artistId, force)
        } catch (_: IOException) {
            // Çevrimdışı ya da sunucu meşgul.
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
