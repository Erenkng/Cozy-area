package com.eren.muzik.catalog

import com.eren.muzik.data.CatalogTrack
import com.eren.muzik.lyrics.LyricsCandidate
import com.eren.muzik.lyrics.LyricsSource
import com.eren.muzik.net.FakeServer
import com.eren.muzik.net.Http
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverFinderTest {
    private fun track(title: String, artist: String, rank: Int = 0) = CatalogTrack("deezer/$title$artist", title, artist, null, 200_000, null, rank)

    @Test
    fun `ad ekleriyle taninir, baska ad alinmaz`() {
        for (yes in listOf("Firuze", "FİRUZE", "Firuze (Akustik)", "Firuze - Live", "Firuze Fingerstyle Guitar Cover", "Firuze (4. Sezon Soundtrack)")) assertTrue(yes, CoverRules.sameTitle("Firuze", yes))
        for (no in listOf("Firuzeler", "Firuze save me", "Benim Firuze", "Fir")) assertFalse(no, CoverRules.sameTitle("Firuze", no))
        assertTrue(CoverRules.sameTitle("Firuze (Remastered)", "firuze"))
    }

    @Test
    fun `turu adindan okunur`() {
        assertEquals(CoverKind.ACOUSTIC, CoverRules.kind("Şarkı (Akustik)"))
        assertEquals(CoverKind.LIVE, CoverRules.kind("Şarkı (Canlı)"))
        assertEquals(CoverKind.INSTRUMENTAL, CoverRules.kind("Şarkı (Enstrümantal)"))
        assertEquals(CoverKind.REMIX, CoverRules.kind("Şarkı (Sped Up)"))
        assertEquals(CoverKind.STUDIO, CoverRules.kind("Şarkı"))
    }

    @Test
    fun `asil soyleyen ve ayni kisinin kopyalari elenir`() {
        val list = CoverRules.gather(
            "Deniz", "Ada Kaya",
            listOf(track("Deniz", "Ada Kaya", 9), track("Deniz", "Mert", 5), track("Deniz", "Mert", 8), track("Deniz (Akustik)", "Mert", 2), track("Deniz (Ada Kaya Cover)", "Su", 1), track("Denizler", "Can", 7)),
        )
        assertEquals(listOf("Su" to true, "Mert" to false, "Mert" to false), list.map { it.track.artist to it.sure })
        assertEquals(8, list[1].track.rank)
    }

    private val sea = "mavi sular alir beni goturur uzak kiyilara dogru yelken acmis eski gemiler gecer onumden sessizce aksam olur"
    private val other = "sokaklarda yuruyorum yagmur yagiyor lambalar sonuk kimseler yok pencerende isik vardi dun gece simdi karanlik kaldi"

    private fun text(artist: String, words: String) = LyricsCandidate(1, "Deniz", artist, 0, false, null, words)

    private fun songs(vararg names: String) = names.withIndex().joinToString(",", """{"data":[""", "]}") { (i, name) ->
        """{"id":${i + 1},"title":"Deniz","duration":200,"rank":${900 - i},"artist":{"name":"$name"}}"""
    }

    @Test
    fun `sozleri tutan kesinlesir, tutmayan elenir, sozu olmayan belki kalir`() = runBlocking {
        FakeServer { 200 to songs("Ada Kaya", "Baska Grup", "Mert", "Sozsuz") }.use { server ->
            val source = object : LyricsSource {
                override suspend fun search(artist: String, title: String) = when (artist) {
                    "Ada Kaya" -> listOf(text("Ada Kaya", sea))
                    "Mert" -> listOf(text("Mert", "$sea hey hey"))
                    else -> emptyList()
                }
                override suspend fun search(text: String) = listOf(text("Baska Grup", other))
            }
            val steps = CoverFinder(DeezerCatalog(Http(), server.url), source).find("Deniz", "Ada Kaya").toList()
            assertEquals(3, steps.first().covers.size)
            assertTrue(steps.first().checking)
            assertEquals(listOf("Mert" to true, "Sozsuz" to false), steps.last().covers.map { it.track.artist to it.sure })
            assertFalse(steps.last().checking)
        }
    }

    @Test
    fun `soz servisi calismazsa bulunanlar yine gorunur`() = runBlocking {
        FakeServer { 200 to songs("Ada Kaya", "Mert") }.use { server ->
            val source = object : LyricsSource {
                override suspend fun search(artist: String, title: String): List<LyricsCandidate> = throw java.io.IOException()
                override suspend fun search(text: String): List<LyricsCandidate> = throw java.io.IOException()
            }
            val last = CoverFinder(DeezerCatalog(Http(), server.url), source).find("Deniz", "Ada Kaya").toList().last()
            assertEquals(listOf("Mert" to false), last.covers.map { it.track.artist to it.sure })
            assertFalse(last.checking)
        }
    }
}
