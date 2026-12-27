package com.eren.muzik.settings

import com.eren.muzik.ui.motion.Effects
import com.eren.muzik.ui.motion.EffectsLevel
import com.eren.muzik.ui.motion.Power
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BatterySaverTest {
    private fun BatterySaver.spent() = listOf(beats, flows, frames == 0, transitions, mixes, shakes, holdsScreen, !black, fillsGaps)

    @After
    fun back() {
        Power.saver = BatterySaver.OFF
        Effects.level = EffectsLevel.FULL
    }

    @Test
    fun `her derece oncekinden az harcar, kapali hicbir seye dokunmaz`() {
        assertEquals("kapalı ve dört derece", 5, BatterySaver.entries.size)
        assertTrue(BatterySaver.OFF.spent().all { it } && BatterySaver.OFF.lightness == 0)
        BatterySaver.entries.zipWithNext().forEach { (less, more) ->
            less.spent().zip(more.spent()).forEach { (a, b) -> assertTrue("$more", a || !b) }
            assertTrue("$more", more.spent().count { it } < less.spent().count { it } && more.lightness >= less.lightness)
        }
        assertEquals(BatterySaver.OFF, BatterySaver.of("yok"))
    }

    @Test
    fun `tasarruf efektleri hafifletir ama agirlastirmaz, kapaninca secim geri gelir`() {
        Effects.level = EffectsLevel.FULL
        Power.saver = BatterySaver.LIGHT
        assertEquals(EffectsLevel.BALANCED, Effects.level)
        Power.saver = BatterySaver.MOST
        assertEquals(EffectsLevel.LIGHT, Effects.level)
        Power.saver = BatterySaver.OFF
        assertEquals(EffectsLevel.FULL, Effects.level)
        Effects.level = EffectsLevel.LIGHT
        Power.saver = BatterySaver.LIGHT
        assertEquals(EffectsLevel.LIGHT, Effects.level)
    }
}
