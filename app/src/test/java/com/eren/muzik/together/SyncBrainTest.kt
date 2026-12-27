package com.eren.muzik.together

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class ClockMatchTest {
    @Test
    fun `saat farki yavas yolda da bulunur`() {
        val random = Random(3)
        val clocks = ClockMatch()
        val gap = 5_000_000_000L
        var now = 1_000_000L
        assertFalse(clocks.ready)
        repeat(20) {
            // Gidiş ve dönüş bazen çok uzar, dosya giderken olduğu gibi.
            val go = 1_500L + if (random.nextInt(3) == 0) random.nextLong(200_000) else random.nextLong(800)
            val back = 1_500L + random.nextLong(800)
            clocks.add(now, now + go + gap, now + go + back)
            now += 120_000
        }
        assertTrue(clocks.ready)
        assertTrue(abs(clocks.theirs(now) - (now + gap)) < 1_000)
    }
}

class SyncBrainTest {
    /** [lag] ms geç başlayan, saati [drift] kadar kayan, yerini [noise] ms oynak söyleyen telefon. */
    private class Phone(val lag: Long, val drift: Double, val noise: Int, seed: Int) {
        private val random = Random(seed)
        var at = 0.0
        var rate = 1f
        private var silentUntil = 0L
        fun jump(to: Long, now: Long) { at = to.toDouble(); silentUntil = now + lag }
        fun pass(ms: Long, now: Long) { if (now > silentUntil) at += ms * rate * (1 + drift) }
        fun said() = at.toLong() + if (noise == 0) 0 else random.nextInt(-noise, noise + 1)
    }

    private fun worstAfter(phone: Phone, start: Long, seconds: Int, from: Int): Pair<Double, Int> {
        val brain = SyncBrain()
        var jumps = 0
        var worst = 0.0
        phone.jump(start, 0)
        for (now in 0L..seconds * 1_000L step 10) {
            phone.pass(10, now)
            if (now % 150 == 0L) when (val act = brain.step(phone.said() - now, now)) {
                SyncBrain.Act.Stay -> Unit
                is SyncBrain.Act.Rate -> phone.rate = act.value
                SyncBrain.Act.Jump -> { jumps++; phone.rate = 1f; phone.jump(now + brain.leadMs, now); brain.jumped(now) }
            }
            if (now > from * 1_000L) worst = maxOf(worst, abs(phone.at - now))
        }
        return worst to jumps
    }

    @Test
    fun `uzaktan baslayan telefon bir iki atlamayla yetisir ve yakin kalir`() {
        for (lag in listOf(40L, 180L, 420L, 900L)) for (noise in listOf(0, 6)) {
            val (worst, jumps) = worstAfter(Phone(lag, 0.00004, noise, 5), start = -30_000, seconds = 90, from = 20)
            assertTrue("gecikme $lag oynama $noise: $worst ms, $jumps atlama", worst < 25 && jumps <= 3)
        }
    }

    @Test
    fun `kucuk fark atlamadan kapanir`() {
        val (worst, jumps) = worstAfter(Phone(0, 0.0, 4, 9), start = 130, seconds = 40, from = 14)
        assertEquals(0, jumps)
        assertTrue("$worst", worst < 20)
    }
}
