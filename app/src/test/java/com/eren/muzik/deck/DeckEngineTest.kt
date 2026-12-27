package com.eren.muzik.deck

import com.eren.muzik.mix.Pcm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

class DeckEngineTest {
    private val rate = Pcm.RATE

    /** Sesin kendisi yerini söyler: yavaşça yükselen iki ton. */
    private fun song(seconds: Int, start: Long = 0) = Pcm(ShortArray(seconds * rate * 2) { i -> val t = (start + i / 2) / rate.toDouble(); (9_000 * sin(2 * PI * 330 * t)).toInt().toShort() }, start)
    private fun deck(at: Double = 10.0, seconds: Int = 60) = DeckEngine(song(seconds), at * rate, rate / 2.0, 0.0, seconds * rate.toLong())
    private fun DeckEngine.run(seconds: Double) = ShortArray((seconds * rate).toInt() / 240 * 480).also { all -> val part = ShortArray(480); for (i in all.indices step 480) { render(part); part.copyInto(all, i) } }
    private fun rms(x: ShortArray) = sqrt(x.sumOf { it.toDouble() * it } / x.size)
    private fun click(x: ShortArray) = (2 until x.size).maxOf { abs(x[it] - x[it - 2]) }

    @Test
    fun `dokunulmazsa sarki aynen calar`() {
        val x = deck().run(1.0)
        val own = song(12).samples
        for (i in x.indices) assertEquals(own[10 * rate * 2 + i].toInt().toDouble(), x[i].toDouble(), 1.0)
    }

    @Test
    fun `parmak plagi ileri geri goturur, birakinca kaldigi yerden surer`() {
        val deck = deck()
        deck.grab()
        deck.run(0.2)
        assertEquals("tutunca durur", 0.0, deck.speed, 0.02)
        val held = deck.place
        assertTrue(rms(deck.run(0.1)) < 60)
        repeat(20) { deck.turn(-DeckEngine.DEGREE * 9); deck.run(0.01) }
        deck.run(0.2)
        assertEquals(held - DeckEngine.DEGREE * 180, deck.place, 200.0)
        deck.letGo()
        val before = deck.place
        deck.run(1.0)
        assertEquals(1.0, deck.speed, 0.001)
        assertTrue(deck.place - before in 0.8 * rate..1.0 * rate)
    }

    @Test
    fun `dongu vurusta baslar, uzunlugunu korur, birakinca devam eder`() {
        for (beats in listOf(4.0, 2.0, 1.0, 0.5, 0.25)) {
            val deck = deck(10.1)
            deck.loop = beats
            val places = List(100) { deck.run(0.05); deck.place / rate }
            assertTrue("$beats ${places.min()} ${places.max()}", places.min() >= 10.0 && places.max() <= 10.0 + beats * 0.5 + 0.26)
            assertTrue("$beats", places.max() - places.min() <= beats * 0.5 + 0.001)
            deck.loop = 0.0
            deck.run(3.0)
            assertTrue(deck.place / rate > 12.5)
        }
    }

    @Test
    fun `donguyu kisaltmak yerinden oynatmaz`() {
        val deck = deck(10.0)
        deck.loop = 4.0
        deck.run(1.7)
        deck.loop = 1.0
        val places = List(40) { deck.run(0.03); deck.place / rate }
        assertTrue("$places", places.all { it in 10.0..10.5 })
    }

    @Test
    fun `kekeleme, geri ve cizik birakinca sarki hic durmamis gibi surer`() {
        for (pad in listOf(DeckPad.STUTTER, DeckPad.REVERSE, DeckPad.SCRATCH)) {
            val deck = deck()
            deck.run(0.5)
            deck.press(pad, true)
            deck.run(1.0)
            assertTrue("$pad ${deck.place / rate}", deck.place / rate < 10.9)
            deck.press(pad, false)
            deck.run(0.5)
            // Geri çevrilen plağın yeniden hızlanması yüzünden küçük bir geç kalma olur.
            assertEquals("$pad", 12.0, deck.place / rate, 0.12)
        }
    }

    @Test
    fun `atlama yerlerinde citlamaz`() {
        val deck = deck()
        // 330 Hz'in bir karede en büyük adımı 389.
        deck.loop = 0.25
        assertTrue("${click(deck.run(2.0))}", click(deck.run(2.0)) < 900)
        deck.loop = 0.0
        deck.press(DeckPad.STUTTER, true)
        assertTrue(click(deck.run(1.0)) < 900)
        deck.press(DeckPad.STUTTER, false)
        assertTrue(click(deck.run(1.0)) < 900)
        deck.motor = false
        assertTrue(click(deck.run(2.0)) < 900)
    }

    @Test
    fun `durdurunca plak yavaslar, sonra sessizdir, yine baslar`() {
        val deck = deck()
        deck.motor = false
        deck.run(0.1)
        assertTrue("${deck.speed}", deck.speed in 0.3..0.9)
        deck.run(1.5)
        assertEquals(0.0, deck.speed, 1e-9)
        assertEquals(0.0, rms(deck.run(0.2)), 1.0)
        deck.motor = true
        deck.run(0.6)
        assertEquals(1.0, deck.speed, 0.001)
    }

    @Test
    fun `suzgec bir ucta tizi, oburunde basi alir, ortada dokunmaz`() {
        fun left(filter: Float) = deck().let { it.filter = filter; it.run(1.0); rms(it.run(1.0)) } / (9_000 / sqrt(2.0))
        assertTrue("${left(1f)}", left(1f) < 0.05)
        assertEquals(1.0, left(0f), 0.01)
        assertTrue("${left(-0.4f)}", left(-0.4f) > 0.8)
        assertTrue("${left(-1f)}", left(-1f) < 0.75)
    }

    @Test
    fun `yanki birakinca soner, ses tasmaz`() {
        val loud = Pcm(ShortArray(60 * rate * 2) { (32_000 * sin(2 * PI * 200 * (it / 2) / rate)).toInt().toShort() }, 0)
        val deck = DeckEngine(loud, 5.0 * rate, rate / 2.0, 0.0, 60L * rate)
        deck.press(DeckPad.ECHO, true)
        deck.run(2.0)
        deck.press(DeckPad.ECHO, false)
        deck.motor = false
        deck.run(1.5)
        val early = rms(deck.run(0.5))
        deck.run(4.0)
        assertTrue("$early", early > 500 && rms(deck.run(0.5)) < early / 20)
    }

    @Test
    fun `sarkinin sonraki bolumu duyulmadan devralir`() {
        val deck = DeckEngine(song(20), 10.0 * rate, rate / 2.0, 0.0, 60L * rate)
        deck.run(0.5)
        deck.swap(song(20, 5L * rate))
        val x = deck.run(1.0)
        assertTrue(click(x) < 420)
        deck.run(9.0)
        assertTrue("yirmi saniyeden sonrası yeni bölümde", rms(deck.run(1.0)) > 5_000)
    }

    @Test
    fun `sarkinin iki ucundan disari cikmaz`() {
        val deck = deck(0.2, 20)
        deck.grab()
        deck.turn(-9e9)
        deck.run(1.0)
        assertEquals(0.0, deck.place, 1.0)
        deck.turn(9e9)
        repeat(4) { deck.run(1.0) }
        deck.letGo()
        deck.run(1.0)
        assertEquals(20.0 * rate - 1, deck.place, 1.0)
    }
}
