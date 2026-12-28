package com.eren.muzik.catalog

import kotlin.random.Random
import com.eren.muzik.net.Json.quote
import com.eren.muzik.data.ArtistShelf
import com.eren.muzik.data.CatalogRelease
import com.eren.muzik.data.ReleaseKind
import com.eren.muzik.data.CatalogList
import com.eren.muzik.data.CatalogPage
import com.eren.muzik.data.CatalogTrack
import com.eren.muzik.net.Http
import com.eren.muzik.net.Json
import com.eren.muzik.net.JsonObject
import com.eren.muzik.core.TextKey
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import java.io.IOException

/** Deezer'ın herkese açık servisi: hesap ve anahtar istemez, günlük sınırı yoktur (5 saniyede 50 istek). Ses alınmaz. */
class DeezerCatalog(private val http: Http, private val base: String = "https://api.deezer.com") {
    suspend fun search(text: String, from: Int): CatalogPage = parsePage(get("search/track?q=${Http.encode(text)}&limit=$PAGE&index=$from"), from)

    /** Tek sorguda verilen en çok şarkı. */
    suspend fun many(text: String): List<CatalogTrack> = parsePage(get("search/track?q=${Http.encode(text)}&limit=100"), 0).tracks

    suspend fun artists(text: String): List<CatalogList> = Json.parse(get("search/artist?q=${Http.encode(text)}&limit=12")).objects("data")
        // Aynı adlı boş sayfalar ve benzetmeler elenir.
        .filter { (it.long("nb_fan") ?: 0) > 500 }
        .mapNotNull { CatalogList("deezer/artist-${it.long("id") ?: return@mapNotNull null}", it.text("name").orEmpty(), it.text("picture_big")) }

    /** Sanatçının en çok dinlenenleri ([id] "deezer/artist-1"). */
    suspend fun top(id: String): List<CatalogTrack> = Json.parse(get("artist/${id.substringAfterLast('-').filter(Char::isDigit)}/top?limit=15")).objects("data").mapNotNull(::track)

    /** Bu sanatçının adı böyle olan şarkıları. */
    suspend fun search(artist: String, title: String): List<CatalogTrack> =
        Json.parse(get("search/track?q=${Http.encode("artist:\"${artist.replace('"', ' ')}\" track:\"${title.replace('"', ' ')}\"")}&limit=10")).objects("data").mapNotNull(::track)

    /** Adı birebir tutan, en çok takipçili sanatçının numarası. */
    private suspend fun find(name: String): JsonObject? = Json.parse(get("search/artist?q=${Http.encode(name)}&limit=12")).objects("data")
        .filter { TextKey.norm(it.text("name").orEmpty()) == TextKey.norm(name) }.maxByOrNull { it.long("nb_fan") ?: 0 }

    suspend fun artistNumber(name: String): Long? = find(name)?.long("id")

    /** Sanatçı sayfasının rafları, yalnız okunan alanlarla; [parseShelf] okur. */
    suspend fun shelf(number: String): String = coroutineScope {
        val top = async { slim(Json.parse(get("artist/$number/top?limit=10")).objects("data"), withCover = true) }
        val related = async { Json.parse(get("artist/$number/related?limit=16")).objects("data") }
        val releases = Json.parse(get("artist/$number/albums?limit=100")).objects("data")
        val some = releases.joinToString(",") { """{"id":${it.long("id")},"title":${quote(it.text("title"))},"cover_big":${quote(it.text("cover_big"))},"release_date":${quote(it.text("release_date"))},"record_type":${quote(it.text("record_type"))}}""" }
        val others = related.await().joinToString(",") { """{"id":${it.long("id")},"name":${quote(it.text("name"))},"picture_big":${quote(it.text("picture_big"))}}""" }
        """{"id":$number,"top":${top.await()},"releases":[$some],"related":[$others]}"""
    }

    /** Adı birebir tutan sanatçının fotoğrafı ve albümleri (yıl, ad); yeniden eskiye. */
    suspend fun profile(name: String): Pair<String?, List<Pair<Int?, String>>>? {
        val found = find(name) ?: return null
        val albums = Json.parse(get("artist/${found.long("id")}/albums?limit=100")).objects("data")
            .filter { it.text("record_type") == "album" }
            .mapNotNull { album -> album.text("title")?.let { album.text("release_date")?.take(4)?.toIntOrNull() to it } }
            .distinctBy { TextKey.norm(it.second) }.sortedByDescending { it.first ?: 0 }
        // Fotoğrafı olmayanın adresinde kimlik boştur.
        return found.text("picture_xl")?.takeUnless { "/artist//" in it } to albums
    }

