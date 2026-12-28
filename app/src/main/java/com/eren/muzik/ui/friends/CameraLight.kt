package com.eren.muzik.ui.friends

import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.R
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.motion.flowFrame
import com.eren.muzik.ui.motion.lerp
import com.eren.muzik.ui.motion.segment
import com.eren.muzik.ui.theme.BrandInk
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.sin

/** Ön kameranın ekrandaki yeri, piksel. */
internal data class CameraSpot(val x: Float, val y: Float, val radius: Float)

/** Ekranın üstündeki deliğin yeri; yoksa durum çubuğunun ortası. */
private fun cameraSpot(view: View, width: Float, density: Float): CameraSpot {
    val insets = view.rootWindowInsets
    val hole = insets?.displayCutout?.boundingRectTop?.takeIf { !it.isEmpty && it.top <= 60 * density }
    if (hole != null) return CameraSpot(hole.exactCenterX(), hole.exactCenterY(), minOf(hole.width(), hole.height()) / 2f)
    val bar = insets?.getInsets(android.view.WindowInsets.Type.statusBars())?.top?.takeIf { it > 0 } ?: (28 * density).toInt()
    return CameraSpot(width / 2, bar / 2f, 10 * density)
}

/**
 * Kameranın çevresinden çıkan ışık. [key] değişince yeniden doğar: önce delikten halkalar yayılır, sonra ışık aşağı
 * damlayıp küçük bir karta açılır. [stays] değilse birkaç saniye sonra ışığa geri çekilir, yalnız halkası kalır.
 */
internal class LightLook(
    val key: Any,
    val name: String,
    val said: String,
    val color: Color,
    val action: String?,
    /** 0-1: halkanın parlaklığı; yaklaştıkça artar. */
    val glow: Float = 1f,
    val stays: Boolean = true,
    val onAction: () -> Unit = {},
    val dismiss: String? = null,
    val onDismiss: () -> Unit = {},
    /** İki düğme de yazılı ve kartın altında: onay istenen bağlantılar için. */
    val reject: Boolean = false,
    /** Karşı ekranda da yazan rakamlar. */
    val code: String? = null,
    /** Işık yalnız kamerada kalmaz, ekranın üstünden aşağı yayılır. */
    val wash: Boolean = false,
    val avatar: @Composable () -> Unit,
)

