package com.eren.muzik.mix

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScoutTest {
    private val rate = Pcm.RATE

    /** [sings] saniyelerinde söylenen, bölümleri 16 saniyede bir değişen şarkı parçası. */
    private fun heard(shape: SongShape, from: Double, to: Double, sings: (Double) -> Boolean, level: (Double) -> Double = { -14.0 }): Heard {
        val size = ((to - from) * Ear.RATE).toInt()
        fun at(i: Int) = from + i / Ear.RATE.toDouble()
        val part = { i: Int -> (at(i) / 16).toInt() % 2 }
        return Heard(
            shape,
            Ear(DoubleArray(size) { if (sings(at(it))) 0.9 else 0.05 }, DoubleArray(size) { level(at(it)) }, DoubleArray(size) { 0.7 }, Array(size) { i -> DoubleArray(4) { part(i) * 1.0 } }, Array(size) { DoubleArray(12) { 1 / 12.0 } }),
            from,
        )
    }

    private fun shape(period: Double = 0.5, key: Int? = 0, trust: Double = 0.95, bar: Double = 0.95) =
        SongShape(0.0, 200.0, 0.0, 200.0, BeatGrid(0.0, period, trust, bar), BeatGrid(0.0, period, trust, bar), key)

    private fun plan(a: Heard, b: Heard, turn: Int = 1) = Scout.plan(a, b, turn, together = true)!!

    @Test
    fun `iki kisi ayni anda soylemez`() {
        // Giden 184'e, gelen 12'den sonra söylüyor: araya sığan yer var.
        val a = heard(shape(), 152.0, 200.0, { it < 184 })
        val b = heard(shape(), 0.0, 56.0, { it > 12 })
        val plan = plan(a, b)
        assertTrue(plan.beats >= 16)
        val middle = plan.from + plan.length / 2
        assertTrue("$plan", (0 until 8).all { i -> val t = plan.length * i / 8; minOf(a.voice(plan.from + t, plan.from + t + 1), b.voice(plan.cue + t, plan.cue + t + 1)) < 0.5 || plan.clash })
        assertEquals("ölçü başında", 0.0, abs((middle / 2) - Math.round(middle / 2)), 0.01)
        // Her yerde söylüyorlarsa ezgiler takas edilir ya da kesilir.
        val crowded = plan(heard(shape(), 152.0, 200.0, { true }), heard(shape(), 0.0, 56.0, { true }))
        assertTrue("$crowded", crowded.clash || crowded.style.cuts)
    }

    @Test
    fun `ton catisinca ezgiler ust uste binmez, tempo uzaksa kesilir`() {
        val b = { key: Int, period: Double -> heard(shape(period, key), 0.0, 56.0, { false }) }
        val a = heard(shape(), 152.0, 200.0, { false })
        assertFalse(plan(a, b(0, 0.52)).clash)
        assertTrue(plan(a, b(6, 0.52)).clash)
        assertTrue(plan(a, b(0, 0.62)).style.cuts)
        assertEquals("vuruşu belirsiz", MixStyle.FADE, plan(heard(shape(trust = 0.3), 152.0, 200.0, { false }), b(0, 0.5)).style)
        assertEquals("davul oynuyorsa üst üste binmez", 0, Scout.plan(a, b(0, 0.5), 1, together = false)!!.beats)
    }

    @Test
    fun `bir arada calma ancak cok uyan ve sirayla soyleyen sarkilarda`() {
        // Giden 176'ya dek söylüyor, gelen 16'dan sonra: gelenin sözü gidenin davulunda duyulur.
        val a = heard(shape(), 152.0, 200.0, { it < 172 })
        val b = { period: Double, key: Int? -> heard(shape(period, key), 0.0, 76.0, { it > 8 }) }
        val plan = Scout.mash(a, b(0.51, 0))!!
        assertEquals(MixStyle.MASH, plan.style)
        assertTrue("$plan", plan.beats >= 32 && plan.length in 14.0..27.0 && plan.swap in 16.0..32.0)
        assertTrue(plan.from + plan.beats * plan.periodA <= 200.05)
        assertEquals("hız uzak", null, Scout.mash(a, b(0.56, 0)))
        assertEquals("ton uzak", null, Scout.mash(a, b(0.51, 6)))
        assertEquals("ton belirsiz", null, Scout.mash(a, b(0.51, null)))
        assertEquals("ikisi birden söylüyor", null, Scout.mash(heard(shape(), 152.0, 200.0, { true }), heard(shape(), 0.0, 76.0, { true })))
        assertEquals("kimse söylemiyor", null, Scout.mash(heard(shape(), 152.0, 200.0, { false }), heard(shape(), 0.0, 76.0, { false })))
        assertEquals("ölçü başı belirsiz", null, Scout.mash(heard(shape(bar = 0.5), 152.0, 200.0, { it < 172 }), b(0.51, 0)))
        // Elle düzenlenince yeri kaymaz.
        assertEquals(plan.from + plan.swap * plan.periodA, MixHand.of(plan).leave, 1e-9)
    }

    @Test
    fun `gelende bosluk varken giden cekilmez, sarkidan cok calinmaz`() {
        // Gelen 20-24 arası susuyor, sonra patlıyor.
        val b = heard(shape(), 0.0, 56.0, { false }, { if (it in 20.0..24.0) -45.0 else -14.0 })
        val plan = plan(heard(shape(), 152.0, 200.0, { false }), b)
        val swap = plan.cue + plan.beats / 2 * plan.periodB
        assertTrue("$plan", swap >= 23.9 || plan.join <= 20.1)
        assertTrue("sondan en çok yirmi saniye", plan.from + plan.length / 2 > 180)
        assertTrue("boşluğun hemen ardından, daha ileri değil: ${plan.cue}", plan.cue < 30)
    }

    @Test
    fun `uyan yer ilerideyse oradan girilir, sebep yoksa bastan`() {
        val a = heard(shape(), 152.0, 200.0, { it < 184 })
        // Gelen kırk dört saniye fısıldıyor, asıl orada başlıyor.
        val far = Scout.plan(a, heard(shape(), 0.0, 76.0, { false }, { if (it < 44) -34.0 else -14.0 }), 1, together = true)!!
        val enters = if (far.beats > 0) far.cue + far.beats / 2 * far.periodB else far.cue
        assertTrue("$enters", enters in 40.0..58.0)
        val plain = Scout.plan(heard(shape(), 152.0, 200.0, { false }), heard(shape(), 0.0, 76.0, { false }), 1, together = true)!!
        assertTrue("${plain.cue}", plain.cue < 20)
    }

    @Test
    fun `hiz degisir ton degismez, hiz ayniyken ses aynidir`() {
        val size = rate * 6
        // Sol 440, sağ 660 hertz; saniyede iki vuruş.
        fun hit(n: Int) = (n % (rate / 2)).let { if (it < 600) 0.4 * sin(it * 0.9) * (1 - it / 600.0) else 0.0 }
        val song = Sound(FloatArray(size) { (0.3 * sin(2 * PI * 440 * it / rate) + hit(it)).toFloat() }, FloatArray(size) { (0.3 * sin(2 * PI * 660 * it / rate) + hit(it)).toFloat() })
        val layers = Layers.of(song)
        assertTrue("katların toplamı şarkıdır", (5_000 until size - 5_000).all { abs(layers.tune.left[it] + layers.hits.left[it] - song.left[it]) < 1e-5 })
        for (back in listOf(false, true)) {
            val same = if (back) Stretch.runBack(layers, size) { it.toDouble() } else Stretch.run(layers, size) { it.toDouble() }
            assertTrue((5_000 until size - 5_000).all { abs(same.tune.left[it] + same.hits.left[it] - song.left[it]) < 1e-4 })
        }
        val slow = Stretch.run(layers, (size / 0.92).toInt()) { it * 0.92 }
        fun power(of: FloatArray, hz: Double): Double {
            var c = 0.0
            var s = 0.0
            for (n in rate until 4 * rate) { c += of[n] * sin(2 * PI * hz * n / rate + PI / 2); s += of[n] * sin(2 * PI * hz * n / rate) }
            return sqrt(c * c + s * s) / (3 * rate) * 2
        }
        assertTrue("la yerinde: ${power(slow.tune.left, 440.0)}", power(slow.tune.left, 440.0) > 0.25)
        assertTrue("hızla birlikte peslemez", power(slow.tune.left, 440 * 0.92) < 0.02)
        assertTrue("sağ sola karışmaz", power(slow.tune.left, 660.0) < 0.01 && power(slow.tune.right, 660.0) > 0.25)
    }

    @Test
    fun `davullar ses ustunde oturtulur, oynayan davul fark edilir`() {
        fun song(offset: Double, sway: Double = 0.0) = Pcm(ShortArray(rate * 20 * 2).also { out ->
            for (k in 0 until 38) {
                val at = ((0.1 + offset + k * 0.5 + (if (k >= 17) sway else 0.0)) * rate).toInt()
                for (i in 0 until 2_000) if (at + i < rate * 20) { val v = (12_000 * sin(i * 0.35) * (1 - i / 2_000.0)).toInt().toShort(); out[2 * (at + i)] = v; out[2 * (at + i) + 1] = v }
            }
        }, 0)
        val plan = MixPlan(0.6, 0.6, 32, 0.5, 0.5)
        assertEquals(0.02, Align.of(plan, song(0.0), song(0.02)).cue - 0.6, 0.004)
        assertEquals(0.0, Align.of(plan, song(0.0), song(0.0)).cue - 0.6, 0.003)
        assertTrue(Align.drift(plan, song(0.0), song(0.0)) < 0.008)
        assertTrue(Align.drift(plan, song(0.0, sway = 0.05), song(0.0)) > 0.035)
    }

    @Test
    fun `dj sarkilari uyan siraya dizer, ilkini oynatmaz`() {
        fun song(bpm: Double, key: Int) = shape(60 / bpm, key)
        val shapes = mapOf(1L to song(120.0, 0), 2L to song(90.0, 6), 3L to song(122.0, 7), 4L to song(92.0, 6))
        assertEquals(listOf(1L, 3L, 2L, 4L), MixOrder.arrange(listOf(1, 2, 3, 4), shapes))
        assertEquals("ölçülmemişse sıra durur", listOf(5L, 6L, 7L), MixOrder.arrange(listOf(5, 6, 7), shapes))
        assertTrue(MixOrder.apart(song(150.0, 0), song(75.0, 0)) < 0.01)
    }
}
