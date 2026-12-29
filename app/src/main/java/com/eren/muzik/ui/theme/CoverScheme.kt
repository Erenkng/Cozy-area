package com.eren.muzik.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.core.graphics.ColorUtils

/**
 * Kapağın renginden Material 3 renk takımı, koyu. Ton ve doygunluk HCT'dedir (Google'ın duvar kâğıdından renk çıkardığı uzay);
 * her rolün tonu Material'ın koyu düzenindekiyle aynı, bu yüzden yazı her kapakta okunur. Doygunluk kapağınkine göre: canlı
 * kapak canlı, gri kapak gri kalır, uydurma renk verilmez.
 */
internal fun coverScheme(seed: Int): ColorScheme {
    val hct = FloatArray(3).also { ColorUtils.colorToM3HCT(seed, it) }
    val hue = hct[0]
    val plain = hct[1] < GRAY
    val main = if (plain) hct[1] else hct[1].coerceIn(36f, 60f)
    fun tone(chroma: Float, tone: Int, turn: Float = 0f) = Color(ColorUtils.M3HCTToColor((hue + turn).mod(360f), chroma, tone.toFloat()))
    fun first(at: Int) = tone(main, at)
    fun second(at: Int) = tone(main * 0.45f, at)
    fun third(at: Int) = tone(main * 0.70f, at, 60f)

    // Zemin de kapağın tonundan hafifçe pay alır.
    fun ground(at: Int) = tone(if (plain) hct[1] * 0.4f else 9f, at)
    fun quiet(at: Int) = tone(if (plain) hct[1] * 0.5f else 13f, at)
    return darkColorScheme(
        primary = first(80), onPrimary = first(20), primaryContainer = first(30), onPrimaryContainer = first(90), inversePrimary = first(40),
        secondary = second(80), onSecondary = second(20), secondaryContainer = second(30), onSecondaryContainer = second(90),
        tertiary = third(80), onTertiary = third(20), tertiaryContainer = third(30), onTertiaryContainer = third(90),
        background = ground(6), onBackground = ground(90), surface = ground(6), onSurface = ground(90),
        surfaceVariant = quiet(30), onSurfaceVariant = quiet(80), surfaceTint = first(80), inverseSurface = ground(90), inverseOnSurface = ground(20),
        outline = quiet(60), outlineVariant = quiet(30),
        surfaceDim = ground(6), surfaceBright = ground(24), surfaceContainerLowest = ground(4), surfaceContainerLow = ground(10), surfaceContainer = ground(12), surfaceContainerHigh = ground(17), surfaceContainerHighest = ground(22),
    )
}

/** Bundan az doygun kapak gri sayılır. */
private const val GRAY = 10f

/** İki takım arasında [part] kadar yol; şarkı değişince renkler atlamaz. Uygulamanın kullandığı roller. */
internal fun lerp(from: ColorScheme, to: ColorScheme, part: Float): ColorScheme {
    if (part >= 1f) return to
    fun mix(role: ColorScheme.() -> Color) = lerp(from.role(), to.role(), part)
    return to.copy(
        primary = mix { primary }, onPrimary = mix { onPrimary }, primaryContainer = mix { primaryContainer }, onPrimaryContainer = mix { onPrimaryContainer },
        secondary = mix { secondary }, onSecondary = mix { onSecondary }, secondaryContainer = mix { secondaryContainer }, onSecondaryContainer = mix { onSecondaryContainer },
        tertiary = mix { tertiary }, onTertiary = mix { onTertiary }, tertiaryContainer = mix { tertiaryContainer }, onTertiaryContainer = mix { onTertiaryContainer },
        background = mix { background }, onBackground = mix { onBackground }, surface = mix { surface }, onSurface = mix { onSurface }, surfaceVariant = mix { surfaceVariant }, onSurfaceVariant = mix { onSurfaceVariant },
        outline = mix { outline }, outlineVariant = mix { outlineVariant },
        surfaceContainerLowest = mix { surfaceContainerLowest }, surfaceContainerLow = mix { surfaceContainerLow }, surfaceContainer = mix { surfaceContainer }, surfaceContainerHigh = mix { surfaceContainerHigh }, surfaceContainerHighest = mix { surfaceContainerHighest },
    )
}
