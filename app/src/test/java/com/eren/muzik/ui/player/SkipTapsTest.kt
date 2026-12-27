package com.eren.muzik.ui.player

import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SkipTapsTest {
    private val left = Offset(10f, 10f)
    private val right = Offset(300f, 10f)

    private object Frames : MonotonicFrameClock {
        override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R {
            delay(4)
            return onFrame(System.nanoTime())
        }
    }

    /** Sistem animasyonları kapalı telefon. */
    private object Still : MotionDurationScale {
        override val scaleFactor = 0f
    }

    private fun taps(action: suspend (SkipTaps) -> Unit) = runBlocking {
        withContext(Frames + Still) {
            action(SkipTaps(this) { false })
            coroutineContext.cancelChildren()
        }
    }

    @Test
    fun `tek dokunus atlamaz, cift dokunus atlar, surdurunce toplanir`() = taps { taps ->
        assertEquals(0, taps.tap(right, true, 1_000, 10))
        assertEquals(1, taps.tap(right, true, 1_200, 10))
        assertEquals(1, taps.tap(right, true, 1_700, 10))
        assertEquals(20, taps.total)
        // Öteki yana ilk dokunuş atlamaz.
        assertEquals(0, taps.tap(left, false, 1_900, 10))
        assertEquals(-1, taps.tap(left, false, 2_100, 10))
        assertEquals(10, taps.total)
        assertEquals(0, taps.tap(left, false, 9_000, 10))
    }

    @Test
    fun `sistem animasyonlari kapaliyken de sure ekranda okunur`() = taps { taps ->
        taps.tap(right, true, 1_000, 10)
        taps.tap(right, true, 1_100, 10)
        delay(300)
        assertEquals(1f, taps.shown.value)
        delay(900)
        assertEquals(0f, taps.shown.value)
        assertTrue(taps.total > 0)
    }
}
