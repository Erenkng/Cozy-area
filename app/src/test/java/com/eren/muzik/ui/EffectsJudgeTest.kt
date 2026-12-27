package com.eren.muzik.ui

import com.eren.muzik.ui.motion.EffectsLevel
import org.junit.Assert.assertEquals
import org.junit.Test

class EffectsJudgeTest {
    @Test
    fun `tek takilma dusurmez, surerse basamak basamak hafifler`() {
        val judge = EffectsJudge()
        assertEquals(EffectsLevel.FULL, judge.window(300, 90, false))
        assertEquals(EffectsLevel.FULL, judge.window(300, 3, false))
        judge.window(300, 90, false)
        assertEquals(EffectsLevel.BALANCED, judge.window(300, 60, false))
        judge.window(300, 90, false)
        assertEquals(EffectsLevel.LIGHT, judge.window(300, 60, false))
    }

    @Test
    fun `uzun sure rahatsa geri cikar, en cok iki kez`() {
        val judge = EffectsJudge()
        fun slow() = repeat(2) { judge.window(300, 90, false) }
        fun calm() = repeat(12) { judge.window(300, 0, false) }
        slow(); calm()
        assertEquals(EffectsLevel.FULL, judge.level)
        slow(); calm()
        assertEquals(EffectsLevel.FULL, judge.level)
        slow(); calm()
        assertEquals("gidip gelmez", EffectsLevel.BALANCED, judge.level)
    }

    @Test
    fun `isinan telefonda hemen hafifler, duran ekran sayilmaz`() {
        val judge = EffectsJudge()
        repeat(5) { assertEquals(EffectsLevel.FULL, judge.window(20, 20, false)) }
        assertEquals(EffectsLevel.LIGHT, judge.window(0, 0, true))
    }
}
