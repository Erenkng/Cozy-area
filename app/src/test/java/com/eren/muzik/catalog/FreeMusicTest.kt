package com.eren.muzik.catalog

import com.eren.muzik.net.FakeServer
import com.eren.muzik.net.Http
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class FreeMusicTest {
    private fun song(id: String, title: String, verified: Boolean = true, extra: String = "") =
        """{"id":"$id","title":"$title","duration":200,"play_count":5000,"is_streamable":true,"is_downloadable":false,"access":{"stream":true,"download":true},"artwork":{"480x480":"https://x/k.jpg"},"user":{"name":"Deniz Kulesi","is_verified":$verified}$extra}"""

    private val jamendo = """{"headers":{"status":"success","code":0},"results":[{"id":"77","name":"Kıyıda","duration":180,"artist_name":"Ayaz","album_name":"Yol","album_image":"https://x/a.jpg","audio":"https://ses/77","audiodownload_allowed":true}]}"""

    private fun server(audius: Int = 200) = FakeServer { path ->
        when {
            path.startsWith("/v1/tracks/search") -> audius to """{"data":[${song("a1", "Rüzgâr")},${song("a2", "Kopya", verified = false)},${song("a3", "Ücretli", extra = ""","is_stream_gated":true""")},${song("a4", "Gizli", extra = ""","is_unlisted":true""")}]}"""
            path.startsWith("/v1/tracks/a1") -> 200 to """{"data":${song("a1", "Rüzgâr")}}"""
            path.startsWith("/v3.0/tracks") && "client_id=dogru123" in path -> 200 to jamendo
            path.startsWith("/v3.0/tracks") -> 200 to """{"headers":{"status":"failed","code":5},"results":[]}"""
            else -> 404 to "{}"
        }
    }

    private fun music(server: FakeServer, audius: Boolean = true, client: String? = "dogru123") = FreeMusic(Http(allowPlain = true), { audius }, { client }, server.url, server.url)

    @Test
    fun `yalniz dogrulanmis ve acik sarkilar gelir`() = runBlocking {
        server().use { server ->
            val found = music(server).search("rüzgâr")
            assertEquals(listOf("audius/a1", "jamendo/77"), found.map { it.key })
            assertEquals("Deniz Kulesi", found[0].artist)
            assertEquals(200_000L to 180_000L, found[0].durationMs to found[1].durationMs)
        }
    }

    @Test
    fun `kapaliyken ve kimlik yokken hic sorulmaz, biri bozulsa oteki gelir`() = runBlocking {
        server().use { server ->
            assertTrue(music(server, audius = false, client = null).search("x").isEmpty())
            assertTrue(server.requests.isEmpty())
        }
        server(audius = 500).use { server -> assertEquals(listOf("jamendo/77"), music(server).search("x").map { it.key }) }
    }

    @Test
    fun `indirme izni sanatcinindir`() = runBlocking {
        server().use { server ->
            assertFalse(music(server).audio("audius/a1")!!.downloadable)
            assertTrue(music(server).audio("jamendo/77")!!.downloadable)
            assertNull(music(server).audio("audius/yok"))
            assertNull(music(server).audio("audius/../a1"))
        }
    }

    @Test
    fun `yedek ancak ad, sanatci ve sure tutunca bulunur`() = runBlocking {
        server().use { server ->
            assertEquals("audius/a1", music(server).match("Rüzgâr", "deniz kulesi", 202_000))
            assertNull(music(server).match("Rüzgâr", "Başkası", 200_000))
            assertNull(music(server).match("Rüzgâr", "Deniz Kulesi", 260_000))
        }
    }

    @Test
    fun `kimlik denenir, hata iletisinde gorunmez`() = runBlocking {
        val gone = server().use { server ->
            assertTrue(music(server).accepts("dogru123"))
            assertFalse(music(server).accepts("yanlis123"))
            music(server)
        }
        val told = try { gone.accepts("gizli123"); "" } catch (e: IOException) { e.stackTraceToString() }
        assertTrue(told.isNotEmpty())
        assertFalse("gizli123" in told)
        assertEquals("ab12cd", FreeMusic.client(" ab12 cd\n"))
        assertNull(FreeMusic.client("https://x"))
    }
}
