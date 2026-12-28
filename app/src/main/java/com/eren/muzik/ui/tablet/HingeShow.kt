package com.eren.muzik.ui.tablet

import androidx.compose.ui.geometry.center
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.Density
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as mixColors
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.eren.muzik.ui.motion.segment
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.sin

/** Menteşeden dönen yarı, menteşesinin durduğu kenarla. */
internal enum class Hinge(val x: Float, val y: Float) { LEFT(0f, 0.5f), RIGHT(1f, 0.5f), BOTTOM(0.5f, 1f) }

/** Hızlı kalkar, yerine az geçerek oturur; sayfa kâğıt gibi durulur. */
internal fun settle(t: Float): Float = if (t >= 1f) 1f else 1 + 2.2f * (t - 1).let { it * it * it } + 1.2f * (t - 1) * (t - 1)

/**
 * Yarı ekran menteşeden kapak gibi açılır: [amount] 0 iken ona dik durur, 1 iken yerindedir. [shaded] ise açılırken
 * üstünden gölge kalkar; zemini saydam yarıda gölge arkadaki rengi kirletirdi. Yalnız çizerken okunur.
 */
internal fun Modifier.swings(hinge: Hinge, shaded: Boolean = false, amount: () -> Float): Modifier = graphicsLayer {
    val t = amount()
    if (t >= 1f) return@graphicsLayer
    val left = 1f - settle(t)
    transformOrigin = TransformOrigin(hinge.x, hinge.y)
    cameraDistance = 16f * density
    when (hinge) {
        Hinge.LEFT -> rotationY = -82f * left
        Hinge.RIGHT -> rotationY = 82f * left
        Hinge.BOTTOM -> rotationX = 78f * left
    }
    alpha = segment(t, 0f, 0.14f)
}.drawWithContent {
    drawContent()
    val dark = if (!shaded) 0f else 0.55f * (1f - segment(amount(), 0.1f, 0.85f))
    if (dark > 0f) drawRect(Color.Black, alpha = dark, blendMode = BlendMode.SrcAtop)
}

/** Kıvrımdan gelen parça: [from] ile [to] arasında aşağı iner, belirir ve büyür. */
internal fun Modifier.dropsIn(amount: () -> Float, from: Float, to: Float): Modifier = graphicsLayer {
    val t = segment(amount(), from, to)
    if (t >= 1f) return@graphicsLayer
    val s = settle(t)
    alpha = segment(t, 0f, 0.5f)
    translationY = -34.dp.toPx() * (1f - s)
    lerp(0.72f, 1f, s).let { scaleX = it; scaleY = it }
}

/** Zemin çalan kapağın arkasından bütün ekrana dökülür; kapanırken ona geri toplanır. */
internal fun Modifier.pours(spread: () -> Float, spot: () -> CoverSpot?): Modifier = drawWithContent {
    val t = spread()
    if (t >= 1f) drawContent() else if (t > 0f) clipPath(puddle(t, spot(), Offset.Zero, size)) { this@drawWithContent.drawContent() }
}

/** Dökülen zeminin altında kalan sayfa: rengin geldiği yer silinir. [window] bütün ekranın dp boyu. */
@Composable
internal fun Modifier.underPour(spread: () -> Float, spot: () -> CoverSpot?, window: DpSize): Modifier {
    val corner = remember { mutableStateOf(Offset.Zero) }
    return onGloballyPositioned { if (spread() == 0f) corner.value = it.positionInRoot() }.drawWithContent {
        val t = spread()
        if (t <= 0f) drawContent()
        else if (t < 1f) clipPath(puddle(t, spot(), corner.value, Size(window.width.toPx(), window.height.toPx())), ClipOp.Difference) { this@drawWithContent.drawContent() }
    }
}

/** [corner] çizenin ekrandaki köşesi. Baştan hızlı, sona doğru ağır yayılır. */
private fun Density.puddle(t: Float, from: CoverSpot?, corner: Offset, window: Size): Path {
    val center = from?.let { Offset(it.center.x.toPx(), it.center.y.toPx()) } ?: window.center
    val start = (from?.side?.toPx() ?: 0f) * 0.4f
    val end = hypot(maxOf(center.x, window.width - center.x), maxOf(center.y, window.height - center.y))
    return Path().apply { addOval(Rect(center - corner, lerp(start, end, 1f - (1f - t) * (1f - t)))) }
}

/**
 * Telefon açılınca ya da masaya konunca kıvrımdan geçen ışık: ortadan uçlara koşar, sonra yanlara yayılıp söner.
 * [flat] kıvrım yatay. Rengi çalan şarkınındır.
 */
@Composable
internal fun HingeLight(unfold: Unfold, flat: Boolean, color: Color) = Canvas(Modifier.fillMaxSize()) {
    val t = unfold.amount.value
    if (t >= 0.9f) return@Canvas
    val run = segment(t, 0.02f, 0.38f).let { 1 - (1 - it) * (1 - it) * (1 - it) }
    val glow = sin(PI * segment(t, 0f, 0.9f)).toFloat()
    val long = (if (flat) size.width else size.height) * run
    val wide = lerp(10.dp.toPx(), 150.dp.toPx(), segment(t, 0.2f, 0.9f))
    val hot = mixColors(color, Color.White, 0.55f)
    fun band(half: Float, tint: Color, strength: Float) {
        val stops = arrayOf(0f to Color.Transparent, 0.5f to tint.copy(alpha = strength * glow), 1f to Color.Transparent)
        if (flat) drawRect(Brush.verticalGradient(*stops, startY = center.y - half, endY = center.y + half), Offset(center.x - long / 2, center.y - half), Size(long, half * 2), blendMode = BlendMode.Plus)
        else drawRect(Brush.horizontalGradient(*stops, startX = center.x - half, endX = center.x + half), Offset(center.x - half, center.y - long / 2), Size(half * 2, long), blendMode = BlendMode.Plus)
    }
    band(wide, color, 0.55f)
    band(wide * 0.22f, hot, 0.8f)
    band(1.5.dp.toPx(), Color.White, 1f - segment(t, 0.45f, 0.8f))
}
