package com.eren.muzik.ui.tablet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OpeningTest {
    @Test
    fun `acilis eli izler, el durunca yerine oturur`() {
        val pace = HingePace(70f)
        pace.turn(70f, 0)
        pace.turn(95f, 40)
        val early = pace.target(41)
        pace.turn(120f, 90)
        val half = pace.target(91)
        assertTrue("$early $half", early in 0.15f..0.4f && half in 0.4f..0.65f)
        // El geri dönerse açılış da geri gelir.
        pace.turn(110f, 130)
        assertTrue(pace.target(131) < half)
        assertEquals(1f, pace.target(130 + HingePace.REST_MS + 1))
    }

    @Test
    fun `acikken azicik oynatmak kapatmaz, kapatmak geri oynatir`() {
        val pace = HingePace(70f)
        pace.turn(100f, 10)
        pace.turn(135f, 20)
        pace.turn(172f, 30)
        pace.target(1_000)
        pace.turn(163f, 1_010)
        assertEquals(1f, pace.target(1_011))
        pace.turn(140f, 1_040)
        val some = pace.target(1_041)
        pace.turn(105f, 1_080)
        val more = pace.target(1_081)
        assertTrue("$some $more", some in 0.6f..0.95f && more < some)
        // Kitap gibi yarı açık tutulunca düzen yine tamdır.
        assertEquals(1f, pace.target(1_500))
    }

    @Test
    fun `kaba menteseye guvenilmez`() {
        val pace = HingePace(0f)
        pace.turn(90f, 10)
        assertTrue(pace.coarse)
        assertEquals(1f, pace.target(11))
    }

    @Test
    fun `yay hedefi hic gecmez ve titremez`() {
        for (frame in listOf(1 / 120f, 1 / 60f, 1 / 20f)) {
            val follow = Follow(0f)
            var last = 0f
            repeat((1.2f / frame).toInt()) {
                val now = follow.step(1f, frame)
                assertTrue("$last $now", now >= last && now <= 1f)
                last = now
            }
            assertTrue("$last", last > 0.995f)
        }
    }

    @Test
    fun `duzen adindan bulunur`() {
        assertEquals(LargeLook.RULER, LargeLook.of("RULER"))
        assertEquals(null, LargeLook.of(null))
        assertEquals(null, LargeLook.of("YOK"))
    }
}
