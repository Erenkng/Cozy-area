package com.eren.muzik.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class GlideTest {
    @Test
    fun `uzaktan da yakindan da bir saniyede yumusakca varir, hicbir karede atlamaz`() {
        listOf(6_000f, -6_000f, 300f).forEach { distance ->
            var left = distance
            var frames = 0
            var biggest = 0f
            while (left != 0f && frames < 400) {
                val step = glideStep(left, 16, 1_400f)
                biggest = maxOf(biggest, abs(step))
                assertTrue("geri dönmez", abs(left - step) <= abs(left))
                left -= step
                frames++
            }
            assertEquals(0f, left)
            assertTrue("$distance: $frames kare", frames < 110)
            assertTrue("bir karede ekranın onda birinden az", biggest <= 140f)
        }
    }
}
