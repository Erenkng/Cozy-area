package com.eren.muzik.ui.components

import com.eren.muzik.ui.theme.Harmony
import com.eren.muzik.ui.theme.ReadableColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverPaletteTest {
    private val blue = 0xFF23357F.toInt()
    private val orange = 0xFFF2643D.toInt()

    @Test
    fun `renkler karismaz, kapaktakinin aynisi gelir`() {
        val pixels = IntArray(1000) { if (it % 10 < 7) blue else orange }
        assertEquals(listOf(blue, orange, blue, blue), CoverPalette.of(pixels))
    }

    @Test
    fun `tek renk yinelenir, kucuk leke sayilmaz`() {
        val pixels = IntArray(1000) { if (it < 10) orange else blue }
        assertEquals(List(4) { blue }, CoverPalette.of(pixels))
    }

    @Test
    fun `soz zemini koyu rengi degistirmez, acik rengi tonunu koruyup okunur yapar`() {
        assertEquals(blue, ReadableColor.behindLyrics(blue))
        listOf(0xFFFFB347, 0xFF7FD3C2, 0xFFF4DDDA, 0xFFFFFFFF).map { it.toInt() }.forEach { light ->
            val ground = ReadableColor.behindLyrics(light)
            assertTrue(ReadableColor.contrast(0xFFFFFFFF.toInt(), ground) >= 3.0)
            if (light != -1) assertEquals(Harmony.split(light)[0], Harmony.split(ground)[0], 4f)
        }
        assertTrue("sarı hakiye değil kehribara döner", Harmony.split(ReadableColor.behindLyrics(0xFFF7E27A.toInt()))[0] < 42f)
    }
}
