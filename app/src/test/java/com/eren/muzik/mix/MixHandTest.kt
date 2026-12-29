package com.eren.muzik.mix

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

class MixHandTest {
    private fun shape(bpm: Double?, key: Int = 0, end: Double = 200.0) = SongShape(0.4, end, 12.0, end - 8, bpm?.let { BeatGrid(0.5, 60 / it, 1.0, 1.0) }, bpm?.let { BeatGrid(end - 40, 60 / it, 1.0, 1.0) }, key)

    @Test
    fun `hizi uymayan sarkilar ust uste binmez, vurusu bilinmeyen yalniz sade gecer`() {
        assertTrue(MixHand.styles(shape(120.0), shape(124.0)).containsAll(MixStyle.entries))
        assertTrue("yarı hız aynı yürür", MixHand.together(shape(140.0), shape(70.0)))
        val far = MixHand.styles(shape(120.0), shape(95.0))
        assertTrue(far.none(MixHand::overlaps) && MixStyle.ECHO in far && MixStyle.FADE in far)
        assertEquals(listOf(MixStyle.FADE), MixHand.styles(shape(null), shape(120.0)))
    }

    @Test
    fun `el degistirme ani olcu basina oturur, plan oraya duser`() {
        val a = shape(120.0)
        val b = shape(126.0)
        for (style in MixStyle.entries) for (length in listOf(4, 8, 16, 32)) {
            val choice = MixHand.fit(MixChoice(style, length, 183.3, 21.7), a, b)
            val plan = MixHand.plan(choice, a, b)!!
            assertEquals(choice, MixHand.fit(choice, a, b))
            assertEquals("$style", choice.copy(length = if (style.cuts) 16 else choice.length), MixHand.of(plan).let { it.copy(leave = choice.leave.takeIf { x -> abs(x - it.leave) < 1e-6 } ?: it.leave, enter = choice.enter.takeIf { x -> abs(x - it.enter) < 1e-6 } ?: it.enter) }.let { if (style.cuts) it.copy(length = 16) else it })
            if (style != MixStyle.FADE) assertEquals("$style", 0.0, ((choice.leave - a.tail!!.first) / 2.0).let { abs(it - Math.round(it)) }, 1e-6)
            assertTrue("$style $plan", plan.from >= a.bodyEnd - Scout.TAIL && plan.cue >= 0 && plan.join < b.bodyStart + Scout.HEAD)
        }
    }

    @Test
    fun `ucuk secimler de okunan bolumun icine cekilir`() {
        val dice = Random(5)
        repeat(3_000) {
            val a = shape(if (it % 7 == 0) null else dice.nextDouble(62.0, 180.0), dice.nextInt(24), dice.nextDouble(45.0, 400.0))
            val b = shape(if (it % 11 == 0) null else dice.nextDouble(62.0, 180.0), dice.nextInt(24), dice.nextDouble(45.0, 400.0))
            val choice = MixChoice(MixStyle.entries.random(dice), listOf(4, 8, 12, 16, 32, 99).random(dice), dice.nextDouble(-50.0, 500.0), dice.nextDouble(-50.0, 500.0))
            val plan = MixHand.plan(choice, a, b)!!
            assertTrue("$choice $plan $a", plan.from >= a.bodyEnd - Scout.TAIL - 1e-6 && plan.from > 0 && plan.cue >= -1e-6)
            assertTrue("$choice $plan $b", plan.join <= b.bodyStart + Scout.HEAD)
            // En uzunu: dakikada 62 vuruşta 32 vuruş, gelen yüzde on iki yavaş.
            assertTrue("$choice $plan", plan.length in 2.0..32.9)
        }
        assertNull(MixHand.plan(MixChoice(null, 0, 150.0, 5.0), shape(120.0), shape(120.0)))
    }

