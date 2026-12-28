package com.eren.muzik.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

class RoomSoundTest {
    private val rate = 48_000
    private val places = RoomPlace.entries - RoomPlace.OFF

    private fun run(flow: RoomFlow, tuning: RoomTuning, count: Int, sound: (Int) -> Pair<Double, Double>): Pair<DoubleArray, DoubleArray> {
        val left = DoubleArray(count)
        val right = DoubleArray(count)
        val frame = DoubleArray(2)
        for (i in 0 until count) {
            if (i % 480 == 0) flow.idle(tuning)
            val (l, r) = sound(i)
            frame[0] = l * 32_768
            frame[1] = r * 32_768
            flow.pass(frame)
            left[i] = frame[0] / 32_768
            right[i] = frame[1] / 32_768
        }
        return left to right
    }

    private fun DoubleArray.power(from: Int = 0, to: Int = size): Double {
        var sum = 0.0
        for (i in from until to) sum += this[i] * this[i]
        return sqrt(sum / (to - from))
    }

    private fun db(a: Double, b: Double) = 20 * log10(a / b)

    @Test
    fun `kapaliyken ses aynen gecer`() {
        assertTrue(RoomFlow(rate, 2).idle(RoomTuning()))
        assertTrue(RoomFlow(rate, 2).idle(RoomTuning(RoomPlace.DOME, amount = 0)))
    }

    @Test
    fun `her odada ve her yerde ses ayni yukseklikte kalir ve tasmaz`() {
        val random = Random(4)
        // Müzikteki gibi pesi güçlü, tizi zayıf.
        fun sound(): DoubleArray {
            var last = 0.0
            return DoubleArray(rate * 2) { last += (random.nextDouble(-1.0, 1.0) - last) * 0.12; last * 0.7 }
        }
        val noise = sound()
        val other = sound()
        for (place in places) for ((x, y) in listOf(0.5f to 0.45f, 0f to 0f, 1f to 1f)) {
            val (l, r) = run(RoomFlow(rate, 2), RoomTuning(place, x, y, 100), rate * 2) { noise[it] to other[it] }
            val change = db(sqrt((l.power(rate) * l.power(rate) + r.power(rate) * r.power(rate)) / 2), noise.power())
            assertTrue("$place $x $y: $change dB", change in -3.5..3.5)
            assertTrue(l.all { abs(it) < 1 } && r.all { abs(it) < 1 })
        }
    }

    /** Kesilen sesin 30 dB inmesi, 60'a uzatılarak. */
    private fun tail(place: RoomPlace): Double {
        val random = Random(9)
        val on = rate
        val (l, _) = run(RoomFlow(rate, 2), RoomTuning(place, 0.5f, 0.9f, 100), rate * 7) { i -> if (i < on) random.nextDouble(-0.3, 0.3).let { it to it } else 0.0 to 0.0 }
        val window = rate / 50
        val levels = (on / window until l.size / window).map { db(l.power(it * window, (it + 1) * window) + 1e-9, 1.0) }
        val top = levels.first()
        val from = levels.indexOfFirst { it < top - 5 }
        val to = levels.indexOfFirst { it < top - 35 }
        return (to - from) * window * 2.0 / rate
    }

    @Test
    fun `kubbe uzun, banyo kisa, araba neredeyse hic yankilanmaz`() {
        val dome = tail(RoomPlace.DOME)
        val bath = tail(RoomPlace.BATHROOM)
        val car = tail(RoomPlace.CAR)
        println("SONME kubbe %.2f banyo %.2f araba %.2f tunel %.2f salon %.2f".format(dome, bath, car, tail(RoomPlace.TUNNEL), tail(RoomPlace.LIVING)))
        assertTrue(dome > 2.5)
        assertTrue(bath in 0.4..1.3)
        assertTrue(car < 0.3)
    }

    @Test
    fun `sola gecince sol hoparlor one cikar`() {
        fun share(x: Float): Double {
            val paths = RoomPaths.of(RoomTuning(RoomPlace.LIVING, x, 0.1f), rate).filter { !it.bounced }
            return paths.filter { it.speaker == 0 }.sumOf { it.gain } / paths.sumOf { it.gain }
        }
        assertTrue(share(0.1f) > 0.55)
        assertTrue(share(0.9f) < 0.45)
        assertEquals(0.5, share(0.5f), 0.01)
    }

    @Test
    fun `arkaya gidince dogrudan ses kisilir, yansima one cikar`() {
        fun direct(y: Float): Double {
            val paths = RoomPaths.of(RoomTuning(RoomPlace.HALL, 0.5f, y), rate)
            return paths.filter { !it.bounced }.sumOf { it.gain } / paths.sumOf { it.gain }
        }
        assertTrue(direct(0f) > direct(0.5f) && direct(0.5f) > direct(1f))
    }

    @Test
    fun `gezerken ve oda degisirken ses citlamaz`() {
        val flow = RoomFlow(rate, 2)
        val frame = DoubleArray(2)
        var last = 0.0
        var jump = 0.0
        for (i in 0 until rate * 4) {
            if (i % 480 == 0) flow.idle(if (i < rate * 3) RoomTuning(RoomPlace.LIVING, (i / (rate * 3f)), 0.3f, 100) else RoomTuning(RoomPlace.BATHROOM, amount = 100))
            val x = sin(2 * PI * 200 * i / rate) * 0.3 * 32_768
            frame[0] = x
            frame[1] = x
            flow.pass(frame)
            if (i > 0) jump = maxOf(jump, abs(frame[0] - last) / 32_768)
            last = frame[0]
        }
        // 200 Hz'lik sesin kendi eğimi en çok 0,008'dir.
        assertTrue("sıçrama $jump", jump < 0.03)
    }

    @Test
    fun `bir saniyelik ses hizla hesaplanir`() {
        val flow = RoomFlow(rate, 2)
        val tuning = RoomTuning(RoomPlace.STADIUM, amount = 100)
        run(flow, tuning, rate * 2) { 0.1 to 0.1 }
        val start = System.nanoTime()
        run(flow, tuning, rate * 5) { 0.1 to 0.1 }
        val each = (System.nanoTime() - start) / 5e6
        println("HIZ saniye başına %.1f ms".format(each))
        assertTrue(each < 250)
    }

    @Test
    fun `ayar yazilir ve okunur, bozugu kapalidir`() {
        val tuning = RoomTuning(RoomPlace.TUNNEL, 0.25f, 0.75f, 55)
        assertEquals(tuning, RoomTuning.restore(tuning.save()))
        for (bad in listOf(null, "", "TUNNEL;1;2", "YOK;1;2;3", "DOME;a;2;3")) assertEquals(RoomTuning(), RoomTuning.restore(bad))
    }
}
