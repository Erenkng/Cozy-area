package com.eren.muzik.player

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

class SoundSceneTest {
    private val rate = 48_000

    private fun flow(scene: SoundScene, amount: Int = 100) = SceneFlow(rate, 2).also { it.idle(SceneTuning(scene, amount)) }

    private fun SceneFlow.play(left: DoubleArray, right: DoubleArray): Pair<DoubleArray, DoubleArray> {
        val a = DoubleArray(left.size)
        val b = DoubleArray(left.size)
        val frame = DoubleArray(2)
        for (i in left.indices) {
            frame[0] = left[i]
            frame[1] = right[i]
            pass(frame)
            a[i] = frame[0]
            b[i] = frame[1]
        }
        return a to b
    }

    private fun tone(hz: Double, seconds: Double = 1.5, level: Double = 6_000.0) = DoubleArray((rate * seconds).toInt()) { level * sin(2 * PI * hz * it / rate) }

    /** Müziğe benzer: basta çok, tizde az. */
    private fun music(seconds: Double, seed: Int, level: Double): DoubleArray {
        val random = Random(seed)
        val states = DoubleArray(3)
        val raw = DoubleArray((rate * seconds).toInt()) {
            val white = random.nextDouble(-1.0, 1.0)
            states[0] = 0.99765 * states[0] + white * 0.0990460
            states[1] = 0.96300 * states[1] + white * 0.2965164
            states[2] = 0.57000 * states[2] + white * 1.0526913
            states.sum() + white * 0.1848
        }
        val scale = level / rms(raw)
        return DoubleArray(raw.size) { raw[it] * scale }
    }

    private fun rms(x: DoubleArray, from: Int = 0) = sqrt((from until x.size).sumOf { x[it] * x[it] } / (x.size - from))
    private fun db(a: Double, b: Double) = 20 * log10(a / b)

    @Test
    fun `kapaliyken ornekler aynen gecer, kaydedilen okunur`() {
        val flow = SceneFlow(rate, 2)
        assertTrue(flow.idle(SceneTuning()))
        assertTrue(flow.idle(SceneTuning(SoundScene.VINYL, 0)))
        assertFalse(flow.idle(SceneTuning(SoundScene.VINYL, 40)))
        for (scene in SoundScene.entries.drop(1)) assertEquals(SceneTuning(scene, 35), SceneTuning.restore(SceneTuning(scene, 35).save()))
        assertEquals(SceneTuning(), SceneTuning.restore("YOK;12"))
        assertEquals(SceneTuning(), SceneTuning.restore(null))
    }

    @Test
    fun `en cok iki efekt birlesir, ucuncusu ilkinin yerine gecer`() {
        var now = SceneTuning().tap(SoundScene.FAR)
        assertEquals(SceneTuning(SoundScene.FAR), now)
        now = now.with(SoundScene.FAR, 40).tap(SoundScene.TAPE)
        // Önce teyp çalar, sesi uzaktan gelir; seçilme sırası önemsiz.
        assertEquals(listOf(SoundScene.TAPE to 70, SoundScene.FAR to 40), now.heard)
        assertEquals(now, SceneTuning.restore(now.save()))
        assertEquals(listOf(SoundScene.TAPE, SoundScene.STAGE), now.tap(SoundScene.STAGE).heard.map { it.first })
        assertEquals(SceneTuning(SoundScene.TAPE), now.tap(SoundScene.FAR))
        assertEquals(SceneTuning(SoundScene.FAR, 40), now.tap(SoundScene.TAPE))
        assertFalse(now.tap(SoundScene.OFF).on)
        assertEquals(SceneTuning(SoundScene.TAPE, 10), SceneTuning.restore("TAPE;10;TAPE;20"))
        assertEquals(SceneTuning(SoundScene.FAR, 20), SceneTuning.restore("OFF;10;FAR;20"))
    }

    @Test
    fun `iki efekt birlikte de tasmaz, cok kisilmaz ve ikisi de duyulur`() {
        val left = music(4.0, 1, 5_500.0)
        val right = music(4.0, 2, 5_500.0)
        val scenes = SoundScene.entries.drop(1)
        for (i in scenes.indices) for (k in i + 1 until scenes.size) {
            val (a, b) = SceneFlow(rate, 2).also { it.idle(SceneTuning(scenes[i], 100, scenes[k], 100)) }.play(left, right)
            assertTrue("${scenes[i]} ${scenes[k]}", (a + b).all { it.isFinite() && abs(it) <= 32_768 })
            val change = db(sqrt((rms(a, rate) * rms(a, rate) + rms(b, rate) * rms(b, rate)) / 2), 5_500.0)
            assertTrue("${scenes[i]} ${scenes[k]}: $change dB", change in -8.0..5.0)
        }
        val tone = tone(5_000.0)
        fun left(tuning: SceneTuning) = rms(SceneFlow(rate, 2).also { it.idle(tuning) }.play(tone, tone).first, rate / 2)
        assertTrue(left(SceneTuning(SoundScene.TAPE, 100, SoundScene.FAR, 100)) < left(SceneTuning(SoundScene.TAPE, 100)) / 10)
    }

