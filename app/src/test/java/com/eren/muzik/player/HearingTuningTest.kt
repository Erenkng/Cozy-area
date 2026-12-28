package com.eren.muzik.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

class HearingTuningTest {
    /** Sağlıklı kulağın bu telefondaki seviyeleri. */
    private val fine = HearingTest.USUAL.map { it - 80 }

    private val lengths = mutableListOf<Int>()

    /** Eşiğe yakın sesi bazen duyan bazen duymayan, [guess] payıyla boşa basan dinleyici. */
    private fun take(left: List<Double>, right: List<Double>, random: Random? = null, guess: Double = 0.0): HearingRun {
        val run = HearingRun()
        var asked = 0
        while (!run.done) {
            val over = run.search.level - (if (run.rightEar) right else left)[run.band]
            val sure = if (random == null) (if (over >= 0) 1.0 else 0.0) else 1 / (1 + exp(-over / 1.7))
            val taps = if (random == null) sure > 0.5 else random.nextDouble() < sure || random.nextDouble() < guess
            if (random != null && random.nextDouble() < guess) run.falseTap()
            run.answer(taps)
            asked++
        }
        assertTrue("$asked ses", asked < 260)
        lengths += asked
        return run
    }

    @Test
    fun `esik uc cikista iki kez duyulan en dusuk duzeydir`() {
        val search = ThresholdSearch(-40.0)
        val levels = mutableListOf<Double>()
        while (!search.done) {
            levels += search.level
            search.answer(search.level >= -57)
        }
        // Tanıtma, onar onar iniş, beşer çıkış, sonra beşer iniş; aynı düzeyde ikinci duyuşta biter.
        assertEquals(listOf(-40.0, -50.0, -60.0, -55.0, -60.0, -55.0), levels)
        assertEquals(-55.0, search.result!!, 0.0)
        assertTrue(search.agreed)
    }

    @Test
    fun `tutarsiz cevapta bes denemeye uzar ve belirtir`() {
        val search = ThresholdSearch(-55.0)
        val hits = listOf(-55.0, -50.0, -45.0, -40.0, -35.0).iterator()
        search.answer(true)
        var wanted = hits.next()
        var first = true
        while (!search.done) {
            val heard = !first && search.level >= wanted
            first = false
            search.answer(heard)
            if (heard && hits.hasNext()) wanted = hits.next()
        }
        assertFalse(search.agreed)
        assertEquals(-45.0, search.result!!, 0.0)
    }

    @Test
    fun `hic duyulmayan ses en yuksek duzeyde birakilir`() {
        val search = ThresholdSearch(-60.0)
        var count = 0
        while (!search.done) { assertTrue(search.level <= ThresholdSearch.LOUDEST); search.answer(false); count++ }
        assertNull(search.result)
        assertTrue(count < 8)
    }

    @Test
    fun `gercekci dinleyicide olcum klinik testin oynamasi icinde kalir`() {
        val random = Random(11)
        val errors = mutableListOf<Double>()
        var steady = 0
        repeat(200) {
            val left = fine.map { it + random.nextDouble(0.0, 40.0) }
            val right = fine.map { it + random.nextDouble(0.0, 40.0) }
            val run = take(left, right, random, guess = 0.02)
            if (run.steady) steady++
            val found = run.profile("", 0)
            (found.left.zip(left) + found.right.zip(right)).forEach { (a, b) -> if (a != null) errors += a - b }
        }
        val mean = errors.average()
        val spread = sqrt(errors.sumOf { (it - mean) * (it - mean) } / errors.size)
        println("UZUNLUK %.0f ses".format(lengths.average()))
        println("OLCUM ortalama %.1f sapma %.1f guvenilir %d/200".format(mean, spread, steady))
        // Klinik testin kendi tekrarında sapma 6 dB'dir (Mahomed 2013).
        assertTrue(abs(mean) < 4 && spread < 6)
        assertTrue(steady > 170)
    }

    @Test
    fun `rastgele basan guvenilir sayilmaz`() {
        val random = Random(3)
        val steady = (0 until 60).count { take(fine, fine, random, guess = 0.45).steady }
        assertTrue("$steady", steady < 9)
    }

    @Test
    fun `formul elle hesaplananla ayni`() {
        // 500: 10, 1000: 20, 2000: 30, 4000: 50 → 0,05 × 60 = 3; 4000 Hz: 3 + 15,5 − 2.
        val gains = HearingTest.prescribed(listOf(0.0, 10.0, 20.0, 30.0, 50.0, null, 0.0))
        assertEquals(16.5, gains[4], 0.01)
        assertEquals(3 + 0.31 * 30 - 1, gains[3], 0.01)
        assertEquals(0.0, gains[0], 0.01)
        assertEquals(3 + 0.31 * HearingTest.UNHEARD_DB - 2, gains[5], 0.01)
        assertTrue(HearingTest.prescribed(List(7) { 5.0 }).all { it == 0.0 })
    }

    @Test
    fun `iyi duyan kulakta hicbir sey degismez`() {
        val (left, right) = HearingTest.gains(take(fine, fine).profile("", 1))
        assertTrue("$left $right", (left + right).all { it == 0f })
    }

    @Test
    fun `bir kulak tizi gec duyuyorsa yalniz o kulagin tizi acilir`() {
        val worse = fine.mapIndexed { i, x -> if (i >= 4) x + 30 else x }
        val (left, right) = HearingTest.gains(take(fine, worse).profile("", 1).copy(amount = 100))
        assertTrue("$left", left.all { it == 0f })
        assertTrue("$right", right[5] > 5f && right[6] > 5f && right[2] == 0f && right[0] == 0f)
        assertTrue(right.all { it <= HearingTest.MOST_DB })
    }

    @Test
    fun `kulakligin sesi genel olarak acik ya da kisik olunca sonuc degismez`() {
        val worse = fine.mapIndexed { i, x -> if (i == 5) x + 25 else x }
        val quiet = HearingTest.gains(take(worse, fine).profile("", 1)).first
        val loud = HearingTest.gains(take(worse.map { it + 10 }, fine.map { it + 10 }).profile("", 1)).first
        quiet.zip(loud).forEach { (a, b) -> assertEquals(a, b, 0.01f) }
    }

    @Test
    fun `iki kulak ayri islenir, kapaliyken ses degismez`() {
        val worse = fine.mapIndexed { i, x -> if (i >= 4) x + 30 else x }
        val profile = take(fine, worse).profile("", 1)
        assertTrue(profile.on)
        assertTrue(HearingFlow(48_000, 2).idle(profile.copy(on = false)))
        val flow = HearingFlow(48_000, 2)
        assertFalse(flow.idle(profile))
        val frame = DoubleArray(2)
        var left = 0.0
        var right = 0.0
        for (i in 0 until 48_000) {
            val x = sin(2 * PI * 5_000 * i / 48_000) * 3_000
            frame[0] = x
            frame[1] = x
            flow.pass(frame)
            if (i > 4_800) {
                left = maxOf(left, abs(frame[0]))
                right = maxOf(right, abs(frame[1]))
            }
        }
        assertTrue(20 * log10(right / left) > 4)
    }

    @Test
    fun `sonuc yazilir ve okunur`() {
        val profile = HearingProfile(true, 55, listOf(-50.0, -60.5, null, -70.0, -61.0, -50.0, null), List(7) { -60.0 }, "Buds; Pro", 20_000, false)
        assertEquals(profile, HearingProfile.restore(profile.save()))
        for (bad in listOf(null, "", "1;2;3", "1;50;1,2;3,4;0;1;x")) assertFalse(HearingProfile.restore(bad).tested)
    }
}
