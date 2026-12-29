package com.eren.muzik.mix

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sin

class HandsTest {
    private fun shape(period: Double = 0.5, end: Double = 200.0) = SongShape(0.0, end, 0.0, end, BeatGrid(0.0, period, 0.95, 0.95), BeatGrid(0.0, period, 0.95, 0.95), 0)

    /** [turn] saniyelerinde renk değişen, [sings] saniyelerinde söylenen parça. */
    private fun heard(shape: SongShape, from: Double, to: Double, turns: List<Double>, sings: (Double) -> Boolean = { false }): Heard {
        val size = ((to - from) * Ear.RATE).toInt()
        fun at(i: Int) = from + i / Ear.RATE.toDouble()
        return Heard(
            shape,
            Ear(DoubleArray(size) { if (sings(at(it))) 0.9 else 0.05 }, DoubleArray(size) { -14.0 }, DoubleArray(size) { 0.7 }, Array(size) { i -> DoubleArray(4) { turns.count { it <= at(i) } % 2 * 1.0 } }, Array(size) { DoubleArray(12) { 1 / 12.0 } }),
            from,
        )
    }

    @Test
    fun `cumle basi bulunur, gecis orada el degistirir`() {
        // Ölçü iki saniye. Bölümler sekiz ölçüde bir, 6. saniyeden başlayarak değişiyor: cümle ne sıfırda ne ölçü sayısının katında.
        val song = heard(shape(), 0.0, 76.0, listOf(6.0, 22.0, 38.0, 54.0, 70.0))
        val phrase = song.phrases(BeatGrid(0.0, 0.5, 0.95, 0.95))
        val best = (0 until 32).map { it * 2.0 }.sortedByDescending(phrase).take(4).toSet()
        assertEquals(setOf(6.0, 22.0, 38.0, 54.0), best)
        assertTrue(phrase(14.0) > phrase(10.0))
        assertEquals("kısa parçada bilinmez", 0.0, heard(shape(), 0.0, 12.0, emptyList()).phrases(BeatGrid(0.0, 0.5, 0.95, 0.95))(4.0), 0.0)
        val going = heard(shape(), 152.0, 200.0, listOf(158.0, 174.0, 190.0))
        val plan = Scout.plan(going, song, 1, together = true)!!
        val swap = plan.from + plan.swap * plan.periodA
        assertEquals("$plan", 0.0, abs((swap - 158) / 16 - Math.round((swap - 158) / 16)), 0.01)
    }

    @Test
    fun `ayni numara ust uste yapilmaz`() {
        val hands = Hands(true, recent = listOf(MixStyle.SINK, MixStyle.WASH, MixStyle.BLEND))
        assertEquals(MixStyle.SINK, hands.pick(listOf(MixStyle.WASH, MixStyle.BLEND, MixStyle.SINK)))
        assertEquals("başka seçenek yoksa en eskisi", MixStyle.WASH, hands.pick(listOf(MixStyle.BLEND, MixStyle.WASH)))
        assertTrue(Hands(true, 0.6).lifts && Hands(true, -0.6).calms)
        assertTrue("yalnız DJ'de", !Hands(false, 0.6).lifts && !Hands(true, 0.2).lifts)
        val seen = ArrayList<MixStyle>()
        val a = heard(shape(), 152.0, 200.0, listOf(168.0, 184.0))
        val b = heard(shape(0.505), 0.0, 76.0, listOf(16.0, 32.0))
        repeat(9) { seen += Scout.plan(a, b, 1, together = true, Hands(true, recent = seen.toList()))!!.style }
        assertTrue("$seen", seen.zipWithNext().none { (x, y) -> x == y } && seen.toSet().size >= 3)
    }

    @Test
    fun `listelerin gecisi hep ayni kalir`() {
        val a = heard(shape(), 152.0, 200.0, listOf(168.0, 184.0))
        val b = heard(shape(0.505), 0.0, 76.0, listOf(16.0, 32.0))
        assertEquals(1, List(5) { Scout.plan(a, b, 7, together = true)!! }.toSet().size)
    }

