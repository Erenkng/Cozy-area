package com.eren.muzik.artist

import com.eren.muzik.core.Clock
import com.eren.muzik.data.ReleaseInfo
import com.eren.muzik.net.Http
import com.eren.muzik.net.Json
import com.eren.muzik.net.JsonObject
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException

/**
 * MusicBrainz (kimlik, tür, albümler), Wikidata (doğru madde) ve Vikipedi (metin, fotoğraf). Üçü de hesapsız ve
 * anahtarsız. Dışarı giden tek bilgi sanatçının adıdır.
 */
class WebArtistSource(private val clock: Clock, private val http: Http = Http()) : ArtistSource {
    private class Host(val gapMs: Long) {
        val turn = Mutex()
        var last = Long.MIN_VALUE / 2
    }

    /** MusicBrainz saniyede bir istek istiyor; Wikimedia'ya da art arda yüklenme. */
    private val musicBrainz = Host(1_100)
    private val wikimedia = Host(250)

    override suspend fun search(name: String): List<ArtistCandidate> {
        val query = "artist:\"${name.replace("\\", "\\\\").replace("\"", "\\\"")}\""
        return parseCandidates(json("$MUSICBRAINZ/artist?query=${Http.encode(query)}&fmt=json&limit=10"))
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
            parsePhoto(json("https://$language.wikipedia.org/api/rest_v1/page/summary/${Http.encode(title.replace(' ', '_'))}"))
        }
        return article.copy(imageUrl = image)
    }

    private fun articleUrl(language: String, title: String) =
        "https://$language.wikipedia.org/w/api.php?action=query&prop=extracts%7Cinfo&exintro=1&explaintext=1" +
            "&inprop=url&redirects=1&format=json&formatversion=2&titles=${Http.encode(title)}"

    override suspend fun image(url: String): ByteArray = get(url, MAX_IMAGE)

    private suspend fun json(url: String): JsonObject = Json.parse(get(url, MAX_JSON).decodeToString())

    private suspend fun get(url: String, limit: Int): ByteArray {
        val host = if (url.startsWith(MUSICBRAINZ)) musicBrainz else wikimedia
        return host.turn.withLock {
            val wait = host.last + host.gapMs - clock.elapsedMs()
            if (wait > 0) delay(wait)
            try {
                val answer = http.get(url, limit = limit)
                when (answer.code) {
                    200 -> answer.body
                    429, 503 -> throw TooManyRequests()
                    else -> throw IOException("Sunucu cevabı: ${answer.code}")
                }
            } finally {
                host.last = clock.elapsedMs()
            }
        }
    }

    companion object {
        private const val MUSICBRAINZ = "https://musicbrainz.org/ws/2"

        private const val MAX_JSON = 2_000_000
        private const val MAX_IMAGE = 8_000_000


        internal fun parseCandidates(answer: JsonObject): List<ArtistCandidate> = answer.objects("artists").mapNotNull { artist ->
            ArtistCandidate(
                id = artist.text("id") ?: return@mapNotNull null,
                name = artist.text("name") ?: return@mapNotNull null,
                aliases = artist.objects("aliases").mapNotNull { it.text("name") },
                score = artist.int("score") ?: 0,
                country = artist.text("country"),
            )
        }

        internal fun parseFacts(answer: JsonObject): ArtistFacts {
            val life = answer.obj("life-span")
            return ArtistFacts(
                isGroup = when (answer.text("type")) {
                    "Group", "Orchestra", "Choir" -> true
                    "Person" -> false
                    else -> null
                },
                place = (answer.obj("begin-area") ?: answer.obj("area"))?.text("name")
                    // MusicBrainz yer adlarını İngilizce yazar.
                    ?.let { if (it == "Istanbul") "İstanbul" else it },
                beginYear = life?.text("begin").year(),
                endYear = life?.text("end").year(),
                genres = answer.objects("genres").sortedByDescending { it.int("count") ?: 0 }.mapNotNull { it.text("name") }.take(4),
                wikidataId = answer.objects("relations")
                    .firstOrNull { it.text("type") == "wikidata" }
                    ?.obj("url")?.text("resource")?.substringAfterLast('/')
                    ?.takeIf { it.matches(Regex("Q\\d+")) },
            )
        }

        /** Yalnız stüdyo albümleri: derleme, konser ve benzerlerinin ikincil türü vardır. Yeniden eskiye. */
        internal fun parseAlbums(answer: JsonObject): List<ReleaseInfo> = answer.objects("release-groups")
            .filter { it.list("secondary-types").isEmpty() }
            .mapNotNull { group -> group.text("title")?.let { ReleaseInfo(group.text("first-release-date").year(), it) } }
            .sortedWith(compareBy({ it.year == null }, { -(it.year ?: 0) }))

        internal fun parseSitelinks(answer: JsonObject): Map<String, String> {
            val links = answer.obj("entities")?.let { entities -> entities.names.firstOrNull()?.let(entities::obj) }?.obj("sitelinks") ?: return emptyMap()
            return links.names.mapNotNull { site -> links.obj(site)?.text("title")?.let { site to it } }.toMap()
        }

        internal fun parseArticle(answer: JsonObject): ArtistBio? {
            val page = answer.obj("query")?.objects("pages")?.firstOrNull() ?: return null
            val text = page.text("extract")?.trim()?.ifEmpty { null } ?: return null
            return ArtistBio(text, page.text("fullurl") ?: return null, imageUrl = null)
        }

        /**
         * Sayfanın baş fotoğrafı. Küçük ya da çok yassı resim (imza, logo) fotoğraf sayılmaz. Büyükse sunucunun
         * hazır tuttuğu 960 piksellik hali istenir.
         */
        internal fun parsePhoto(summary: JsonObject): String? {
            val original = summary.obj("originalimage") ?: return null
            val url = original.text("source") ?: return null
            val width = original.int("width") ?: 0
            val height = original.int("height") ?: 0
            if (minOf(width, height) < 250 || maxOf(width, height) > 2.2 * minOf(width, height)) return null
            if (NOT_A_PHOTO.containsMatchIn(url.substringBefore('?'))) return null
            val small = summary.obj("thumbnail")?.text("source")
            return if (width > 960 && small != null && "/330px-" in small) small.replace("/330px-", "/960px-") else url
        }

        private val NOT_A_PHOTO = Regex("logo|imza|signature|\\.svg$", RegexOption.IGNORE_CASE)

        private fun String?.year(): Int? = this?.take(4)?.toIntOrNull()
    }
}