    suspend fun albums(text: String): List<CatalogList> = Json.parse(get("search/album?q=${Http.encode(text)}&limit=12")).objects("data")
        .mapNotNull { CatalogList("deezer/album-${it.long("id") ?: return@mapNotNull null}", it.text("title").orEmpty(), it.text("cover_big"), it.obj("artist")?.text("name")) }

    /** İnsanların yaptığı listeler: "koşu", "yağmurlu gün", "anadolu rock". */
    suspend fun playlists(text: String): List<CatalogList> = Json.parse(get("search/playlist?q=${Http.encode(text)}&limit=10")).objects("data").filter { (it.int("nb_tracks") ?: 0) >= 15 }.mapNotNull(::list)

    suspend fun genres(): String = get("genre")

    /** Listenin ham cevabı, `{"list":…,"data":…}` biçiminde; [parseList] okur. [id] "deezer/" olmadan. */
    suspend fun list(id: String): String {
        val number = id.substringAfter('-')
        return when {
            id.startsWith("artist-") -> artist(number)
            id.startsWith(RADIO) -> """{"list":${get("artist/$number")},"tracks":${slim(radio(number), withCover = true)}}"""
            id.startsWith(DISCOVERY) -> discovery(number.substringBefore('-'), number.substringAfter('-').split('_'))
            id.startsWith(NEWS) -> news(number.split('_'))
            id.startsWith("album-") -> get("album/$number").let { """{"list":$it}""" }
            id.startsWith("chart-") -> """{"tracks":${get("chart/$number/tracks?limit=100")}}"""
            else -> get("playlist/$id").let { """{"list":$it}""" }
        }
    }

    /** Sanatçının ve ona benzeyenlerin karışığı; her soruşta başka. */
    private suspend fun radio(number: String): List<JsonObject> = Json.parse(get("artist/$number/radio?limit=50")).objects("data")

    /** Birkaç sanatçının radyosundan, o sanatçıların kendileri çıkarılarak. Aynı [week] aynı sıra. */
    private suspend fun discovery(week: String, artists: List<String>): String {
        val known = artists.mapNotNull { it.toLongOrNull() }.toSet()
        val found = artists.flatMap { number ->
            try {
                radio(number)
            } catch (_: IOException) {
                emptyList()
            }
        }.filter { it.obj("artist")?.long("id") !in known }.distinctBy { it.long("id") }.shuffled(Random(week.hashCode()))
        if (found.isEmpty()) throw IOException("Keşif boş")
        // Bir sanatçıdan en çok iki şarkı.
        val counts = HashMap<Long?, Int>()
        val some = found.filter { counts.merge(it.obj("artist")?.long("id"), 1, Int::plus)!! <= 2 }.take(40)
        return """{"list":{"title":"","picture_big":${quote(some.first().obj("album")?.text("cover_big"))}},"tracks":${slim(some, withCover = true)}}"""
    }

    /** Yeni albümlerin her birinden ilk şarkılar, sırayla karışık: hepsinin birincisi, sonra ikincileri. */
    private suspend fun news(albums: List<String>): String {
        val each = albums.mapNotNull { number ->
            try {
                Json.parse(get("album/$number")).let { album -> album.obj("tracks")?.objects("data").orEmpty().take(3).map { it to album } }.ifEmpty { null }
            } catch (_: IOException) {
                null
            }
        }
        if (each.isEmpty()) throw IOException("Yeni çıkan yok")
        val some = (0..2).flatMap { place -> each.mapNotNull { it.getOrNull(place) } }
        val tracks = some.joinToString(",", """{"data":[""", "]}") { (track, album) ->
            """{"id":${track.long("id")},"title":${quote(track.text("title"))},"duration":${track.long("duration") ?: 0},"artist":{"name":${quote(track.obj("artist")?.text("name"))}},"album":{"title":${quote(album.text("title"))},"cover_medium":${quote(album.text("cover_medium"))}}}"""
        }
        return """{"list":{"title":"","picture_big":${quote(each.first().first().second.text("cover_big"))}},"tracks":$tracks}"""
    }