@Composable
internal fun CameraLight(look: LightLook?) {
    var shown by remember { mutableStateOf(look) }
    if (look != null) shown = look
    val light = remember { Animatable(0f) }
    val drop = remember { Animatable(0f) }
    var time by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(look?.key) {
        if (look == null) {
            drop.animateTo(0f, Motion.defaultEffects())
            light.animateTo(0f, tween(if (Motion.enabled) 420 else 120))
            shown = null
            return@LaunchedEffect
        }
        light.animateTo(1f, tween(if (Motion.enabled) 520 else 120))
        drop.animateTo(1f, if (Motion.enabled) spring(dampingRatio = 0.68f, stiffness = 190f) else tween(150))
        if (look.stays) return@LaunchedEffect
        delay(REST_MS)
        drop.animateTo(0f, Motion.defaultSpatial())
    }
    val now = shown ?: return
    LaunchedEffect(Unit) {
        var last = 0L
        if (Motion.enabled) while (true) flowFrame { at ->
            if (last != 0L) time += (at - last).coerceIn(0, 50) / 1_000f
            last = at
        }
    }
    val view = LocalView.current
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = constraints.maxWidth.toFloat()
        val spot = remember(wide) { cameraSpot(view, wide, density.density) }
        val card = minOf(maxWidth - 24.dp, 380.dp)
        val cardPx = with(density) { card.toPx() }
        // Kart kameranın altından açılır; durum çubuğuna dokunulamaz, içeriği onun altında durur.
        val left = (spot.x - cardPx / 2).coerceIn(with(density) { 12.dp.toPx() }, (wide - cardPx - with(density) { 12.dp.toPx() }).coerceAtLeast(with(density) { 12.dp.toPx() }))
        val top = spot.y - spot.radius - with(density) { 7.dp.toPx() }
        val head = with(density) { (spot.radius * 2 + 14.dp.toPx() + 4.dp.toPx()).toDp() }
        Box(Modifier.fillMaxSize().drawBehind {
            if (now.wash) wash(spot, now.color, light.value, time)
            rings(spot, now.color, light.value * now.glow, time)
        })
        Box(
            Modifier.offset(with(density) { left.toDp() }, with(density) { top.toDp() }).width(card)
                .drawBehind { drop(spot.x - left, spot.y - top, spot.radius, now.color, light.value, drop.value) }
                .graphicsLayer { alpha = segment(drop.value, 0.55f, 0.95f) },
        ) {
            if (drop.value > 0.3f) Column { Row(
                Modifier.fillMaxWidth().padding(16.dp, head, 12.dp, if (now.reject) 12.dp else 14.dp).semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
            ) {
                now.avatar()
                Column(Modifier.weight(1f)) {
                    Text(now.name, color = Color.White, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(now.said, color = Color.White.copy(alpha = 0.72f), style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                now.code?.let { Text(it, Modifier.padding(end = 6.dp), Color.White, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp) }
                if (now.reject) return@Row
                now.dismiss?.let { IconAction(R.drawable.ic_close, it, now.onDismiss, Modifier.background(Color.White.copy(alpha = 0.14f), CircleShape), tint = Color.White, size = 44.dp, iconSize = 18.dp) }
                now.action?.let { Small(it, now.onAction) }
            }
            if (now.reject) Row(Modifier.fillMaxWidth().padding(14.dp, 0.dp, 14.dp, 14.dp), Arrangement.spacedBy(10.dp)) {
                now.dismiss?.let { Small(it, now.onDismiss, Modifier.weight(1f), quiet = true) }
                now.action?.let { Small(it, now.onAction, Modifier.weight(1f)) }
            } }
        }
    }
}

@Composable
private fun Small(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, quiet: Boolean = false) = Box(
    modifier.clip(CircleShape).background(if (quiet) Color.White.copy(alpha = 0.16f) else Color.White).clickable(role = Role.Button, onClick = onClick).heightIn(min = 44.dp).padding(horizontal = 16.dp), Alignment.Center,
) { Text(text, color = if (quiet) Color.White else BrandInk, style = MaterialTheme.typography.labelLarge, maxLines = 1) }

/** Üstten inen ışık: önce kameranın altında parlar, sonra ekranın yarısına dek yayılır. */
private fun DrawScope.wash(spot: CameraSpot, color: Color, level: Float, time: Float) {
    if (level <= 0.01f) return
    val breath = 0.92f + 0.08f * sin(time * 1.7f)
    val deep = size.height * (0.10f + 0.52f * level)
    drawRect(Brush.verticalGradient(0f to color.copy(alpha = 0.72f * level * breath), 0.4f to color.copy(alpha = 0.26f * level * breath), 1f to Color.Transparent, endY = deep), size = size.copy(height = deep))
    val center = Offset(spot.x, 0f)
    val far = size.maxDimension * (0.12f + 0.42f * level)
    drawCircle(Brush.radialGradient(0f to Color.White.copy(alpha = 0.34f * level * breath), 0.3f to color.copy(alpha = 0.34f * level * breath), 1f to Color.Transparent, center = center, radius = far), far, center)
}

/** Deliğin kenarında parlayan halka ve ondan yayılan iki dalga. */
private fun DrawScope.rings(spot: CameraSpot, color: Color, level: Float, time: Float) {
    if (level <= 0.01f) return
    val center = Offset(spot.x, spot.y)
    val breath = 0.86f + 0.14f * sin(time * 2.6f)
    val far = spot.radius * (3.4f + 1.2f * level)
    drawCircle(Brush.radialGradient(0f to color.copy(alpha = 0.62f * level * breath), 0.45f to color.copy(alpha = 0.22f * level * breath), 1f to Color.Transparent, center = center, radius = far), far, center)
    repeat(2) { i ->
        val t = (time / 1.9f + i * 0.5f) % 1f
        drawCircle(color, spot.radius * (1.1f + 2.6f * t), center, alpha = 0.55f * level * (1 - t) * (1 - t), style = Stroke(1.6.dp.toPx()))
    }
    drawCircle(Color.White, spot.radius + 2.dp.toPx(), center, alpha = 0.9f * level * breath, style = Stroke(2.dp.toPx()))
}

/** Delik boyunda bir damladan karta: önce aşağı uzar, sonra yanlara açılır. */
private fun DrawScope.drop(x: Float, y: Float, radius: Float, color: Color, light: Float, open: Float) {
    if (open <= 0.001f) return
    val edge = radius + 5.dp.toPx()
    val wide = segment(open, 0.15f, 1f).let { if (open > 1f) open else it }
    val tall = segment(open, 0f, 0.7f)
    val rect = Rect(lerp(x - edge, 0f, wide), lerp(y - edge, 0f, tall), lerp(x + edge, size.width, wide), lerp(y + edge, size.height, tall))
    val corner = CornerRadius(minOf(lerp(edge, 32.dp.toPx(), wide), rect.height / 2))
    val shape = Path().apply { addRoundRect(RoundRect(rect, corner)) }
    drawPath(shape, BrandInk)
    val center = Offset(x, y)
    drawPath(shape, Brush.radialGradient(0f to color.copy(alpha = 0.55f * light), 1f to Color.Transparent, center = center, radius = (size.width * 0.62f).coerceAtLeast(1f)))
    drawPath(shape, Brush.radialGradient(0f to color, 1f to color.copy(alpha = 0.12f), center = center, radius = (size.width * 0.7f).coerceAtLeast(1f)), alpha = light, style = Stroke(1.5.dp.toPx()))
    // Kameranın kendisi: kartın içinde de deliği belli olsun.
    drawCircle(Color.Black, radius + 1.dp.toPx(), center)
    drawCircle(Color.White, radius + 2.dp.toPx(), center, alpha = 0.85f * light, style = Stroke(1.6.dp.toPx()))
}

private const val REST_MS = 7_000L

/** Kartın içindeki resmin boyu. */
internal val LightAvatar: Dp = 44.dp
