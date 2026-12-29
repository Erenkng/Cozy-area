package com.eren.muzik.mix

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.sin
import kotlin.random.Random

/** Bilinen tempolu, davullu ve akorlu sahte şarkı. */
internal object FakeSong {
    fun make(bpm: Double, seconds: Int, first: Double, rate: Int = Pcm.RATE, root: Double = 220.0, fadeOut: Int = 0, quietIntro: Int = 0, seed: Int = 1, swing: Double = 0.0): DoubleArray {
        val out = DoubleArray(seconds * rate)
        val random = Random(seed)
        for (i in out.indices) {
            val t = i / rate.toDouble()
            for (f in doubleArrayOf(1.0, 1.26, 1.498, 2.0)) out[i] += 0.03 * sin(2 * PI * root * f * t)
        }
        fun hit(at: Double, decay: Double, amount: Double, tone: Double?) {
            val from = (at * rate).toInt()
            for (n in 0 until (decay * 6 * rate).toInt()) {
                val i = from + n
                if (i !in out.indices) continue
                val e = exp(-n / (decay * rate))
                out[i] += amount * e * if (tone != null) sin(2 * PI * tone * n / rate) else random.nextDouble() * 2 - 1
            }
        }
        val period = 60 / bpm
        var beat = 0
        while (first + beat * period < seconds) {
            val at = first + beat * period + if (swing > 0) random.nextDouble() * swing else 0.0
            if (beat % 4 == 0) hit(at, 0.09, 0.5, 55.0) else if (beat % 4 == 2) hit(at, 0.07, 0.25, 60.0)
            if (beat % 2 == 1) hit(at, 0.05, 0.22, null)
            hit(at, 0.012, 0.10, null)
            hit(at + period / 2, 0.012, 0.07, null)
            beat++
        }
        for (i in out.indices) {
            val t = i / rate.toDouble()
            if (fadeOut > 0) out[i] *= ((seconds - t) / fadeOut).coerceIn(0.0, 1.0)
            if (t < quietIntro) out[i] *= 0.12
        }
        return out
    }

    fun shape(song: DoubleArray, rate: Int = Pcm.RATE) = RhythmMeter(rate).also { meter -> song.forEach(meter::add) }.result()

    fun pcm(song: DoubleArray, from: Int = 0, to: Int = song.size) = Pcm(ShortArray((to - from) * 2) { (song[from + it / 2] * 32_767).toInt().coerceIn(-32_768, 32_767).toShort() }, from.toLong())
}

class MixTest {
    private fun off(time: Double, first: Double, period: Double) = ((time - first) / period).let { abs(it - Math.round(it)) * period }

    @Test
    fun `sarkinin sonuna sarilinca kalan yerde yine karisir`() {
        val a = FakeSong.make(120.0, 120, 0.3)
        val b = FakeSong.make(122.0, 100, 0.2, seed = 2)
        val sides = MixSides(FakeSong.shape(a)!!, FakeSong.shape(b)!!, FakeSong.pcm(a, 70 * Pcm.RATE), FakeSong.pcm(b, 0, 78 * Pcm.RATE), 1)
        for (after in listOf(80.0, 95.0, 104.0, 110.0, 114.0)) {
            val plan = checkNotNull(sides.late(after)) { "$after" }
            assertTrue("$after: ${plan.from}", plan.from >= after && plan.from + plan.length <= 120.05)
            val near = sides.around(plan)
            val mix = MixRender.render(plan, near.going, near.coming, 0.0, 0.0)
            assertTrue(mix.sound.any { abs(it.toInt()) > 3_000 })
        }
        assertNull("iki saniyede karışmaz", sides.late(118.0))
    }

    @Test
    fun `tempo ve vuruslarin yeri bulunur`() {
        for ((i, bpm) in listOf(75.0, 92.3, 104.0, 120.0, 127.96, 140.0, 172.0).withIndex()) {
            val first = 0.21 + i * 0.07
            val rate = if (i % 2 == 0) 44_100 else 48_000
            val shape = FakeSong.shape(FakeSong.make(bpm, 100, first, rate, seed = i), rate)!!
            for ((where, grid) in listOf("baş" to shape.head!!, "son" to shape.tail!!)) {
                val folded = listOf(grid.bpm, grid.bpm * 2, grid.bpm / 2).minBy { abs(it - bpm) }
                assertEquals("$bpm $where", bpm, folded, bpm * 0.0015)
                assertTrue("$bpm $where güven ${grid.trust}", grid.trust > 0.8)
                // Bölümün iki ucunda da vuruşun üstünde.
                for (k in listOf(0, 40, 80)) assertTrue("$bpm $where kayma ${off(grid.first + k * grid.period, first, 30 / bpm)}", off(grid.first + k * grid.period, first, 30 / bpm) < 0.012)
            }
        }
    }

