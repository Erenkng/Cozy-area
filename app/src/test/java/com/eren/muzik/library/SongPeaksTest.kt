package com.eren.muzik.library

import com.eren.muzik.mix.Pcm
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.math.sin

class SongPeaksTest {
    @get:Rule
    val folder = TemporaryFolder()

    /** 60 saniye: ilk 20'si kısık, ortası yüksek, sonu sessiz. */
    private class Sound(var there: Boolean = true) : SongSound {
        var reads = 0
        override suspend fun ready(mediaUri: String) = there
        override suspend fun measure(mediaUri: String) = null
        override suspend fun read(mediaUri: String, from: Double, to: Double): Pcm {
            reads++
            val start = (from * Pcm.RATE).toLong()
            val count = ((to - from) * Pcm.RATE).toInt()
            return Pcm(ShortArray(count * 2) { i -> val t = (start + i / 2) / Pcm.RATE.toDouble(); (sin(t * 2_700) * if (t < 20) 3_000 else if (t < 40) 20_000 else 0).toInt().toShort() }, start)
        }
    }

    @Test
    fun `dalga sarkinin yuksek ve sessiz yerlerini gosterir, bir kez hesaplanir`() = runBlocking {
        val sound = Sound()
        val peaks = SongPeaks(sound, folder.newFolder())
        val first = peaks.of(7, "a", 60_000)!!
        assertEquals(SongPeaks.COUNT, first.size)
        assertTrue(first[80] in 0.2f..0.6f && first[240] > 0.95f && first[400] < 0.01f)
        val reads = sound.reads
        assertArrayEquals(first, peaks.of(7, "a", 60_000)!!, 1 / 200f)
        assertEquals("yeniden okunmaz", reads, sound.reads)
    }

    @Test
    fun `dosya telefonda degilse dalga uydurulmaz`() = runBlocking {
        assertNull(SongPeaks(Sound(there = false), folder.newFolder()).of(1, "a", 60_000))
        assertNull("saatlik kayıt", SongPeaks(Sound(), folder.newFolder()).of(2, "a", 3 * 3_600_000L))
    }
}
