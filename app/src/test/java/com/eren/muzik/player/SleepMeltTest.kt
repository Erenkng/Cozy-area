package com.eren.muzik.player

import com.eren.muzik.core.Clock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

class SleepMeltTest {
    private val rate = 48_000
    private fun run(melt: SleepMelt, seconds: Double, sound: (Double) -> Double): DoubleArray {
        val frame = DoubleArray(2)
        return DoubleArray((seconds * rate).toInt()) { i -> val x = sound(i / rate.toDouble()); frame[0] = x; frame[1] = x; if (!melt.idle) melt.pass(frame); frame[0] }
    }

    private fun rms(x: DoubleArray, from: Int) = sqrt(x.drop(from).sumOf { it * it } / (x.size - from))

    /** [hz] ne kadar duyuluyor? */
    private fun tone(x: DoubleArray, from: Int, hz: Double): Double {
        var re = 0.0; var im = 0.0
        for (i in from until x.size) { re += x[i] * cos(2 * PI * hz * i / rate); im += x[i] * sin(2 * PI * hz * i / rate) }
        return hypot(re, im) * 2 / (x.size - from)
    }

    @Test
    fun `kapaliyken ses aynen gecer, bitince yine aynen`() {
        val melt = SleepMelt(rate, 2)
        val sound = { t: Double -> 8_000 * sin(2 * PI * 440 * t) }
        assertEquals(sound(0.5), run(melt, 1.0, sound)[rate / 2], 1e-9)
        melt.depth = 1f
        run(melt, 5.0, sound)
        melt.depth = 0f
        run(melt, 4.5, sound)
        assertTrue(melt.idle)
        assertEquals(sound(0.25), run(melt, 0.5, sound)[rate / 4], 1e-9)
    }

    @Test
    fun `derinde tiz kapanir, bas kalir, perde iner`() {
        fun left(hz: Double) = SleepMelt(rate, 2).let { it.depth = 1f; val x = run(it, 9.0) { t -> 8_000 * sin(2 * PI * hz * t) }; rms(x, 6 * rate) / (8_000 / sqrt(2.0)) }
        assertTrue("${left(6_000.0)}", left(6_000.0) < 0.05)
        assertTrue("${left(110.0)}", left(110.0) in 0.4..1.4)
        val x = SleepMelt(rate, 2).let { it.depth = 1f; run(it, 9.0) { t -> 8_000 * sin(2 * PI * 200 * t) } }
        assertTrue("${tone(x, 6 * rate, 184.0)} ${tone(x, 6 * rate, 200.0)}", tone(x, 6 * rate, 184.0) > 3 * tone(x, 6 * rate, 200.0))
    }

    @Test
    fun `erirken ve geri gelirken citlamaz, tasmaz`() {
        val melt = SleepMelt(rate, 2)
        melt.depth = 1f
        val x = run(melt, 6.0) { t -> 12_000 * sin(2 * PI * 220 * t) }
        melt.depth = 0f
        val y = run(melt, 5.0) { t -> 12_000 * sin(2 * PI * 220 * t) }
        // 220 Hz'in bir örnekteki en büyük adımı 346; dikiş yeri olsa çok daha büyük sıçrardı.
        for (z in listOf(x, y)) { assertTrue("${z.maxOf { abs(it) }}", z.all { abs(it) < 24_000 }); assertTrue("${z.toList().zipWithNext { a, b -> abs(a - b) }.max()}", z.toList().zipWithNext { a, b -> abs(a - b) }.max() < 1_200) }
    }

    @Test
    fun `muzige benzeyen ses tasmaz, girenden yuksek olmaz`() {
        val dice = java.util.Random(2)
        var pink = 0.0
        // Pes ağırlıklı gürültü ve davul: tam kısık olmayan bir kayıt gibi.
        val music = DoubleArray(9 * rate) { i -> pink = 0.97 * pink + dice.nextGaussian() * 900; val k = i % (rate / 2) / rate.toDouble(); (pink + 14_000 * kotlin.math.exp(-k * 20) * sin(2 * PI * 55 * k)).coerceIn(-32_000.0, 32_000.0) }
        for (depth in listOf(0.3f, 0.6f, 1f)) {
            val x = SleepMelt(rate, 2).let { it.depth = depth; run(it, 9.0) { t -> music[(t * rate + 0.5).toInt().coerceAtMost(music.lastIndex)] } }
            assertTrue("$depth ${x.maxOf { abs(it) }}", x.all { abs(it) <= 32_768 })
            assertTrue("$depth", rms(x, 5 * rate) <= rms(music, 5 * rate) * 1.05)
        }
    }

    @Test
    fun `sayac son dakikalarda eritir, uzatinca geri cekilir`() {
        var time = 0L
        val timer = SleepTimer(object : Clock { override fun wallMs() = time; override fun elapsedMs() = time })
        timer.start(30, melts = true)
        time = 21 * 60_000L
        assertEquals(0f, timer.depth())
        assertEquals(1f, timer.volume())
        time = 26 * 60_000L
        assertTrue("${timer.depth()}", timer.depth() in 0.3f..0.5f)
        assertEquals(1f, timer.volume())
        time = 29 * 60_000L
        assertTrue(timer.depth() > 0.8f && timer.volume() < 0.4f)
        timer.extend(15)
        assertEquals(0f, timer.depth())
        assertEquals(1f, timer.volume())
        timer.start(30)
        time += 28 * 60_000L
        assertEquals(0f, timer.depth())
        assertEquals(1f, timer.volume())
        // Kısa sayaçta yarısı erir.
        assertEquals(5 * 60_000L, SleepCurve.window(10))
        timer.cancel()
        timer.tryMelt()
        time += 9_000
        assertEquals(0.9f, timer.depth(), 0.01f)
        time += 5_000
        assertEquals(0f, timer.depth())
    }
}
