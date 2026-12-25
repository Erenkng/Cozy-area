package com.eren.muzik.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoInfoTest {
    @Test
    fun `youtube muzik bilgisi varsa o kullanilir`() {
        val info = VideoInfo.of("""{"title":"Kum Saati - Pencere (Official Video)","track":"Pencere","artist":"Kum Saati","album":"Cam","release_year":2020,"duration":201.5,"channel":"K"}""", "x", null)
        assertEquals(VideoInfo("Kum Saati - Pencere (Official Video)", "K", "Pencere", "Kum Saati", "Cam", 2020, 201_500), info)
    }

    @Test
    fun `yoksa addan ayrilir, bilgi okunamazsa eldeki adla yetinilir`() {
        val info = VideoInfo.of("""{"title":"Kum Saati - Pencere (Official Video)","channel":"Bir Plak"}""", "x", null)
        assertEquals("Pencere" to "Kum Saati", info.title to info.artist)
        assertEquals("Ad" to "Defne Ay", VideoInfo.of("bozuk", "Ad", "Defne Ay - Topic").let { it.title to it.artist })
    }

    @Test
    fun `dosya adi guvenli, emoji ortadan bolunmez`() {
        fun name(title: String) = VideoInfo("", null, title, null, null, null, null).fileName()
        assertEquals("AC DC Çığlık Ne", name("AC/DC: Çığlık? \"Ne\"."))
        assertEquals("Adsız", name("???"))
        val long = name("🎵ş".repeat(100))
        assertTrue(long.encodeToByteArray().size <= 180)
        assertTrue(long.replace("🎵", "").replace("ş", "").isEmpty())
    }
}
