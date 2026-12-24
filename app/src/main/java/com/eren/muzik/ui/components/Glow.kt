package com.eren.muzik.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.theme.ReadableColor

/** Ekranın tepesinden inen, çalan kapağın renginde ışık. [top] ışığın başladığı yer; null ise çizilmez. */
@Composable
fun Modifier.coverGlow(coverColor: Int?, top: () -> Float? = { 0f }): Modifier {
    val glow by animateColorAsState(
        coverColor?.let { Color(ReadableColor.background(it)) } ?: MaterialTheme.colorScheme.background,
        Motion.colorFlow(),
        label = "ışık",
    )
    return drawBehind {
        val start = top() ?: return@drawBehind
        val height = 460.dp.toPx()
        drawRect(
            Brush.verticalGradient(
                0f to glow.copy(alpha = 0.85f),
                0.35f to glow.copy(alpha = 0.5f),
                0.7f to glow.copy(alpha = 0.14f),
                1f to glow.copy(alpha = 0f),
                startY = start,
                endY = start + height,
            ),
            Offset(0f, start),
            Size(size.width, height),
        )
    }
}
