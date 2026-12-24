package com.eren.muzik.catalog

import com.eren.muzik.data.CatalogList
import com.eren.muzik.data.CatalogPage
import com.eren.muzik.data.CatalogTrack
import com.eren.muzik.net.Http
import com.eren.muzik.net.Json
import com.eren.muzik.net.JsonObject
import java.io.IOException

/** Deezer'ın herkese açık servisi: hesap ve anahtar istemez, günlük sınırı yoktur (5 saniyede 50 istek). Ses alınmaz. */
class DeezerCatalog(private val http: Http, private val base: String = "https://api.deezer.com") {
    suspend fun search(text: String, from: Int): CatalogPage = parsePage(get("search/track?q=${Http.encode(text)}&limit=$PAGE&index=$from"), from)

    suspend fun artists(text: String): List<CatalogList> = Json.parse(get("search/artist?q=${Http.encode(text)}&limit=12")).objects("data")
        // Aynı adlı boş sayfalar ve benzetmeler elenir.
        .filter { (it.long("nb_fan") ?: 0) > 500 }
        .mapNotNull { CatalogList("deezer/artist-${it.long("id") ?: return@mapNotNull null}", it.text("name").orEmpty(), it.text("picture_big")) }

    suspend fun albums(text: String): List<CatalogList> = Json.parse(get("search/album?q=${Http.encode(text)}&limit=12")).objects("data")
        .mapNotNull { CatalogList("deezer/album-${it.long("id") ?: return@mapNotNull null}", it.text("title").orEmpty(), it.text("cover_big"), it.obj("artist")?.text("name")) }

    suspend fun genres(): String = get("genre")

    /** Listenin ham cevabı, `{"list":…,"data":…}` biçiminde; [parseList] okur. [id] "deezer/" olmadan. */
    suspend fun list(id: String): String {
        val number = id.substringAfter('-')
        return when {
            id.startsWith("artist-") -> """{"list":${get("artist/$number")},"tracks":${get("artist/$number/top?limit=50")}}"""
            id.startsWith("album-") -> get("album/$number").let { """{"list":$it}""" }
            id.startsWith("chart-") -> """{"tracks":${get("chart/$number/tracks?limit=100")}}"""
            else -> get("playlist/$id").let { """{"list":$it}""" }
        }
    }

    /** Deezer'ın o günkü öne çıkan listeleri. */
    suspend fun featured(): String = get("chart/0/playlists?limit=8")

    /** Şarkının 1000 piksellik kapağı. */
    suspend fun coverOf(trackId: String): String? = Json.parse(get("track/$trackId")).obj("album")?.text("cover_xl")

    private suspend fun get(path: String): String {
        val answer = http.get("$base/$path")
        if (answer.code != 200) throw IOException("Katalog: ${answer.code}")
        // Hatayı da 200 ile verir.
        if (answer.text.startsWith("{\"error\"")) throw IOException("Katalog hatası")
        return answer.text
    }

    companion object {
        const val PAGE = 30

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
            return list to data.mapNotNull(::track).map { it.copy(album = it.album ?: album, coverUrl = it.coverUrl ?: head?.text("cover_medium")) }.distinctBy { it.key }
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
        )
    }
}
