package com.eren.muzik.catalog

import com.eren.muzik.data.db.FollowedArtistEntity
import com.eren.muzik.catalog.DeezerCatalog
import com.eren.muzik.core.TextKey
import com.eren.muzik.data.CatalogRelease
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import com.eren.muzik.data.CatalogList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import java.time.Instant
import java.time.ZoneId
import com.eren.muzik.core.Clock
import com.eren.muzik.data.LibraryRepo
import com.eren.muzik.data.PlayRow
import com.eren.muzik.data.db.FollowedArtistDao

data class FreshRelease(val artist: String, val release: CatalogRelease)

/** İnternetten gelen karışım: haftanın keşfi, yeni çıkanlar ([news]) ya da bir sanatçının radyosu ([artist]). [id] katalog listesi. */
data class Discovery(val id: String, val artist: String?, val covers: List<String>, val news: Boolean = false)

data class FreshShelves(val releases: List<FreshRelease> = emptyList(), val artists: List<CatalogList> = emptyList(), val following: List<CatalogList> = emptyList(), val discoveries: List<Discovery> = emptyList(), val done: Boolean = false)

/** Ana ekranın internetten gelen rafları. Telefonda da bilgisayarda da aynıdır. */
class FreshFinder(private val library: LibraryRepo, private val plays: suspend () -> List<PlayRow>, private val catalog: CatalogRepo, private val follows: FollowedArtistDao, private val clock: Clock) {
    private val _fresh = MutableStateFlow(FreshShelves())

    /** Dinlediğin sanatçıların yenileri ve onlara benzeyen, kitaplığında olmayan sanatçılar. */
    val fresh: StateFlow<FreshShelves> = _fresh

    /** Ana ekran çizildikten sonra, sırayla; katalogdan gelenler saklanır, günde iki kez yenilenir. */
    suspend fun find() = follows.observe().collectLatest { followed ->
        val keys = followed.map { it.nameKey }
        if (_fresh.value.done && keys == lastFollowed) return@collectLatest
        delay(if (_fresh.value.done) 300 else 1_500)
        find(followed)
        lastFollowed = keys
    }

    private var lastFollowed: List<String>? = null

    private suspend fun find(followed: List<FollowedArtistEntity>) {
        val songs = library.songs("").first()
        val heard = plays().filter { it.artist != null }.groupBy { it.artist!! }.mapValues { (_, rows) -> rows.sumOf { it.listenedMs } }
        val owned = songs.mapNotNull { it.artist }.groupingBy { it }.eachCount()
        // Dinleme geçmişi yoksa en çok şarkısı olanlar.
        val names = (heard.entries.sortedByDescending { it.value }.map { it.key } + owned.entries.sortedByDescending { it.value }.map { it.key }).distinct()
            .filter { TextKey.norm(it) !in followed.mapTo(HashSet()) { artist -> artist.nameKey } }.take(10)
        val own = followed.take(MOST_FOLLOWED).mapNotNull { artist -> catalog.artistShelf(artist.number?.let { "deezer/artist-$it" } ?: artist.name)?.let { artist.name to it } }
        val shelves = own + names.mapNotNull { name -> catalog.artistShelf(name)?.let { name to it } }
        val today = Instant.ofEpochMilli(clock.wallMs()).atZone(ZoneId.systemDefault()).toLocalDate()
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
        val news = releases.map { it.release.id.substringAfterLast('-') }.take(12).takeIf { it.size >= 4 }?.let { Discovery("deezer/${DeezerCatalog.NEWS}${it.joinToString("_")}", null, emptyList(), news = true) }
        // Raftaki fotoğraf yok; en bilinen şarkısının kapağı durur.
        val following = own.map { (name, shelf) -> CatalogList(shelf.id, name, shelf.popular.firstOrNull()?.coverUrl) }
        _fresh.value = FreshShelves(releases, artists, following, listOfNotNull(news) + discoveries, done = shelves.isNotEmpty())
    }

    private companion object {
        const val MOST_FOLLOWED = 40
    }
}
