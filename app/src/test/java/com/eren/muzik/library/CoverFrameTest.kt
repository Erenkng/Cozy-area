package com.eren.muzik.library

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverFrameTest {
    private fun image(frame: Int, noise: Int = 0) = IntArray(100 * 100) { i ->
        val x = i % 100
        val y = i / 100
        if (x < frame || y < frame || x >= 100 - frame || y >= 100 - frame) 0xFF203040.toInt() + (i % (noise + 1)) else 0xFF000000.toInt() or (i * 7919 and 0xFFFFFF)
    }

    @Test
    fun `cerceveli resim bulunur, dolu ve duz kapak cerceveli sayilmaz`() {
        assertTrue(CoverFrame.isFramed(image(20), 100, 100))
        assertTrue("sıkıştırma gürültüsü", CoverFrame.isFramed(image(20, noise = 6), 100, 100))
        assertFalse(CoverFrame.isFramed(image(0), 100, 100))
        assertFalse("ince kenarlık", CoverFrame.isFramed(image(3), 100, 100))
        assertFalse("tek renk kapak", CoverFrame.isFramed(image(50), 100, 100))
    }
}
