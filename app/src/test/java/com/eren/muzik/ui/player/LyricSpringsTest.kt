package com.eren.muzik.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class LyricSpringsTest {
    private val springs = LyricSprings(20)

    /** Ekranda görünen yer: listenin yeri + yayın farkı. Bir karedeki en büyük adımı verir. */
    private fun play(everyMs: Long, lines: Int, px: Float = 160f): Pair<Float, Float> {
        var now = 1_000L
        var scrolled = 0f
        var active = 0
        var biggest = 0f
        val before = FloatArray(20)
        springs.advance(now)
        while (now < 1_000 + everyMs * lines + 3_000) {
            now += 16
            if (active < lines && now >= 1_000 + everyMs * (active + 1)) {
                active++
                scrolled += px
                springs.move(px, active, everyMs, now)
            }
            springs.advance(now)
            for (row in 0 until 20) {
                val seen = springs.offset(row) - scrolled
                biggest = maxOf(biggest, abs(seen - before[row]))
                before[row] = seen
            }
        }
        return biggest to springs.offset(5)
    }

    @Test
    fun `hizli gelen satirlarda hicbir satir sicramaz ve sonunda yerine oturur`() {
        listOf(3_000L, 900L, 350L, 150L).forEach { every ->
            val (biggest, rest) = LyricSpringsTest().play(every, lines = 8)
            // Yolun tamamını tek karede geçmek sıçramadır.
            assertTrue("$every ms: bir karede $biggest px", biggest < 45f)
            assertEquals("$every ms", 0f, rest, 0.5f)
        }
    }

    @Test
    fun `alttaki satir biraz gec kalkar`() {
        springs.advance(0)
        springs.move(160f, 1, 3_000, 0)
        (1..8).forEach { springs.advance(it * 16L) }
        assertTrue(springs.offset(5) > springs.offset(1) + 10)
    }

    @Test
    fun `uzaga atlayinca hepsi yerindedir`() {
        springs.advance(0)
        springs.move(160f, 1, 3_000, 0)
        springs.jump()
        assertEquals(0f, springs.offset(3))
        assertTrue(springs.settled)
    }
}
