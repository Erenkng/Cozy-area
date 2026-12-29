package com.eren.muzik.ui.search

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.eren.muzik.MuzikApp
import com.eren.muzik.catalog.CatalogRepo
import com.eren.muzik.data.CatalogList
import com.eren.muzik.data.RecentFind
import com.eren.muzik.stream.toVideo
import com.eren.muzik.youtube.YouTubeVideo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class Discover(val trending: List<YouTubeVideo> = emptyList(), val genres: List<CatalogList> = emptyList())

/** Arama kutusu boşken görünenler. İnternetsizken son kaydedilenler. */
class DiscoverViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as MuzikApp).container
    private val _discover = MutableStateFlow(Discover())
    val discover: StateFlow<Discover> = _discover
    val recent: StateFlow<List<RecentFind>> = container.settings.recentFinds.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch {
            container.online.collectLatest { online ->
                val songs = container.catalogRepo.load(CatalogRepo.APPLE_TR, online)?.second.orEmpty().take(20).map { it.toVideo() }
                val genres = container.catalogRepo.genres(online)
                _discover.value = Discover(songs.ifEmpty { _discover.value.trending }, genres.ifEmpty { _discover.value.genres })
            }
        }
    }

    /** Yalnız sonucu kullanılan arama hatırlanır; yarım yazılanlar değil. */
    fun remember(find: RecentFind, query: String? = null) {
        viewModelScope.launch { container.settings.addRecentFind(find, query) }
    }

    fun forget() {
        viewModelScope.launch { container.settings.clearRecentFinds() }
    }

    /** Sevilenler değişmiş olabilir; arama sayfası her açılışında tartılır. */
    fun weigh() {
        viewModelScope.launch { container.weighSearch() }
    }
}
