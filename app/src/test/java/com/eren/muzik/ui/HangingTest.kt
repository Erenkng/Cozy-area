package com.eren.muzik.ui

import com.eren.muzik.ui.components.Pace
import com.eren.muzik.ui.components.Rope
import com.eren.muzik.ui.components.Swings
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HangingTest {
    private fun seconds(many: Float, frame: Float = 0.025f, step: (Float) -> Unit) { val pace = Pace(); var now = 0f; while (now <= many) { pace.run(now, step); now += frame } }

    @Test
    fun `itilen sarkac savrulur, sonra durur`() {
        val one = Swings(1, { 50f }, 0.85f)
        one.push(0, 5f)
        var far = 0f
        seconds(2f) { one.step(it); far = maxOf(far, abs(one.angle[0])) }
        assertTrue("$far", far in 0.4f..1.2f)
        seconds(12f) { one.step(it) }
        assertTrue(abs(one.angle[0]) < 0.01f)
    }

    @Test
    fun `ip uclarindan ayrilmaz, uzamaz, ayni yere doner`() {
        val rope = Rope(0f, 400f, 10f, 30f, 10, 4_000f)
        seconds(6f) { rope.step(it) }
        val rested = rope.y[5]
        assertEquals(40f, rested, 6f)
        repeat(9) { rope.push(it + 1, 900f, -900f) }
        var most = 0f
        seconds(1f) { rope.step(it); most = maxOf(most, abs(rope.y[5] - rested)); assertTrue(rope.x.all { x -> x in -40f..440f }) }
        assertTrue("$most", most > 5f)
        seconds(15f) { rope.step(it) }
        assertEquals(rested, rope.y[5], 0.5f)
        assertEquals(0f, rope.x[0], 0f)
        assertEquals(400f, rope.x[10], 0f)
        assertTrue(rope.still())
    }

    @Test
    fun `kare araligi degisse de sonuc ayni`() {
        fun after(frame: Float) = Swings(1, { 50f }, 0.85f).also { one -> one.push(0, 4f); seconds(1f, frame) { one.step(it) } }.angle[0]
        assertEquals(after(0.0083f), after(0.05f), 0.12f)
    }

    @Test
    fun `cok sert ve art arda itilse de patlamaz`() {
        val rope = Rope(0f, 400f, 10f, 30f, 10, 4_000f)
        val many = Swings(3, { 60f }, 0.85f)
        seconds(5f) { repeat(9) { i -> rope.push(i + 1, 600f, 600f) }; many.push(1, 50f); rope.step(it); many.step(it) }
        assertTrue(rope.x.all { it.isFinite() && abs(it) < 2_000 } && many.angle.all { it.isFinite() })
    }
}
