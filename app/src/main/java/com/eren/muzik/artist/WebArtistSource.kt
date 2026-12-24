package com.eren.muzik.artist

import com.eren.muzik.core.Clock
import com.eren.muzik.data.ReleaseInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * MusicBrainz (kimlik, tür, albümler), Wikidata (doğru madde) ve Vikipedi (metin, fotoğraf). Üçü de hesapsız ve
 * anahtarsız. Dışarı giden tek bilgi sanatçının adıdır.
 */
class WebArtistSource(private val clock: Clock) : ArtistSource {
    private class Host(val gapMs: Long) {
        val turn = Mutex()
        var last = Long.MIN_VALUE / 2
    }

    /** MusicBrainz saniyede bir istek istiyor; Wikimedia'ya da art arda yüklenme. */
    private val musicBrainz = Host(1_100)
    private val wikimedia = Host(250)

    override suspend fun search(name: String): List<ArtistCandidate> {
        val query = "artist:\"${name.replace("\\", "\\\\").replace("\"", "\\\"")}\""
        return parseCandidates(json("$MUSICBRAINZ/artist?query=${encode(query)}&fmt=json&limit=10"))
    }

    override suspend fun facts(mbid: String) = parseFacts(json("$MUSICBRAINZ/artist/$mbid?inc=url-rels+genres&fmt=json"))

    override suspend fun albums(mbid: String) = parseAlbums(json("$MUSICBRAINZ/release-group?artist=$mbid&type=album&limit=100&fmt=json"))

    override suspend fun bio(wikidataId: String): ArtistBio? {
        val links = parseSitelinks(
            json("https://www.wikidata.org/w/api.php?action=wbgetentities&ids=$wikidataId&props=sitelinks&sitefilter=trwiki%7Cenwiki&format=json"),
        )
        val titles = listOf("tr", "en").mapNotNull { language -> links["${language}wiki"]?.let { language to it } }
        val article = titles.firstNotNullOfOrNull { (language, title) -> parseArticle(json(articleUrl(language, title))) } ?: return null
        // Fotoğraf Türkçe maddede yoksa ya da imza, logo gibi bir şeyse İngilizcesine bakılır.
        val image = titles.firstNotNullOfOrNull { (language, title) ->
            parsePhoto(json("https://$language.wikipedia.org/api/rest_v1/page/summary/${encode(title.replace(' ', '_'))}"))
        }
        return article.copy(imageUrl = image)
    }

    private fun articleUrl(language: String, title: String) =
        "https://$language.wikipedia.org/w/api.php?action=query&prop=extracts%7Cinfo&exintro=1&explaintext=1" +
            "&inprop=url&redirects=1&format=json&formatversion=2&titles=${encode(title)}"

    override suspend fun image(url: String): ByteArray = get(url, MAX_IMAGE)

    private suspend fun json(url: String): JSONObject {
        val text = get(url, MAX_JSON).decodeToString()
        return try {
            JSONObject(text)
        } catch (e: JSONException) {
            throw IOException("Anlaşılmayan cevap", e)
        }
    }

    private suspend fun get(url: String, limit: Int): ByteArray {
        val host = if (url.startsWith(MUSICBRAINZ)) musicBrainz else wikimedia
        return host.turn.withLock {
            val wait = host.last + host.gapMs - clock.elapsedMs()
            if (wait > 0) delay(wait)
            try {
                runInterruptible(Dispatchers.IO) { request(url, limit) }
            } finally {
                host.last = clock.elapsedMs()
            }
        }
    }

    private fun request(url: String, limit: Int): ByteArray {
        require(url.startsWith("https://")) { "Yalnız https" }
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 20_000
            connection.setRequestProperty("User-Agent", USER_AGENT)
            when (val code = connection.responseCode) {
                200 -> Unit
                429, 503 -> throw TooManyRequests()
                else -> throw IOException("Sunucu cevabı: $code")
            }
            return connection.inputStream.use { input ->
                val bytes = input.readNBytes(limit + 1)
                if (bytes.size > limit) throw IOException("Beklenenden büyük cevap")
                bytes
            }
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        private const val MUSICBRAINZ = "https://musicbrainz.org/ws/2"

        /** Kişisel bilgi içermez. */
        private const val USER_AGENT = "Muzik/0.5 (Android music player)"
        private const val MAX_JSON = 2_000_000
        private const val MAX_IMAGE = 8_000_000

        private fun encode(text: String) = URLEncoder.encode(text, "UTF-8").replace("+", "%20")

        internal fun parseCandidates(answer: JSONObject): List<ArtistCandidate> = answer.optJSONArray("artists").objects().map { artist ->
            ArtistCandidate(
                id = artist.getString("id"),
                name = artist.getString("name"),
                aliases = artist.optJSONArray("aliases").objects().mapNotNull { it.text("name") },
                score = artist.optInt("score"),
                country = artist.text("country"),
            )
        }

        internal fun parseFacts(answer: JSONObject): ArtistFacts {
            val life = answer.optJSONObject("life-span")
            return ArtistFacts(
                isGroup = when (answer.text("type")) {
                    "Group", "Orchestra", "Choir" -> true
                    "Person" -> false
                    else -> null
                },
                place = (answer.optJSONObject("begin-area") ?: answer.optJSONObject("area"))?.text("name")
                    // MusicBrainz yer adlarını İngilizce yazar.
                    ?.let { if (it == "Istanbul") "İstanbul" else it },
                beginYear = life?.text("begin").year(),
                endYear = life?.text("end").year(),
                genres = answer.optJSONArray("genres").objects().sortedByDescending { it.optInt("count") }.mapNotNull { it.text("name") }.take(4),
                wikidataId = answer.optJSONArray("relations").objects()
                    .firstOrNull { it.text("type") == "wikidata" }
                    ?.optJSONObject("url")?.text("resource")?.substringAfterLast('/')
                    ?.takeIf { it.matches(Regex("Q\\d+")) },
            )
        }

        /** Yalnız stüdyo albümleri: derleme, konser ve benzerlerinin ikincil türü vardır. Yeniden eskiye. */
        internal fun parseAlbums(answer: JSONObject): List<ReleaseInfo> = answer.optJSONArray("release-groups").objects()
            .filter { (it.optJSONArray("secondary-types")?.length() ?: 0) == 0 }
            .mapNotNull { group -> group.text("title")?.let { ReleaseInfo(group.text("first-release-date").year(), it) } }
            .sortedWith(compareBy({ it.year == null }, { -(it.year ?: 0) }))

        internal fun parseSitelinks(answer: JSONObject): Map<String, String> {
            val entities = answer.optJSONObject("entities") ?: return emptyMap()
            val links = entities.keys().asSequence().firstOrNull()?.let(entities::optJSONObject)?.optJSONObject("sitelinks") ?: return emptyMap()
            return links.keys().asSequence().mapNotNull { site -> links.optJSONObject(site)?.text("title")?.let { site to it } }.toMap()
        }

        internal fun parseArticle(answer: JSONObject): ArtistBio? {
            val page = answer.optJSONObject("query")?.optJSONArray("pages").objects().firstOrNull() ?: return null
            val text = page.text("extract")?.trim()?.ifEmpty { null } ?: return null
            return ArtistBio(text, page.text("fullurl") ?: return null, imageUrl = null)
        }

        /**
         * Sayfanın baş fotoğrafı. Küçük ya da çok yassı resim (imza, logo) fotoğraf sayılmaz. Büyükse sunucunun
         * hazır tuttuğu 960 piksellik hali istenir.
         */
        internal fun parsePhoto(summary: JSONObject): String? {
            val original = summary.optJSONObject("originalimage") ?: return null
            val url = original.text("source") ?: return null
            val width = original.optInt("width")
            val height = original.optInt("height")
            if (minOf(width, height) < 250 || maxOf(width, height) > 2.2 * minOf(width, height)) return null
            if (NOT_A_PHOTO.containsMatchIn(url.substringBefore('?'))) return null
            val small = summary.optJSONObject("thumbnail")?.text("source")
            return if (width > 960 && small != null && "/330px-" in small) small.replace("/330px-", "/960px-") else url
        }

        private val NOT_A_PHOTO = Regex("logo|imza|signature|\\.svg$", RegexOption.IGNORE_CASE)

        private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull(::optJSONObject)

        /** JSON null'ı "null" metni yerine null verir. */
        private fun JSONObject.text(name: String): String? = if (isNull(name)) null else optString(name).ifEmpty { null }

        private fun String?.year(): Int? = this?.take(4)?.toIntOrNull()
    }
}
