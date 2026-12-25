package com.eren.muzik.ui.home

import com.eren.muzik.player.PlayContext
import kotlinx.coroutines.flow.Flow
import com.eren.muzik.data.StatsRange
import com.eren.muzik.data.RecentItem
import com.eren.muzik.data.db.FollowedArtistEntity
import com.eren.muzik.catalog.DeezerCatalog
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
    val recent: List<RecentItem> = emptyList(),
    val loaded: Boolean = false,
)

data class FreshRelease(val artist: String, val release: CatalogRelease)

/** İnternetten gelen karışım: haftanın keşfi ([artist] null) ya da bir sanatçının radyosu. [id] katalog listesi. */
data class Discovery(val id: String, val artist: String?, val covers: List<String>)

data class FreshShelves(val releases: List<FreshRelease> = emptyList(), val artists: List<CatalogList> = emptyList(), val following: List<CatalogList> = emptyList(), val discoveries: List<Discovery> = emptyList(), val done: Boolean = false)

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

    /** Kitaplığın tamamı karışık çalar. */
    fun shuffleAll() {
        viewModelScope.launch { container.playerConnection.shuffleAll(library.songs("").first().filter { !it.missing }.map { it.id }.ifEmpty { return@launch }, PlayContext("all")) }
    }

    fun startDj() {
        viewModelScope.launch { container.dj.start() }
    }

    private val plays = container.queueRepo.plays().shareIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 1)

    /** Uzun dönem; yalnız sayfası açıkken okunur. */
    fun stats(range: StatsRange): Flow<ListeningSummary> = container.queueRepo.plays(2L * 370).map { ListeningSummary.of(it, container.clock.wallMs(), ZoneId.systemDefault(), range) }.flowOn(Dispatchers.Default)

    /** Bu haftanın özeti; hiç dinleme yoksa null. */
    val summary: StateFlow<ListeningSummary?> = plays.map { rows -> ListeningSummary.of(rows, container.clock.wallMs(), ZoneId.systemDefault()).takeIf { it.minutes > 0 || it.before > 0 } }
        .flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Günün karışımları. Şarkı çaldıkça değişmesin diye gün içinde bir kez kurulur; yeni şarkı gelince yenilenir. */
    val mixes: StateFlow<List<Mix>> = library.songs("").distinctUntilChangedBy { it.size }.map { songs ->
        DailyMixes.of(songs, plays.first(), container.clock.wallMs(), ZoneId.systemDefault(), library.years())
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    private val _fresh = MutableStateFlow(FreshShelves())

    /** Dinlediğin sanatçıların yenileri ve onlara benzeyen, kitaplığında olmayan sanatçılar. */
    val fresh: StateFlow<FreshShelves> = _fresh

    /** Ana ekran çizildikten sonra, sırayla; katalogdan gelenler saklanır, günde iki kez yenilenir. */
    suspend fun findFresh() = container.followedArtists.observe().collectLatest { followed ->
        val keys = followed.map { it.nameKey }
        if (_fresh.value.done && keys == lastFollowed) return@collectLatest
        delay(if (_fresh.value.done) 300 else 1_500)
        find(followed)
        lastFollowed = keys
    }

    private var lastFollowed: List<String>? = null

    private suspend fun find(followed: List<FollowedArtistEntity>) {
        val songs = library.songs("").first()
        val heard = plays.first().filter { it.artist != null }.groupBy { it.artist!! }.mapValues { (_, rows) -> rows.sumOf { it.listenedMs } }
        val owned = songs.mapNotNull { it.artist }.groupingBy { it }.eachCount()
        // Dinleme geçmişi yoksa en çok şarkısı olanlar.
        val names = (heard.entries.sortedByDescending { it.value }.map { it.key } + owned.entries.sortedByDescending { it.value }.map { it.key }).distinct()
            .filter { TextKey.norm(it) !in followed.mapTo(HashSet()) { artist -> artist.nameKey } }.take(10)
        val own = followed.take(MOST_FOLLOWED).mapNotNull { artist -> container.catalogRepo.artistShelf(artist.number?.let { "deezer/artist-$it" } ?: artist.name)?.let { artist.name to it } }
        val shelves = own + names.mapNotNull { name -> container.catalogRepo.artistShelf(name)?.let { name to it } }
        val today = Instant.ofEpochMilli(container.clock.wallMs()).atZone(ZoneId.systemDefault()).toLocalDate()
        val since = today.minusDays(120).toString()
        val releases = shelves.flatMap { (name, shelf) -> shelf.releases.filter { (it.date ?: "") in since..today.toString() }.take(2).map { FreshRelease(name, it) } }
            // Takip edilenlerinki önde.
            .sortedWith(compareByDescending<FreshRelease> { release -> own.any { it.first == release.artist } }.thenByDescending { it.release.date }).distinctBy { it.release.id }.take(16)
        val have = owned.keys.mapTo(HashSet(), TextKey::norm)
        val artists = shelves.flatMap { it.second.related.take(12) }.filter { TextKey.norm(it.title) !in have }.groupBy { it.id }.values
            .sortedByDescending { it.size }.map { it.first() }.take(14)
        val numbers = shelves.map { (name, shelf) -> Triple(name, shelf.id.substringAfterLast('-'), shelf.popular.mapNotNull { it.coverUrl }.distinct()) }
        // Hafta değişince kimlik, dolayısıyla karışım da değişir.
        val week = today.toEpochDay() / 7
        val discoveries = if (numbers.isEmpty()) emptyList() else {
            listOf(Discovery("deezer/${DeezerCatalog.DISCOVERY}$week-${numbers.take(5).joinToString("_") { it.second }}", null, artists.mapNotNull { it.coverUrl }.take(3))) +
                numbers.take(6).map { (name, number, covers) -> Discovery("deezer/${DeezerCatalog.RADIO}$number", name, covers.take(3)) }
        }
        // Raftaki fotoğraf yok; en bilinen şarkısının kapağı durur.
        val following = own.map { (name, shelf) -> CatalogList(shelf.id, name, shelf.popular.firstOrNull()?.coverUrl) }
        _fresh.value = FreshShelves(releases, artists, following, discoveries, done = shelves.isNotEmpty())
    }

    private companion object {
        const val MOST_FOLLOWED = 40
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
