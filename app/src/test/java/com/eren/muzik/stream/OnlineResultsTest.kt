package com.eren.muzik.stream

import com.eren.muzik.data.CatalogTrack
import com.eren.muzik.youtube.YouTubeVideo
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnlineResultsTest {
    private var id = 0
    private fun track(title: String, artist: String, rank: Int) = CatalogTrack("deezer/${++id}", title, artist, null, 200_000L + id * 7_000, null, rank)
    private fun video(title: String, channel: String) = YouTubeVideo("v${++id}", title, channel, null, 200_000)
    private fun OnlineResults.names() = shown.map { "${it.title} / ${it.channel}" }

    @Test
    fun `ayni addaki sarkilardan sevilen sanatcininki one gecer`() {
        val tracks = listOf(track("Yalan", "Ünlü Biri", 700_000), track("Yalan", "Defne Ay", 420_000), track("Yalan Dolan", "Mavi Kedi", 500_000))
        assertEquals("Yalan / Ünlü Biri", OnlineResults("yalan", tracks).names().first())
        val taste = SearchTaste(mapOf("defne ay" to 1.0, "mavi kedi" to 1.0))
        assertEquals("Yalan / Defne Ay", OnlineResults("yalan", tracks, taste = taste).names().first())
        assertEquals("adı yazılan yine önde", "Yalan / Ünlü Biri", OnlineResults("yalan ünlü biri", tracks, taste = taste).names().first())
        assertEquals("ortak şarkıda da tanınır", 22.0, taste.bonus("x", "Başkası feat. Defne Ay"), 0.01)
        assertTrue(SearchTaste(songs = setOf(SearchTaste.key("Yalan", "Ünlü Biri"))).bonus("YALAN", "ünlü biri") > 0)
    }

    @Test
    fun `soz yazilinca benzer adlar degil videolarin sirasi`() {
        val tracks = listOf(track("Şehir", "Biri", 900_000), track("Işıklar", "Öteki", 800_000))
        val videos = listOf(video("Kum Saati - Kapında (Official Video)", "Kum Saati"), video("Akşam", "Biri"))
        val query = "şehrin ışıkları sönerken ben kapında beklerim"
        val results = OnlineResults(query, tracks, videos)
        assertTrue(SearchBlend.spoken(query, results.ranked))
        assertEquals(videos.map { it.id }, results.shown.take(2).map { it.id })
        val named = OnlineResults("kum saati kapında", tracks, videos)
        assertFalse("ad yazılmış", SearchBlend.spoken("kum saati kapında", named.ranked))
        assertFalse("iki sözcük söz sayılmaz", SearchBlend.spoken("eski mektup", OnlineResults("eski mektup", tracks, videos).ranked))
    }

    @Test
    fun `sozu gercekten tutan video bulunur, ayni sarkinin esi bir kez`() = runTest {
        val words = mapOf("Kapında" to listOf("Şehrin ışıkları sönerken", "ben kapında beklerim"), "Akşam" to listOf("bambaşka bir akşamdı", "kimse yoktu"))
        val videos = listOf(video("Akşam", "Biri"), video("Kum Saati - Kapında (Official Video)", "Kum Saati"), video("Kum Saati - Kapında (Lyrics)", "Sözler"), video("Hata", "Biri"))
        val found = OnlineSearch.heard("şehrin ışıkları sönerkn ben kapında", videos) { _, title -> if (title == "Hata") throw java.io.IOException("yok") else words[title].orEmpty() }
        assertEquals(listOf(videos[1].id to "Şehrin ışıkları sönerken / ben kapında beklerim"), found.map { it.first.id to it.second })
    }
}
