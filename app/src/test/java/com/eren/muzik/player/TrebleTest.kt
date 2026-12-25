package com.eren.muzik.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.log10
import kotlin.math.pow
import kotlin.random.Random

class TrebleTest {
    private val rate = 44_100

    /** Tize doğru oktavda 6 desibel inen gürültü; [cut] üstü sıfır. */
    private fun noise(cut: Double, seconds: Int = 4): ShortArray {
        val n = 1 shl 15
        val out = ShortArray(n * ((seconds * rate) / n + 1))
        val random = Random(3)
        for (part in 0 until out.size / n) {
            val re = DoubleArray(n)
            val im = DoubleArray(n)
            for (k in 1 until n / 2) {
                val hz = k * rate.toDouble() / n
                if (hz > cut) continue
                val size = 40_000.0 * 500 / maxOf(hz, 500.0)
                val angle = random.nextDouble() * 2 * Math.PI
                re[k] = size * kotlin.math.cos(angle); im[k] = size * kotlin.math.sin(angle)
                re[n - k] = re[k]; im[n - k] = -im[k]
            }
            Treble.fft(re, im)
            for (i in 0 until n) out[part * n + i] = (re[i] / 400).toInt().coerceIn(-32_768, 32_767).toShort()
        }
        return out
    }

    private fun level(samples: ShortArray, from: Double, to: Double): Double {
        val n = Treble.FFT
        var sum = 0.0
        var count = 0
        for (start in samples.size / 2 until samples.size - n step n) {
            val re = DoubleArray(n) { samples[start + it] * (0.5 - 0.5 * kotlin.math.cos(2 * Math.PI * it / n)) }
            val im = DoubleArray(n)
            Treble.fft(re, im)
            for (k in (from * n / rate).toInt()..(to * n / rate).toInt()) { sum += re[k].pow(2) + im[k].pow(2); count++ }
        }
        return 10 * log10(sum / count + 1e-9)
    }

    private fun play(samples: ShortArray, chunk: Int = 4_096, on: Boolean = true, report: (Int?) -> Unit = {}): ShortArray {
        val processor = TrebleProcessor(report).apply { enabled = on }
        processor.configure(AudioProcessor.AudioFormat(rate, 1, C.ENCODING_PCM_16BIT))
        processor.flush(AudioProcessor.StreamMetadata.DEFAULT)
        val out = ArrayList<Short>(samples.size)
        for (start in samples.indices step chunk) {
            val part = samples.copyOfRange(start, minOf(start + chunk, samples.size))
            val buffer = ByteBuffer.allocateDirect(part.size * 2).order(ByteOrder.nativeOrder())
            part.forEach { buffer.putShort(it) }
            buffer.flip()
            processor.queueInput(buffer)
            val result = processor.output
            while (result.hasRemaining()) out += result.short
        }
        return out.toShortArray()
    }

    @Test
    fun `kesik bulunur ve ustu sarkinin egimiyle tamamlanir`() {
        for (cut in listOf(14_000.0, 16_000.0, 18_000.0)) {
            var found: Int? = null
            val source = noise(cut)
            val out = play(source) { found = it }
            assertEquals("$cut", cut, found!!.toDouble(), 250.0)
            val full = noise(22_000.0)
            val middle = (cut + 20_500) / 2
            val wanted = level(full, middle - 400, middle + 400)
            assertTrue("$cut önce boş", level(source, middle - 400, middle + 400) < wanted - 25)
            assertEquals("$cut üstü", wanted, level(out, middle - 400, middle + 400), 6.0)
            // Duyulan bölüm değişmez.
            for (hz in listOf(1_000.0, 5_000.0, 10_000.0, cut - 1_500)) assertEquals("$cut: $hz", level(source, hz - 300, hz + 300), level(out, hz - 300, hz + 300), 0.4)
        }
    }

    @Test
    fun `kayipsiz ses, sessizlik ve kapali ayar hic degismez`() {
        var found: Int? = null
        val full = noise(22_000.0, 2)
        assertArrayEquals(full, play(full) { found = it })
        assertNull(found)
        val silent = ShortArray(60_000)
        assertArrayEquals(silent, play(silent))
        val cut = noise(16_000.0, 2)
        assertArrayEquals(cut, play(cut, on = false))
    }

    @Test
    fun `parca boyu sonucu degistirmez`() {
        val source = noise(16_000.0, 2)
        val a = play(source, 4_096)
        val b = play(source, 777)
        assertTrue(a.indices.all { kotlin.math.abs(a[it] - b[it]) <= 1 })
    }

    @Test
    fun `tek nota ve pes ses kesik sanilmaz`() {
        val tone = ShortArray(rate * 2) { (8_000 * kotlin.math.sin(2 * Math.PI * 440 * it / rate)).toInt().toShort() }
        assertArrayEquals(tone, play(tone))
        val low = noise(5_000.0, 2)
        assertArrayEquals(low, play(low))
    }
}