    /** Herkese açık listenin adı ve bütün şarkıları. */
    suspend fun playlist(number: String): Pair<String, List<CatalogTrack>> {
        val head = Json.parse(get("playlist/$number?limit=1"))
        val tracks = mutableListOf<CatalogTrack>()
        while (tracks.size < MAX_LIST) {
            val page = Json.parse(get("playlist/$number/tracks?limit=100&index=${tracks.size}")).objects("data")
            tracks += page.mapNotNull(::track)
            if (page.size < 100) break
            delay(120)
        }
        return head.text("title").orEmpty() to tracks
    }

    /** Sanatçının en çok dinlenenleri, arkasından bütün albümleri: "top" listesi şarkıların yalnız bir bölümünü verir. */
    private suspend fun artist(number: String): String = coroutineScope {
        val head = async { get("artist/$number") }
        val top = async { slim(Json.parse(get("artist/$number/top?limit=300")).objects("data"), withCover = true) }
        val albums = Json.parse(get("artist/$number/albums?limit=100")).objects("data").mapNotNull { it.long("id") }.take(MAX_ALBUMS)
        // Servisin sınırı 5 saniyede 50 istek.
        val each = albums.chunked(8).flatMap { some ->
            some.map { id ->
                async {
                    try {
                        val album = Json.parse(get("album/$id"))
                        """{"title":${quote(album.text("title"))},"cover_medium":${quote(album.text("cover_medium"))},"tracks":${slim(album.obj("tracks")?.objects("data").orEmpty(), withCover = false)}}"""
                    } catch (_: IOException) {
                        null
                    }
                }
            }.awaitAll().also { delay(250) }
        }
        """{"list":${head.await()},"tracks":${top.await()},"albums":[${each.filterNotNull().joinToString(",")}]}"""
    }

    /** Deezer'ın o günkü öne çıkan listeleri. */
    suspend fun featured(): String = get("chart/0/playlists?limit=8")

    /** Katalog şarkısının sanatçısı ve albümü. */
    suspend fun placesOf(trackId: String): Places? = places(Json.parse(get("track/$trackId")))

    /** Aranan şarkının sanatçısı ve albümü; adı tutan ilk kayıttan. */
    suspend fun placesOf(artist: String, title: String): Places? {
        val wanted = TextKey.norm(artist)
        val rows = Json.parse(get("search/track?q=${Http.encode("$artist $title")}&limit=10")).objects("data")
        val row = rows.firstOrNull { row -> TextKey.norm(row.obj("artist")?.text("name").orEmpty()).let { it.isNotEmpty() && (it in wanted || wanted in it) } }
        return row?.let(::places) ?: artistNumber(artist)?.let { Places("deezer/artist-$it", null) }
    }

    private fun places(track: JsonObject): Places? =
        track.obj("artist")?.long("id")?.let { artist -> Places("deezer/artist-$artist", track.obj("album")?.long("id")?.let { "deezer/album-$it" }) }

    /** Katalogdaki en büyük kapağın adresi. */
    suspend fun coverOf(trackId: String): String? = Json.parse(get("track/$trackId")).obj("album")?.text("cover_xl")

    private suspend fun get(path: String): String {
        val answer = http.get("$base/$path")
        if (answer.code != 200) throw IOException("Katalog: ${answer.code}")
        // Hatayı da 200 ile verir.
        if (answer.text.startsWith("{\"error\"")) throw RefusedException()
        return answer.text
    }

    /** Servis cevap verdi ama istenen yok ya da gizli. */
    class RefusedException : IOException("Katalog hatası")

