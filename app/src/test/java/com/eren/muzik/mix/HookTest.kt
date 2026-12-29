package com.eren.muzik.mix

import com.eren.muzik.data.db.SongShapeEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.pow
import kotlin.random.Random

class HookTest {
    /** [parts]: harf, saniye, desibel. Aynı harf aynı akorlarla çalar; üstünde her seferinde başka bir gürültü. */
    private fun notes(parts: List<Triple<Char, Int, Double>>, seed: Int): Pair<FloatArray, FloatArray> {
        val random = Random(seed)
        val seconds = parts.sumOf { it.second }
        val notes = FloatArray(seconds * 10 * 24)
        val power = FloatArray(seconds * 100)
        var from = 0
        for ((letter, length, db) in parts) {
            val tune = Random(letter.code * 7)
            val chords = List(8) { List(3) { tune.nextInt(12) } + (12 + tune.nextInt(12)) }
            for (n in 0 until length * 10) {
                val chord = chords[n / 20 % 8]
                for (k in 0 until 24) notes[((from * 10 + n) * 24) + k] = ((if (k in chord) 1.0 else 0.12) * (0.6 + 0.8 * random.nextDouble())).toFloat()
            }
            for (n in 0 until length * 100) power[from * 100 + n] = (0.05 * 10.0.pow(db / 10) * (0.7 + 0.6 * random.nextDouble())).toFloat()
            from += length
        }
        return notes to power
    }

    @Test
    fun `en cok yinelenen ve yukselen yer nakarattir`() {
        // Giriş, kıta, nakarat, kıta, nakarat, köprü, nakarat, kapanış. Kıta da yineleniyor ama daha sönük ve iki kez.
        val song = listOf(Triple('I', 14, -6.0), Triple('A', 34, -3.0), Triple('N', 28, 0.0), Triple('A', 34, -3.0), Triple('N', 28, 0.0), Triple('K', 22, -4.0), Triple('N', 28, 0.5), Triple('S', 12, -8.0))
        val doors = listOf(48.0, 110.0, 160.0)
        repeat(6) { seed ->
            val (notes, power) = notes(song, seed)
            val (found, last) = HookFinder.find(notes, power, 0.0, 200.0)!!
            assertTrue("$found", doors.any { abs(it - found) <= 5 })
            assertTrue("son nakarat 188'de biter: $last", abs(188 - last!!) <= 8)
        }
    }

    @Test
    fun `yinelemeyen sarkida dolu yer verilir, kisa sarkida hic`() {
        val (notes, power) = notes(listOf(Triple('A', 40, -8.0), Triple('B', 40, 0.0), Triple('C', 40, -8.0)), 1)
        assertTrue(HookFinder.chorus(notes, power, 0.0, 120.0)!! in 34.0..62.0)
        assertNull(HookFinder.chorus(notes, power, 0.0, 50.0))
        assertNull("yinelenen yok", HookFinder.find(notes, power, 0.0, 120.0)!!.second)
    }

    @Test
    fun `bolum sarkinin icinde kalir, saklanip okununca ayni`() {
        assertEquals(40.0 to 96.0, HookFinder.around(48.0, 2.0, 200.0))
        assertEquals("baştaki nakarat", 2.0 to 58.0, HookFinder.around(4.0, 2.0, 200.0))
        assertEquals("sondaki nakarat", 144.0 to 200.0, HookFinder.around(190.0, 2.0, 200.0))
        val shape = FakeSong.shape(FakeSong.make(120.0, 150, 0.2))!!
        val hook = shape.hook!!
        assertTrue(hook.from >= shape.bodyStart && hook.to <= shape.bodyEnd && hook.to - hook.from > 50)
        assertEquals(120.0, hook.head!!.bpm, 0.5)
        val back = SongShapeEntity.of(1, shape).shape()!!.hook!!
        assertEquals(hook.from, back.from, 1e-3)
        assertEquals(hook.tail!!.period, back.tail!!.period, 1e-9)
        assertEquals(77.5, SongShapeEntity.of(1, shape.copy(hook = hook.copy(last = 77.5))).shape()!!.hook!!.last!!, 1e-9)
        assertNull("0.58.1'in satırı", SongShapeEntity.readHook("48.0;40.0;96.0;;")!!.last)
        assertNull(SongShapeEntity.readHook("bozuk"))
        assertNull(SongShapeEntity.of(1, shape.copy(hook = null)).shape()!!.hook)
    }

    @Test
    fun `nakaratlar arasindaki gecis bolumun icindedir`() {
        val a = FakeSong.make(120.0, 200, 0.3, seed = 1)
        val b = FakeSong.make(123.0, 200, 0.5, seed = 2)
        val one = FakeSong.shape(a)!!.onlyHook()
        val two = FakeSong.shape(b)!!.onlyHook()
        val pa = FakeSong.pcm(a)
        val pb = FakeSong.pcm(b)
        fun heard(shape: SongShape, pcm: Pcm, from: Double, to: Double) = pcm.part(from, to).let { Heard(shape, Ear.of(it), it.start / 48_000.0) to it }
        val (ha, sa) = heard(one, pa, one.bodyEnd - Scout.TAIL, one.end)
        val (hb, sb) = heard(two, pb, two.start - 0.6, two.end)
        val plan = Scout.plan(ha, hb, sa, sb, 1)!!
        assertTrue("$plan", plan.from + plan.length / 2 > one.start + 20 && plan.from + plan.length <= one.end + 0.1)
        assertTrue("$plan ${two.start}", plan.cue >= two.start - 0.7 && plan.join < two.end - 15)
        assertNotNull(MixRender.render(plan, sa, sb, 0.0, 0.0))
    }

    @Test
    fun `nakarati olmayan sarki oldugu gibi kalir`() {
        val shape = SongShape(0.0, 200.0, 1.0, 199.0, null, null, 0)
        assertEquals(shape, shape.onlyHook())
    }
}
