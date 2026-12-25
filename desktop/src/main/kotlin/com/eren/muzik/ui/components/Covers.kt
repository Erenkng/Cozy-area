package com.eren.muzik.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.eren.muzik.R
import com.eren.muzik.ui.theme.CoverShape
import java.io.File

// Ortak ekran parçalarının beklediği adlar; telefondakilerin bilgisayara göre hali.

/** Kapak dosyalarının yeri. */
data class CoverFiles(val small: (String) -> File, val large: (String) -> File)

val LocalCovers = staticCompositionLocalOf<CoverFiles> { error("CoverFiles verilmedi") }

/** Kapak; kare değilse çevresi kendi rengiyle dolar. */
@Composable
fun Cover(coverKey: String?, color: Int?, modifier: Modifier = Modifier, large: Boolean = false, shape: Shape = CoverShape, crop: Boolean = false) {
    val covers = LocalCovers.current
    Box(modifier.clip(shape).background(color?.let(::Color) ?: MaterialTheme.colorScheme.surfaceVariant), Alignment.Center) {
        if (coverKey != null) AsyncImage(
            if (large) covers.large(coverKey) else covers.small(coverKey), null, Modifier.fillMaxSize(),
            contentScale = if (crop) ContentScale.Crop else ContentScale.Fit, alignment = if (crop) BiasAlignment(0f, -0.5f) else Alignment.Center,
        ) else Icon(painterResource(R.drawable.ic_note), null, Modifier.fillMaxSize(0.45f), MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun IconAction(icon: Int, description: String, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 40.dp, iconSize: Dp = 20.dp, tint: Color = LocalContentColor.current) =
    IconButton(onClick, modifier.size(size)) { Icon(painterResource(icon), description, Modifier.size(iconSize), tint) }

/** Köşeleri [shape] olan yarı saydam zemin. */
fun Modifier.glass(shape: Shape, ink: Color): Modifier = clip(shape).background(ink).border(1.dp, Color.White.copy(alpha = 0.13f), shape)
