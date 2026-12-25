package com.eren.muzik.pc

import com.eren.muzik.mix.Mix
import com.eren.muzik.mix.ReadyMix
import com.eren.muzik.pc.audio.BufferedPcm
import com.eren.muzik.pc.audio.Engine
import com.eren.muzik.pc.audio.EngineListener
import com.eren.muzik.pc.audio.PcmStream
import com.eren.muzik.pc.audio.SoundOut
import com.eren.muzik.pc.audio.Track
import com.eren.muzik.player.BeatMeter
import java.util.Collections
import kotlin.math.abs
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Sesi hoparlör yerine belleğe yazar; gerçek zamandan [speed] kat hızlı çalar. */
private class MemoryOut(private val speed: Int = 20) : SoundOut {
    val sound = ArrayList<Float>()
    private var frames = 0L
    override fun open() = true
    override fun write(sound: FloatArray, frames: Int): Int {
        synchronized(this.sound) { for (i in 0 until frames * 2) this.sound += sound[i] }
        this.frames += frames
        if (this.frames % (480L * speed) == 0L) Thread.sleep(10)
        return frames
    }

    override val heard get() = frames
    override fun pause() = Unit
    override fun resume() = Unit
    override fun flush() { frames = 0 }
    override fun close() = Unit
}

/** Her örneği yerini söyleyen şarkı: sol kanal [mark], sağ kanal kare sırası. */
private class Counting(override val from: Long, private val mark: Float, private val length: Long) : PcmStream {
    private var at = from
    override val ready get() = minOf(length - at, 6L * BufferedPcm.RATE).toInt()
    override val problem: Throwable? = null
    override fun read(to: FloatArray, at: Int, frames: Int): Int {
        val count = minOf(frames.toLong(), length - this.at).toInt()
        if (count <= 0) return -1
        for (n in 0 until count) {
            to[2 * (at + n)] = mark
            to[2 * (at + n) + 1] = (this.at + n) / 1_000_000f
        }
        this.at += count
        return count
    }
    override fun close() = Unit
}

class EngineTest {
    private val out = MemoryOut()
    private val events: MutableList<String> = Collections.synchronizedList(mutableListOf())
    private val listener = object : EngineListener {
        override fun moved(item: Long) { events += "geçti $item" }
        override fun ended() { events += "bitti" }
        override fun failed(item: Long, problem: Throwable?) { events += "olmadı $item" }
    }
    private val engine = Engine(out, PcClock, BeatMeter(), listener) { track, from -> Counting(from, track.item / 10f, 48_000L * 3) }

    @After fun close() = engine.close()

    private fun until(done: () -> Boolean) {
        val end = System.currentTimeMillis() + 8_000
        while (!done()) {
            check(System.currentTimeMillis() < end) { "Olmadı: $events" }
            Thread.sleep(5)
        }
    }

    private fun left() = synchronized(out.sound) { out.sound.filterIndexed { i, _ -> i % 2 == 0 } }
    private fun right() = synchronized(out.sound) { out.sound.filterIndexed { i, _ -> i % 2 == 1 } }

    @Test fun `sarkilar arasinda tek kare bosluk yok`() {
        engine.load(Track(1, "a"), 0, play = true)
        engine.setNext(Track(2, "b"))
        until { "bitti" in events }
        assertEquals(listOf("geçti 2", "bitti"), events.toList())
        val sound = left()
        assertEquals(48_000 * 6, sound.size)
        assertEquals(0.1f, sound[143_999], 1e-4f)
        assertEquals(0.2f, sound[144_000], 1e-4f)
        assertEquals(143_999 / 1_000_000f, right()[143_999], 1e-4f)
        assertEquals(0f, right()[144_000], 1e-4f)
        assertEquals(false, engine.heard.value.playing)
    }

    @Test fun `hazir karisim yerine oturur ve gelen sarki kaldigi yerden surer`() {
        val length = 48_000
        val from = 96_000L
        val join = 60_000L
        // Karışımın sonu gelenin devamıdır; aynı değerleri taşır.
        val sound = ShortArray((length + Mix.BLEND) * 2) { i -> val n = i / 2; (if (i % 2 == 0) 0.2f else (join - length + n).coerceAtLeast(0) / 1_000_000f).times(32_768).toInt().toShort() }
        engine.load(Track(1, "a"), 0, play = true)
        engine.setNext(Track(2, "b"))
        engine.setMix(ReadyMix("1", "2", Mix(sound, from, length, join, ShortArray(0), ShortArray(0))))
        until { engine.mixing.value != null }
        assertEquals(2_000L, engine.mixing.value!!.fromMs)
        until { "bitti" in events }
        assertNull(engine.mixing.value)
        val right = right()
        val total = 96_000 + 48_000 + (144_000 - 60_000)
        assertEquals(total, right.size)
        // Bağlanma yerinde sıçrama yok: her kare bir öncekinin devamı.
        for (n in 96_000 + 48_000 - 500 until total) assertTrue("$n", abs(right[n] - (60_000 + n - 144_000) / 1_000_000f) < 1e-3f)
    }

    @Test fun `sarinca oradan surer ve siradaki kaybolmaz`() {
        engine.load(Track(1, "a"), 0, play = false)
        engine.setNext(Track(2, "b"))
        engine.seek(2_500)
        assertEquals(2_500L, engine.position())
        engine.play()
        until { "bitti" in events }
        assertEquals(24_000 + 144_000, left().size)
    }

    @Test fun `kazanc ve ses duzeyi uygulanir`() {
        engine.volume = 0.5f
        engine.gains = mapOf(1L to -6.0206)
        engine.load(Track(1, "a"), 0, play = true)
        until { "bitti" in events }
        assertEquals(0.1f * 0.5f * 0.5f, left()[100_000], 1e-4f)
    }

    @Test fun `kol elle itilince siradaki sarki devralir`() {
        engine.load(Track(1, "a"), 0, play = true)
        engine.setNext(Track(2, "b"))
        until { engine.position() > 200 }
        engine.slide(0.5f)
        // Ortada ikisi de duyulur: 0,1 ve 0,2'nin eşit güçlü toplamı.
        until { left().takeLast(1).firstOrNull()?.let { it > 0.2f } == true }
        assertEquals(0.5f, engine.byHand.value)
        engine.slide(1f)
        until { "geçti 2" in events && engine.byHand.value == null }
        until { "bitti" in events }
        assertEquals(0.2f, left().last(), 1e-3f)
    }

    @Test fun `kol geri cekilince calan surer`() {
        engine.load(Track(1, "a"), 0, play = true)
        engine.setNext(Track(2, "b"))
        until { engine.position() > 100 }
        engine.slide(0.3f)
        until { left().last() > 0.13f }
        engine.slide(0f)
        until { engine.byHand.value == null }
        assertEquals(1L, engine.heard.value.item)
        until { "bitti" in events }
        assertEquals(listOf("geçti 2", "bitti"), events.toList())
    }
}
