package com.eren.muzik.ui.player

import com.eren.muzik.ui.motion.flowFrame
import androidx.compose.ui.graphics.toArgb
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eren.muzik.R
import com.eren.muzik.ui.theme.Harmony
import com.eren.muzik.ui.theme.LyricStyle
import com.eren.muzik.ui.motion.segment
import androidx.compose.ui.text.drawText
import androidx.compose.runtime.staticCompositionLocalOf
import com.eren.muzik.mix.Mixing
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.theme.ReadableColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import com.eren.muzik.data.PlayableSong

/** Ekranın karışımdan bildiği: [on] sürüyor, [part] ne kadarı geçti, gidenin ve gelenin rengi, gelenin adı. */
@Stable
internal class MixingLook {
    var on by mutableStateOf(false)
    var part by mutableFloatStateOf(0f)

    /** Bitince de son hali kalır ki yazı sönerken değişmesin. */
    var from by mutableStateOf(Color.White)
    var to by mutableStateOf(Color.White)
    var next by mutableStateOf("")

    fun colors(giving: Color, coming: Color) {
        from = lit(giving.toArgb())
        to = lit(coming.toArgb())
    }

    /** Kapak, şarkı değişene kadar (yarıya dek) tamamen değişir; karışım yoksa -1. */
    val cover: Float get() = if (on) (part * 2).coerceAtMost(1f) else -1f
}

internal val LocalMixing = staticCompositionLocalOf { MixingLook() }

/** [itemId] çalan sıra öğesi, [liveMs] duyulan konum. */
@Composable
internal fun rememberMixingLook(mixing: Mixing?, itemId: Long?, isPlaying: Boolean, songOfItem: (Long) -> Flow<PlayableSong?>?, liveMs: () -> Long): MixingLook {
    val look = remember { MixingLook() }
    val live by rememberUpdatedState(liveMs)
    val item by rememberUpdatedState(itemId)
    LaunchedEffect(mixing) {
        if (mixing == null) return@LaunchedEffect
        songOfItem(mixing.from)?.collect { song -> look.from = lit(song?.coverColor) }
    }
    LaunchedEffect(mixing) {
        if (mixing == null) return@LaunchedEffect
        songOfItem(mixing.to)?.collect { song ->
            look.to = lit(song?.coverColor)
            look.next = song?.title.orEmpty()
        }
    }
    LaunchedEffect(mixing, isPlaying) {
        if (mixing == null) {
            look.on = false
            return@LaunchedEffect
        }
        var seen = -1L
        while (true) withFrameMillis { now ->
            // Şarkı değişirken konum bir an eskisinin kalır; yazı o arada kaybolmasın.
            val part = mixing.progress(item, live())
            if (part != null) {
                if (!look.on || part > look.part) look.part = part
                seen = now
            }
            look.on = part != null || seen >= 0 && now - seen < 350
        }.also { if (!look.on) delay(80) else if (!isPlaying) delay(200) }
    }
    return look
}

/** Şarkının kendi renginin ışık hali: parlak, ama koyu zeminde okunur. */
private fun lit(color: Int?): Color {
    val (hue, saturation, _) = Harmony.split(color ?: 0xFFFFC36B.toInt())
    return Color(ReadableColor.mix(Harmony.join(hue, saturation.coerceIn(0f, 0.85f), 1f), 0xFFFFFFFF.toInt(), 0.18))
}

/**
 * "Karıştırılıyor": söz satırı gibi harf harf alttan gelir, gidenin renginde parlar ve karışım ilerledikçe soldan sağa
 * gelenin rengine döner. Üstünden ışık geçer, harfler hafifçe dalgalanır. Altında gelen şarkının adı.
 */
