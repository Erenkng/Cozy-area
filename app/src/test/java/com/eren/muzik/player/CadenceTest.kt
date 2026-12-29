package com.eren.muzik.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CadenceTest {
    @Test
    fun `adim hizi bulunur, durunca unutulur`() {
        val cadence = Cadence()
        var at = 0L
        var pace: Int? = null
        // Dakikada 160 adım; biri kaçtı.
        repeat(30) { i -> at += 375; if (i != 12) pace = cadence.step(at) }
        assertEquals(160, pace)
        assertEquals("sırası bozuk adım sayılmaz", 160, cadence.step(at - 100))
        assertNull(cadence.pace(at + 4_000))
        repeat(9) { at += 340; pace = cadence.step(at + 20_000) }
        assertNull("birkaç adım yetmez", pace)
        repeat(20) { at += 340; pace = cadence.step(at + 20_000) }
        assertEquals(176, pace)
    }

    @Test
    fun `yurumeyen telefonun sarsintisi kosu sanilmaz`() {
        val cadence = Cadence()
        var pace: Int? = null
        repeat(20) { pace = cadence.step(it * 900L) }
        assertNull(pace)
    }
}