    @Test
    fun `olcu basi bulunur, tempo kayiyorsa guvenilmez`() {
        val grid = FakeSong.shape(FakeSong.make(120.0, 90, 0.4))!!.head!!
        assertTrue("${off(grid.first, 0.4, 2.0)}", off(grid.first, 0.4, 2.0) < 0.02)
        val free = FakeSong.shape(FakeSong.make(100.0, 90, 0.4, swing = 0.45))!!
        assertTrue("${free.head} ${free.tail}", (free.head?.trust ?: 0.0) < 0.8)
        val random = Random(5)
        val noise = FakeSong.shape(DoubleArray(48_000 * 60) { random.nextDouble() * 0.2 - 0.1 })!!
        assertTrue("${noise.head}", (noise.head?.trust ?: 0.0) < 0.8)
        assertNull("çok kısa", FakeSong.shape(FakeSong.make(120.0, 20, 0.4)))
    }

    @Test
    fun `sessiz bas, kisilan son ve ton`() {
        val shape = FakeSong.shape(DoubleArray(48_000 * 2) + FakeSong.make(120.0, 100, 0.0, fadeOut = 20, quietIntro = 12) + DoubleArray(48_000 * 3))!!
        assertEquals(2.0, shape.start, 0.15)
        assertTrue("${shape.end}", shape.end in 95.0..102.2)
        assertEquals(14.0, shape.bodyStart, 1.5)
        assertTrue("${shape.bodyEnd}", shape.bodyEnd in 86.0..97.0)
        assertEquals("La majör", 9, FakeSong.shape(FakeSong.make(120.0, 60, 0.0))!!.key)
        assertTrue(MixPlan.fits(0, 7) && MixPlan.fits(0, 9 + 12) && MixPlan.fits(5, 5) && MixPlan.fits(null, 3))
        assertFalse(MixPlan.fits(0, 6) || MixPlan.fits(0, 1))
    }

    @Test
    fun `hiz gidenden gelene duzgunce gecer`() {
        val plan = MixPlan(180.0, 2.0, 32, 0.5, 0.52)
        assertEquals("başta gidenin hızı", 2.0, (plan.beatAt(0.01) - plan.beatAt(0.0)) / 0.01, 0.01)
        assertEquals(32.0, plan.beatAt(plan.length), 1e-6)
        assertEquals("sonda gelenin hızı", 1 / 0.52, (plan.beatAt(plan.length) - plan.beatAt(plan.length - 0.01)) / 0.01, 0.01)
        assertEquals(2.0 + 32 * 0.52, plan.join, 1e-9)
    }

    /** İki uydurma şarkıyı dinleyip geçişi seçer. */
    private fun plan(a: DoubleArray, b: DoubleArray): MixPlan {
        val pa = FakeSong.pcm(a)
        val pb = FakeSong.pcm(b)
        return Scout.plan(Heard(FakeSong.shape(a)!!, Ear.of(pa), 0.0), Heard(FakeSong.shape(b)!!, Ear.of(pb), 0.0), pa, pb, 1)!!
    }

    /** Karışımın bir yerindeki vuruşların zamanı: en güçlü yükselişler. */
    private fun beats(sound: ShortArray, from: Int, to: Int): BeatGrid = FakeSong.shape(DoubleArray((to - from)) { sound[2 * (from + it)] / 32_768.0 }.let { part -> DoubleArray(maxOf(part.size, 48_000 * 31)) { part[it % part.size] } })!!.head!!

