package com.eren.muzik.haptics

import com.eren.muzik.core.Clock
import com.eren.muzik.player.BeatMeter
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

@OptIn(ExperimentalCoroutinesApi::class)
class BassHapticsTest {
    private val rate = 48_000

    /** Yarım saniyede bir bas davul; ilki 0,5'te. */
    private fun kicks(meter: BeatMeter, seconds: Int, atUs: Long = 0) {
        val x = FloatArray(seconds * rate) { i -> val t = i / rate.toDouble(); val k = t % 0.5; if (t < 0.5) 0f else (0.8 * exp(-k * 18) * sin(2 * PI * 60 * k)).toFloat() }
        meter.feed(x, x.size, rate, atUs)
    }

    private fun TestScope.shakes(tuning: BassTuning, seconds: Int, outlet: Outlet = Outlet.PHONE, before: (BeatMeter) -> Unit = {}): List<Long> {
        val at = ArrayList<Long>()
        val scope = this
        val clock = object : Clock { override fun wallMs() = 0L; override fun elapsedMs() = scope.currentTime }
        val meter = BeatMeter()
        val shaker = object : Shaker { override val works = true; override fun shake(pulse: BassPulse) { at += scope.currentTime } }
        backgroundScope.launch { while (true) { meter.heard(scope.currentTime * 1_000, scope.currentTime); kotlinx.coroutines.delay(10) } }
        backgroundScope.launch { BassHaptics(meter, shaker, clock).run({ tuning }, { outlet }) }
        advanceTimeBy(5)
        assertTrue(meter.active)
        kicks(meter, seconds)
        before(meter)
        advanceTimeBy(seconds * 1_000L)
        return at
    }

    @Test
    fun `vurusla ayni anda, motorun gecikmesi kadar once titrer`() = runTest {
        val at = shakes(BassTuning(on = true, lagMs = 40), 5)
        assertEquals(8, at.size.coerceAtMost(8))
        // Davulun algılanması on beş milisaniye kadar sürer.
        at.forEach { t -> val off = (t + 40) % 500; assertTrue("$at", off < 45 || off > 485) }
    }

    @Test
    fun `kulakla yapilan ayar yalniz o cikista gecerli`() = runTest {
        val tuning = BassTuning(on = true, lagMs = 0).shifted(Outlet.BLUETOOTH, 120)
        val at = shakes(tuning, 4, Outlet.BLUETOOTH)
        assertTrue("$at", at.isNotEmpty() && at.all { it % 500 in 115..165 })
        assertEquals(0, tuning.shift(Outlet.PHONE))
        assertEquals(300, tuning.shifted(Outlet.PHONE, 900).shift(Outlet.PHONE))
    }

    @Test
    fun `basa sarinca susup kalmaz`() = runTest {
        val at = ArrayList<Long>()
        val scope = this
        val clock = object : Clock { override fun wallMs() = 0L; override fun elapsedMs() = scope.currentTime }
        val meter = BeatMeter()
        backgroundScope.launch { BassHaptics(meter, object : Shaker { override val works = true; override fun shake(pulse: BassPulse) { at += scope.currentTime } }, clock).run({ BassTuning(on = true) }, { Outlet.PHONE }) }
        kicks(meter, 3, 100_000_000)
        meter.heard(101_600_000, scope.currentTime)
        advanceTimeBy(300)
        val first = at.size
        meter.reset()
        kicks(meter, 3, 0)
        repeat(20) { meter.heard(it * 100_000L, scope.currentTime); advanceTimeBy(100) }
        assertTrue("$first ${at.size}", at.size > first + 1)
    }

