package com.eren.muzik.net

import com.eren.muzik.data.OnlineQuality
import com.eren.muzik.youtube.Thumbnails
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DataSaverTest {
    @Test
    fun `her derece oncekinden az veri harcar`() {
        val all = DataSaver.entries
        assertEquals("kapalı ve dört derece", 5, all.size)
        all.zipWithNext().forEach { (less, more) ->
            assertTrue("$more", more.coverSide <= less.coverSide && more.shelfSide < less.shelfSide)
            for (chosen in OnlineQuality.entries) assertTrue(more.quality(chosen) >= less.quality(chosen))
            assertTrue(less.fillsGaps || !more.fillsGaps)
            assertTrue(less.readsAhead || !more.readsAhead)
            assertTrue(less.findsNew || !more.findsNew)
            assertTrue(!less.downloadsWait || more.downloadsWait)
        }
        // Tasarruf seçilen kaliteyi yükseltmez.
        assertEquals(OnlineQuality.LOW, DataSaver.LIGHT.quality(OnlineQuality.LOW))
        assertEquals(OnlineQuality.NORMAL, DataSaver.MEDIUM.quality(OnlineQuality.HIGH))
        assertEquals(DataSaver.OFF, DataSaver.of("yok"))
    }

    @Test
    fun `kapak adresi istenen boya cevrilir`() {
        val deezer = "https://cdn-images.dzcdn.net/images/cover/abc123/250x250-000000-80-0-0.jpg"
        assertEquals("https://cdn-images.dzcdn.net/images/cover/abc123/1400x1400-000000-95-0-0.jpg", CoverSize.of(deezer, 1_400))
        assertEquals("https://cdn-images.dzcdn.net/images/cover/abc123/500x500-000000-85-0-0.jpg", CoverSize.of(deezer, 500))
        val apple = "https://is1-ssl.mzstatic.com/image/thumb/Music/x/y.jpg/100x100bb.jpg"
        assertEquals("https://is1-ssl.mzstatic.com/image/thumb/Music/x/y.jpg/1400x1400bb.jpg", CoverSize.of(apple, 1_400))
        val video = "https://i.ytimg.com/vi/abc/hq720.jpg"
        assertEquals(video, CoverSize.of(video, 500))
        assertEquals(listOf(video), CoverSize.tries(video, 500))
        assertEquals(listOf(CoverSize.of(deezer, 500), deezer), CoverSize.tries(deezer, 500))
        // Başka sitenin benzeyen adresine dokunulmaz.
        assertFalse(CoverSize.of("https://ornek.com/250x250-000000-80-0-0.jpg", 500).contains("500"))
    }

    @Test
    fun `raf resmi dereceye gore iner, buyugu varsa yeniden inmez`() {
        val small = "https://cdn-images.dzcdn.net/images/cover/abc123/250x250-000000-80-0-0.jpg"
        val large = "https://cdn-images.dzcdn.net/images/cover/abc123/1000x1000-000000-80-0-0.jpg"
        assertEquals(500, Thumbnails.wanted(small, DataSaver.OFF))
        assertEquals(1_000, Thumbnails.wanted(large, DataSaver.OFF))
        assertEquals(0, Thumbnails.wanted(large, DataSaver.MOST))
        assertEquals(500, Thumbnails.wanted("https://i.ytimg.com/vi/abc/hq720.jpg", DataSaver.OFF))
        for (saver in DataSaver.entries) for (url in listOf(small, large)) Thumbnails.wanted(url, saver).let { assertTrue(it == 0 || it in Thumbnails.SIDES) }
        assertEquals(Thumbnails.SIDES.sortedDescending(), Thumbnails.SIDES)
    }
}
