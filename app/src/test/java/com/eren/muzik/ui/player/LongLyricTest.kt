package com.eren.muzik.ui.player

import org.junit.Assert.assertEquals
import org.junit.Test

class LongLyricTest {
    @Test
    fun `sigmayan satir soylendikce kayar, sonda bosluk kalmaz`() {
        assertEquals(listOf(0, 1, 2, 3, 3), (0..4).map { firstShown(it, fits = 2, lines = 5) })
        assertEquals(0, firstShown(1, fits = 3, lines = 2))
    }

    @Test
    fun `uzun satir alttaki bulaniga tasmaz, usttekine girmez`() {
        // Alan 1000: bulanık 760'ta başlar, üstteki 200'de biter.
        assertEquals("kısa satır yerinde", 0f, tallLift(200, above = 400f, end = 1_000f))
        assertEquals(140f, tallLift(500, above = 400f, end = 1_000f))
        assertEquals(200f, tallLift(900, above = 400f, end = 1_000f))
    }
}
