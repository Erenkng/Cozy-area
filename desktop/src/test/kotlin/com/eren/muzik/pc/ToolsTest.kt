package com.eren.muzik.pc

import com.eren.muzik.pc.audio.Tools
import java.io.File
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Gerçek ffmpeg ile. Karışım, aynı dosyanın iki ayrı yerinden okunan sesin kare kare aynı olmasına dayanır. */
class ToolsTest {
    @get:Rule val folder = TemporaryFolder()
    private val tools = Tools(null)

    @Before fun ready() = assumeTrue(try { ProcessBuilder("ffmpeg", "-version").start().also { it.inputStream.readAllBytes() }.waitFor() == 0 } catch (_: java.io.IOException) { false })

    /** Hiç yinelenmeyen ses: kayan perde ve gürültü. */
    private fun song(name: String, vararg codec: String): File {
        val wav = folder.newFile("$name.pcm")
        val random = java.util.Random(4)
        val bytes = ByteBuffer.allocate(RATE * SECONDS * 4).order(ByteOrder.LITTLE_ENDIAN)
        var turn = 0.0
        for (n in 0 until RATE * SECONDS) {
            turn += 2 * PI * (200 + 900.0 * n / (RATE * SECONDS)) / RATE
            val value = ((sin(turn) * 0.4 + random.nextGaussian() * 0.05) * 32_767).toInt().coerceIn(-32_768, 32_767).toShort()
            bytes.putShort(value).putShort(value)
        }
        wav.writeBytes(bytes.array())
        val out = File(folder.root, name)
        val code = ProcessBuilder(listOf("ffmpeg", "-v", "error", "-y", "-f", "s16le", "-ar", "$RATE", "-ac", "2", "-i", wav.path) + codec + out.path).inheritIO().start().waitFor()
        assertEquals(0, code)
        return out
    }

    private fun InputStream.floats(): FloatArray = use { readAllBytes() }.let { ByteBuffer.wrap(it).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().let { view -> FloatArray(view.remaining()).also(view::get) } }

    private fun check(file: File, at: Long) {
        val whole = tools.decode(file, 0).floats()
        val part = tools.decode(file, at, 24_000).floats()
        assertEquals("${file.name} boyu", 48_000, part.size)
        // Çözücünün oturması için ilk 100 ms sayılmaz.
        fun apart(shift: Int) = (9_600 until 40_000 step 7).sumOf { abs(whole[(at * 2).toInt() + it + shift * 2] - part[it]).toDouble() } / 4_343
        val best = (-3_000..3_000).minBy(::apart)
        println("${file.name}: kayma $best, fark ${apart(best)}")
        assertEquals("${file.name} kayması", 0, best)
        assertTrue(apart(0) < 0.01)
    }

    @Test fun `mp3 sariminda kayma yok`() = song("a.mp3", "-c:a", "libmp3lame", "-q:a", "2").let { check(it, 48_000 * 7 + 12_345) }
    @Test fun `m4a sariminda kayma yok`() = song("a.m4a", "-c:a", "aac", "-b:a", "192k").let { check(it, 48_000 * 7 + 12_345) }
    @Test fun `opus sariminda kayma yok`() = song("a.webm", "-ar", "48000", "-c:a", "libopus", "-b:a", "128k").let { check(it, 48_000 * 7 + 12_345) }
    @Test fun `flac sariminda kayma yok`() = song("a.flac", "-c:a", "flac").let { check(it, 48_000 * 7 + 12_345) }

    @Test fun `bozuk dosya hata verir`() {
        val bad = folder.newFile("bozuk.mp3").apply { writeText("ses değil") }
        assertTrue(try { tools.decode(bad, 0).use { it.readAllBytes() }; false } catch (_: java.io.IOException) { true })
    }

    private companion object {
        const val RATE = 44_100
        const val SECONDS = 12
    }
}