@Composable
internal fun MixingLine(look: MixingLook, size: TextUnit, modifier: Modifier = Modifier, detail: Boolean = true) {
    val word = stringResource(R.string.mixing)
    val said = if (look.next.isEmpty()) word else stringResource(R.string.mixing_said, look.next)
    val shown = animateFloatAsState(if (look.on) 1f else 0f, tween(if (!Motion.enabled) 120 else if (look.on) 1_300 else 700, easing = LinearEasing), label = "karışım yazısı")
    if (!look.on && shown.value <= 0f) return
    var time by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        val start = withFrameMillis { it }
        if (Motion.enabled) while (true) flowFrame { time = it - start }
    }
    val style = LyricStyle.copy(fontSize = size, lineHeight = size * 1.24f, letterSpacing = (-0.4).sp)
    val measurer = rememberTextMeasurer(cacheSize = 0)
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val letters = remember(layout) { layout?.let { letters(it, word, style, measurer) }.orEmpty() }
    Column(
        modifier.clearAndSetSemantics {
            contentDescription = said
            liveRegion = LiveRegionMode.Polite
        },
        Arrangement.spacedBy(2.dp),
    ) {
        Text(word, Modifier.drawWithContent { drawLetters(letters, look, shown, time / 1000f) }, style = style, maxLines = 1, softWrap = false, onTextLayout = { layout = it })
        if (detail && look.next.isNotEmpty()) Text(
            look.next,
            Modifier.graphicsLayer {
                val come = segment(shown.value, 0.45f, 1f)
                alpha = come * 0.86f
                translationY = (1f - come) * 10.dp.toPx() * if (look.on) 1f else -1f
            },
            Color.White, style = MaterialTheme.typography.titleMedium.copy(shadow = Shadow(Color.Black.copy(alpha = 0.45f), blurRadius = 24f)), maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

private class Letter(val text: TextLayoutResult, val x: Float)

private fun letters(whole: TextLayoutResult, word: String, style: TextStyle, measurer: TextMeasurer): List<Letter> =
    word.indices.map { i -> Letter(measurer.measure(word[i].toString(), style, softWrap = false), whole.getBoundingBox(i).left) }

private fun DrawScope.drawLetters(letters: List<Letter>, look: MixingLook, shown: State<Float>, time: Float) {
    val last = letters.lastIndex.coerceAtLeast(1)
    val leaving = !look.on
    // Renk sınırı karışımla ilerler; ışık ağır ağır geçer.
    val front = -0.2f + 1.4f * look.part
    val sweep = (time / 3.6f % 1f) * 1.8f - 0.4f
    letters.forEachIndexed { i, letter ->
        val at = i.toFloat() / last
        val come = if (leaving) shown.value else segment(shown.value, 0.55f * at, 0.55f * at + 0.45f).let { 1 - (1 - it) * (1 - it) * (1 - it) }
        if (come <= 0f) return@forEachIndexed
        val base = lerp(look.from, look.to, segment(front - at, -0.18f, 0.18f))
        val light = exp(-((at - sweep) * (at - sweep)) * 26f)
        val color = lerp(base, Color.White, 0.30f + 0.62f * light)
        val breath = 0.62f + 0.20f * sin(time * 2.6f - at * PI.toFloat() * 1.4f) + 0.30f * light
        val lift = if (Motion.enabled) 0.8.dp.toPx() * sin(time * 1.9f - i * 0.4f) else 0f
        val rise = if (leaving) -14.dp.toPx() * (1 - come) else 18.dp.toPx() * (1 - come)
        translate(letter.x, rise + lift) {
            // Önce koyu gölge: açık kapağın üstünde de okunsun. Sonra kendi renginde ışık.
            drawText(letter.text, base, alpha = come, shadow = Shadow(Color.Black.copy(alpha = 0.5f), blurRadius = 13.dp.toPx()))
            drawText(letter.text, base, alpha = come, shadow = Shadow(base.copy(alpha = (breath * 0.95f).coerceIn(0f, 1f)), blurRadius = 17.dp.toPx()))
            drawText(letter.text, color, alpha = come, shadow = Shadow.None)
        }
    }
}

/** Mini oynatıcıda sanatçının yerinde: aynı renkler, düz bir geçişle. */
@Composable
internal fun MixingShort(look: MixingLook, style: TextStyle, modifier: Modifier = Modifier) {
    var time by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) { if (Motion.enabled) while (true) flowFrame { time = it } }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        stringResource(R.string.mixing),
        modifier.drawWithContent {
            val text = layout ?: return@drawWithContent
            val wide = text.size.width.toFloat()
            val sweep = ((time % 3_200) / 3_200f * 1.8f - 0.4f) * wide
            // Zemin zaten şarkının renginde; yazı beyaza yakın durur, renk ışıltısından gelir.
            val tint = lerp(look.from, look.to, look.part)
            drawText(text, lerp(tint, Color.White, 0.62f), shadow = Shadow(tint.copy(alpha = 0.8f), blurRadius = 8.dp.toPx()))
            drawText(text, Brush.horizontalGradient(0f to Color.Transparent, 0.5f to Color.White, 1f to Color.Transparent, startX = sweep - wide * 0.25f, endX = sweep + wide * 0.25f), shadow = Shadow.None)
        },
        style = style, maxLines = 1, softWrap = false, onTextLayout = { layout = it },
    )
}
