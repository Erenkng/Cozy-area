package com.eren.muzik.ui.components

import com.eren.muzik.ui.theme.ReadableColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtistHeroTest {
    private fun rgb(value: Long) = value.toInt()

    @Test
    fun `vurgu rengi zemine zit olandir ve okunur`() {
        val ground = rgb(0xFF123A52)
        val accent = accentOn(listOf(rgb(0xFF1E88B8), rgb(0xFFFF7A5A), rgb(0xFF1E6A9A), rgb(0xFF205070)), ground)
        assertTrue("mercan", (accent shr 16 and 0xFF) > (accent and 0xFF) + 60)
        assertTrue(ReadableColor.contrast(accent, ground) >= 5.0)
        // Koyu tek renkte de okunacak kadar açılır.
        assertTrue(ReadableColor.contrast(accentOn(List(4) { rgb(0xFF101418) }, rgb(0xFF0E0E11)), rgb(0xFF0E0E11)) >= 5.0)
    }

    @Test
    fun `ad kendi dilinde buyutulur`() {
        assertEquals("TROYE SIVAN", shout("Troye Sivan"))
        assertEquals("GÜLŞEN İZMİR", shout("Gülşen İzmir"))
        assertEquals("AND ONE", shout("And One"))
    }
}
