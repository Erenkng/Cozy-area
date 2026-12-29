package com.eren.muzik.ui.components

import com.eren.muzik.ui.theme.Skin
import com.eren.muzik.ui.theme.plate
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eren.muzik.R
import com.eren.muzik.core.TextKey
import com.eren.muzik.radio.GenreColors
import com.eren.muzik.ui.motion.Motion
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Hazırlanmakta olan mix'in adı; hazırlanmıyorsa null. Oynatıcılar ve ışıyan yazı buradan okur. */
val LocalMaking = compositionLocalOf<String?> { null }

/** Aynı ad her yerde aynı renkleri alır. */
fun mixIndex(name: String): Int = abs(TextKey.norm(name).hashCode() % 997)

/**
 * Mix'in kapağı: renklerin birbirine aktığı zemin, sağ alt köşeden doğan plak. [picture] verilirse plağın içi
 * sanatçının ya da şarkının resmidir. Hazırlanırken ([working]) plak döner, kenarı parlar.
 */
@Composable
fun MixCard(name: String, note: String?, index: Int, modifier: Modifier, working: Boolean = false, picture: (@Composable (Modifier) -> Unit)? = null, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val turn = spin(working)
    BoxWithConstraints(modifier.pressScale(source, 0.96f).snowyCard(name, 26.dp, 9.dp).clip(RoundedCornerShape(26.dp)).then(Skin.paint?.let { Modifier.flatArt(it, index) } ?: Modifier.drawBehind { ground(index) }).clickable(source, null, role = Role.Button, onClick = onClick)) {
        val wide = maxWidth > maxHeight * 1.25f
        val text = if (wide) maxWidth * 0.62f else maxWidth
        // Plak kartın dışına taşar; yazıya yer kalır.
        val disc = if (wide) maxHeight * 1.12f else maxWidth * 0.94f
        Box(Modifier.align(Alignment.BottomEnd).offset(disc * 0.24f, disc * (if (wide) 0.24f else 0.27f)).size(disc)) {
            if (picture != null) picture(Modifier.fillMaxSize().padding(disc * 0.05f).clip(CircleShape))
            if (!Skin.flat) Box(Modifier.fillMaxSize().drawBehind { plate(index, picture != null, working, turn.value) })
        }
        Column(Modifier.padding(16.dp, 14.dp), Arrangement.spacedBy(2.dp)) {
            Text(name, Modifier.width(text), Skin.paint?.card(index)?.second ?: Color.White, style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, lineHeight = 23.sp, fontWeight = FontWeight.ExtraBold), maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (note != null) Text(note, color = (Skin.paint?.card(index)?.second ?: Color.White).copy(alpha = 0.82f), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Saniyeler; yalnız [on] iken ve animasyonlar açıkken akar. */
@Composable
private fun spin(on: Boolean): State<Float> =
    if (on && Motion.enabled) rememberInfiniteTransition(label = "mix").animateFloat(0f, 1f, infiniteRepeatable(tween(2_600, easing = LinearEasing)), label = "dönüş")
    else remember { mutableFloatStateOf(0f) }

private fun DrawScope.ground(index: Int) {
    val (dark, one, two) = GenreColors.of(index)
    drawRect(Color(dark))
    val reach = maxOf(size.width, size.height)
    // Işıkların yeri de renge göre değişir; yan yana iki kart aynı görünmesin.
    val lean = (index % 3 - 1) * 0.14f
    fun light(color: Long, x: Float, y: Float, wide: Float, strong: Float) {
        val center = Offset(size.width * x, size.height * y)
        drawRect(Brush.radialGradient(0f to Color(color).copy(alpha = strong), 0.55f to Color(color).copy(alpha = strong * 0.36f), 1f to Color.Transparent, center = center, radius = reach * wide))
    }
    light(one, 0.96f + lean, 0.52f, 0.86f, 0.92f)
    light(two, 0.42f - lean, 1.08f, 0.74f, 0.80f)
    // Adın durduğu köşe koyu kalır ki beyaz yazı okunsun.
    drawRect(Brush.linearGradient(0f to Color(dark).copy(alpha = 0.88f), 0.62f to Color.Transparent, start = Offset.Zero, end = Offset(size.width * 0.72f, size.height * 0.9f)))
}

/** Plağın kendisi: oluklar, logodaki gibi, yalnız bir yarıda; ortada göbek. */
private fun DrawScope.plate(index: Int, pictured: Boolean, working: Boolean, turn: Float) {
    val (dark, one, two) = GenreColors.of(index)
    val radius = size.minDimension / 2
    val center = Offset(size.width / 2, size.height / 2)
    if (working) {
        val beat = 0.5f + 0.5f * sin(turn * 2 * PI.toFloat())
        for (i in 5 downTo 1) drawCircle(Color.White, radius * (0.98f + 0.045f * i * (0.6f + 0.6f * beat)), center, 0.055f)
    }
    if (pictured) {
        drawCircle(Brush.linearGradient(listOf(Color(one).copy(alpha = 0.55f), Color.Transparent, Color(two).copy(alpha = 0.45f)), Offset(0f, 0f), Offset(size.width, size.height)), radius * 0.9f, center, blendMode = BlendMode.SrcOver)
    } else {
        drawCircle(Brush.linearGradient(listOf(Color(one), Color(two)), Offset(center.x - radius, center.y - radius * 0.4f), Offset(center.x + radius * 0.5f, center.y + radius)), radius * 0.95f, center)
    }
    rotate(-38f + turn * 360f, center) {
        for (i in 0..3) {
            val r = radius * (0.84f - i * 0.13f)
            drawArc(Color(dark).copy(alpha = if (pictured) 0.42f else 0.5f), -90f, 180f, false, center - Offset(r, r), Size(r * 2, r * 2), style = Stroke(radius * 0.035f))
        }
    }
    drawCircle(Color(dark), radius * 0.17f, center)
    drawCircle(Color.White.copy(alpha = 0.92f), radius * 0.055f, center)
    drawCircle(Color.White.copy(alpha = 0.34f), radius * 0.95f, center, style = Stroke(1.2.dp.toPx()))
}

/**
 * "Mixin hazırlanıyor": içinden ışıyan küçük hap. Işık yazının arkasında soldan sağa süzülür, kenarı onunla parlar,
 * çevresine yayılır. Şarkının biçiminin yazdığı yerde durur.
 */
@Composable
fun GlowPill(text: String, index: Int, modifier: Modifier = Modifier) {
    val flow = if (Motion.enabled) rememberInfiniteTransition(label = "ışıma").animateFloat(0f, 1f, infiniteRepeatable(tween(2_200, easing = LinearEasing)), label = "süzülme") else remember { mutableFloatStateOf(0.35f) }
    val (dark, one, two) = GenreColors.of(index)
    Row(
        modifier.drawBehind {
            val beat = 0.5f - 0.5f * cos(flow.value * 2 * PI.toFloat())
            val reach = 13.dp.toPx()
            for (i in 7 downTo 1) {
                val out = reach * i / 7 * (0.72f + 0.28f * beat)
                drawRoundRect(Color(if (i % 2 == 0) one else two), Offset(-out, -out), Size(size.width + 2 * out, size.height + 2 * out), CornerRadius(size.height / 2 + out), alpha = 0.045f + 0.03f * beat)
            }
        }.clip(CircleShape).drawWithContent {
            drawRect(Color(dark))
            val x = size.width * (flow.value * 1.7f - 0.35f)
            drawRect(Brush.radialGradient(0f to Color(two), 0.5f to Color(one).copy(alpha = 0.85f), 1f to Color.Transparent, center = Offset(x, size.height * 0.5f), radius = size.width * 0.46f))
            drawRect(Brush.radialGradient(0f to Color.White.copy(alpha = 0.5f), 1f to Color.Transparent, center = Offset(x, size.height * 0.5f), radius = size.height * 0.9f))
            drawContent()
            val line = 1.2.dp.toPx()
            drawRoundRect(Brush.radialGradient(0f to Color.White.copy(alpha = 0.95f), 1f to Color.White.copy(alpha = 0.22f), center = Offset(x, 0f), radius = size.width * 0.5f), Offset(line / 2, line / 2), Size(size.width - line, size.height - line), CornerRadius(size.height / 2), style = Stroke(line))
        }.padding(horizontal = 13.dp, vertical = 5.dp),
        Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
    ) {
        Icon(
            painterResource(R.drawable.ic_smart), null,
            Modifier.size(16.dp).graphicsLayer { val beat = 0.5f - 0.5f * cos(flow.value * 4 * PI.toFloat()); scaleX = 0.88f + 0.2f * beat; scaleY = scaleX; rotationZ = 14f * beat }, tint = Color.White,
        )
        Text(text, color = Color.White, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), maxLines = 1)
    }
}