    @Test
    fun `guclu vurus guclu titrer, zayif vurus secime gore atlanir`() {
        val tuning = BassTuning(on = true, power = 80, floor = 50)
        val peaks = listOf(0.3f, 0.6f, 1f).map { tuning.pulse(it)!!.amplitudes[0] }
        assertEquals(peaks.sorted(), peaks)
        assertTrue("$peaks", peaks.first() > 50 && peaks.last() <= 255)
        assertNull(tuning.copy(taste = BassTaste.STRONG).pulse(0.3f))
        assertNull(tuning.copy(power = 0).pulse(1f))
        val pulse = tuning.pulse(0.7f)!!
        assertEquals(pulse.amplitudes.sortedDescending(), pulse.amplitudes.toList())
        assertTrue(pulse.lengthMs in 25..70 && pulse.timings.all { it > 0 })
        for (floor in listOf(1, 120, 200)) for (s in 1..10) BassTuning(floor = floor, power = 100, taste = BassTaste.ALL).pulse(s / 10f)?.amplitudes?.forEach { assertTrue(it in 1..255) }
    }

    @Test
    fun `kayit geri gelir, bozugu varsayilan olur`() {
        val tuning = BassTuning(true, 45, 88, 31, BassTaste.STRONG, mapOf(Outlet.PHONE to -40, Outlet.BLUETOOTH to 180), true)
        assertEquals(tuning, BassTuning.restore(tuning.save()))
        listOf(null, "", "true|x", "true|50|60|25|USUAL|true|1,2").forEach { assertEquals(BassTuning(), BassTuning.restore(it)) }
    }

    /** Masadaki telefon: gürültü, motorun gecikmesi ve gücüyle orantılı titreme. */
    private fun table(lag: Double, noise: Float, alive: Boolean = true): Pair<List<Jolt>, List<Tap>> {
        val dice = Random(3)
        val taps = MotorProbe.STEPS.flatMap { a -> List(MotorProbe.ROUNDS) { a } }.mapIndexed { i, a -> Tap((500 + i * MotorProbe.GAP_MS) * 1_000_000, a, MotorProbe.TAP_MS) }
        val jolts = List(1_500) { i ->
            val t = i * 5.0
            val hit = taps.lastOrNull { it.atNs / 1e6 + lag <= t && t < it.atNs / 1e6 + lag + it.lengthMs }
            Jolt((t * 1e6).toLong(), 9.81f + (dice.nextFloat() - 0.5f) * noise + if (hit == null || !alive) 0f else (hit.amplitude / 255f * 1.6f * sin(i * 2.4)).toFloat())
        }
        return jolts to taps
    }

    @Test
    fun `telefon kendi motorunu olcer`() {
        for (lag in listOf(12.0, 35.0, 80.0)) {
            val (jolts, taps) = table(lag, 0.03f)
            val found = MotorProbe.read(jolts, taps)!!
            assertTrue("$lag $found", abs(found.lagMs - lag) <= 14)
            assertTrue("$found", found.floor <= 60 && found.linear)
        }
        assertNull(MotorProbe.read(table(20.0, 0.03f, alive = false).first, table(20.0, 0.03f).second))
        assertNull(MotorProbe.read(table(20.0, 6f).first, table(20.0, 6f).second))
        assertNull(MotorProbe.read(emptyList(), emptyList()))
    }

    @Test
    fun `sorularla elin siniri bulunur`() {
        for (limit in listOf(8, 45, 90, 170)) {
            var search = FeelSearch()
            while (!search.done) search = search.answer(search.now >= limit)
            assertTrue("$limit ${search.floor}", search.floor in limit..limit + 26)
            assertTrue(search.asked <= 6)
        }
        assertFalse(FeelSearch().done)
    }

    @Test
    fun `ayarin davulu titresimin dinledigi bir bastir`() {
        val x = KickLoop.sound()
        assertEquals((KickLoop.BEAT_MS * 48).toInt() * 2, x.size)
        // Uçları sessiz: art arda dönerken çıtlamaz.
        assertTrue(abs(x[0].toInt()) < 300 && abs(x.last().toInt()) < 300)
        val meter = BeatMeter()
        val mono = FloatArray(4 * x.size / 2) { x[2 * (it % (x.size / 2))] / 32_768f }
        meter.feed(mono, mono.size, rate, 0)
        val beats = generateSequence(meter.after(Long.MIN_VALUE)) { meter.after(it.first) }.map { it.first / 1_000 }.toList()
        assertTrue("$beats", beats.size >= 3 && beats.all { it % 700 < 45 })
    }
}
