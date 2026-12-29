package com.eren.muzik.ui

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import com.eren.muzik.ui.theme.AppTheme
import com.eren.muzik.ui.theme.Ink
import com.eren.muzik.ui.theme.OnSolid
import com.eren.muzik.ui.theme.Skin
import com.eren.muzik.ui.theme.Solid
import com.eren.muzik.ui.theme.plate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SkinTest {
    private val paint = darkColorScheme()

    @After
    fun back() = Skin.wear(AppTheme.COVER, paint)

    @Test
    fun `renkler giyilen gorunusten gelir`() {
        Skin.wear(AppTheme.COVER, paint)
        assertEquals(Color.White, Ink)
        assertEquals(Color.White, Solid)
        assertEquals(Color.Black.copy(alpha = 0.2f), plate(0.2f))
        Skin.wear(AppTheme.MATERIAL, paint)
        assertTrue(Skin.flat)
        assertEquals(paint.onSurface, Ink)
        assertEquals(paint.primary to paint.onPrimary, Solid to OnSolid)
        assertEquals(paint.surfaceContainerHigh, plate(0.2f))
    }

    @Test
    fun `bilinmeyen ayar ilk gorunustur`() {
        assertEquals(AppTheme.COVER, AppTheme.of(null))
        assertEquals(AppTheme.COVER, AppTheme.of("BASKA"))
        assertEquals(AppTheme.MATERIAL, AppTheme.of("MATERIAL"))
    }
}