    companion object {
        const val PAGE = 30
        private const val MAX_ALBUMS = 40
        private const val MAX_LIST = 3_000
        const val RADIO = "radio-"
        const val DISCOVERY = "kesif-"
        const val NEWS = "yeni-"

        /** Cevabın yalnız okunan alanları; yüzlerce şarkının tam cevabı veritabanının satır sınırını aşar. */
        private fun slim(tracks: List<JsonObject>, withCover: Boolean): String = tracks.joinToString(",", """{"data":[""", "]}") { track ->
            val album = track.obj("album")?.takeIf { withCover }?.let { ""","album":{"title":${quote(it.text("title"))},"cover_medium":${quote(it.text("cover_medium"))}}""" }.orEmpty()
            """{"id":${track.long("id")},"title":${quote(track.text("title"))},"duration":${track.long("duration") ?: 0},"artist":{"name":${quote(track.obj("artist")?.text("name"))}}$album}"""
        }

        internal fun parsePage(json: String, from: Int): CatalogPage {
            val root = Json.parse(json)
            return CatalogPage(root.objects("data").mapNotNull(::track), (from + PAGE).takeIf { root.text("next") != null })
        }

        fun parseList(id: String, json: String): Pair<CatalogList, List<CatalogTrack>> {
            val root = Json.parse(json)
            val head = root.obj("list")
            val cover = head?.let { it.text("picture_big") ?: it.text("cover_big") }
            val list = CatalogList("deezer/$id", head?.let { it.text("title") ?: it.text("name") }.orEmpty(), cover, head?.obj("artist")?.text("name"))
            val data = (root.obj("tracks") ?: head?.obj("tracks"))?.objects("data").orEmpty()
            // Albümün şarkılarında albüm bilgisi tekrar edilmez.
            val album = if (id.startsWith("album-")) list.title else null
            val own = data.mapNotNull(::track).map { it.copy(album = it.album ?: album, coverUrl = it.coverUrl ?: head?.text("cover_medium")) }.distinctBy { it.key }
            // Aynı şarkı toplama albümlerde de vardır; ilk görülen kalır.
            val seen = own.mapTo(HashSet()) { TextKey.norm(it.title) }
            val rest = root.objects("albums").flatMap { entry ->
                entry.obj("tracks")?.objects("data").orEmpty().mapNotNull(::track)
                    .map { it.copy(album = entry.text("title"), coverUrl = entry.text("cover_medium")) }
            }.filter { TextKey.norm(it.artist) == TextKey.norm(list.title) && seen.add(TextKey.norm(it.title)) }
            return list to own + rest
        }

        private val LIVE = Regex("\\b(live|canlı|konser|unplugged)\\b", RegexOption.IGNORE_CASE)

        fun parseShelf(json: String): ArtistShelf {
            val root = Json.parse(json)
            val releases = root.objects("releases").mapNotNull { entry ->
                val title = entry.text("title") ?: return@mapNotNull null
                val type = entry.text("record_type")
                val kind = when {
                    type == "compile" || LIVE.containsMatchIn(title) -> ReleaseKind.COLLECTION
                    type == "single" || type == "ep" -> ReleaseKind.SINGLE
                    else -> ReleaseKind.ALBUM
                }
                entry.text("release_date").orEmpty() to CatalogRelease("deezer/album-${entry.long("id")}", title, entry.text("cover_big"), entry.text("release_date")?.take(4)?.toIntOrNull()?.takeIf { it > 1900 }, kind, type == "ep", entry.text("release_date")?.takeIf { it > "1900" })
            }.sortedByDescending { it.first }.map { it.second }.distinctBy { TextKey.norm(it.title) to it.kind }
            val related = root.objects("related").map { CatalogList("deezer/artist-${it.long("id")}", it.text("name").orEmpty(), it.text("picture_big")) }
            return ArtistShelf("deezer/artist-${root.long("id")}", root.obj("top")?.objects("data").orEmpty().mapNotNull(::track), releases, related)
        }

        /** Seçtiklerimiz, bizim sıramızla. */
        fun parseGenres(json: String): List<CatalogList> {
            val all = Json.parse(json).objects("data").associateBy { it.long("id") }
            return GENRES.mapNotNull { id -> all[id]?.let { CatalogList("deezer/chart-$id", it.text("name").orEmpty(), it.text("picture_big")) } }
        }

        private val GENRES = listOf(132L, 116, 152, 106, 165, 85, 113, 129, 464, 98, 169, 173)

        fun parseFeatured(json: String): List<CatalogList> = Json.parse(json).objects("data").mapNotNull(::list)

        private fun list(entry: JsonObject): CatalogList? {
            val id = entry.long("id") ?: return null
            return CatalogList("deezer/$id", entry.text("title").orEmpty(), entry.text("picture_big"))
        }

        private fun track(entry: JsonObject): CatalogTrack? = CatalogTrack(
            key = "deezer/${entry.long("id") ?: return null}",
            title = entry.text("title") ?: return null,
            artist = entry.obj("artist")?.text("name") ?: return null,
            album = entry.obj("album")?.text("title"),
            durationMs = (entry.long("duration") ?: 0) * 1000,
            coverUrl = entry.obj("album")?.text("cover_medium"),
            rank = (entry.long("rank") ?: 0).toInt(),
        )
    }
}
