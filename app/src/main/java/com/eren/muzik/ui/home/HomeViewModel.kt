package com.eren.muzik.ui.home

import android.app.Application
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.eren.muzik.MuzikApp
import com.eren.muzik.R
import com.eren.muzik.data.SongListItem
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import com.eren.muzik.data.CatalogList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.io.File
import java.time.Instant
import java.time.ZoneId

data class HomeShelves(
    val played: List<SongListItem> = emptyList(),
    val forgotten: List<SongListItem> = emptyList(),
    val recent: List<SongListItem> = emptyList(),
    val loaded: Boolean = false,
)

class HomeViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as MuzikApp).container
    private val library = container.libraryRepo

    val shelves = combine(
        library.recentlyPlayed(),
        library.forgotten(container.clock.wallMs()),
        library.recentlyAdded(),
    ) { played, forgotten, recent -> HomeShelves(played, forgotten, recent, loaded = true) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeShelves())

    private val _charts = MutableStateFlow<List<CatalogList>>(emptyList())

    /** Hazır listeler; önce kayıtlı olanlar, çevrimiçi olunca yenileri. */
    val charts: StateFlow<List<CatalogList>> = _charts

    init {
        viewModelScope.launch {
            container.online.collectLatest { online ->
                if (online && _charts.value.isEmpty()) _charts.value = container.catalogRepo.lists(online = false)
                _charts.value = container.catalogRepo.lists(online).ifEmpty { _charts.value }
            }
        }
    }

    suspend fun thumbnail(url: String): File? = container.thumbnails.file(url)

    fun hour(): Int = Instant.ofEpochMilli(container.clock.wallMs()).atZone(ZoneId.systemDefault()).hour
}

@StringRes
internal fun greeting(hour: Int): Int = when (hour) {
    in 5..10 -> R.string.good_morning
    in 11..17 -> R.string.good_day
    in 18..22 -> R.string.good_evening
    else -> R.string.good_night
}
