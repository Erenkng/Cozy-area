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

    /** Cevap arka planda değil hemen hazırlanır. */
    private fun flow() = RoomFlow(rate, 2) { it.run() }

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

    /** Müzikteki gibi pesi güçlü gürültü. */
    private fun music(random: Random, seconds: Int): DoubleArray {
        var slow = 0.0
        var mid = 0.0
        return DoubleArray(rate * seconds) { val x = random.nextDouble(-1.0, 1.0); slow += (x - slow) * 0.02; mid += (x - mid) * 0.2; slow * 0.9 + mid * 0.18 }
    }

    @Test
    fun `kapaliyken ses aynen gecer`() {
        assertTrue(flow().idle(RoomTuning()))
        assertTrue(flow().idle(RoomTuning(RoomPlace.DOME, amount = 0)))
    }

    @Test
    fun `her odada ve her yerde ses yaklasik ayni yukseklikte kalir ve tasmaz`() {
        val random = Random(4)
        val a = music(random, 3)
        val b = music(random, 3)
        for (place in places) for ((x, y) in listOf(0.5f to 0.45f, 0f to 0f, 1f to 1f)) {
            val (l, r) = run(flow(), RoomTuning(place, x, y, 100), a.size) { a[it] to b[it] }
            val change = db(sqrt((l.power(rate) * l.power(rate) + r.power(rate) * r.power(rate)) / 2), a.power())
            println("SEVIYE $place $x $y %.1f".format(change))
            assertTrue("$place $x $y: $change dB", change in -5.5..5.5)
            assertTrue(l.all { abs(it) < 1 } && r.all { abs(it) < 1 })
        }
    }

    @Test
    fun `hava tizi yutar, olculen degerlerle ayni`() {
        // ISO 9613-1'den Pyroomacoustics tablosu, 20 °C, %50-70 nem; enerji için 1/metre.
        val known = mapOf(125.0 to 0.0001, 250.0 to 0.0003, 500.0 to 0.0006, 1_000.0 to 0.0010, 2_000.0 to 0.0019, 4_000.0 to 0.0058, 8_000.0 to 0.0203)
        for ((hz, m) in known) assertTrue("$hz ${Acoustics.air(hz)}", abs(Acoustics.air(hz) - m) < 0.35 * m + 0.00005)
    }

    @Test
    fun `kafa sesi uzak kulaga gec ve bogu gonderir`() {
        // Tam yandan gelen ses iki kulağa 0,66 ms arayla varır (Woodworth, 8,75 cm).
        assertEquals(0.000656, Acoustics.delay(-1.0) - Acoustics.delay(1.0), 0.00001)
        assertEquals(0.0, Acoustics.delay(0.0), 1e-9)
        assertEquals(1.0, Acoustics.shadow(60.0, -1.0), 0.05)
        assertTrue(db(Acoustics.shadow(8_000.0, 1.0), Acoustics.shadow(8_000.0, -0.9)) > 15)
        for (i in 0..400) { val hz = 30 * Math.pow(700.0, i / 400.0); assertEquals(1.0, (0 until 9).sumOf { Acoustics.share(it, hz) }, 1e-9) }
    }

    @Test
    fun `fourier donusumu geri alinir`() {
        val random = Random(2)
        val a = FloatArray(4_096) { random.nextFloat() - 0.5f }
        val b = FloatArray(4_096) { random.nextFloat() - 0.5f }
        val re = a.copyOf()
        val im = b.copyOf()
        FloatFft(4_096).run { run(re, im); back(re, im) }
        for (i in a.indices) { assertEquals(a[i], re[i], 1e-5f); assertEquals(b[i], im[i], 1e-5f) }
    }

    @Test
    fun `gercek zamanda carpma dogrudan hesapla ayni`() {
        // Bilinen bir cevap: rastgele, 40 bin örnek; üç parça boyunun hepsi kullanılır.
        val random = Random(8)
        val response = Array(4) { FloatArray(40_000) { i -> if (random.nextInt(400) == 0) (random.nextFloat() - 0.5f) else if (i == 0) 1f else 0f } }
        // İlk parça sessizlikten açıldığı için ses biraz sonra başlar.
        val x = FloatArray(90_000) { if (it > 18_000 && random.nextInt(50) == 0) random.nextFloat() - 0.5f else 0f }
        val kernel = RoomKernelProbe.of(response)
        val line = RoomConvolver().apply { use(kernel) }
        val got = FloatArray(x.size) { line.pass(x[it], 0f); line.left }
        val spots = x.indices.filter { x[it] != 0f }
        for (n in listOf(18_900, 24_000, 40_011, 71_000, 89_999)) {
            var want = 0.0
            for (s in spots) { val lag = n - RoomConvolver.DELAY - s; if (lag in 0 until 40_000) want += x[s] * response[0][lag] }
            assertEquals("$n", want, got[n].toDouble(), 2e-3)
        }
    }

    @Test
    fun `kubbe uzun, banyo orta, araba neredeyse hic yankilanmaz`() {
        fun t(place: RoomPlace) = place.spec.decay[4]
        println("SONME " + places.joinToString(" ") { "$it=%.2f".format(t(it)) })
        assertTrue(t(RoomPlace.DOME) in 4.0..8.0)
        assertTrue(t(RoomPlace.HALL) in 1.6..2.4)
        assertTrue(t(RoomPlace.BATHROOM) in 0.6..1.5)
        assertTrue(t(RoomPlace.LIVING) in 0.3..0.6)
        assertTrue(t(RoomPlace.CAR) < 0.15)
        // Büyük yerde hava tizi yutar: ince ses kalından çabuk söner.
        assertTrue(RoomPlace.DOME.spec.decay[7] < 0.5 * RoomPlace.DOME.spec.decay[3])
    }

    @Test
    fun `uretilen yanki istenen surede soner`() {
        for (place in listOf(RoomPlace.HALL, RoomPlace.LIVING)) {
            val tail = RoomResponse(place.spec, rate).late(0)[0]
            fun level(from: Double) = (from * rate).toInt().let { at -> var sum = 0.0; for (i in at until at + rate / 25) sum += tail[i] * tail[i]; 10 * log10(sum) }
            val t = place.spec.decay[4]
            val start = place.spec.mixing + 0.03
            val slope = (level(start) - level(start + t * 0.45)) / (t * 0.45)
            assertEquals("$place", 60 / t, slope, 60 / t * 0.25)
        }
    }

    @Test
    fun `kucuk odanin rezonanslari denklemdeki yerinde, kosede guclu`() {
        val response = RoomResponse(RoomPlace.BATHROOM.spec, rate)
        // 2,8 metrelik kenar: 343 / 2 / 2,8.
        val first = response.modes.minBy { it.hz }
        assertEquals(61.25, first.hz, 0.01)
        assertEquals(1.0, abs(response.shape(first, Spot(0.0, 0.0, 0.0))), 1e-9)
        assertEquals(0.0, response.shape(first, Spot(1.1, 1.4, 1.2)), 1e-9)
        assertTrue(RoomResponse(RoomPlace.HALL.spec, rate).modes.isEmpty())
        assertTrue(places.all { RoomResponse(it.spec, rate).modes.size <= 160 })
    }

    @Test
    fun `sola gecince sol hoparlor one cikar, yaklasinca dogrudan ses artar`() {
        val response = RoomResponse(RoomPlace.LIVING.spec, rate)
        fun direct(x: Float, y: Float, speaker: Int): Double = response.early(RoomSeat(response.spec, RoomTuning(RoomPlace.LIVING, x, y)), 0)[2 * speaker].maxOf { abs(it) }.toDouble()
        assertTrue(direct(0.1f, 0.1f, 0) > direct(0.1f, 0.1f, 1) * 1.4)
        assertTrue(direct(0.5f, 0f, 0) > direct(0.5f, 1f, 0) * 1.5)
    }

    @Test
    fun `gezerken ve oda degisirken ses citlamaz`() {
        val flow = flow()
        val frame = DoubleArray(2)
        var last = 0.0
        var before = 0.0
        var jump = 0.0
        for (i in 0 until rate * 4) {
            if (i % 480 == 0) flow.idle(if (i < rate * 3) RoomTuning(RoomPlace.LIVING, (i / 4_800) / 30f, 0.3f, 100) else RoomTuning(RoomPlace.BATHROOM, amount = 100))
            val x = sin(2 * PI * 200 * i / rate) * 0.2 * 32_768
            frame[0] = x
            frame[1] = x
            flow.pass(frame)
            // İkinci fark: düzgün ses neredeyse sıfırdır, çıtlama öne çıkar.
            if (i > 2) jump = maxOf(jump, abs(frame[0] - 2 * last + before) / 32_768)
            before = last
            last = frame[0]
        }
        assertTrue("sıçrama $jump", jump < 0.004)
    }

    @Test
    fun `hizla hesaplanir`() {
        for (place in listOf(RoomPlace.DOME, RoomPlace.BATHROOM)) {
            val flow = flow()
            val tuning = RoomTuning(place, amount = 100)
            run(flow, tuning, rate * 3) { 0.1 to 0.1 }
            val start = System.nanoTime()
            run(flow, tuning, rate * 5) { 0.1 to 0.1 }
            val each = (System.nanoTime() - start) / 5e6
            println("HIZ $place saniye başına %.1f ms".format(each))
            assertTrue(each < 250)
        }
    }

    @Test
    fun `ayar yazilir ve okunur, bozugu kapalidir`() {
        val tuning = RoomTuning(RoomPlace.TUNNEL, 0.25f, 0.75f, 55)
        assertEquals(tuning, RoomTuning.restore(tuning.save()))
        for (bad in listOf(null, "", "TUNNEL;1;2", "YOK;1;2;3", "DOME;a;2;3")) assertEquals(RoomTuning(), RoomTuning.restore(bad))
    }

    @Test
    fun `rafta en cok uc oda durur, dorduncu en eskiyi cikarir`() {
        assertEquals(3, RoomShelf.restore(null).rooms.size)
        val full = RoomShelf().toggle(RoomTuning(RoomPlace.DOME))
        assertEquals(listOf(RoomPlace.CLUB, RoomPlace.HALL, RoomPlace.DOME), full.rooms.map { it.place })
        assertEquals(2, full.toggle(RoomTuning(RoomPlace.CLUB)).rooms.size)
        assertEquals(full, full.toggle(RoomTuning()))
        // Rafta duran odada gezince yeri değişir, rafta olmayan rafı değiştirmez.
        val moved = RoomTuning(RoomPlace.HALL, 0.2f, 0.9f, 60)
        assertEquals(moved, full.keep(moved).rooms[1])
        assertEquals(full, full.keep(RoomTuning(RoomPlace.CAR)))
        assertEquals(full.keep(moved), RoomShelf.restore(full.keep(moved).save()))
        assertTrue(RoomShelf.restore(RoomShelf(emptyList()).save()).rooms.isEmpty())
    }
}

/** Verilen cevabı çalmaya hazır hale getirir; [RoomMaker] ile aynı bölme. */
private object RoomKernelProbe {
    fun of(all: Array<FloatArray>) = RoomKernel(RoomTuning(RoomPlace.HALL), RoomResponse(RoomPlace.HALL.spec, 48_000), Array(RoomConvolver.LEVELS.size) { RoomMaker.cut(all, it) }, Array(3) { DoubleArray(0) }, 1.0, 0)
}
