package com.eren.muzik.catalog

import com.eren.muzik.core.Clock
import com.eren.muzik.data.db.SearchCacheEntity
import com.eren.muzik.data.db.YouTubeDao
import com.eren.muzik.net.FakeServer
import com.eren.muzik.net.Http
import com.eren.muzik.net.webSample
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import com.eren.muzik.data.ReleaseKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

/** Örnekler 24.12.2026'daki gerçek cevaplardan kısaltıldı. */
class CatalogTest {
    private val clock = object : Clock {
        var now = 1_000_000_000L
        override fun elapsedMs() = now
        override fun wallMs() = now
    }
    private val dao = object : YouTubeDao {
        val cache = mutableMapOf<String, SearchCacheEntity>()
        override fun observeSearches(day: String): Flow<Int?> = flowOf(null)
        override suspend fun count(day: String, searches: Int, units: Int) = Unit
        override suspend fun exhaust(day: String, limit: Int) = Unit
        override suspend fun cached(key: String, page: String) = cache[key]
        override suspend fun cache(entry: SearchCacheEntity) { cache[entry.queryKey] = entry }
        override suspend fun deleteCacheBefore(before: Long) = Unit
    }

    private fun answer(path: String) = when {
        "search" in path -> webSample("deezer-search.json")
        "chart" in path -> webSample("deezer-featured.json")
        "genre" in path -> """{"data":[{"id":116,"name":"Rap/Hip Hop","picture_big":"https://x/116"},{"id":132,"name":"Pop","picture_big":"https://x/132"},{"id":2,"name":"African","picture_big":"x"}]}"""
        "songs.json" in path -> webSample("apple-songs.json")
        else -> webSample("deezer-playlist.json")
    }

    private fun repo(server: FakeServer) = Http(allowPlain = true).let { CatalogRepo(DeezerCatalog(it, server.url), AppleCharts(it, server.url), dao, clock) }

    @Test
    fun `deezer aramasi okunur`() {
        val page = DeezerCatalog.parsePage(webSample("deezer-search.json"), 0)
        val song = page.tracks.first()
        assertEquals("Gülpembe" to "Barış Manço", song.title to song.artist)
        assertEquals("deezer/66156227" to 284_000L, song.key to song.durationMs)
        assertEquals(30, page.next)
        assertNull(DeezerCatalog.parsePage("""{"data":[]}""", 30).next)
    }

    @Test
    fun `album, sanatci ve tur listeleri okunur`() {
        val song = """{"id":1,"title":"Ad","duration":200,"artist":{"name":"Biri"}"""
        val album = DeezerCatalog.parseList("album-5", """{"list":{"title":"Albüm","cover_big":"b","cover_medium":"m","artist":{"name":"Biri"},"tracks":{"data":[$song}]}}}""")
        assertEquals("Albüm" to "Biri", album.first.title to album.first.subtitle)
        assertEquals("Albüm" to "m", album.second.single().album to album.second.single().coverUrl)
        val artist = DeezerCatalog.parseList("artist-7", """{"list":{"name":"Biri","picture_big":"p"},"tracks":{"data":[$song,"album":{"title":"A","cover_medium":"c"}}]}}""")
        assertEquals(listOf("Biri", "p", "A"), listOf(artist.first.title, artist.first.coverUrl, artist.second.single().album))
        assertEquals(listOf("deezer/chart-132", "deezer/chart-116"), DeezerCatalog.parseGenres(answer("genre")).map { it.id })
    }

    @Test
    fun `sanatcinin albumlerindeki sarkilar da gelir, ayni sarki bir kez`() {
        fun song(id: Int, title: String, artist: String = "Biri") = """{"id":$id,"title":"$title","duration":200,"artist":{"name":"$artist"}}"""
        val (_, songs) = DeezerCatalog.parseList(
            "artist-7",
            """{"list":{"name":"Biri"},"tracks":{"data":[${song(1, "Ünlü")}]},"albums":[
                {"title":"İlk","cover_medium":"c","tracks":{"data":[${song(2, "ünlü")},${song(3, "Az Bilinen")},${song(4, "Konuk", "Başkası")}]}}]}""",
        )
        assertEquals(listOf("Ünlü", "Az Bilinen"), songs.map { it.title })
        assertEquals("İlk" to "c", songs.last().album to songs.last().coverUrl)
        assertEquals("\"a\\\"b\\\\c\\u000a\"", com.eren.muzik.net.Json.quote("a\"b\\c\n"))
    }

    @Test
    fun `sanatci raflari turune ve tarihine gore ayrilir`() {
        fun release(id: Int, title: String, type: String, date: String) = """{"id":$id,"title":"$title","release_date":"$date","record_type":"$type","cover_big":"k"}"""
        val shelf = DeezerCatalog.parseShelf(
            """{"id":7,"top":{"data":[]},"releases":[${release(1, "Eski", "album", "1999-01-01")},${release(2, "Yeni", "album", "2020-05-01")},
                ${release(3, "Tek", "single", "2024-01-01")},${release(4, "Kısa", "ep", "2010-01-01")},${release(5, "Harbiye Konser", "album", "2015-01-01")},
                ${release(6, "yeni", "album", "0000-00-00")}],"related":[{"id":9,"name":"Komşu","picture_big":"p"}]}""",
        )
        fun titles(kind: ReleaseKind) = shelf.releases.filter { it.kind == kind }.map { it.title to it.year }
        assertEquals("Tek", shelf.releases.first().title)
        assertEquals("aynı albüm bir kez", listOf("Yeni" to 2020, "Eski" to 1999), titles(ReleaseKind.ALBUM))
        assertEquals(listOf("Tek" to 2024, "Kısa" to 2010), titles(ReleaseKind.SINGLE))
        assertEquals(listOf("Harbiye Konser" to 2015), titles(ReleaseKind.COLLECTION))
        assertEquals("deezer/artist-9" to "Komşu", shelf.related.single().let { it.id to it.title })
    }

    @Test
    fun `apple listesi okunur`() {
        val song = AppleCharts.parse(webSample("apple-songs.json")).first()
        assertTrue(song.key.startsWith("apple/") && song.title.isNotEmpty() && song.artist.isNotEmpty())
        assertTrue(song.coverUrl!!.contains("300x300"))
    }

    @Test
    fun `listeler saklanir, on iki saatte yenilenir, internetsiz de acilir`() = runBlocking {
        val calls = mutableListOf<String>()
        FakeServer { calls += it; 200 to answer(it) }.use { server ->
            val repo = repo(server)
            assertTrue(repo.lists(online = false).isEmpty())
            val lists = repo.lists(online = true)
            assertEquals(CatalogRepo.APPLE_TR, lists.first().id)
            assertTrue(lists.all { it.coverUrl != null })
            val before = calls.size
            repo.lists(online = true)
            assertEquals(before, calls.size)
            clock.now += 13 * 60 * 60 * 1000L
            repo.lists(online = true)
            assertEquals(before * 2, calls.size)
        }
        clock.now += 24 * 60 * 60 * 1000L
        FakeServer { 500 to "" }.use { assertTrue(repo(it).load(CatalogRepo.APPLE_TR, online = true)!!.second.isNotEmpty()) }
    }

    @Test
    fun `iki yuz ile gelen hata da hatadir`() {
        FakeServer { 200 to """{"error":{"type":"Exception","message":"Quota limit exceeded","code":4}}""" }.use {
            val repo = repo(it)
            assertThrows(IOException::class.java) { runBlocking { repo.search("x") } }
        }
    }
}
