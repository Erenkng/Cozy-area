package com.eren.muzik.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SwipeOffsetTest {
    @Test
    fun `esige kadar parmakla gider, sonra agirlasir, iki yon ayni`() {
        assertEquals(100f, swipeOffset(100f, 1000f))
        assertEquals(250f, swipeOffset(250f, 1000f))
        val far = swipeOffset(600f, 1000f)
        assertTrue(far > 250f && far < 400f)
        assertEquals(-far, swipeOffset(-600f, 1000f))
    }

    @Test
    fun `yaylanirken tutulan satir sicramaz ama kendiliginden is yapmaz`() {
        assertEquals(60f, swipeOffset(swipeDragged(60f, 400f), 400f), 0.01f)
        assertEquals(-60f, swipeOffset(swipeDragged(-60f, 400f), 400f), 0.01f)
        assertTrue(swipeDragged(180f, 400f) < 400f * SWIPE_AT)
    }
}