    @Test
    fun `her efektte ses yakin yukseklikte kalir, tasmaz ve bozulmaz`() {
        val left = music(6.0, 1, 5_500.0)
        val right = music(6.0, 2, 5_500.0)
        for (scene in SoundScene.entries.drop(1)) for (amount in listOf(30, 70, 100)) {
            val (a, b) = flow(scene, amount).play(left, right)
            assertTrue("$scene", (a + b).all { it.isFinite() && abs(it) <= 32_768 })
            val change = db(sqrt((rms(a, rate) * rms(a, rate) + rms(b, rate) * rms(b, rate)) / 2), 5_500.0)
            assertTrue("$scene $amount: $change dB", change in -5.0..3.0)
        }
        // Tavana yakın kayıtta da.
        val loud = music(3.0, 3, 11_000.0)
        for (scene in SoundScene.entries.drop(1)) flow(scene).play(loud, loud).let { (a, b) -> assertTrue("$scene", (a + b).all { abs(it) <= 32_768 }) }
    }

    @Test
    fun `efektler soyledigi gibi duyulur`() {
        fun passed(scene: SoundScene, hz: Double) = tone(hz).let { db(rms(flow(scene).play(it, it).first, rate / 2), rms(it, rate / 2)) }
        // Uzaktaki ve su altındaki seste tiz kalmaz, bas kalır.
        for (scene in listOf(SoundScene.FAR, SoundScene.WATER)) assertTrue("$scene", passed(scene, 200.0) - passed(scene, 5_000.0) > 25)
        assertTrue(passed(SoundScene.RADIO, 1_500.0) - passed(SoundScene.RADIO, 90.0) > 15)
        assertTrue(passed(SoundScene.POCKET, 2_500.0) - passed(SoundScene.POCKET, 15_000.0) > 20)
        // Radyo tek kanaldır.
        val (a, b) = flow(SoundScene.RADIO).play(tone(1_000.0), DoubleArray(rate * 3 / 2))
        assertTrue(abs(db(rms(a, rate / 2), rms(b, rate / 2))) < 0.5)
        // Sahnede şarkı susunca yankı sürer, sonra biter.
        val short = DoubleArray(rate * 4) { if (it < rate) 8_000 * sin(2 * PI * 440 * it / rate) else 0.0 }
        val tail = flow(SoundScene.STAGE).play(short, short).first
        val soon = rms(tail.copyOfRange(rate + rate / 10, rate + rate / 2))
        assertTrue("$soon", soon > 150)
        assertTrue(rms(tail.copyOfRange(rate * 7 / 2, rate * 4)) < soon / 20)
    }

    @Test
    fun `donen ses bir kulaktan otekine gecer`() {
        val music = music(11.0, 4, 5_000.0)
        val (a, b) = flow(SoundScene.ORBIT).play(music, music)
        val sides = (0 until 11).map { s -> db(rms(a.copyOfRange(s * rate, (s + 1) * rate)), rms(b.copyOfRange(s * rate, (s + 1) * rate))) }
        assertTrue("$sides", sides.max() > 4 && sides.min() < -4)
    }

    @Test
    fun `calarken degisince citlamaz`() {
        val tone = tone(200.0, 1.0, 9_000.0)
        val flow = SceneFlow(rate, 2)
        val frame = DoubleArray(2)
        var before = 0.0
        var most = 0.0
        for (i in tone.indices) {
            val wanted = if (i < rate / 3) SceneTuning() else if (i < rate * 2 / 3) SceneTuning(SoundScene.FAR, 100) else SceneTuning()
            frame[0] = tone[i]
            frame[1] = tone[i]
            if (!flow.idle(wanted)) flow.pass(frame)
            if (i > 0) most = maxOf(most, abs(frame[0] - before))
            before = frame[0]
        }
        // 200 Hz'lik tonun kendi en dik yeri 236; geçiş bunun üstüne çok çıkmaz.
        assertTrue("$most", most < 420)
        assertArrayEquals(doubleArrayOf(tone.last()), doubleArrayOf(frame[0]), 0.001)
    }

    @Test
    fun `hesap calmaktan cok hizlidir`() {
        val music = music(10.0, 5, 5_000.0)
        val flow = flow(SoundScene.STAGE)
        flow.play(music, music)
        val start = System.nanoTime()
        flow.play(music, music)
        val seconds = (System.nanoTime() - start) / 1e9
        assertTrue("$seconds", seconds < 1.5)
    }
}
