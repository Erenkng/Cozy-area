package com.eren.muzik.download

import com.eren.muzik.net.FakeServer
import com.eren.muzik.net.Http
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.security.MessageDigest

class OwnSourcesTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val wanted = LosslessWanted("Gece Yolu", "Mavi Kedi", null, 200_000)

    private fun of(server: FakeServer, kind: SourceKind, user: String = "ben") = OwnSource("a", kind, server.url, user).let { it to OwnSources(Http(), { listOf(it) }) { "gizli" } }

    private fun fetch(song: SourceSong) = temp.newFile().also { runBlocking { song.fetch(it) {} } }.readText()

    private fun subsonic(inside: String, status: String = "ok") = """{"subsonic-response":{"status":"$status","version":"1.16.1"$inside}}"""

    @Test
    fun `sunucuda bulunan sarkinin asli iner, parola gonderilmez`() {
        val songs = listOf(
            """{"id":"1","title":"Gece Yolu","artist":"Mavi Kedi","duration":200,"suffix":"mp3","bitRate":320,"size":3}""",
            """{"id":"2","title":"Gece Yolu","artist":"Mavi Kedi & Ay","duration":201,"suffix":"flac","bitRate":900,"size":4}""",
            """{"id":"3","title":"Gece Yolu (Live)","artist":"Mavi Kedi","duration":200,"suffix":"flac","bitRate":999,"size":4}""",
            """{"id":"4","title":"Gece Yolu","artist":"Biri","duration":200,"suffix":"flac","bitRate":999,"size":4}""",
        )
        FakeServer { path -> 200 to if ("/download.view" in path) "sesi" else if ("search3" in path) subsonic(""","searchResult3":{"song":[${songs.joinToString()}]}""") else subsonic("") }.use { server ->
            val (source, own) = of(server, SourceKind.SUBSONIC)
            runBlocking { own.test(source, "gizli") }
            val song = runBlocking { own.find(wanted) }!!
            assertEquals("flac" to 4L, song.extension to song.size)
            assertEquals("sesi", fetch(song))
            val paths = server.requests.map { it.path }
            assertTrue("id=2" in paths.last())
            assertFalse(paths.any { "gizli" in it })
            val query = paths.last().substringAfter('?').split('&').associate { it.substringBefore('=') to it.substringAfter('=') }
            assertEquals(MessageDigest.getInstance("MD5").digest(("gizli" + query["s"]).encodeToByteArray()).joinToString("") { "%02x".format(it) }, query["t"])
        }
    }

    @Test
    fun `klasorde ada ve sanatci klasorune gore bulunur, disari cikilmaz`() {
        val pages = mapOf(
            "/" to """<a href="../">..</a><a href="?C=N">Ad</a><a href="/Mavi%20Kedi/">Mavi Kedi/</a><a href="https://baska.example.com/x.mp3">x</a><a href="Mavi%20Kedi%20-%20Yol.mp3">y</a>""",
            "/Mavi%20Kedi/" to """<A HREF='01%20Gece%20Yolu.mp3'>a</A><a href="01 Gece Yolu.flac">b</a><a href="02 Gece Yolu (Remix).flac">c</a>""",
        )
        FakeServer { path -> pages[path]?.let { 200 to it } ?: (200 to "ses:$path") }.use { server ->
            val (source, own) = of(server, SourceKind.FOLDER)
            runBlocking { own.test(source, "gizli") }
            val song = runBlocking { own.find(wanted) }!!
            assertEquals("flac", song.extension)
            assertEquals("ses:/Mavi%20Kedi/01%20Gece%20Yolu.flac", fetch(song))
            assertEquals("ses:/Mavi%20Kedi%20-%20Yol.mp3", fetch(runBlocking { own.find(wanted.copy(title = "Yol")) }!!))
            assertNull(runBlocking { own.find(wanted.copy(artist = "Kedi Mavi")) })
            assertTrue(server.requests.all { it.headers["authorization"] == "Basic YmVuOmdpemxp" })
        }
    }

    @Test
    fun `calismayan kaynak nedenini soyler`() {
        fun problem(kind: SourceKind, code: Int, body: String) = FakeServer { code to body }.use { server ->
            val (source, own) = of(server, kind)
            assertThrows(SourceException::class.java) { runBlocking { own.test(source, "x") } }.problem
        }
        assertEquals(SourceProblem.LOGIN, problem(SourceKind.SUBSONIC, 200, subsonic(""","error":{"code":40,"message":"x"}""", "failed")))
        assertEquals(SourceProblem.WRONG_KIND, problem(SourceKind.SUBSONIC, 200, "<html>merhaba</html>"))
        assertEquals(SourceProblem.LOGIN, problem(SourceKind.FOLDER, 401, ""))
        assertEquals(SourceProblem.EMPTY, problem(SourceKind.FOLDER, 200, "<a href=\"yazi.txt\">a</a>"))
        val gone = FakeServer { 200 to "" }.also { it.close() }
        val (source, own) = of(gone, SourceKind.SUBSONIC)
        assertEquals(SourceProblem.OFFLINE, assertThrows(SourceException::class.java) { runBlocking { own.test(source, "x") } }.problem)
        assertNull(runBlocking { own.find(wanted) })
        assertEquals(SourceProblem.INSECURE, assertThrows(SourceException::class.java) { runBlocking { own.test(source.copy(url = "http://muzik.example.com"), "x") } }.problem)
    }

    @Test
    fun `adres duzeltilir, icinde parola olan kabul edilmez`() {
        assertEquals("http://192.168.1.20:4533", OwnSource.address(" 192.168.1.20:4533/ "))
        assertEquals("http://nas.local/muzik", OwnSource.address("nas.local/muzik"))
        assertEquals("https://muzik.example.com", OwnSource.address("muzik.example.com"))
        for (bad in listOf("", "iki kelime", "https://ben:gizli@example.com", "ftp://example.com", "https://example.com/?a=1")) assertNull(bad, OwnSource.address(bad))
        val sources = listOf(OwnSource("a", SourceKind.FOLDER, "https://x.example.com/\"m", ""), OwnSource("b", SourceKind.SUBSONIC, "http://10.0.0.2", "ben"))
        assertEquals(sources, OwnSource.restore(OwnSource.save(sources)))
        assertEquals(emptyList<OwnSource>(), OwnSource.restore("bozuk"))
    }

    @Test
    fun `sifresiz baglanti yalniz ev aginda`() {
        for (home in listOf("192.168.1.5", "10.1.2.3", "172.20.0.1", "100.100.1.1", "127.0.0.1", "nas", "nas.local", "[fd00::1]")) assertTrue(home, Http.isHome(home))
        for (far in listOf("example.com", "8.8.8.8", "172.32.0.1", "192.169.1.1", "local.example.com", null, "")) assertFalse("$far", Http.isHome(far))
        assertThrows(IllegalArgumentException::class.java) { runBlocking { Http().get("http://example.com/") } }
    }
}
