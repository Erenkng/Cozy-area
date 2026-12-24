package com.eren.muzik.player

import com.eren.muzik.core.Clock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlayTrackerTest {
    private val clock = object : Clock {
        var now = 0L
        override fun elapsedMs() = now
        override fun wallMs() = 1_000_000 + now
    }
    private val tracker = PlayTracker(clock)

    private fun listen(ms: Long, duration: Long = 200_000, completed: Boolean = false): PlayResult? {
        tracker.start(7, duration, playing = true)
        clock.now += ms
        return tracker.finish(completed)
    }

    @Test
    fun `30 saniyeden fazlasi sayilir`() {
        assertEquals(PlayResult(7, 1_000_000, 30_001, EndReason.STOPPED, counts = true), listen(30_001))
        assertEquals(false, listen(30_000)?.counts)
    }

    @Test
    fun `kisa sarkida yarisi yeter`() = assertEquals(true, listen(21_000, duration = 40_000)?.counts)

    @Test
    fun `ilk 5 saniyede gecilen atlanmistir`() {
        assertEquals(EndReason.SKIPPED, listen(4_999)?.reason)
        assertEquals(EndReason.STOPPED, listen(5_000)?.reason)
        assertEquals(EndReason.COMPLETED, listen(3_000, duration = 3_000, completed = true)?.reason)
    }

    @Test
    fun `duraklama dinleme sayilmaz`() {
        tracker.start(7, 200_000, playing = true)
        clock.now += 10_000
        tracker.setPlaying(false)
        clock.now += 600_000
        tracker.setPlaying(true)
        clock.now += 5_000
        assertEquals(15_000L, tracker.finish(false)?.listenedMs)
    }

    @Test
    fun `hic calmadiysa kayit yok`() {
        assertNull(tracker.finish(false))
        tracker.start(7, 1, playing = false)
        clock.now += 1_000
        assertNull(tracker.finish(false))
    }
}
