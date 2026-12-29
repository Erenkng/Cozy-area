package com.eren.muzik.ui

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import com.eren.muzik.ui.theme.AppTheme
import com.eren.muzik.ui.theme.Ink
import com.eren.muzik.ui.theme.OnSolid
import com.eren.muzik.ui.theme.Skin
import com.eren.muzik.ui.theme.Solid
import com.eren.muzik.ui.theme.plate
import com.eren.muzik.ui.theme.coverScheme
import com.eren.muzik.ui.theme.ReadableColor
import androidx.compose.ui.graphics.toArgb
import kotlinx.coroutines.test.runTest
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
    fun `kapaktan cikan takimda yazi okunur, renk kapagin tonundadir`() {
        val covers = (0 until 360 step 30).map { androidx.core.graphics.ColorUtils.M3HCTToColor(it.toFloat(), 50f, 55f) } + 0xFF777777.toInt() + 0xFF000000.toInt() + 0xFFFFFFFF.toInt()
        for (cover in covers) {
            val made = coverScheme(cover)
            for ((ink, ground) in listOf(
                made.onSurface to made.surface, made.onSurfaceVariant to made.surfaceContainerHigh, made.onPrimary to made.primary, made.onPrimaryContainer to made.primaryContainer,
                made.onSecondaryContainer to made.secondaryContainer, made.onTertiaryContainer to made.tertiaryContainer, made.primary to made.surfaceContainer,
            )) assertTrue("${Integer.toHexString(cover)}", ReadableColor.contrast(ink.toArgb(), ground.toArgb()) >= 4.5)
            val own = FloatArray(3).also { androidx.core.graphics.ColorUtils.colorToM3HCT(cover, it) }
            val main = FloatArray(3).also { androidx.core.graphics.ColorUtils.colorToM3HCT(made.primary.toArgb(), it) }
            if (own[1] > 20) assertTrue("ton ${own[0]} ${main[0]}", minOf((own[0] - main[0]).mod(360f), (main[0] - own[0]).mod(360f)) < 12) else assertTrue("gri kalır", main[1] < 12)
        }
    }

    @Test
    fun `sarki calarken kapak, susunca duvar kagidi`() = runTest {
        Skin.wear(AppTheme.MATERIAL, paint)
        Skin.tint(null)
        assertEquals(paint, Skin.colors)
        Skin.tint(0xFFD8246C.toInt())
        val pink = Skin.colors!!
        assertEquals(coverScheme(0xFFD8246C.toInt()).primary, pink.primary)
        Skin.tint(0xFF2E7D32.toInt())
        assertTrue(Skin.colors!!.primary != pink.primary)
        Skin.tint(null)
        assertEquals(paint.primary, Skin.colors!!.primary)
    }

    @Test
    fun `bilinmeyen ayar ilk gorunustur`() {
        assertEquals(AppTheme.COVER, AppTheme.of(null))
        assertEquals(AppTheme.COVER, AppTheme.of("BASKA"))
        assertEquals(AppTheme.MATERIAL, AppTheme.of("MATERIAL"))
    }
}
