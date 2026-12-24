package com.eren.muzik.youtube

import com.eren.muzik.net.Http
import com.eren.muzik.net.Json
import com.eren.muzik.net.JsonObject
import java.io.IOException
import java.time.Duration
import java.time.format.DateTimeParseException

data class YouTubeVideo(
    val id: String,
    val title: String,
    val channel: String?,
    val thumbnail: String?,
    /** Bilinmiyorsa null (anahtarsız tek video). */
    val durationMs: Long?,
    /** Gizli, silinmiş ya da canlı yayın: indirilemez. */
    val available: Boolean = true,
    /** Yalnız katalog şarkısında; orada [id] "deezer/123" biçimindedir. */
    val album: String? = null,
)

data class YouTubePage(val videos: List<YouTubeVideo>, val nextPage: String?)

/** YouTube Data API v3. Anahtar yalnız istek başlığındadır. Sorunlar [YouTubeException] olarak gelir. */
class YouTubeApi(
    private val http: Http,
    private val keys: ApiKeyStore,
    private val quota: QuotaTracker,
    private val base: String = "https://www.googleapis.com/youtube/v3",
) {
    /** Bir arama hakkı harcar. Ham cevap önbelleğe konsun diye metin olarak döner; [readPage] okur. */
    suspend fun search(query: String, page: String?): String {
        val search = call(
            "search?part=snippet&type=video&videoCategoryId=10&maxResults=25&regionCode=TR&q=${Http.encode(query)}" +
                page?.let { "&pageToken=${Http.encode(it)}" }.orEmpty(),
            isSearch = true,
        )
        val ids = Json.parse(search).objects("items").mapNotNull { it.obj("id")?.text("videoId") }
        return """{"list":$search,"videos":${details(ids)}}"""
    }

    /** Listenin bir sayfası; en çok 50 video. */
    suspend fun playlist(playlistId: String, page: String?): YouTubePage {
        val list = call(
            "playlistItems?part=snippet&maxResults=50&playlistId=${Http.encode(playlistId)}" + page?.let { "&pageToken=${Http.encode(it)}" }.orEmpty(),
        )
        val ids = Json.parse(list).objects("items").mapNotNull { it.obj("snippet")?.obj("resourceId")?.text("videoId") }
        return readPage("""{"list":$list,"videos":${details(ids)}}""")
    }

    suspend fun video(id: String): YouTubeVideo? = Json.parse(details(listOf(id))).objects("items").firstOrNull()?.toVideo()

    /** [key] çalışıyor mu? Kaydetmeden önce; arama hakkı harcamaz. Çalışmıyorsa nedeni atılır. */
    suspend fun test(key: String) {
        call("videos?part=id&id=$KNOWN_VIDEO", testKey = key)
    }

    private suspend fun details(ids: List<String>): String {
        if (ids.isEmpty()) return "{}"
        return call("videos?part=snippet,contentDetails,status&maxResults=50&id=${ids.distinct().joinToString(",")}")
    }

    private suspend fun call(path: String, isSearch: Boolean = false, testKey: String? = null): String {
        val key = testKey ?: keys.get()
        if (key.isNullOrEmpty()) throw YouTubeException(YouTubeProblem.NO_KEY)
        // Başlığa yalnız görünür ASCII konabilir; başka harf içeren metin zaten anahtar değildir.
        if (key.any { it !in '!'..'~' }) throw YouTubeException(YouTubeProblem.BAD_KEY)
        val answer = try {
            http.get("$base/$path", mapOf("X-Goog-Api-Key" to key))
        } catch (_: IOException) {
            // Asıl istisna zincire eklenmez: iletisinde adres olabilir.
            throw YouTubeException(YouTubeProblem.OFFLINE)
        }
        // Ulaşan her istek sayılır, hatalı olan da; bağlanamayan sayılmaz.
        if (isSearch) quota.countSearch() else quota.countUnits(1)
        if (answer.code == 200) return answer.text
        val problem = YouTubeErrors.classify(answer.code, answer.text)
        if (problem == YouTubeProblem.QUOTA && isSearch) quota.exhausted()
        throw YouTubeException(problem, answer.code)
    }

    companion object {
        /** YouTube'un ilk videosu; yıllardır yerinde. */
        private const val KNOWN_VIDEO = "jNQXAC9IVRw"

        /** Arama ya da liste cevabını, sırasını koruyarak süre ve durum bilgisiyle birleştirir. */
        fun readPage(json: String): YouTubePage {
            val root = Json.parse(json)
            val details = root.obj("videos")?.objects("items").orEmpty().mapNotNull { it.toVideo() }.associateBy { it.id }
            val list = root.obj("list")
            val videos = list?.objects("items").orEmpty().mapNotNull { item ->
                val snippet = item.obj("snippet")
                val id = item.obj("id")?.text("videoId") ?: snippet?.obj("resourceId")?.text("videoId") ?: return@mapNotNull null
                // Ayrıntısı gelmeyen video gizlidir ya da silinmiştir.
                details[id] ?: YouTubeVideo(id, unescape(snippet?.text("title").orEmpty()), snippet?.text("channelTitle"), null, null, available = false)
            }
            return YouTubePage(videos.distinctBy { it.id }, list?.text("nextPageToken"))
        }

        private fun JsonObject.toVideo(): YouTubeVideo? {
            val snippet = obj("snippet") ?: return null
            val status = obj("status")
            val live = snippet.text("liveBroadcastContent") ?: "none"
            return YouTubeVideo(
                id = text("id") ?: return null,
                title = unescape(snippet.text("title").orEmpty()),
                channel = snippet.text("channelTitle"),
                thumbnail = snippet.obj("thumbnails")?.let { it.obj("medium") ?: it.obj("high") ?: it.obj("default") }?.text("url"),
                durationMs = parseDuration(obj("contentDetails")?.text("duration")),
                available = live == "none" && status?.text("privacyStatus") != "private" && (status?.text("uploadStatus") ?: "processed") == "processed",
            )
        }

        internal fun parseDuration(iso: String?): Long? = try {
            iso?.let { Duration.parse(it).toMillis() }
        } catch (_: DateTimeParseException) {
            null
        }

        /** Arama cevabında adlar HTML kaçışlı gelir: "Rock &amp;amp; Roll". */
        internal fun unescape(text: String): String = text.replace("&quot;", "\"").replace("&#39;", "'").replace("&lt;", "<")
            .replace("&gt;", ">").replace("&amp;", "&")
    }
}