    @Test
    fun `elle kurulan gecis calinabilir`() {
        fun pcm(from: Double, to: Double, hz: Double) = Pcm(ShortArray(((to - from) * Pcm.RATE).toInt() * 2) { i -> val t = from + i / 2 / 48_000.0; (sin(2 * PI * hz * t) * 9_000 * (1 - (t * 2) % 1)).toInt().toShort() }, (from * Pcm.RATE).toLong())
        val a = shape(120.0)
        val b = shape(120.0, 7)
        val going = pcm(140.0, 201.0, 220.0)
        val coming = pcm(0.0, 90.0, 330.0)
        for (style in MixStyle.entries) {
            val mix = MixRender.render(MixHand.plan(MixChoice(style, 16, 184.0, 20.0), a, b)!!, going, coming, 0.0, 0.0)
            assertTrue("$style", mix.length > Pcm.RATE && mix.sound.maxOf { abs(it.toInt()) } in 3_000..32_767)
        }
    }

    @Test
    fun `uyumlu siralama komsulari yaklastirir, hicbir sarkiyi yitirmez`() {
        val dice = Random(9)
        val songs = List(60) { MixSong(it.toLong(), if (it % 13 == 5) null else dice.nextDouble(70.0, 170.0), dice.nextInt(24)) }
        val order = MixSorter.arrange(songs)
        assertEquals(songs.map { it.id }.toSet(), order.toSet())
        assertEquals(songs.size, order.size)
        assertEquals("ilk şarkı yerinde", 0L, order.first())
        val byId = songs.associateBy { it.id }
        val known = order.mapNotNull { byId.getValue(it).takeIf { song -> song.bpm != null } }
        assertTrue(MixSorter.total(known) < 0.4 * MixSorter.total(songs.filter { it.bpm != null }))
        assertEquals("ölçülmeyenler sonda", songs.filter { it.bpm == null }.map { it.id }, order.takeLast(songs.count { it.bpm == null }))
        assertEquals(listOf(3L, 1L), MixSorter.arrange(listOf(MixSong(3, 100.0, 1), MixSong(1, null, null))))
        val start = System.nanoTime()
        MixSorter.arrange(List(500) { MixSong(it.toLong(), dice.nextDouble(70.0, 170.0), dice.nextInt(24)) })
        assertTrue((System.nanoTime() - start) / 1_000_000 < 4_000)
    }

    @Test
    fun `uyum ve ton adlari`() {
        val la = MixSong(1, 120.0, 21)
        assertEquals("Am", keyName(21))
        assertEquals("F#", keyName(6))
        assertEquals(MixMatch.GOOD, MixHand.match(la, MixSong(2, 124.0, 0)))
        assertEquals(MixMatch.TEMPO, MixHand.match(la, MixSong(2, 61.0, 6)))
        assertEquals(MixMatch.FAR, MixHand.match(la, MixSong(2, 150.0, 0)))
        assertEquals(MixMatch.UNKNOWN, MixHand.match(la, MixSong(2, null, 0)))
        assertFalse(MixHand.lengths(MixStyle.LOOP).contains(8))
    }

    @Test
    fun `dalga sesin yerini ve basini gosterir`() {
        val pcm = Pcm(ShortArray(4 * Pcm.RATE * 2) { i -> val t = i / 2 / 48_000.0; if (t < 1) 0 else if (t < 2) (20_000 * sin(2 * PI * 60 * t)).toInt().toShort() else (10_000 * sin(2 * PI * 5_000 * t)).toInt().toShort() }, 48_000)
        val wave = Wave.of(pcm)
        assertEquals(1.0, wave.start, 1e-9)
        assertEquals(5.0, wave.end, 0.02)
        assertTrue(wave.high[50] < 0.01f && wave.high[150] > 0.9f && wave.high[300] in 0.4f..0.6f)
        assertTrue("${wave.low[150]} ${wave.low[300]}", wave.low[150] > 0.7f && wave.low[300] < 0.1f)
    }
}
