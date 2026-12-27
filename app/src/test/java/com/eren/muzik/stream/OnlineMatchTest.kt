package com.eren.muzik.stream

import com.eren.muzik.data.CatalogTrack
import com.eren.muzik.youtube.YouTubeVideo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class OnlineMatchTest {
    private fun video(id: String, title: String, channel: String = "Mavi Kedi", seconds: Int? = 200) = YouTubeVideo(id, title, channel, null, seconds?.times(1000L))
    private fun pick(vararg videos: YouTubeVideo, title: String = "Gece Treni", artist: String = "Mavi Kedi", seconds: Int = 200) =
        VideoMatcher.pick(title, artist, seconds * 1000L, videos.toList())?.id

    @Test
    fun `suresi tutan resmi kayit secilir`() {
        assertEquals("b", pick(video("a", "Mavi Kedi - Gece Treni (Official Video)", seconds = 225), video("b", "Gece Treni", "Mavi Kedi - Topic", 201)))
        assertEquals("a", pick(video("a", "Mavi Kedi - Gece Treni (Official Video)", seconds = 225)))
        assertEquals("a", pick(video("a", "GECE TRENİ", "MaviKediVEVO")))
    }

    @Test
    fun `karaoke, cover, canli ve baskasinin sarkisi secilmez`() {
        assertNull(pick(video("a", "Mavi Kedi - Gece Treni (Karaoke)", "Karaoke Dünyası")))
        assertNull(pick(video("a", "Gece Treni", "Kum Saati")))
        assertNull(pick(video("a", "Mavi Kedi - Sabah Vapuru")))
        assertEquals("b", pick(video("a", "Mavi Kedi - Gece Treni Canlı"), video("b", "Mavi Kedi - Gece Treni")))
        assertEquals("a", pick(video("a", "Mavi Kedi - Gece Treni (Canlı)"), title = "Gece Treni (Canlı)"))
        assertNull(pick(video("a", "Mavi Kedi - Gece Treni 1 saat", seconds = 3600)))
    }

    @Test
    fun `sure bilinmiyorsa da secer, birden cok sanatciyi tanir`() {
        assertEquals("a", pick(video("a", "Mavi Kedi - Gece Treni"), seconds = 0))
        assertEquals("a", pick(video("a", "Kum Saati - Gece Treni", "Kum Saati"), artist = "Mavi Kedi & Kum Saati"))
    }

    private fun track(id: Int, title: String, artist: String = "Mavi Kedi", seconds: Int = 200) = CatalogTrack("deezer/$id", title, artist, "Raylar", seconds * 1000L, null)

    @Test
    fun `katalogda olan video ikinci kez gorunmez, olmayan eklenir`() {
        val shown = SearchBlend.merge(
            "gece treni", listOf(track(1, "Gece Treni"), track(2, "Uzak")),
            listOf(video("a", "Mavi Kedi - Gece Treni (Official Video)", seconds = 210), video("b", "Gece Treni (Kum Saati Remix)", "Kum Saati"), video("c", "Gece Treni", "Mavi Kedi - Topic", 900)),
        )
        // Dört kat uzun kayıt ayrı şarkıdır; yeterince doğru sonuç varken alakasız olan elenir.
        // Aslı remiksten önce gelir.
        assertEquals(listOf("deezer/1", "c", "b"), shown.map { it.id })
        assertEquals(listOf("deezer/2", "deezer/1"), SearchBlend.merge("uza", listOf(track(1, "Gece Treni"), track(2, "Uzak")), emptyList()).map { it.id })
    }

    @Test
    fun `arama satiri okunur`() {
        val video = YouTubeSearch.parse("""VIDEO|{"id": "abcdefghijk", "title": "Ad", "channel": "K", "uploader": null, "duration": 201.0, "live_status": null}""")!!
        assertEquals(YouTubeVideo("abcdefghijk", "Ad", "K", "https://i.ytimg.com/vi/abcdefghijk/mqdefault.jpg", 201_000), video)
        assertFalse(YouTubeSearch.parse("""VIDEO|{"id": "abcdefghijk", "title": "Ad", "live_status": "is_live"}""")!!.available)
        assertNull(YouTubeSearch.parse("[youtube:search] x"))
        assertNull(YouTubeSearch.parse("""VIDEO|{"id": "kanal", "title": "Ad"}"""))
    }
}