    @Test
    fun `karisim iki ucta sarkilarla ayni, ortada vuruslar ust uste`() {
        val a = FakeSong.make(120.0, 100, 0.3, seed = 1)
        val b = FakeSong.make(125.0, 100, 0.5, seed = 2, root = 329.6)
        val plan = plan(a, b)
        assertEquals(125.0, 60 / plan.periodB, 0.2)
        assertTrue(plan.beats >= 8)
        val pa = FakeSong.pcm(a)
        val pb = FakeSong.pcm(b)
        val most = maxOf((1 until pa.frames).maxOf { abs(pa.samples[2 * it] - pa.samples[2 * it - 2]) }, (1 until pb.frames).maxOf { abs(pb.samples[2 * it] - pb.samples[2 * it - 2]) })
        val blends = listOf(MixStyle.WASH, MixStyle.LOOP, MixStyle.BLEND, MixStyle.SINK, MixStyle.JET, MixStyle.SOFT, MixStyle.MASH)
        val mixes = blends.map { style -> MixRender.render(plan.copy(style = style), pa, pb, 0.0, 0.0) }
        for ((style, mix) in blends zip mixes) {
            assertEquals((mix.length + Mix.BLEND) * 2, mix.sound.size)
            for (n in 0 until Mix.BLEND) assertEquals("$style başı giden", pa.samples[2 * (mix.from.toInt() + n)].toDouble(), mix.sound[2 * n].toDouble(), 60.0)
            for (n in 0 until Mix.BLEND) assertEquals("$style sonu gelen", pb.samples[2 * (mix.join.toInt() + n)].toDouble(), mix.sound[2 * (mix.length + n)].toDouble(), 3.0)
            assertTrue("$style çıtlamaz", (1 until mix.sound.size / 2).maxOf { abs(mix.sound[2 * it] - mix.sound[2 * it - 2]) } <= most * 2)
            assertTrue("$style taşmaz", mix.sound.maxOf { abs(it.toInt()) } < 32_100)
        }
        assertEquals("her tür başka duyulur", mixes.size, mixes.map { it.sound.contentHashCode() }.toSet().size)
        val mix = mixes[blends.indexOf(MixStyle.BLEND)]
        // Bir vuruş gidende neredeyse gelende de orada.
        for (beat in 0..plan.beats) {
            val atA = plan.from + beat * plan.periodA
            val atB = plan.cue + beat * plan.periodB
            assertTrue("$beat", off(atA, 0.3, 0.25) < 0.02 && off(atB, 0.5, 0.24) < 0.02)
        }
        assertTrue(mix.sound.maxOf { abs(it.toInt()) } < 32_000)
        assertNotNull(beats(mix.sound, 0, mix.length))
    }

    @Test
    fun `bir arada calarken iki ezgi de duyulur, davul el degistirir`() {
        val a = FakeSong.make(120.0, 100, 0.3, seed = 1, root = 220.0)
        val b = FakeSong.make(122.0, 100, 0.5, seed = 2, root = 330.0)
        val plan = MixPlan(60.3, 10.5, 48, 0.5, 60 / 122.0, style = MixStyle.MASH, swap = 32.0)
        val mix = MixRender.render(plan, FakeSong.pcm(a), FakeSong.pcm(b), 0.0, 0.0)
        assertTrue(mix.sound.maxOf { abs(it.toInt()) } < 32_100)
        /** [hz] çevresindeki en güçlü ses, desibel: hız değişirken ses bir iki hertz oynar. */
        fun tone(near: Double, at: Double): Double = (-8..8).maxOf { step ->
            val hz = near + step * 0.5
            var re = 0.0
            var im = 0.0
            val from = (at * 48_000).toInt()
            for (n in 0 until 48_000) (mix.sound[2 * (from + n)] / 32_768.0).let { x -> re += x * kotlin.math.cos(2 * PI * hz * n / 48_000); im += x * sin(2 * PI * hz * n / 48_000) }
            10 * log10((re * re + im * im) / 48_000.0 / 48_000.0 + 1e-15)
        }
        val before = tone(440.0, 0.2)
        // Sekizinci vuruştan son çeyreğe: ikisi de var.
        for (at in listOf(8.0, 12.0, 17.0)) {
            assertTrue("$at giden ${tone(440.0, at)} başta $before", tone(440.0, at) > before - 9)
            assertTrue("$at gelen ${tone(660.0, at)}", tone(660.0, at) > before - 9)
        }
        assertTrue("sonda giden çekilir", tone(440.0, plan.length - 1.05) < before - 12)
    }

