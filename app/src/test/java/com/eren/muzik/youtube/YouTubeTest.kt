package com.eren.muzik.youtube

import com.eren.muzik.core.Clock
import com.eren.muzik.data.db.DownloadEntity
import com.eren.muzik.data.db.SearchCacheEntity
import com.eren.muzik.data.db.YouTubeDao
import com.eren.muzik.net.FakeServer
import com.eren.muzik.net.Http
import com.eren.muzik.net.webSample
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

private const val KEY = "AIzaSy-COK-GIZLI-ANAHTAR-0123456789"
private const val DAY = 24 * 60 * 60 * 1000L

class YouTubeTest {
    private val clock = object : Clock {
        var now = Instant.parse("2026-12-24T12:00:00Z").toEpochMilli()
        override fun elapsedMs() = now
        override fun wallMs() = now
    }
    private val keys = object : ApiKeyStore {
        var key: String? = KEY
        override val hasKey: Flow<Boolean> = flowOf(true)
        override suspend fun get() = key
        override suspend fun save(key: String) { this.key = key }
        override suspend fun delete() { key = null }
    }
    private val dao = FakeDao()
    private var answer: (String) -> Pair<Int, String> = { 200 to "{}" }
    private val server = FakeServer { answer(it) }
    private val http = Http(allowPlain = true)
    private val quota = QuotaTracker(dao, clock)
    private val api = YouTubeApi(http, keys, quota, server.url)
    private val repo = YouTubeRepo(api, dao, http, clock, server.url + "/oembed")

    @After
    fun close() = server.close()

    private fun errorOf(action: suspend () -> Unit): YouTubeException {
        try {
            runBlocking { action() }
        } catch (e: YouTubeException) {
            return e
        }
        fail("Hata bekleniyordu")
        error("")
    }

    private fun reason(code: Int, reason: String) =
        code to """{"error":{"code":$code,"message":"x","errors":[{"message":"x","domain":"y","reason":"$reason"}]}}"""

    private val found = """{"nextPageToken":"SONRA","items":[{"id":{"videoId":"aaaaaaaaaaa"},"snippet":{"title":"Rock &amp; Roll","channelTitle":"K"}},
        {"id":{"videoId":"bbbbbbbbbbb"},"snippet":{"title":"Gizli","channelTitle":"K"}}]}"""
    private val details = """{"items":[{"id":"aaaaaaaaaaa","snippet":{"title":"Rock & Roll","channelTitle":"K","liveBroadcastContent":"none",
        "thumbnails":{"medium":{"url":"https://i/1.jpg"}}},"contentDetails":{"duration":"PT1H2M3S"},"status":{"privacyStatus":"public","uploadStatus":"processed"}}]}"""

    private fun working() {
        answer = { 200 to if (it.startsWith("/search")) found else details }
    }

    @Test
    fun `dort anahtar durumu dort ayri sorun verir`() {
        keys.key = null
        assertEquals(YouTubeProblem.NO_KEY, errorOf { api.search("a", null) }.problem)
        keys.key = KEY
        // Google'ın gerçek cevabı: errors yalnız "badRequest" der, asıl neden details içinde.
        answer = { 400 to webSample("yt-bad-key.json") }
        assertEquals(YouTubeProblem.BAD_KEY, errorOf { api.test(KEY) }.problem)
        answer = { reason(403, "accessNotConfigured") }
        assertEquals(YouTubeProblem.API_DISABLED, errorOf { api.test(KEY) }.problem)
        answer = { reason(403, "quotaExceeded") }
        assertEquals(YouTubeProblem.QUOTA, errorOf { api.search("a", null) }.problem)
        assertEquals(0, runBlocking { quota.searchesLeft().first() })
    }

    @Test
    fun `oteki hatalar`() {
        assertEquals(YouTubeProblem.BUSY, YouTubeErrors.classify(429, ""))
        assertEquals(YouTubeProblem.NOT_FOUND, YouTubeErrors.classify(404, reason(404, "playlistNotFound").second))
        assertEquals(YouTubeProblem.OTHER, YouTubeErrors.classify(500, "<html>"))
        assertEquals(YouTubeProblem.KEY_BLOCKED, YouTubeErrors.classify(403, """{"error":{"details":[{"reason":"API_KEY_SERVICE_BLOCKED"}]}}"""))
        server.close()
        assertEquals(YouTubeProblem.OFFLINE, errorOf { api.search("a", null) }.problem)
        assertEquals("ulaşamayan istek hak yemez", 100, runBlocking { quota.searchesLeft().first() })
    }

    @Test
    fun `anahtar yalniz baslikta gider, adreste ve hatada gecmez`() {
        val errors = listOf<(String) -> Pair<Int, String>>({ 400 to webSample("yt-bad-key.json") }, { reason(403, "quotaExceeded") }, { 500 to "çöp" })
            .map { answer = it; errorOf { api.search("gizli arama", null) } }.toMutableList()
        working()
        runBlocking { repo.search("şarkı"); repo.playlist("PL1234567890123"); repo.video("aaaaaaaaaaa"); api.test(KEY) }
        server.requests.forEach {
            assertEquals(KEY, it.headers["x-goog-api-key"])
            assertFalse(it.path.contains(KEY))
        }
        assertTrue(server.requests.size >= 8)
        server.close()
        errors += errorOf { api.search("gizli arama", null) }
        errors.forEach { error ->
            val text = error.stackTraceToString()
            assertFalse(text.contains(KEY) || text.contains("gizli arama") || text.contains("127.0.0.1"))
        }
        assertFalse(dao.cache.values.any { it.json.contains(KEY) || it.queryKey.contains(KEY) })
    }

