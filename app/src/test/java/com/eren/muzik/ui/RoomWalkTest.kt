package com.eren.muzik.ui

import androidx.compose.ui.geometry.Offset
import com.eren.muzik.ui.sound.RoomWalk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomWalkTest {
    private fun RoomWalk.run(seconds: Float, each: (Offset, Offset) -> Unit = { _, _ -> }): Float {
        var time = 0f
        while (time < seconds && busy) {
            val before = at
            step(1 / 120f, 1.35f)
            each(before, at)
            time += 1 / 120f
        }
        return time
    }

    @Test fun `dokunulan yere yuruyerek varir, hedefi gecmez, iz birakir ve durur`() {
        val walk = RoomWalk(Offset(0.1f, 0.1f))
        walk.go(Offset(0.9f, 0.8f))
        var arrived = 0f
        var time = 0f
        var steps = 0
        walk.run(6f) { before, now ->
            time += 1 / 120f
            assertTrue("sıçradı", (now - before).getDistance() < 0.02f)
            assertTrue("geçti", now.x < 0.905f && now.y < 0.805f)
            steps = maxOf(steps, walk.prints.size)
            if (arrived == 0f && now == walk.goal) arrived = time
        }
        assertEquals(Offset(0.9f, 0.8f), walk.at)
        assertTrue("süre $arrived", arrived in 0.7f..2f)
        assertTrue(steps > 8)
        assertFalse(walk.busy)
    }

    @Test fun `yolda yon degisince hizi kesilmez, tutulunca parmaga yetisir`() {
        val walk = RoomWalk(Offset(0f, 0.5f))
        walk.go(Offset(1f, 0.5f))
        repeat(50) { walk.step(1 / 120f, 1.35f) }
        val before = walk.at
        walk.go(Offset(0.5f, 0f))
        walk.step(1 / 120f, 1.35f)
        assertTrue("durdu", walk.at.x > before.x)
        walk.hold(Offset(0.2f, 0.9f))
        repeat(30) { walk.step(1 / 120f, 1.35f) }
        assertTrue((walk.at - Offset(0.2f, 0.9f)).getDistance() < 0.03f)
        assertTrue(walk.lift > 0.8f)
        walk.release()
        walk.run(4f)
        assertEquals(0f, walk.lift, 0.01f)
    }
}
