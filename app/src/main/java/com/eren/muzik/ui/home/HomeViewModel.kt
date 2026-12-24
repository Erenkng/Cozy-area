package com.eren.muzik.ui.home

import com.eren.muzik.core.TextKey
import com.eren.muzik.data.CatalogRelease
import com.eren.muzik.data.DailyMixes
import com.eren.muzik.data.ListeningSummary
import com.eren.muzik.data.Mix
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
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

data class FreshRelease(val artist: String, val release: CatalogRelease)

data class FreshShelves(val releases: List<FreshRelease> = emptyList(), val artists: List<CatalogList> = emptyList(), val done: Boolean = false)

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

    private val plays = container.queueRepo.plays().shareIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 1)

    /** Bu haftanın özeti; hiç dinleme yoksa null. */
    val summary: StateFlow<ListeningSummary?> = plays.map { rows -> ListeningSummary.of(rows, container.clock.wallMs(), ZoneId.systemDefault()).takeIf { it.minutes > 0 || it.before > 0 } }
        .flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Günün karışımları. Şarkı çaldıkça değişmesin diye gün içinde bir kez kurulur; yeni şarkı gelince yenilenir. */
    val mixes: StateFlow<List<Mix>> = library.songs("").distinctUntilChangedBy { it.size }.map { songs ->
        DailyMixes.of(songs, plays.first(), container.clock.wallMs(), ZoneId.systemDefault())
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    private val _fresh = MutableStateFlow(FreshShelves())

    /** Dinlediğin sanatçıların yenileri ve onlara benzeyen, kitaplığında olmayan sanatçılar. */
    val fresh: StateFlow<FreshShelves> = _fresh

    /** Ana ekran çizildikten sonra, sırayla; katalogdan gelenler saklanır, günde iki kez yenilenir. */
    suspend fun findFresh() {
        if (_fresh.value.done) return
        delay(1_500)
        val songs = library.songs("").first()
        val heard = plays.first().filter { it.artist != null }.groupBy { it.artist!! }.mapValues { (_, rows) -> rows.sumOf { it.listenedMs } }
        val owned = songs.mapNotNull { it.artist }.groupingBy { it }.eachCount()
        // Dinleme geçmişi yoksa en çok şarkısı olanlar.
        val names = (heard.entries.sortedByDescending { it.value }.map { it.key } + owned.entries.sortedByDescending { it.value }.map { it.key }).distinct().take(10)
        val shelves = names.mapNotNull { name -> container.catalogRepo.artistShelf(name)?.let { name to it } }
        val today = Instant.ofEpochMilli(container.clock.wallMs()).atZone(ZoneId.systemDefault()).toLocalDate()
        val since = today.minusDays(120).toString()
        val releases = shelves.flatMap { (name, shelf) -> shelf.releases.filter { (it.date ?: "") in since..today.toString() }.take(2).map { FreshRelease(name, it) } }
            .sortedByDescending { it.release.date }.distinctBy { it.release.id }.take(12)
        val have = owned.keys.mapTo(HashSet(), TextKey::norm)
        val artists = shelves.flatMap { it.second.related.take(12) }.filter { TextKey.norm(it.title) !in have }.groupBy { it.id }.values
            .sortedByDescending { it.size }.map { it.first() }.take(14)
        _fresh.value = FreshShelves(releases, artists, done = shelves.isNotEmpty())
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
