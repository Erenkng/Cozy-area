package com.eren.muzik.dj

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DjMoodTest {
    @Test
    fun `harman iki duyguya birden uyani one alir`() {
        val blend = DjBlend.of(listOf(DjMood.ENERGETIC, DjMood.SAD))
        val middle = blend.fits(DjFeel(0.3, minor = true), 2020)
        assertTrue(middle > blend.fits(DjFeel(1.4, minor = false), 2020))
        assertTrue(middle > blend.fits(DjFeel(-0.8, minor = true), 2020))
        // Pay büyüyünce o duyguya yaklaşır.
        val fast = blend.share(90)
        assertTrue(fast.fits(DjFeel(1.3), 2020) > fast.fits(DjFeel(-0.6), 2020))
        assertTrue(DjMood.NOSTALGIC.fits(DjFeel(0.0), 1995) > DjMood.NOSTALGIC.fits(DjFeel(0.0), 2024))
    }

    @Test
    fun `en cok uc duygu secilir, paylari yuz eder ve saklanir`() {
        val all = DjMood.entries.take(4).fold(DjBlend()) { blend, mood -> blend.toggle(mood) }
        assertEquals(DjMood.entries.slice(1..3), all.moods)
        assertEquals(100, all.parts.values.sum())
        assertEquals(all, DjBlend.restore(all.save()))
        val two = all.toggle(DjMood.entries[1]).share(70)
        assertEquals(listOf(70, 30), two.parts.values.toList())
        assertEquals(two, DjBlend.restore(two.save()))
        assertEquals(DjBlend(), DjBlend.restore("bozuk:5,,SAD"))
        assertEquals(DjBlend(), DjBlend.restore(null))
        assertEquals(listOf(DjMood.SAD), DjBlend.restore("SAD:40").moods)
    }
}
