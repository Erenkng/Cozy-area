package com.eren.muzik.player

import com.eren.muzik.player.QualityLabel.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QualityLabelTest {
    @Test
    fun `kayipsiz bicimler`() {
        assertEquals(QualityLabel("FLAC", Kind.LOSSLESS, null), QualityLabel.of("flac", 900_000, AudioQuality(44_100, 16)))
        assertEquals(QualityLabel("FLAC", Kind.HI_RES, null), QualityLabel.of("flac", null, AudioQuality(96_000, 24)))
        assertEquals(QualityLabel("WAV", Kind.HI_RES, null), QualityLabel.of("x-wav", null, AudioQuality(44_100, 24)))
    }

    @Test
    fun `dosya henuz acilmadiysa hi-res denmez`() =
        assertEquals(QualityLabel("FLAC", Kind.LOSSLESS, null), QualityLabel.of("flac", null, null))

    @Test
    fun `kayipli bicimde bit hizi yazar, yuksek ornekleme hi-res degildir`() {
        assertEquals(QualityLabel("MP3", Kind.LOSSY, 320), QualityLabel.of("mpeg", 319_999, AudioQuality(44_100, null)))
        assertEquals(QualityLabel("AAC", Kind.LOSSY, null), QualityLabel.of("mp4", null, AudioQuality(96_000, null)))
    }

    @Test
    fun `bilinmeyen tur`() {
        assertNull(QualityLabel.of(null, null, null))
        assertEquals("OPUS", QualityLabel.of("opus", null, null)?.format)
    }

    @Test
    fun `kabin adi degil icindeki sesin adi yazar`() {
        assertEquals(QualityLabel("OPUS", Kind.LOSSY, 133), QualityLabel.of("ogg", 133_000, AudioQuality(48_000, null, "opus")))
        assertEquals("OGG", QualityLabel.of("ogg", null, AudioQuality(44_100, null, "vorbis"))?.format)
        assertEquals(QualityLabel("ALAC", Kind.LOSSLESS, null), QualityLabel.of("mp4", 900_000, AudioQuality(44_100, 16, "alac")))
        assertEquals("FLAC", QualityLabel.of("flac", null, AudioQuality(44_100, 16, "raw"))?.format)
    }
}
