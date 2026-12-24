package com.eren.muzik.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

class EqualizerTest {
    private val rate = 48_000

    private fun processor(tuning: SoundTuning) = EqualizerProcessor().apply {
        this.tuning = tuning
        configure(AudioProcessor.AudioFormat(rate, 2, C.ENCODING_PCM_16BIT))
        flush(AudioProcessor.StreamMetadata.DEFAULT)
    }

    private fun EqualizerProcessor.play(samples: ShortArray): ShortArray {
        val input = ByteBuffer.allocateDirect(samples.size * 2).order(ByteOrder.nativeOrder())
        input.asShortBuffer().put(samples)
        queueInput(input)
        val out = output
        return ShortArray(out.remaining() / 2).also { out.asShortBuffer().get(it) }
    }

    private fun tone(hz: Float, level: Double = 8_000.0, seconds: Double = 0.5) =
        ShortArray((rate * seconds).toInt() * 2) { i -> (level * sin(2 * PI * hz * (i / 2) / rate)).toInt().toShort() }

    /** İlk yarısı süzgecin oturması için sayılmaz. */
    private fun level(samples: ShortArray) = sqrt(samples.drop(samples.size / 2).sumOf { it.toDouble() * it } / (samples.size / 2))

    @Test
    fun `duz ayar sesi degistirmez`() {
        val tone = tone(440f)
        assertArrayEquals(tone, processor(SoundTuning(on = true)).play(tone))
        assertArrayEquals(tone, processor(SoundTuning(on = false, gains = SoundPreset.BASS.gains)).play(tone))
    }

    @Test
    fun `ses egrinin dedigi kadar degisir`() {
        for (preset in SoundPreset.entries) for (hz in listOf(40f, 150f, 1_000f, 5_000f, 15_000f)) {
            val tone = tone(hz)
            val change = 20 * log10(level(processor(SoundTuning(true, preset.gains)).play(tone)) / level(tone))
            val cut = Equalizer.peak(Equalizer.filters(preset.gains, rate), rate)
            assertEquals("$preset $hz", Equalizer.response(preset.gains, hz, rate) - cut, change, 0.15)
        }
    }

    @Test
    fun `cekilen nokta egrinin ustunde durur`() = Equalizer.BANDS.forEachIndexed { i, hz ->
        val gains = List(Equalizer.BANDS.size) { if (it == i) 8f else 0f }
        assertEquals("$hz", 8f, Equalizer.response(gains, hz), 1.3f)
    }

    @Test
    fun `yukseltmek sesi tasirmaz`() {
        val loud = SoundTuning(true, List(Equalizer.BANDS.size) { Equalizer.MOST_DB })
        for (hz in listOf(60f, 400f, 3_000f)) assertTrue(processor(loud).play(tone(hz, 32_000.0)).drop(20_000).maxOf { abs(it.toInt()) } <= 32_400)
    }

    @Test
    fun `calarken degisince citlamaz`() {
        val eq = processor(SoundTuning(on = true))
        val tone = tone(200f)
        val before = eq.play(tone)
        eq.tuning = SoundTuning(true, SoundPreset.BASS.gains)
        val joined = before.takeLast(400) + eq.play(tone).toList()
        val jump = (2 until joined.size).maxOf { abs(joined[it] - joined[it - 2]) }
        val normal = (2 until tone.size).maxOf { abs(tone[it] - tone[it - 2]) }
        assertTrue("$jump $normal", jump < normal * 2)
    }

    @Test
    fun `ayar kaydedilip okunur, bozugu duz sayilir`() {
        val tuning = SoundTuning(true, listOf(1.5f, -3f, 0f, 12f, 0f, 0f, 0f, -12f))
        assertEquals(tuning, SoundTuning.restore(tuning.save()))
        for (bad in listOf(null, "", "1;1,2", "1;a,0,0,0,0,0,0,0", "1;NaN,0,0,0,0,0,0,0")) assertEquals(SoundTuning(), SoundTuning.restore(bad))
    }
}