    @Test
    fun `anahtarsiz oembed istegine anahtar konmaz`() {
        answer = { if (it.startsWith("/oembed")) 200 to """{"title":"Ad","author_name":"Kanal"}""" else reason(403, "quotaExceeded") }
        val video = runBlocking { repo.video("aaaaaaaaaaa") }
        assertEquals("Ad" to "Kanal", video.title to video.channel)
        assertNull(server.requests.last().headers["x-goog-api-key"])
    }

    @Test
    fun `anahtara dokunan kod gunluge yazmaz`() {
        val folders = listOf("youtube", "net", "ui/youtube", "ui/settings").map { File("src/main/java/com/eren/muzik/$it") }
        val files = folders.flatMap { it.walk().filter { file -> file.extension == "kt" } }
        assertTrue(files.size > 8)
        files.forEach { file ->
            assertFalse(file.name, Regex("\\bLog\\.|println|printStackTrace|HttpLogging").containsMatchIn(file.readText()))
        }
    }

    @Test
    fun `sonuclar sure ve durumla birlesir`() {
        working()
        val page = runBlocking { repo.search("rock") }
        assertEquals("SONRA", page.nextPage)
        assertEquals(YouTubeVideo("aaaaaaaaaaa", "Rock & Roll", "K", "https://i/1.jpg", 3_723_000), page.videos[0])
        assertFalse("ayrıntısı gelmeyen kapalıdır", page.videos[1].available)
        assertTrue(server.requests[0].path.contains("type=video&videoCategoryId=10&maxResults=25&regionCode=TR&q=rock"))
    }

    @Test
    fun `ayni arama bir gun onbellekten gelir, otuz gunde silinir`() = runBlocking {
        working()
        repo.search("Çay")
        repo.search(" çay ")
        assertEquals(99, quota.searchesLeft().first())
        clock.now += DAY + 1
        repo.search("çay")
        assertEquals(1, server.requests.count { it.path.startsWith("/search") } - 1)
        server.close()
        clock.now += DAY + 1
        assertEquals("bağlantı yoksa eskisi", 2, repo.search("çay").videos.size)
        clock.now += 31 * DAY
        repo.deleteOldCache()
        assertTrue(dao.cache.isEmpty())
    }

    @Test
    fun `gun Kaliforniya gece yarisinda doner`() = runBlocking {
        val turkey = ZoneId.of("Europe/Istanbul")
        clock.now = Instant.parse("2026-12-24T07:59:00Z").toEpochMilli()
        assertEquals("2026-12-23", quota.today())
        assertEquals(LocalTime.of(11, 0), quota.resetTime(turkey))
        quota.countSearch()
        assertEquals(99, quota.searchesLeft().first())
        clock.now = Instant.parse("2026-12-24T08:00:00Z").toEpochMilli()
        assertEquals(100, quota.searchesLeft().first())
        clock.now = Instant.parse("2026-07-01T12:00:00Z").toEpochMilli()
        assertEquals(LocalTime.of(10, 0), quota.resetTime(turkey))
    }

    @Test
    fun `yapistirilan anahtar temizlenir ve maskelenir`() {
        assertEquals("AIzaXY", ApiKeyStore.clean(" AIza\nXY\u200B \t"))
        assertEquals("••••••••6789", ApiKeyStore.mask(KEY))
        assertEquals(YouTubeProblem.BAD_KEY, errorOf { api.test("anahtarım değil ş") }.problem)
        assertTrue(server.requests.isEmpty())
    }
}

private class FakeDao : YouTubeDao {
    val cache = mutableMapOf<Pair<String, String>, SearchCacheEntity>()
    private val searches = MutableStateFlow(mapOf<String, Int>())
    override fun observeSearches(day: String): Flow<Int?> = flowOf(searches.value[day])
    override suspend fun count(day: String, searches: Int, units: Int) {
        this.searches.value += day to (this.searches.value[day] ?: 0) + searches
    }
    override suspend fun exhaust(day: String, limit: Int) { searches.value += day to maxOf(searches.value[day] ?: 0, limit) }
    override suspend fun cached(key: String, page: String) = cache[key to page]
    override suspend fun cache(entry: SearchCacheEntity) { cache[entry.queryKey to entry.pageToken] = entry }
    override suspend fun deleteCacheBefore(before: Long) { cache.values.removeAll { it.fetchedAt < before } }
    override fun observeDownloads(): Flow<List<DownloadEntity>> = flowOf(emptyList())
    override suspend fun enqueue(download: DownloadEntity) = 1L
    override suspend fun removeDownload(id: String) = Unit
    override suspend fun songOf(videoId: String): Long? = null
    override fun observeOwned(): Flow<List<String>> = flowOf(emptyList())
}
