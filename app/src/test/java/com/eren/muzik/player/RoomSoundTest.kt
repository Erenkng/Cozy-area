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
    fun `olculen bas sesi uzak kulaga gec ve bogu gonderir`() {
        val head = Head.at(rate)
        val left = head.nearest(-1.0, 0.0, 0.0)
        val right = head.nearest(1.0, 0.0, 0.0)
        // Tam yandan gelen ses iki kulağa 0,6-0,8 ms arayla varır.
        assertTrue(head.late[right] - head.late[left] in 0.0006..0.00085)
        fun tone(i: Int, hz: Double) = (hz / rate * Head.SIZE).toInt().let { k -> sqrt(head.tones[i][2 * k] * head.tones[i][2 * k] + head.tones[i][2 * k + 1] * head.tones[i][2 * k + 1]) }
        assertTrue(db(tone(left, 6_000.0), tone(right, 6_000.0)) > 12)
        assertTrue(abs(db(tone(left, 200.0), tone(right, 200.0))) < 7)
        // Kulak kepçesi önü arkadan ayırır.
        assertTrue(db(tone(head.nearest(0.0, 1.0, 0.0), 12_000.0), tone(head.nearest(0.0, -1.0, 0.0), 12_000.0)) > 4)
        // Her yönden eşit gelen seste renk düz kalır.
        for (hz in listOf(200.0, 1_000.0, 4_000.0, 10_000.0)) assertEquals("$hz", 0.0, 10 * log10(head.tones.indices.sumOf { tone(it, hz).let { x -> x * x } } / head.tones.size), 1.5)
        assertTrue(head.alike(60.0) > 0.9 && abs(head.alike(3_000.0)) < 0.3)
        // Aynı yön her çalma hızında aynı yerdedir.
        assertEquals(left, Head.at(44_100).nearest(-1.0, 0.0, 0.0))
        for (i in 0..400) { val hz = 30 * Math.pow(700.0, i / 400.0); assertEquals(1.0, (0 until 9).sumOf { Acoustics.share(it, hz) }, 1e-9) }
    }

    @Test
    fun `her yerde once hoparlorun kendisi duyulur`() {
        for (place in places) for (y in listOf(0f, 0.45f, 1f)) {
            val seat = RoomSeat(place.spec, RoomTuning(place, 0.5f, y))
            val line = RoomResponse(place.spec, rate).early(seat, 0)[0]
            val first = (seat.first * rate).toInt() + RoomResponse.LEAD
            fun energy(from: Int, to: Int) = (from until to).sumOf { line[it].toDouble() * line[it] }
            val direct = energy(first - 40, first + 200)
            assertTrue("$place $y: ses yok", direct > 0)
            assertTrue("$place $y: önce yankı geliyor", energy(0, first - 60) < direct * 0.05)
        }
    }

    @Test
    fun `kucuk yerler gercekte olculen surede soner`() {
        // Ölçülen ortancalar, 1 kHz: RoomSound.kt.
        for ((place, wanted) in mapOf(RoomPlace.CAR to 0.06, RoomPlace.BATHROOM to 0.63, RoomPlace.LIVING to 0.35, RoomPlace.STAIRS to 1.56, RoomPlace.SUBWAY to 0.83)) assertEquals("$place", wanted, place.spec.decay[4], wanted * 0.25)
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
        assertTrue(t(RoomPlace.BATHROOM) in 0.5..0.8)
        assertTrue(t(RoomPlace.LIVING) in 0.28..0.45)
        assertTrue(t(RoomPlace.CAR) < 0.15)
        assertTrue(t(RoomPlace.POOL) in 1.5..3.5)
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
        // Eski kayıt: dokunulmamış %80 tam odaya geçer, elle seçilen kalır.
        assertEquals(100, RoomTuning.restore("DOME;50;45;80").amount)
        assertEquals(60, RoomTuning.restore("DOME;50;45;60").amount)
        assertEquals(80, RoomTuning.restore(RoomTuning(RoomPlace.DOME, amount = 80).save()).amount)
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
