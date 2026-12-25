package com.eren.muzik.catalog

import com.eren.muzik.data.ArtistShelf
import com.eren.muzik.core.Clock
import com.eren.muzik.data.CatalogList
import com.eren.muzik.data.CatalogPage
import com.eren.muzik.data.CatalogTrack
import com.eren.muzik.data.db.SearchCacheEntity
import com.eren.muzik.data.db.YouTubeDao
import java.io.IOException

/** Hazır listeler ve katalog araması. Listeler telefonda saklanır: günde bir yenilenir, internetsiz de açılır. */
class CatalogRepo(private val deezer: DeezerCatalog, private val apple: AppleCharts, private val dao: YouTubeDao, private val clock: Clock) {
    suspend fun search(text: String, from: Int = 0): CatalogPage = deezer.search(text, from)

    suspend fun artists(text: String): List<CatalogList> = deezer.artists(text)

    suspend fun playlists(text: String): List<CatalogList> = deezer.playlists(text)

    suspend fun albums(text: String): List<CatalogList> = deezer.albums(text)

    suspend fun genres(online: Boolean): List<CatalogList> = cached("deezer/turler", online) { deezer.genres() }?.let(DeezerCatalog::parseGenres).orEmpty()

    /** Ana ekrandaki listeler. [online] değilse ya da olmazsa elde kayıtlı olanlar. */
    suspend fun lists(online: Boolean): List<CatalogList> {
        val own = OWN.mapNotNull { id -> load(id, online)?.let { (list, tracks) -> list.copy(coverUrl = list.coverUrl ?: tracks.firstOrNull()?.coverUrl) } }
        val featured = cached(FEATURED, online) { deezer.featured() }?.let(DeezerCatalog::parseFeatured).orEmpty()
        return (own + featured).distinctBy { it.id }
    }

    /** Listenin adı ve şarkıları; hiç alınamadıysa null. */
    suspend fun load(id: String, online: Boolean): Pair<CatalogList, List<CatalogTrack>>? = if (id == APPLE_TR) {
        cached(id, online) { apple.songs() }?.let { CatalogList(id, "", null) to AppleCharts.parse(it) }
    } else {
        id.substringAfter('/').let { own -> cached(id, online) { deezer.list(own) }?.let { DeezerCatalog.parseList(own, it) } }
    }

    /** Sanatçının rafları; [artist] "deezer/artist-1" ya da sanatçının adı. Bulunamazsa null. */
    suspend fun artistShelf(artist: String): ArtistShelf? = cached("raf/$artist", online = true) {
        val number = if (artist.startsWith(ARTIST)) artist.removePrefix(ARTIST) else deezer.artistNumber(artist)?.toString() ?: throw IOException("Katalogda yok")
        deezer.shelf(number)
    }?.let(DeezerCatalog::parseShelf)

    private suspend fun cached(id: String, online: Boolean, fetch: suspend () -> String): String? {
        val key = if ("/artist-" in id) "sanatci|$id" else "liste|$id"
        val saved = dao.cached(key, "")
        if (!online || saved != null && saved.fetchedAt > clock.wallMs() - FRESH_MS) return saved?.json
        return try {
            fetch().also { dao.cache(SearchCacheEntity(key, "", it, clock.wallMs())) }
        } catch (_: IOException) {
            saved?.json
        }
    }

    companion object {
        private const val ARTIST = "deezer/artist-"
        const val APPLE_TR = "apple/songs"
        const val DEEZER_TR = "deezer/1116189071"
        const val DEEZER_WORLD = "deezer/3155776842"
        private val OWN = listOf(APPLE_TR, DEEZER_TR, DEEZER_WORLD)
        private const val FEATURED = "deezer/one-cikan"
        private const val FRESH_MS = 12L * 60 * 60 * 1000
    }
}
