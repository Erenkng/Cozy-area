package com.eren.muzik.player

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

class RoomDemoTest {
    private fun ShortArray.power(fromMs: Int, toMs: Int): Double {
        val from = fromMs * RoomDemo.RATE / 1_000 * 2
        val to = toMs * RoomDemo.RATE / 1_000 * 2
        var sum = 0.0
        for (i in from until to) sum += this[i].toDouble() * this[i]
        return sqrt(sum / (to - from))
    }

    @Test
    fun `ornekler duyulur, tasmaz ve sessiz biter`() {
        for (place in RoomDemo.PLACES) {
            val sound = RoomDemo.render(place)
            assertEquals((RoomDemo.RATE * RoomDemo.LENGTH_MS / 1_000 * 2).toInt(), sound.size)
            assertTrue("$place", sound.power(0, 1_500) > 800)
            assertTrue("$place", sound.all { abs(it.toInt()) < 32_700 })
            assertTrue("$place", sound.takeLast(200).all { abs(it.toInt()) < 40 })
        }
    }

    @Test
    fun `yanki yerine gore uzar`() {
        val after = RoomDemo.PLACES.associateWith { RoomDemo.render(it).power(2_600, 3_000) }
        assertTrue("$after", after.getValue(RoomPlace.DOME) > after.getValue(RoomPlace.BATHROOM) * 3)
        assertTrue(after.getValue(RoomPlace.OFF) < 60)
    }

    @Test
    fun `her seferinde ayni ses`() = assertArrayEquals(RoomDemo.render(RoomPlace.CLUB), RoomDemo.render(RoomPlace.CLUB))
}
