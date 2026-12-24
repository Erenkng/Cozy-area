package com.eren.muzik.ui

import com.eren.muzik.ui.theme.ReadableColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** [Q23] */
class ReadableColorTest {
    private val white = 0xFFFFFFFF.toInt()

    @Test
    fun `beyaz siyah ve neon kapakta yazi okunur`() {
        val colors = listOf(0xFFFFFF, 0x000000, 0x39FF14, 0xFFFF00, 0xFF00FF, 0x00FFFF, 0xFF6A4D, 0x808080, 0x23357F)
        for (rgb in colors) {
            val background = ReadableColor.background(0xFF000000.toInt() or rgb)
            val secondary = ReadableColor.mix(background, white, ReadableColor.SECONDARY_ALPHA.toDouble())
            assertTrue("%06x".format(rgb), ReadableColor.contrast(secondary, background) >= 4.5)
            assertTrue("%06x".format(rgb), ReadableColor.contrast(white, background) >= 4.5)
        }
    }

    @Test
    fun `zaten koyu renk degismez`() = assertEquals(0xFF1F2F6B.toInt(), ReadableColor.background(0xFF1F2F6B.toInt()))
}