    @Test
    fun `sarki son nakaratinin ardindan birakilir, cok erken ya da bos yere degil`() {
        fun at(last: Double?) = shape().copy(hook = Hook(50.0, 42.0, 98.0, last = last)).leaves()
        assertEquals(150.0, at(150.0)!!, 0.0)
        assertNull("sonuna yakın", at(185.0))
        assertNull("daha yarısı", at(100.0))
        assertNull(at(null))
        assertNull(shape().leaves())
        val early = shape().leaving(150.0)
        assertEquals(156.0, early.bodyEnd, 0.0)
        assertTrue(early.end <= 180.0 && early.tail == null)
        val song = FakeSong.make(124.0, 60, 0.3)
        val grid = beatsIn(FakeSong.pcm(song).let { Pcm(it.samples, 48_000L * 90) })!!
        assertEquals(124.0, grid.bpm, 0.3)
        assertTrue("şarkının saniyesiyle", grid.first > 90)
    }

    @Test
    fun `iki kisi soylerken biri geri cekilir, sonda iz kalmaz`() {
        val plan = MixPlan(160.0, 4.0, 32, 0.5, 0.5)
        val a = heard(shape(), 152.0, 200.0, emptyList()) { true }
        val b = heard(shape(), 0.0, 76.0, emptyList()) { true }
        val ride = Ride.of(plan, a, b)!!
        assertTrue("başta söz gidenin", ride.coming(4.0) > 0.7 && ride.going(4.0) < 0.05)
        assertTrue("sonra gelenin", ride.going(11.0) > 0.7 && ride.coming(11.0) < 0.05)
        assertEquals(0.0, ride.coming(plan.length), 1e-6)
        assertNull("sırayla söylüyorlarsa gerek yok", Ride.of(plan, heard(shape(), 152.0, 200.0, emptyList()) { it < 165 }, heard(shape(), 0.0, 76.0, emptyList()) { it > 14 }))
        assertNull(Ride.of(MixPlan(190.0, 0.0, 0, 0.0, 0.0), a, b))
    }

    @Test
    fun `geri cekilen yalniz ortadaki sestir`() {
        // Gelende ortada 880, yanda 1.500 hertz.
        fun pcm(middle: Double, side: Double) = Pcm(ShortArray(48_000 * 60 * 2) { i ->
            val t = i / 2 / 48_000.0
            val m = 5_000 * sin(2 * PI * middle * t)
            val s = 3_000 * sin(2 * PI * side * t)
            (if (i % 2 == 0) m + s else m - s).toInt().toShort()
        }, 0)
        val a = pcm(400.0, 700.0)
        val b = pcm(880.0, 1_500.0)
        val plan = MixPlan(20.0, 4.0, 32, 0.5, 0.5)
        val count = (plan.length * Ride.RATE).toInt() + 2
        val ride = Ride(FloatArray(count), FloatArray(count) { if (it in 40..70) Ride.MOST else 0f })
        fun tone(mix: Mix, hz: Double, sign: Int): Double {
            var re = 0.0
            var im = 0.0
            for (n in 5 * 48_000 until 6 * 48_000) {
                val x = (mix.sound[2 * n] + sign * mix.sound[2 * n + 1]) / 65_536.0
                re += x * cos(2 * PI * hz * n / 48_000)
                im += x * sin(2 * PI * hz * n / 48_000)
            }
            return 10 * log10(re * re + im * im + 1e-9)
        }
        val plain = MixRender.render(plan, a, b, 0.0, 0.0)
        val mixed = MixRender.render(plan.copy(ride = ride), a, b, 0.0, 0.0)
        assertTrue("ortadaki ses çekildi: ${tone(mixed, 880.0, 1) - tone(plain, 880.0, 1)}", tone(mixed, 880.0, 1) - tone(plain, 880.0, 1) in -16.0..-9.0)
        assertEquals("yandaki kaldı", 0.0, tone(mixed, 1_500.0, -1) - tone(plain, 1_500.0, -1), 2.0)
        for (n in 0 until Mix.BLEND) assertEquals("sonu gelenin kendisi", b.samples[2 * (mixed.join.toInt() + n)].toDouble(), mixed.sound[2 * (mixed.length + n)].toDouble(), 3.0)
        assertNotNull(mixed)
    }
}
