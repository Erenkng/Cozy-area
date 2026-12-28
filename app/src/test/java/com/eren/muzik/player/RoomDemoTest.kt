package com.eren.muzik.player

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

class RoomDemoTest {
    private val round = RoomDemoSound.LENGTH.toInt()

    /** Örnek 10 ms'lik parçalarla istenir, telefondaki gibi. */
    private fun play(seconds: Int, tuning: (Int) -> RoomTuning): ShortArray {
        val sound = RoomDemoSound(RoomFlow(RoomDemo.RATE, 2) { it.run() })
        val part = ShortArray(960)
        return ShortArray(seconds * RoomDemo.RATE * 2).also { all -> for (i in 0 until all.size / part.size) { sound.next(part, tuning(i)); part.copyInto(all, i * part.size) } }
    }

    private fun ShortArray.power(fromMs: Int, toMs: Int): Double {
        val from = fromMs * RoomDemo.RATE / 1_000 * 2
        val to = toMs * RoomDemo.RATE / 1_000 * 2
        var sum = 0.0
        for (i in from until to) sum += this[i].toDouble() * this[i]
        return sqrt(sum / (to - from))
    }

    @Test
    fun `ezgi her yerde duyulur ve tasmaz`() {
        for (place in RoomPlace.entries) {
            val sound = play(3) { RoomTuning(place, amount = 100) }
            assertTrue("$place", sound.power(0, 1_500) > 800)
            assertTrue("$place", sound.all { abs(it.toInt()) < 32_700 })
        }
    }

    @Test
    fun `yanki yerine gore uzar`() {
        val after = listOf(RoomPlace.OFF, RoomPlace.BATHROOM, RoomPlace.DOME).associateWith { place -> play(3) { RoomTuning(place, amount = 100) }.power(2_650, 2_950) }
        assertTrue("$after", after.getValue(RoomPlace.DOME) > after.getValue(RoomPlace.BATHROOM) * 3)
        assertTrue("$after", after.getValue(RoomPlace.OFF) < 80)
    }

    @Test
    fun `parmakla gezerken ve yer degisirken citlamaz`() {
        val sound = play(6) { i -> RoomTuning(if (i < 450) RoomPlace.CLUB else RoomPlace.DOME, (i % 100) / 100f, 0.5f, 100) }
        // Sessizlikte (ezginin arası) ani sıçrama olmamalı.
        var jump = 0
        for (i in (round - 9_600) * 2 until round * 2 - 2) jump = maxOf(jump, abs(sound[i + 2] - sound[i]))
        assertTrue("$jump", jump < 1_500)
    }
}
