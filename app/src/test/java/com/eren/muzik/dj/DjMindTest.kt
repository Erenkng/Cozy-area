package com.eren.muzik.dj

import com.eren.muzik.dj.DjRemark.Kind
import java.text.Normalizer
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DjMindTest {
    private val zone = ZoneId.of("Europe/Istanbul")
    private fun at(day: Int, hour: Int) = LocalDateTime.of(2026, 12, day, hour, 30).atZone(zone).toInstant().toEpochMilli()
    private fun opened(seen: Long, now: Long) = DjMind().apply { open(seen, now, zone) }

    @Test
    fun `acilista yalniz gercek olani soyler`() {
        // 25 Aralık 2026 cuma.
        assertEquals(DjRemark(Kind.BACK, 5), opened(at(17, 23), at(22, 9)).remark(opening = true, apology = false))
        assertEquals(DjRemark(Kind.LATE), opened(at(22, 20), at(23, 2)).remark(true, false))
        assertEquals(DjRemark(Kind.WEEKEND), opened(at(24, 20), at(25, 19)).remark(true, false))
        assertNull(opened(at(24, 20), at(25, 10)).remark(true, false))
        assertNull("hiç tanışmadık", opened(0, at(22, 9)).remark(true, false))
    }

    @Test
    fun `yilbasi sozu gunde bir kez ve yalniz aciksa`() {
        fun on(seen: Long, now: Long, festive: Boolean = true) = DjMind().apply { open(seen, now, zone, festive) }.remark(true, false)?.kind
        val first = LocalDateTime.of(2027, 1, 1, 14, 0).atZone(zone).toInstant().toEpochMilli()
        assertEquals(Kind.YEAR_END, on(at(29, 20), at(30, 10)))
        assertNull("o gün daha önce açıldı", on(at(30, 9), at(30, 10)))
        assertEquals(Kind.NEW_YEAR, on(at(25, 9), first))
        assertNull(on(at(29, 20), at(30, 10), festive = false))
        assertNull("henüz erken", on(at(9, 20), at(10, 10)))
    }

    @Test
    fun `degistirmeleri sayar, ucuncuden sonra sayisini soyler`() {
        val mind = opened(0, at(22, 9))
        repeat(2) { mind.changed(); assertEquals(DjRemark(Kind.CHANGED), mind.remark(false, false)) }
        mind.changed()
        assertEquals(DjRemark(Kind.RESTLESS, 3), mind.remark(false, false))
        mind.refused()
        assertEquals(DjRemark(Kind.REFUSED), mind.remark(false, false))
        // Yeni oturumda sayaç baştan.
        mind.open(at(22, 9), at(22, 12), zone)
        mind.changed()
        assertEquals(DjRemark(Kind.CHANGED), mind.remark(false, false))
    }

    @Test
    fun `sekiz sarkida bir seriyi fark eder, atlayinca bastan sayar`() {
        val mind = opened(0, at(22, 9))
        repeat(8) { mind.heard(true) }
        assertEquals(DjRemark(Kind.STREAK, 8), mind.remark(false, false))
        repeat(4) { mind.heard(true) }
        assertTrue("aynı gözlem üst üste gelmez", mind.remark(false, false)?.kind != Kind.STREAK)
        repeat(4) { mind.heard(true) }
        assertEquals(DjRemark(Kind.STREAK, 16), mind.remark(false, false))
        mind.heard(false)
        repeat(8) { mind.heard(true) }
        assertEquals(DjRemark(Kind.STREAK, 8), mind.remark(false, false))
    }

    @Test
    fun `kendi fikrini uc bolumde bir soyler, ozur dilerken susar`() {
        val mind = opened(0, at(22, 9))
        assertEquals(listOf(null, null, Kind.ASIDE, null, null, Kind.ASIDE), List(6) { mind.remark(false, false)?.kind })
        repeat(5) { assertNull(mind.remark(false, apology = true)) }
    }

    @Test
    fun `sayilar okundugu gibi yazilir`() {
        assertEquals("on iki", TurkishNumbers.words(12))
        assertEquals("bin dokuz yüz doksan dört", TurkishNumbers.words(1994))
        assertEquals("iki bin on", TurkishNumbers.words(2010))
        assertEquals("yüz bir", TurkishNumbers.words(101))
        assertEquals("sıfır", TurkishNumbers.words(0))
        assertEquals("iki bin onlardan üç şarkı", TurkishNumbers.spell("2010’lardan 3 şarkı"))
    }

    @Test
    fun `model yazisi harflerine ayrilir ve noktayla biter`() {
        assertEquals("<tr>" + Normalizer.normalize("Şarkı, güzel.", Normalizer.Form.NFKD) + "</tr>", Supertonic.prepare("Şarkı , güzel"))
        assertEquals(1, Supertonic.sentences("Kısa söz. Bir daha.").size)
        assertTrue(Supertonic.sentences("Uzun bir cümle burada duruyor. ".repeat(12)).all { it.length <= 220 })
    }

    @Test
    fun `sozcukler sirayla baslar ve ses yuzdesi kulaga gore iner`() {
        val starts = wordStarts("Tamam, sardım. Başka yerden giriyorum.")
        assertEquals(5, starts.size)
        assertEquals(0f, starts.first(), 0f)
        assertTrue(starts.zipWithNext().all { (a, b) -> a < b } && starts.last() < 1f)
        assertEquals(1f, voiceGain(100), 0f)
        assertTrue(voiceGain(50) < 0.35f && voiceGain(0) == 0f)
    }

    @Test
    fun `ses hep ayni yukseklikte cikar, tasmaz`() {
        val quiet = FloatArray(20_000) { kotlin.math.sin(it * 0.05f) * 0.05f }
        val loud = FloatArray(20_000) { kotlin.math.sin(it * 0.05f) * 0.9f }
        assertEquals(Supertonic.level(quiet).max(), Supertonic.level(loud).max(), 0.03f)
        val spike = quiet.copyOf().also { it[100] = 1f }
        assertTrue(Supertonic.level(spike).max() <= 0.951f)
    }
}
