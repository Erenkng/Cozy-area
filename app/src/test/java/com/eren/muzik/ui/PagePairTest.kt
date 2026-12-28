package com.eren.muzik.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class PagePairTest {
    @Test
    fun `yeni sayfa gelirken serit bir sayfa kayar`() {
        // Sağdan girecek sayfa dışarıda, eskisi sağda.
        assertEquals(2f, pairPlace(1f, emptyList()))
        assertEquals(1f, pairPlace(0f, listOf(1f)))
        // Yarı yolda ikisi de yarım sayfa kaymıştır.
        assertEquals(1.5f, pairPlace(0.5f, emptyList()))
        assertEquals(0.5f, pairPlace(0f, listOf(0.5f)))
        // Vardı: açılan sağda, geldiğin solda, daha eskisi dışarıda.
        assertEquals(1f, pairPlace(0f, emptyList()))
        assertEquals(0f, pairPlace(0f, listOf(0f)))
        assertEquals(-1f, pairPlace(0f, listOf(0f, 0f)))
    }
}
