package com.eren.muzik.catalog

import com.eren.muzik.core.TextKey
import com.eren.muzik.stream.SearchRank
import com.eren.muzik.data.ArtistShelf
import com.eren.muzik.core.Clock
import com.eren.muzik.data.CatalogList
import com.eren.muzik.data.CatalogPage
import com.eren.muzik.data.CatalogTrack
import com.eren.muzik.data.db.SearchCacheEntity
import com.eren.muzik.data.db.YouTubeDao
import java.io.IOException

/** Çevrimiçi şarkının katalogdaki sayfaları; albümü bilinmiyorsa null. */
data class Places(val artist: String, val album: String?)

/** Hazır listeler ve katalog araması. Listeler telefonda saklanır: günde bir yenilenir, internetsiz de açılır. */
class CatalogRepo(private val deezer: DeezerCatalog, private val apple: AppleCharts, private val dao: YouTubeDao, private val clock: Clock) {
    suspend fun search(text: String, from: Int = 0): CatalogPage = deezer.search(text, from)

    /**
     * Aranan bir sanatçının adıysa en çok dinlenenleri; yanında bir şey daha yazılmışsa o sanatçının o adlı şarkıları.
     * "sezen firuze" gibi kısaltılmış ad için sözcükler tek tek denenir. Bulunamazsa boş.
     */
    suspend fun closer(text: String, artists: List<CatalogList>): List<CatalogTrack> {
        val words = TextKey.norm(text).split(' ').filter { it.isNotEmpty() }
        from(words, artists)?.let { if (it.isNotEmpty()) return it }
        if (words.size < 2) return emptyList()
        for (part in listOf(words.take(words.size - 1).take(2), words.take(1), words.takeLast(1)).distinct()) {
            if (part.joinToString("").length < 3) continue
            from(words, deezer.artists(part.joinToString(" ")).take(2))?.let { if (it.isNotEmpty()) return it }
        }
        return emptyList()
    }

    private suspend fun from(words: List<String>, artists: List<CatalogList>): List<CatalogTrack>? {
        for (artist in artists.take(3)) {
            val name = TextKey.norm(artist.title).split(' ')
            fun like(i: Int, part: String) = SearchRank.likeness(words[i], part, i == words.lastIndex)
            val used = name.mapNotNull { part -> words.indices.maxByOrNull { like(it, part) }?.takeIf { like(it, part) >= 0.7 } }.toSet()
            // Adının yarısı bile geçmiyorsa başkasıdır.
            if (used.size * 2 < name.size) continue
            val rest = words.filterIndexed { i, _ -> i !in used }
            if (rest.isNotEmpty()) return deezer.search(artist.title, rest.joinToString(" "))
            if (used.size < name.size) continue
            // Sanatçının kendi sırası korunsun: katalog onu dünyadaki dinlenmeye göre değil, sanatçınınkine göre dizer.
            val top = deezer.top(artist.id)
            val most = top.maxOfOrNull { it.rank } ?: 0
            return top.mapIndexed { i, one -> one.copy(rank = (most - i * 9_000).coerceAtLeast(0)) }
        }
        return null
    }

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

    /** Çevrimiçi şarkının sanatçı ve albüm sayfası. Uygulama açık kaldıkça bir kez sorulur. */
    suspend fun places(key: String, title: String, artist: String?): Places? {
        known[key]?.let { return it }
        val number = key.removePrefix("deezer/").takeIf { key.startsWith("deezer/") && it.all(Char::isDigit) }
        val found = if (number != null) deezer.placesOf(number) else artist?.let { deezer.placesOf(it, title) }
        return found?.also { known[key] = it }
    }

    private val known = java.util.concurrent.ConcurrentHashMap<String, Places>()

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
