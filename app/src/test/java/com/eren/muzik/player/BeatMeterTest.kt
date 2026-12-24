package com.eren.muzik.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

class BeatMeterTest {
    private val rate = 44_100

    /** Sürekli tiz ses üstüne her [everyMs] ms'de bir 60 Hz davul. */
    private fun song(everyMs: Int, seconds: Int, drum: Float = 0.8f) = FloatArray(rate * seconds) { i ->
        val inBeat = (i % (rate * everyMs / 1000)).toFloat() / rate
        val kick = drum * exp(-inBeat * 18f) * sin(2 * PI * 60 * inBeat).toFloat()
        0.15f * sin(2 * PI * 1_800 * i / rate).toFloat() + kick
    }

    private fun meter(song: FloatArray) = BeatMeter().also { meter ->
        // Telefondaki gibi küçük parçalar halinde.
        for (from in song.indices step 1_024) {
            val part = song.copyOfRange(from, minOf(from + 1_024, song.size))
            meter.feed(part, part.size, rate, from * 1_000_000L / rate)
        }
    }

    private fun BeatMeter.at(ms: Long): Float {
        heard(ms * 1_000, 0)
        return pulse(0)
    }

    @Test
    fun `vurus duyuldugu anda yukselir, arada soner`() {
        val meter = meter(song(everyMs = 500, seconds = 4))
        for (beat in listOf(2_000L, 2_500L, 3_000L)) {
            val peak = (0L..120L step 10).maxOf { meter.at(beat + it) }
            assertTrue("$beat: $peak", peak > 0.3f)
            assertTrue("arada söner", meter.at(beat + 480) < peak * 0.45f)
        }
    }

    @Test
    fun `davulsuz seste vurus yok, sarinca eski vuruslar silinir`() {
        val quiet = meter(song(everyMs = 500, seconds = 3, drum = 0f))
        assertTrue((500L..2_900L step 50).all { quiet.at(it) < 0.05f })
        val meter = meter(song(everyMs = 500, seconds = 3))
        meter.reset()
        assertEquals(0f, meter.at(2_050))
    }

    @Test
    fun `olcum arasinda konum saatle ilerler`() {
        val meter = meter(song(everyMs = 500, seconds = 4))
        meter.heard(2_000_000, nowMs = 100)
        assertTrue(abs(meter.pulse(160) - meter.at(2_060)) < 0.01f)
    }
}
