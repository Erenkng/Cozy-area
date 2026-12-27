package com.eren.muzik.ui

import com.eren.muzik.ui.components.WinterItem
import com.eren.muzik.ui.components.WinterLook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WinterLookTest {
    @Test
    fun `her parca ayri kapanir ve saklanir`() {
        val look = WinterLook().with(WinterItem.CANE, false).with(WinterItem.TREE, false).with(WinterItem.TREE, true).copy(amount = 80, speed = 10)
        assertFalse(look.has(WinterItem.CANE))
        assertTrue(look.has(WinterItem.TREE) && look.has(WinterItem.SNOW))
        assertEquals(look, WinterLook.restore(look.save()))
        assertEquals("hiç ayarlanmadıysa hepsi açık", WinterLook(), WinterLook.restore(null))
        assertEquals("bozuk kayıt", WinterLook(setOf(WinterItem.GIFT)), WinterLook.restore("999;x;GIFT,YOK"))
    }

    @Test
    fun `ilk degerlerde yogunluk ve hiz eskisi gibi`() {
        assertEquals(1f, WinterLook().share, 1e-6f)
        assertEquals(1f, WinterLook().pace, 1e-6f)
        assertTrue(WinterLook(speed = 0).pace > 0f)
    }
}
