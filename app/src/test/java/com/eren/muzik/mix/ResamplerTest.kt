package com.eren.muzik.mix

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin

class ResamplerTest {
    private fun run(rate: Int, channels: Int, samples: ShortArray): ShortArray {
        val out = ArrayList<Short>()
        val resampler = Resampler(rate, channels)
        for (n in 0 until samples.size / channels) resampler.add({ samples[n * channels + it] }) { l, r -> out += l; out += r }
        resampler.finish { l, r -> out += l; out += r }
        return out.toShortArray()
    }

    @Test
    fun `hiz degisir, ses ve yeri degismez`() {
        for (rate in listOf(22_050, 32_000, 44_100)) for (hz in listOf(200.0, 3_000.0, rate * 0.40)) {
            val out = run(rate, 1, ShortArray(rate) { (20_000 * sin(2 * PI * hz * it / rate)).toInt().toShort() })
            assertEquals("$rate", 48_000.0, out.size / 2.0, 3.0)
            var error = 0.0
            for (n in 2_000 until 46_000) error += (out[2 * n] - 20_000 * sin(2 * PI * hz * n / 48_000)).let { it * it }
            val db = 10 * log10(error / 44_000 / (2e8))
            assertTrue("$rate $hz: $db", db < -60)
        }
    }

    @Test
    fun `48 kHz oldugu gibi gecer, tek kanal ikiye yazilir`() {
        val stereo = ShortArray(2_000) { (it * 7).toShort() }
        assertTrue(stereo.contentEquals(run(48_000, 2, stereo)))
        val mono = run(48_000, 1, ShortArray(10) { it.toShort() })
        assertTrue((0 until 10).all { mono[2 * it] == it.toShort() && mono[2 * it + 1] == it.toShort() })
        assertTrue(abs(run(44_100, 2, ShortArray(0)).size) == 0)
    }
}
