package com.eren.muzik.ui.theme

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

/** Seçilen tasarım: "Kapak Rengi", koyu (docs/tasarim.md). */
private val DarkColors = darkColorScheme(
    primary = Color(0xFF8FB4FF),
    onPrimary = Color(0xFF0C0C0E),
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
    inversePrimary = Color(0xFF2B55B0),
)

val CoverShape = RoundedCornerShape(10.dp)

@Composable
fun MuzikTheme(content: @Composable () -> Unit) {
    val base = Typography()
    MaterialTheme(
        colorScheme = DarkColors,
        shapes = Shapes(large = RoundedCornerShape(20.dp), medium = RoundedCornerShape(14.dp), small = RoundedCornerShape(10.dp)),
        typography = Typography(
            headlineLarge = base.headlineLarge.copy(fontFamily = Outfit, fontWeight = FontWeight.Bold, fontSize = 30.sp),
            headlineSmall = base.headlineSmall.copy(fontFamily = Outfit, fontWeight = FontWeight.Bold, fontSize = 25.sp),
            titleMedium = base.titleMedium.copy(fontFamily = Outfit, fontWeight = FontWeight.Bold, fontSize = 18.sp),
            bodyLarge = base.bodyLarge.copy(fontFamily = Outfit),
            bodyMedium = base.bodyMedium.copy(fontFamily = Outfit),
            bodySmall = base.bodySmall.copy(fontFamily = Outfit, fontSize = 13.sp),
            labelLarge = base.labelLarge.copy(fontFamily = Outfit, fontWeight = FontWeight.SemiBold, fontSize = 15.sp),
            labelMedium = base.labelMedium.copy(fontFamily = Outfit, fontSize = 13.sp),
        ),
        content = content,
    )
}
