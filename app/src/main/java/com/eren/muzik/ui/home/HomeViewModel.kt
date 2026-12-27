package com.eren.muzik.ui.home

import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import com.eren.muzik.data.DailyGift
import com.eren.muzik.data.Gift
import com.eren.muzik.catalog.CatalogRepo
import kotlinx.coroutines.delay
import com.eren.muzik.catalog.Suggestions
import com.eren.muzik.catalog.FreshFinder
import com.eren.muzik.catalog.FreshShelves
import com.eren.muzik.player.PlayContext
import kotlinx.coroutines.flow.Flow
import com.eren.muzik.data.StatsRange
import com.eren.muzik.data.RecentItem
import com.eren.muzik.data.DailyMixes
import com.eren.muzik.data.ListeningSummary
import com.eren.muzik.data.Mix
import kotlinx.coroutines.Dispatchers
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

    /** Hazır listeler; önce kayıtlı olanlar, çevrimiçi olunca yenileri. Ağırlıklı yabancı dinleyene dünya listesi başta gelir. */
    val charts: StateFlow<List<CatalogList>> = combine(_charts, container.genres) { lists, taste ->
        if (taste == null || taste.turkish >= 0.4) lists else lists.sortedBy { it.id == CatalogRepo.APPLE_TR || it.id == CatalogRepo.DEEZER_TR }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch {
            container.online.collectLatest { online ->
                if (online && _charts.value.isEmpty()) _charts.value = container.catalogRepo.lists(online = false)
                _charts.value = container.catalogRepo.lists(online && container.saving().findsNew).ifEmpty { _charts.value }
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

    private fun today() = Instant.ofEpochMilli(container.clock.wallMs()).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()

    /** Günün hediyesi; gece yarısı yenisi gelir. Kitaplık boşsa yoktur. */
    val gift: StateFlow<Gift?> = combine(library.songs(""), plays, container.settings.gift, flow { while (true) { emit(today()); delay(30_000) } }.distinctUntilChanged()) { songs, rows, opened, day ->
        DailyGift.of(songs, rows.groupBy { it.songId }.mapValues { (_, own) -> own.maxOf { it.startedAt } }, container.clock.wallMs(), day, opened)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun openGift(gift: Gift) { viewModelScope.launch { container.settings.setGift(DailyGift.note(today(), gift.song.id)) } }

    /** Uzun dönem; yalnız sayfası açıkken okunur. */
    fun stats(range: StatsRange): Flow<ListeningSummary> = container.queueRepo.plays(2L * 370).map { ListeningSummary.of(it, container.clock.wallMs(), ZoneId.systemDefault(), range) }.flowOn(Dispatchers.Default)

    /** Bu haftanın özeti; hiç dinleme yoksa null. */
    val summary: StateFlow<ListeningSummary?> = plays.map { rows -> ListeningSummary.of(rows, container.clock.wallMs(), ZoneId.systemDefault()).takeIf { it.minutes > 0 || it.before > 0 } }
        .flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Günün karışımları. Şarkı çaldıkça değişmesin diye gün içinde bir kez kurulur; yeni şarkı gelince yenilenir. */
    val mixes: StateFlow<List<Mix>> = library.songs("").distinctUntilChangedBy { it.size }.map { songs ->
        DailyMixes.of(songs, plays.first(), container.clock.wallMs(), ZoneId.systemDefault(), library.years(), library.moods())
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    private val finder = FreshFinder(library, { plays.first() }, container.catalogRepo, container.followedArtists, container.clock)

    /** Dinlediğin sanatçıların yenileri ve onlara benzeyen, kitaplığında olmayan sanatçılar. */
    val fresh: StateFlow<FreshShelves> = finder.fresh

    suspend fun findFresh() { if (container.saving().findsNew) finder.find() }

    /** Dinlediklerine göre, kitaplığında olmayan şarkılar. */
    val suggestions: StateFlow<Suggestions> = container.suggester.found

    /** İnternet gelince; ana ekranın kendisi beklemez. */
    suspend fun findSuggestions() = container.online.collectLatest { online -> if (online && container.saving().findsNew) { delay(900); container.suggester.find() } }

    suspend fun thumbnail(url: String): File? = container.thumbnails.file(url)

    fun hour(): Int = Instant.ofEpochMilli(container.clock.wallMs()).atZone(ZoneId.systemDefault()).hour
}

/** Yılın son akşamı ve ilk günü. */
@StringRes
internal fun newYear(day: java.time.LocalDate, hour: Int): Int? = if (day.monthValue == 12 && day.dayOfMonth == 31 && hour >= 17 || day.dayOfYear == 1) R.string.happy_new_year else null

@StringRes
internal fun greeting(hour: Int): Int = when (hour) {
    in 5..10 -> R.string.good_morning
    in 11..17 -> R.string.good_day
    in 18..22 -> R.string.good_evening
    else -> R.string.good_night
}
