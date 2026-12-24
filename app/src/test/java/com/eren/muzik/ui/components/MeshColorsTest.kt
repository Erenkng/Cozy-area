package com.eren.muzik.ui.components

import com.eren.muzik.ui.theme.ReadableColor
import org.junit.Assert.assertTrue
import org.junit.Test

class MeshColorsTest {
    private val white = 0xFFFFFFFF.toInt()

    private fun cover(corners: List<Int>) = IntArray(16 * 16) { i -> corners[(if (i / 16 < 8) 0 else 2) + (if (i % 16 < 8) 0 else 1)] }

    @Test
    fun `her kapakta yazi okunur`() {
        val covers = listOf(
            List(4) { white }, List(4) { 0xFF000000.toInt() },
            listOf(0xFFFFEE00, 0xFF00FFCC, 0xFFFF66AA, 0xFFFFFFFF).map { it.toInt() },
        )
        covers.forEach { cover ->
            MeshColors.of(cover(cover), 16, 16).forEach { color ->
                val quiet = ReadableColor.mix(color, white, ReadableColor.SECONDARY_ALPHA.toDouble())
                assertTrue(ReadableColor.contrast(quiet, color) >= 4.5)
            }
        }
    }

    @Test
    fun `her kose kendi rengini verir, gri renge canlisi baskin gelir`() {
        val (red, green, blue, mixed) = MeshColors.vivid(
            cover(listOf(0xFFCC2020, 0xFF20CC20, 0xFF2020CC, 0xFF808080).map { it.toInt() }).also { pixels ->
                // Son köşenin dörtte biri mor.
                for (y in 8 until 12) for (x in 8 until 12) pixels[y * 16 + x] = 0xFFB030D0.toInt()
            },
            16, 16,
        )
        fun Int.channel(shift: Int) = this shr shift and 0xFF
        assertTrue(red.channel(16) > 2 * red.channel(8))
        assertTrue(green.channel(8) > 2 * green.channel(16))
        assertTrue(blue.channel(0) > 2 * blue.channel(8))
        assertTrue("mor grinin içinde kaybolmaz", mixed.channel(0) > mixed.channel(8) * 5 / 4)
    }
}
