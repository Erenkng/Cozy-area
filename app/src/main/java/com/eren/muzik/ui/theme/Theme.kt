package com.eren.muzik.ui.theme

import com.eren.muzik.ui.motion.Power
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.toArgb
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eren.muzik.R

private val Outfit = FontFamily(
    Font(R.font.outfit_regular, FontWeight.Normal),
    Font(R.font.outfit_semibold, FontWeight.SemiBold),
    Font(R.font.outfit_bold, FontWeight.Bold),
    Font(R.font.outfit_extrabold, FontWeight.ExtraBold),
)

/** Akan sözler: iri, sıkı ve çok kalın. */
val LyricStyle = TextStyle(fontFamily = Outfit, fontWeight = FontWeight.ExtraBold, fontSize = 33.sp, lineHeight = 41.sp, letterSpacing = (-0.6).sp)

/** Yalnız logoda ve "Beğendiklerim"in kapağında. Düz kullanılır; geçişe girmez. */
val Brand = Color(0xFFF6F1E7)
val BrandInk = Color(0xFF1D1D1F)

/** Seçilen tasarım: "Kapak Rengi", koyu (docs/tasarim.md). */
private val DarkColors = darkColorScheme(
    // Uygulamanın kendi vurgu rengi yoktur; çalan kapaktan gelir (SongAccent). Çalan yokken beyazdır.
    primary = Color(0xFFF5F5F7),
    onPrimary = Color(0xFF0C0C0E),
    // Verilmezse Material'ın moru gelir.
    primaryContainer = Color(0xFF333338),
    onPrimaryContainer = Color(0xFFF5F5F7),
    inversePrimary = Color(0xFF3A3A40),
    secondary = Color(0xFFD2D2D7),
    onSecondary = Color(0xFF1D1D1F),
    secondaryContainer = Color(0xFF3A3A40),
    onSecondaryContainer = Color(0xFFF5F5F7),
    tertiary = Color(0xFFD2D2D7),
    onTertiary = Color(0xFF1D1D1F),
    tertiaryContainer = Color(0xFF3A3A40),
    onTertiaryContainer = Color(0xFFF5F5F7),
    outline = Color(0xFF8E8E93),
    outlineVariant = Color(0xFF3A3A40),
    background = Color(0xFF121214),
    onBackground = Color(0xFFF5F5F7),
    surface = Color(0xFF121214),
    onSurface = Color(0xFFF5F5F7),
    onSurfaceVariant = Color(0xFFB2B2B6),
    surfaceVariant = Color(0xFF222226),
    surfaceContainerLowest = Color(0xFF0D0D0F),
    surfaceContainerLow = Color(0xFF1B1B1E),
    surfaceContainer = Color(0xFF222226),
    surfaceContainerHigh = Color(0xFF2A2A2F),
    surfaceContainerHighest = Color(0xFF333338),
    inverseSurface = Color(0xFFF5F5F7),
    inverseOnSurface = Color(0xFF121214),
)

val CoverShape = RoundedCornerShape(10.dp)

@Composable
fun MuzikTheme(content: @Composable () -> Unit) {
    val base = Typography()
    MaterialTheme(
        colorScheme = if (Power.saver.black) DarkColors.copy(background = Color.Black, surface = Color.Black) else DarkColors,
        shapes = Shapes(large = RoundedCornerShape(20.dp), medium = RoundedCornerShape(14.dp), small = RoundedCornerShape(10.dp)),
        typography = Typography(
            headlineLarge = base.headlineLarge.copy(fontFamily = Outfit, fontWeight = FontWeight.Bold, fontSize = 30.sp),
            headlineSmall = base.headlineSmall.copy(fontFamily = Outfit, fontWeight = FontWeight.Bold, fontSize = 25.sp),
            titleMedium = base.titleMedium.copy(fontFamily = Outfit, fontWeight = FontWeight.Bold, fontSize = 18.sp),
            bodyLarge = base.bodyLarge.copy(fontFamily = Outfit),
            bodyMedium = base.bodyMedium.copy(fontFamily = Outfit),
            bodySmall = base.bodySmall.copy(fontFamily = Outfit, fontSize = 13.sp),
            labelLarge = base.labelLarge.copy(fontFamily = Outfit, fontWeight = FontWeight.SemiBold, fontSize = 15.sp),
            labelSmall = base.labelSmall.copy(fontFamily = Outfit),
            titleLarge = base.titleLarge.copy(fontFamily = Outfit, fontWeight = FontWeight.Bold),
            titleSmall = base.titleSmall.copy(fontFamily = Outfit),
            labelMedium = base.labelMedium.copy(fontFamily = Outfit, fontSize = 13.sp),
        ),
        content = content,
    )
}

/** Altındaki her şeyin vurgu rengi çalan kapağın rengidir; zeminde okunacak kadar açılır. */
@Composable
fun SongAccent(coverColor: Int?, content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val accented = remember(coverColor, colors) {
        if (coverColor == null) colors else colors.copy(primary = Color(ReadableColor.accent(coverColor, colors.background.toArgb())), onPrimary = Color(0xFF141416))
    }
    MaterialTheme(accented, content = content)
}
