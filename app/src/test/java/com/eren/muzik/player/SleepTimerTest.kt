package com.eren.muzik.player

import com.eren.muzik.core.Clock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SleepTimerTest {
    private val clock = object : Clock {
        var now = 0L
        override fun elapsedMs() = now
        override fun wallMs() = now
    }
    private val timer = SleepTimer(clock)

    @Test
    fun `son 30 saniyeye kadar ses tam, sonra kisilir`() {
        timer.start(1)
        assertEquals(1f, timer.volume())
        clock.now = 30_000
        assertEquals(1f, timer.volume())
        val steps = (30_000L..60_000L step 5_000).map { clock.now = it; timer.volume() }
        assertTrue(steps.zipWithNext().all { (a, b) -> b < a })
        assertEquals(0f, steps.last())
        assertEquals(0L, timer.remainingMs())
    }

    @Test
    fun `sure uzatilinca ses geri acilir`() {
        timer.start(1)
        clock.now = 55_000
        timer.extend(15)
        assertEquals(1f, timer.volume())
        assertEquals(15 * 60_000L + 5_000, timer.remainingMs())
    }

    @Test
    fun `sarki sonunda ses kisilmaz ve uzatilamaz`() {
        timer.atEndOfSong()
        timer.extend(15)
        assertEquals(SleepPlan.EndOfSong, timer.plan.value)
        assertEquals(1f, timer.volume())
        assertNull(timer.remainingMs())
    }

    @Test
    fun `ekrandaki dakika yukari yuvarlanir`() {
        assertEquals(15, SleepTimer.minutesLeft(15 * 60_000L))
        assertEquals(15, SleepTimer.minutesLeft(14 * 60_000L + 1))
        assertEquals(1, SleepTimer.minutesLeft(400))
    }
}