    @Test
    fun `yuksek sesler tasmaz, sade gecis yuksekligi korur`() {
        val loud = DoubleArray(48_000 * 100) { 0.95 * sin(2 * PI * 440 * it / 48_000) }
        val other = DoubleArray(48_000 * 100) { 0.95 * sin(2 * PI * 623 * it / 48_000) }
        val plan = MixPlan(92.0, 0.0, 0, 0.0, 0.0)
        val mix = MixRender.render(plan, FakeSong.pcm(loud), FakeSong.pcm(other), 0.0, 0.0)
        assertTrue(mix.sound.maxOf { abs(it.toInt()) } <= 32_000)
        val quiet = MixRender.render(plan, FakeSong.pcm(loud), FakeSong.pcm(other), -12.0, -12.0)
        fun level(from: Int) = 10 * log10((from until from + 9_600).sumOf { quiet.sound[2 * it].toDouble().let { x -> x * x } } / 9_600)
        for (at in 0 until quiet.length - 9_600 step 24_000) assertEquals("$at", level(0), level(at), 1.0)
    }

    @Test
    fun `kesimli geciste gelen tam olcu basinda butun gucuyle girer`() {
        val a = FakeSong.make(120.0, 100, 0.3, seed = 1)
        val b = FakeSong.make(97.0, 100, 0.5, seed = 2, root = 329.6)
        val pa = FakeSong.pcm(a)
        val pb = FakeSong.pcm(b)
        val chosen = plan(a, b)
        for (style in MixStyle.entries.filter { it.cuts }) {
            val plan = chosen.copy(style = style)
            assertTrue(plan.style.cuts)
            assertEquals("kesim gidenin ölçü başında", 0.0, off(plan.from + plan.length / 2, 0.3, 0.5), 0.02)
            assertEquals("gelen ölçü başından", 0.0, off(plan.cue, 0.5, 60 / 97.0), 0.02)
            val mix = MixRender.render(plan, pa, pb, 0.0, 0.0)
            for (n in 0 until Mix.BLEND) assertEquals("başı giden", pa.samples[2 * (mix.from.toInt() + n)].toDouble(), mix.sound[2 * n].toDouble(), 60.0)
            for (n in 0 until Mix.BLEND) assertEquals("sonu gelen", pb.samples[2 * (mix.join.toInt() + n)].toDouble(), mix.sound[2 * (mix.length + n)].toDouble(), 3.0)
            val cue = (mix.join - mix.length / 2).toInt()
            fun power(at: Int, sample: (Int) -> Double) = (at until at + 24_000).sumOf { sample(it).let { x -> x * x } }
            // Kesimden hemen sonra duyulan, gelenin kendisidir; üstünde yalnız sönen yankı var.
            val rest = power(0) { mix.sound[2 * (mix.length - 24_000 + it)] - pb.samples[2 * (cue + mix.length / 2 - 24_000 + it)].toDouble() }
            val whole = power(0) { pb.samples[2 * (cue + mix.length / 2 - 24_000 + it)].toDouble() }
            assertTrue("yankı sönmüş: ${rest / whole}", rest < whole * 0.01)
            assertTrue(mix.sound.maxOf { abs(it.toInt()) } < 32_100)
            if (plan.style == MixStyle.BRAKE) {
                val cut = mix.length / 2
                fun loud(from: Int) = (from until from + 2_400).sumOf { mix.sound[2 * it].toDouble().let { x -> x * x } }
                assertTrue("plak durunca sessizlik", loud(cut - 3_000) < loud(cut - 60_000) * 0.05)
            }
            // Hiçbir yerde çıt yok: komşu iki örnek arasında şarkıların kendisinden sert sıçrama olmaz.
            val most = maxOf((1 until pa.frames).maxOf { abs(pa.samples[2 * it] - pa.samples[2 * it - 2]) }, (1 until pb.frames).maxOf { abs(pb.samples[2 * it] - pb.samples[2 * it - 2]) })
            assertTrue("${plan.style}", (1 until mix.length).maxOf { abs(mix.sound[2 * it] - mix.sound[2 * it - 2]) } <= most * 1.3)
        }
    }
}
