package com.eren.muzik.youtube

import com.eren.muzik.core.Clock
import com.eren.muzik.core.TextKey
import com.eren.muzik.data.db.SearchCacheEntity
import com.eren.muzik.data.db.YouTubeDao
import com.eren.muzik.net.Http
import com.eren.muzik.net.Json
import java.io.IOException

/** Arama önbelleği ve bağlantıdan video. */
class YouTubeRepo(
    private val api: YouTubeApi,
    private val dao: YouTubeDao,
    private val http: Http,
    private val clock: Clock,
    private val oembed: String = "https://www.youtube.com/oembed",
) {
    /** Aynı arama 24 saat önbellekten gelir, hak harcamaz. Bağlantı yoksa eski sonuç da olur. */
    suspend fun search(query: String, page: String? = null): YouTubePage {
        val key = TextKey.norm(query) + "|TR"
        val saved = dao.cached(key, page.orEmpty())
        if (saved != null && saved.fetchedAt > clock.wallMs() - DAY) return YouTubeApi.readPage(saved.json)
        val json = try {
            api.search(query, page)
        } catch (e: YouTubeException) {
            if (saved != null && e.problem == YouTubeProblem.OFFLINE) return YouTubeApi.readPage(saved.json)
            throw e
        }
        dao.cache(SearchCacheEntity(key, page.orEmpty(), json, clock.wallMs()))
        return YouTubeApi.readPage(json)
    }

    suspend fun playlist(id: String, page: String? = null): YouTubePage = api.playlist(id, page)

    /**
     * Bağlantısı yapıştırılan tek video. Anahtar varsa ayrıntılı; yoksa ya da hak bittiyse YouTube'un anahtarsız
     * oEmbed servisinden yalnız adı ve kanalı. O da olmazsa yalnız kimlik: indirme yine yapılabilir.
     */
    suspend fun video(id: String): YouTubeVideo {
        try {
            return api.video(id) ?: YouTubeVideo(id, "", null, null, null, available = false)
        } catch (_: YouTubeException) {
            // Anahtarsız yola geç.
        } catch (_: IOException) {
            // Anlaşılmayan cevap: aynı yol.
        }
        val link = Http.encode("https://www.youtube.com/watch?v=$id")
        return try {
            val answer = http.get("$oembed?url=$link&format=json")
            if (answer.code != 200) return YouTubeVideo(id, "", null, null, null, available = answer.code !in listOf(400, 401, 403, 404))
            val info = Json.parse(answer.text)
            YouTubeVideo(id, info.text("title").orEmpty(), info.text("author_name"), "https://i.ytimg.com/vi/$id/mqdefault.jpg", null)
        } catch (_: IOException) {
            YouTubeVideo(id, "", null, null, null)
        }
    }

    /** YouTube'un kuralı: API'den gelen veri en çok 30 gün saklanır. */
    suspend fun deleteOldCache() = dao.deleteCacheBefore(clock.wallMs() - 30 * DAY)

    private companion object {
        const val DAY = 24 * 60 * 60 * 1000L
    }
}
