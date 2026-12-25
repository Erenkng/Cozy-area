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
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

class LoudnessTest {
    private fun sine(db: Double, seconds: Int, hz: Double = 1_000.0, rate: Int = 48_000) = DoubleArray(rate * seconds) { 10.0.pow(db / 20) * sin(2 * PI * hz * it / rate) }

    /** Aynı ses iki kanalda. */
    private fun measure(mono: DoubleArray, rate: Int = 48_000) = LoudnessMeter(rate, 2).apply { add(mono.size) { mono[it / 2] } }.result()

    /** EBU Tech 3341'in ölçüleri: beklenen değerden en çok 0,1 sapma. */
    @Test
    fun `standart isaretler dogru olculur`() {
        for (rate in listOf(44_100, 48_000, 96_000)) assertEquals("$rate", -23.0, measure(sine(-23.0, 20, rate = rate), rate).lufs, 0.1)
        assertEquals(-33.0, measure(sine(-33.0, 20)).lufs, 0.1)
        assertEquals("sessiz bölümler sayılmaz", -23.0, measure(sine(-36.0, 10) + sine(-23.0, 60) + sine(-36.0, 10)).lufs, 0.1)
        assertEquals(-23.0, measure(sine(-72.0, 10) + sine(-36.0, 10) + sine(-23.0, 60) + sine(-36.0, 10) + sine(-72.0, 10)).lufs, 0.1)
        assertEquals(-6.0, measure(sine(-6.0, 5)).peakDb, 0.05)
        assertEquals(Loudness.UNKNOWN, measure(DoubleArray(48_000 * 3)).lufs, 0.0)
        assertEquals("çok kısa", Loudness.UNKNOWN, measure(sine(-6.0, 1).copyOf(4_800)).lufs, 0.0)
    }

    @Test
    fun `kazanc hedefe getirir, tepeyi tasirmaz`() {
        assertEquals(-5.0, Leveling.gain(Loudness(-9.0, 0.0), LevelTarget.NORMAL), 1e-9)
        assertEquals(6.0, Leveling.gain(Loudness(-20.0, -10.0), LevelTarget.NORMAL), 1e-9)
        assertEquals("tepe -1 dB'de durur", 2.0, Leveling.gain(Loudness(-20.0, -3.0), LevelTarget.NORMAL), 1e-9)
        assertEquals("tepesi dolu ses yükseltilmez", 0.0, Leveling.gain(Loudness(-20.0, 0.0), LevelTarget.NORMAL), 1e-9)
        assertEquals("en çok 12", 12.0, Leveling.gain(Loudness(-40.0, -30.0), LevelTarget.LOUD), 1e-9)
        assertEquals(0.0, Leveling.gain(Loudness(-9.0, 0.0), LevelTarget.OFF), 0.0)
        assertEquals("ölçülemeyene dokunulmaz", 0.0, Leveling.gain(Loudness(Loudness.UNKNOWN, 0.0), LevelTarget.LOUD), 0.0)
    }

    @Test
    fun `album tek ses, bilinmeyen sarki ortanca`() {
        val album = Leveling.album(listOf(Loudness(-10.0, -1.0) to 100L, Loudness(-10.0, -3.0) to 300L, Loudness(Loudness.UNKNOWN, 0.0) to 50L))!!
        assertEquals(-10.0, album.lufs, 1e-9)
        assertEquals(-1.0, album.peakDb, 0.0)
        assertTrue("yüksek şarkı ağır basar", Leveling.album(listOf(Loudness(-8.0, 0.0) to 100L, Loudness(-30.0, 0.0) to 100L))!!.lufs > -12)
        assertNull(Leveling.album(emptyList()))
        assertEquals(-9.0, Leveling.usual(listOf(-7.0, -9.0, Loudness.UNKNOWN, -14.0)).lufs, 0.0)
        assertEquals(Loudness.USUAL, Leveling.usual(emptyList()).lufs, 0.0)
    }

    private fun level(heard: (HeardLoudness) -> Unit = {}) = LevelProcessor(heard).apply {
        configure(AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT))
        flush(AudioProcessor.StreamMetadata.DEFAULT)
    }

    private fun LevelProcessor.play(samples: ShortArray): ShortArray {
        val buffer = ByteBuffer.allocateDirect(samples.size * 2).order(ByteOrder.nativeOrder())
        samples.forEach { buffer.putShort(it) }
        buffer.flip()
        queueInput(buffer)
        return output.let { out -> ShortArray(out.remaining() / 2) { out.short } }
    }

    @Test
    fun `kazanc sarkinin ilk orneginde degisir, calarken kayar`() {
        val processor = level()
        val samples = ShortArray(96_000) { if (it % 2 == 0) 10_000 else -10_000 }
        processor.gains = mapOf("1" to -6.0205999, "2" to 0.0)
        processor.begin("1")
        assertTrue(processor.play(samples).all { it.toInt() == 5_000 || it.toInt() == -5_000 })
        processor.begin("2")
        assertArrayEquals("kazançsız ses hiç değişmez", samples, processor.play(samples))
        processor.gains = mapOf("2" to -6.0205999)
        val slid = processor.play(samples)
        assertEquals("sıçramaz", 10_000.0, slid[0].toDouble(), 5.0)
        assertEquals("saniyede 4 dB", 10_000 * 10.0.pow(-4 / 20.0), slid[95_998].toDouble(), 5.0)
        assertEquals(5_000, processor.play(samples)[95_998].toInt())
    }

    @Test
    fun `bastan sona calan sarki olculur, sarilan olculmez`() {
        val heard = ArrayList<HeardLoudness>()
        val processor = level(heard::add)
        val second = ShortArray(96_000) { (32_768 * 10.0.pow(-23 / 20.0) * sin(2 * PI * 1_000 * (it / 2) / 48_000)).toInt().toShort() }
        processor.measured = setOf("1", "3")
        processor.gains = mapOf("1" to -10.0)
        processor.begin("1")
        processor.flush(AudioProcessor.StreamMetadata.DEFAULT)
        repeat(10) { processor.play(second) }
        processor.begin("2")
        repeat(3) { processor.play(second) }
        processor.begin("3")
        processor.play(second)
        processor.flush(AudioProcessor.StreamMetadata.DEFAULT)
        repeat(5) { processor.play(second) }
        processor.queueEndOfStream()
        assertEquals("yalnız ölçülmemiş ve sarılmamış olan", listOf("1"), heard.map { it.mediaId })
        assertEquals("kazançtan önceki ses", -23.0, heard[0].sound.lufs, 0.1)
        assertEquals(10.0, heard[0].seconds, 0.0)
    }

    @Test
    fun `akisin yeri dogru sarkiyi acar`() {
        val processor = level()
        val bounds = SongBounds(processor, MixProcessor())
        val loud = ShortArray(8) { 1_000 }
        processor.gains = mapOf("a" to -20.0, "b" to 0.0)
        bounds.expect(0, "a")
        bounds.expect(200_000_000, "b")
        bounds.reach(0)
        assertEquals(100, processor.play(loud)[0].toInt())
        bounds.reach(200_000_000)
        assertEquals(1_000, processor.play(loud)[0].toInt())
    }
}
