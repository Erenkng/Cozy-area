package com.eren.muzik.mix

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class DjMixingTest {
    private val grid = BeatGrid(0.0, 0.5, 0.95, 0.95)
    private val song = SongShape(0.0, 220.0, 1.0, 218.0, grid, grid, 0, hook = Hook(58.0, 50.0, 106.0, grid.copy(first = 50.0), grid.copy(first = 90.0), last = 170.0))
    private fun with(leave: DjMixing.Leave, enter: DjMixing.Enter = DjMixing.Enter.START) = DjMixing(leave, enter)

    @Test
    fun `sarkidan secilen yerde cikilir`() {
        assertEquals("ilk nakarattan sonra", 106.0, song.leaves(with(DjMixing.Leave.CHORUS))!!, 0.0)
        assertEquals(170.0, song.leaves(with(DjMixing.Leave.LAST_CHORUS))!!, 0.0)
        assertNull(song.leaves(with(DjMixing.Leave.END)))
        assertNull("nakaratı bilinmiyorsa sonuna dek", song.copy(hook = null).leaves(with(DjMixing.Leave.CHORUS)))
        val late = song.copy(hook = song.hook!!.copy(to = 205.0, from = 150.0))
        assertEquals("sona yakın nakaratta öteki", 170.0, late.leaves(with(DjMixing.Leave.CHORUS))!!, 0.0)
    }

    @Test
    fun `nakaratindan girilir, sure ona gore sayilir`() {
        val chorus = with(DjMixing.Leave.CHORUS, DjMixing.Enter.CHORUS)
        val entered = song.entering(chorus)
        assertEquals(50.0, entered.start, 0.0)
        assertEquals(58.0, entered.bodyStart, 0.0)
        assertEquals("sonu aynı kalır", song.end, entered.end, 0.0)
        assertEquals("nakaratı ve ardındaki geçiş", 60.0, song.played(chorus)!!, 0.0)
        assertEquals(174.0, song.played(DjMixing())!!, 0.0)
        assertNull(song.played(with(DjMixing.Leave.END)))
        assertEquals("nakarattan sonuna", 170.0, song.played(with(DjMixing.Leave.END, DjMixing.Enter.CHORUS))!!, 0.0)
        val early = song.copy(hook = song.hook!!.copy(from = 4.0))
        assertSame("nakarat zaten başta", early, early.entering(chorus))
    }

    @Test
    fun `kapatilan efekt yapilmaz`() {
        val only = Hands(true, mixing = DjMixing(off = DjMixing.EFFECTS.toSet() - MixStyle.JET - MixStyle.RISE))
        assertEquals(MixStyle.JET, only.pick(listOf(MixStyle.BLEND, MixStyle.JET)))
        assertEquals("uygunların hepsi kapalıysa aynı türden açık olan", MixStyle.RISE, only.pick(listOf(MixStyle.ECHO, MixStyle.REVERB)))
        assertEquals(MixStyle.JET, only.pick(listOf(MixStyle.WASH)))
        val none = Hands(true, mixing = DjMixing(off = DjMixing.EFFECTS.toSet()))
        assertTrue(!none.blends && !none.cuts)
        assertTrue("listelerde ayar geçmez", none.copy(pro = false).blends)
    }

    @Test
    fun `ayar saklanir, bozugu varsayilanla okunur`() {
        for (preset in DjMixing.Preset.entries) {
            assertEquals(preset.mixing, DjMixing.of(preset.mixing.toText()))
            assertEquals(preset, preset.mixing.preset)
        }
        val own = DjMixing(DjMixing.Leave.CHORUS, DjMixing.Enter.START, DjMixing.Length.LONG, setOf(MixStyle.SPIN, MixStyle.WASH), ride = false, echo = false)
        assertEquals(own, DjMixing.of(own.toText()))
        assertNull(own.preset)
        assertEquals(DjMixing(), DjMixing.of(null))
        assertEquals(DjMixing(), DjMixing.of("x;y"))
    }

    @Test
    fun `uzunluk secimi gecise yansir, hepsi kapaliysa sade gecer`() {
        fun heard(from: Double, to: Double): Heard {
            val size = ((to - from) * Ear.RATE).toInt()
            return Heard(
                SongShape(0.0, 200.0, 0.0, 200.0, grid, grid, 0),
                Ear(DoubleArray(size) { 0.05 }, DoubleArray(size) { -14.0 }, DoubleArray(size) { 0.7 }, Array(size) { i -> DoubleArray(4) { ((from + i / Ear.RATE.toDouble()) / 16).toInt() % 2 * 1.0 } }, Array(size) { DoubleArray(12) { 1 / 12.0 } }),
                from,
            )
        }
        val a = heard(152.0, 200.0)
        val b = heard(0.0, 76.0)
        fun plan(mixing: DjMixing) = Scout.plan(a, b, 1, together = true, Hands(true, mixing = mixing))!!
        assertTrue(plan(DjMixing(length = DjMixing.Length.LONG)).beats >= 32)
        assertTrue(plan(DjMixing(length = DjMixing.Length.SHORT)).beats <= 16)
        assertEquals(MixStyle.FADE, plan(DjMixing(off = DjMixing.EFFECTS.toSet())).style)
        assertTrue("yalnız kesen efektler", plan(DjMixing(off = setOf(MixStyle.BLEND, MixStyle.WASH, MixStyle.SINK, MixStyle.JET))).style.cuts)
        assertTrue("yalnız üst üste binenler", !plan(DjMixing(off = DjMixing.EFFECTS.filter { it.cuts }.toSet())).style.cuts)
    }
}
