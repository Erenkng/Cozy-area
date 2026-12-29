package com.eren.muzik.ui.components

import com.eren.muzik.ui.theme.Skin
import com.eren.muzik.ui.theme.Ink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.progressSemantics
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import com.eren.muzik.ui.motion.Motion
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin

/**
 * Bekleme halkası: soluk tam bir halkanın üstünde, kuyruğu eriyen bir ışık döner. Halka hep tamdır; ilerleme halkasının
 * yerinde açılıp kapanınca biçim sıçramaz. Boyunu [modifier] verir.
 */
@Composable
fun WaitingRing(modifier: Modifier, color: Color, width: Dp) {
    if (Skin.flat && Motion.enabled) return Morphing(modifier, color)
    // Animasyonlar kapalıyken ışık durur; beklendiği halkadan ve yazıdan yine anlaşılır.
    val turn by if (Motion.enabled) rememberInfiniteTransition(label = "bekleme").animateFloat(0f, 360f, infiniteRepeatable(tween(950, easing = LinearEasing)), label = "bekleme") else remember { Animatable(0f) }.asState()
    Spacer(modifier.progressSemantics().drawWithCache {
        val line = width.toPx()
        val radius = (size.minDimension - line) / 2
        val stroke = Stroke(line)
        val tail = Brush.sweepGradient(0f to color.copy(alpha = 0f), 0.25f to color.copy(alpha = 0f), 0.7f to color.copy(alpha = 0.55f), 1f to color)
        // Işığın başı yuvarlaktır ve halkanın dolduğu yerde biter.
        val head = Math.toDegrees(2.0 * asin(line / 4.0 / radius)).toFloat()
        val at = Offset(center(size).x - radius, center(size).y - radius)
        onDrawBehind {
            drawCircle(color.copy(alpha = 0.18f * color.alpha), radius, style = stroke)
            rotate(turn - 90f) {
                drawArc(tail, 90f, 270f - head, false, at, Size(radius * 2, radius * 2), style = stroke)
                val end = Math.toRadians(-head.toDouble())
                drawCircle(color, line / 2, center + Offset((radius * cos(end)).toFloat(), (radius * sin(end)).toFloat()))
            }
        }
    })
}

private fun center(size: Size) = Offset(size.width / 2, size.height / 2)

/** Düz durmayan düğme zemini: ışığı üstten alır, kenarı üstte parlak, altta söner. [body] zeminin rengi. */
fun Modifier.raised(body: Color = Ink.copy(alpha = 0.10f)): Modifier = drawWithCache {
    val round = CornerRadius(size.minDimension / 2)
    Skin.paint?.let { paint -> return@drawWithCache onDrawBehind { drawRoundRect(paint.secondaryContainer, cornerRadius = round) } }
    val line = 1.dp.toPx()
    val shine = Brush.verticalGradient(0f to Ink.copy(alpha = 0.20f), 0.55f to Ink.copy(alpha = 0.04f), 1f to Color.Transparent)
    val rim = Brush.verticalGradient(0f to Ink.copy(alpha = 0.42f), 1f to Ink.copy(alpha = 0.08f))
    onDrawBehind {
        drawRoundRect(body, cornerRadius = round)
        drawRoundRect(shine, cornerRadius = round)
        drawRoundRect(rim, Offset(line / 2, line / 2), Size(size.width - line, size.height - line), round, style = Stroke(line))
    }
}

/** [on] sürdükçe döner; bitince turunu tamamlayıp yerine oturur. */
@Composable
fun Modifier.spins(on: Boolean): Modifier {
    val turn = remember { Animatable(0f) }
    LaunchedEffect(on) {
        if (on && Motion.enabled) while (true) {
            turn.animateTo(turn.value + 360f, tween(900, easing = LinearEasing))
            turn.snapTo(turn.value % 360f)
        } else if (turn.value != 0f) {
            turn.animateTo(360f, tween(500, easing = LinearOutSlowInEasing))
            turn.snapTo(0f)
        }
    }
    return graphicsLayer { rotationZ = turn.value }
}
