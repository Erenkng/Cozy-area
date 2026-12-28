package com.eren.muzik.ui.wallpaper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class WallSceneTest {
    private val red = List(4) { 0xFFFF0000.toInt() }
    private val blue = List(4) { 0xFF0000FF.toInt() }
    private fun scene() = WallScene(red, Random(1))
    private fun WallScene.run(seconds: Float, flow: Float, beat: Float = 0f) = repeat((seconds * 30).toInt()) { step(1 / 30f, flow, beat) }

    @Test
    fun `muzik durunca akis yavaslar ve kare cizimi biter`() {
        val scene = scene()
        scene.run(3f, 1f)
        assertTrue(scene.pace > 0.95f)
        assertFalse(scene.still)
        val before = scene.time
        scene.run(0.3f, 0f)
        assertTrue("aniden durmaz", scene.time > before && !scene.still)
        scene.run(4f, 0f)
        assertTrue(scene.still)
        val stopped = scene.time
        scene.run(5f, 0f)
        assertEquals(stopped, scene.time, 0f)
    }

    @Test
    fun `vurus hizla kabarir, yavasca iner ve akisi iter`() {
        val scene = scene()
        scene.run(3f, 1f)
        scene.step(1 / 30f, 1f, 1f)
        scene.step(1 / 30f, 1f, 1f)
        assertTrue("${scene.pulse}", scene.pulse > 0.9f)
        scene.step(1 / 30f, 1f, 0f)
        assertTrue(scene.pulse > 0.6f)
        val calm = scene().apply { run(5f, 1f) }.let { val a = it.time; it.run(2f, 1f); it.time - a }
        val lively = scene().apply { run(5f, 1f, 0.5f) }.let { val a = it.time; it.run(2f, 1f, 0.5f); it.time - a }
        assertTrue(lively > calm * 2)
    }

    @Test
    fun `sarki degisince renk gecer, ayni renkte bir sey olmaz`() {
        val scene = scene()
        scene.recolor(red, soft = true)
        assertTrue(scene.go >= 1f)
        scene.recolor(blue, soft = true)
        assertEquals(red, scene.before)
        assertEquals(blue, scene.now)
        assertEquals(0f, scene.go, 0f)
        // Dururken de geçiş sonuna kadar oynar.
        assertFalse(scene.still)
        scene.run(WallScene.CHANGE_SECONDS + 0.2f, 0f)
        assertEquals(1f, scene.go, 0f)
        assertTrue(scene.still)
        scene.recolor(red, soft = false)
        assertEquals(1f, scene.go, 0f)
        assertEquals(red, scene.now)
    }

    @Test
    fun `dokunus halkasi yayilir ve biter, birikmez`() {
        val scene = scene()
        repeat(9) { scene.touch(it * 10f, 5f) }
        assertTrue(scene.ripples.size <= 4)
        assertFalse(scene.still)
        scene.run(WallScene.RIPPLE_SECONDS + 0.2f, 0f)
        assertTrue(scene.still)
    }

    @Test
    fun `uzun aradan sonra sicramaz`() {
        val scene = scene()
        scene.run(3f, 1f)
        val before = scene.time
        scene.step(3_600f, 1f, 0f)
        assertTrue(scene.time - before < 0.2f)
    }

    @Test
    fun `pil tasarrufunda hic akmaz, istenirse muzik dururken agir akar`() {
        assertEquals(0f, WallPace.flow(playing = true, always = true, flows = false), 0f)
        assertEquals(1f, WallPace.flow(playing = true, always = false, flows = true), 0f)
        assertEquals(0f, WallPace.flow(playing = false, always = false, flows = true), 0f)
        assertTrue(WallPace.flow(playing = false, always = true, flows = true) in 0.1f..0.6f)
        assertTrue(WallPace.gapMs(playing = true, light = true) > WallPace.gapMs(playing = true, light = false))
    }

    @Test
    fun `cift dokunus yakin ve art arda olmali`() {
        val tap = DoubleTap()
        assertFalse(tap.hit(100f, 100f, 1_000, 60f))
        assertTrue(tap.hit(110f, 105f, 1_200, 60f))
        // Üçüncüsü yeni bir ikiliye başlar.
        assertFalse(tap.hit(110f, 105f, 1_350, 60f))
        assertFalse(DoubleTap().run { hit(0f, 0f, 1_000, 60f); hit(300f, 0f, 1_200, 60f) })
        assertFalse(DoubleTap().run { hit(0f, 0f, 1_000, 60f); hit(0f, 0f, 1_900, 60f) })
    }

    @Test
    fun `ayar yazilir ve okunur, bozugu ilk halidir`() {
        val tuning = WallTuning(WallStyle.RECORD, 60, always = true, tapPlays = true)
        assertEquals(tuning, WallTuning.restore(tuning.save()))
        for (bad in listOf(null, "", "YOK;1;0;0", "SILK;1")) assertEquals(WallTuning(), WallTuning.restore(bad))
    }
}
