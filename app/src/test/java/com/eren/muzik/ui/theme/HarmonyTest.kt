package com.eren.muzik.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class HarmonyTest {
    private fun colors(vararg values: Long) = values.map { it.toInt() }
    private fun hue(color: Int) = Harmony.split(color)[0]
    private fun apart(a: Float, b: Float) = abs(((a - b + 540f) % 360f) - 180f)

    @Test
    fun `gokkusagi tek aileye iner, baskin renk degismez`() {
        val mixed = colors(0xFF24357A, 0xFFF7A23B, 0xFF7FD3C2, 0xFFD81E63)
        val result = Harmony.of(mixed)
        val strongest = mixed.maxBy { Harmony.split(it).let { (_, saturation, value) -> saturation * value } }
        val base = hue(strongest)
        result.forEach { assertTrue("${hue(it)}", apart(hue(it), base) <= 40f) }
        assertTrue(apart(hue(result[mixed.indexOf(strongest)]), base) < 2f)
        mixed.zip(result).forEach { (a, b) -> assertEquals("parlaklık aynı", Harmony.split(a)[2], Harmony.split(b)[2], 0.01f) }
    }

    @Test
    fun `yakin renkler ve gri kapak oldugu gibi kalir`() {
        val green = colors(0xFFB9D084, 0xFF6FBF8A, 0xFF8FC47A, 0xFF3A6B4E)
        Harmony.of(green).zip(green).forEach { (a, b) -> assertTrue(apart(hue(a), hue(b)) < 40f) }
        val gray = colors(0xFF101010, 0xFF808080, 0xFFF0F0F0, 0xFF404040)
        assertEquals(gray, Harmony.of(gray))
    }
}
