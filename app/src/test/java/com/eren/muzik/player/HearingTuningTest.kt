package com.eren.muzik.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin

class HearingTuningTest {
    /** Eşiği [limits] olan biri testi yapar; duyduğu ilk vuruşta dokunur. */
    private fun take(left: List<Double>, right: List<Double>): HearingProfile {
        val run = HearingRun()
        var beeps = 0
        while (!run.done) {
            val limit = (if (run.rightEar) right else left)[run.band]
            if (run.search.level >= limit) run.search.hears() else run.search.silent()
            run.settle()
            beeps++
        }
        assertTrue("$beeps vuruş", beeps < 420)
        return run.profile("Kulaklık", 5)
    }

    /** Sağlıklı kulağın bu telefondaki seviyeleri. */
    private val fine = listOf(28.0, 13.0, 5.5, 3.5, 11.0, 18.5, 36.0).map { it - 78 }

    @Test
    fun `iyi duyan kulakta hicbir sey degismez`() {
        val profile = take(fine, fine)
        val (left, right) = HearingTest.gains(profile)
        assertTrue("$left", left.all { it <= 1.8f } && right.all { it <= 1.8f })
    }

    @Test
    fun `bir kulak tizi gec duyuyorsa yalniz o kulagin tizi yukselir`() {
        val worse = fine.mapIndexed { i, x -> if (i >= 4) x + 18 else x }
        val (left, right) = HearingTest.gains(take(fine, worse))
        assertTrue(left.all { it <= 1.8f })
        assertTrue("$right", right[5] > 5f && right[6] > 5f && right[2] <= 1.8f)
        assertTrue(right.all { it <= HearingTest.MOST_DB })
    }

    @Test
    fun `kulakligin sesi genel olarak acik ya da kisik olunca sonuc degismez`() {
        val worse = fine.mapIndexed { i, x -> if (i == 5) x + 15 else x }
        val quiet = HearingTest.gains(take(worse, fine)).first
        val loud = HearingTest.gains(take(worse.map { it + 10 }, fine.map { it + 10 })).first
        quiet.zip(loud).forEach { (a, b) -> assertEquals(a, b, 1.3f) }
    }

    @Test
    fun `hic duyulmayan en ince ses zorlanmaz`() {
        val run = HearingRun()
        while (!run.done) {
            if (run.band == 6) run.skip() else {
                if (run.search.level >= fine[run.band]) run.search.hears() else run.search.silent()
                run.settle()
            }
        }
        val profile = run.profile("", 1)
        assertNull(profile.left[6])
        assertEquals(0f, HearingTest.gains(profile).first.last(), 0f)
    }

    @Test
    fun `erken dokunus sayilmaz, sesini bulamayan arama biter`() {
        val search = ThresholdSearch()
        repeat(3) { search.silent() }
        search.early()
        assertEquals(ThresholdSearch.START, search.level, 0.0)
        repeat(100) { search.silent() }
        assertTrue(search.done)
        assertNull(search.result)
        assertTrue(search.level <= ThresholdSearch.LOUDEST)
    }

    @Test
    fun `iki kulak ayri islenir, kapaliyken ses degismez`() {
        val worse = fine.mapIndexed { i, x -> if (i >= 4) x + 18 else x }
        val profile = take(fine, worse)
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
        val profile = HearingProfile(true, 55, listOf(-50.0, -60.5, null, -70.0, -61.0, -50.0, null), List(7) { -60.0 }, "Buds; Pro", 20_000)
        assertEquals(profile, HearingProfile.restore(profile.save()))
        for (bad in listOf(null, "", "1;2;3", "1;50;1,2;3,4;0;x")) assertFalse(HearingProfile.restore(bad).tested)
    }
}
