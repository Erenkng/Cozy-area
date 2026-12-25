package com.eren.muzik.ui.dj

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.player.BeatFlow
import com.eren.muzik.ui.player.LiquidGround
import com.eren.muzik.ui.player.rememberCoverClock
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/** DJ'in kendi renkleri; kapağa göre değişmez ki nerede görülse tanınsın. */
internal object DjLook {
    val Mint = Color(0xFF6BF5C8)
    val Teal = Color(0xFF17C3B2)
    val Blue = Color(0xFF1F6BFF)
    val Violet = Color(0xFF5A2BE0)
    val Night = Color(0xFF070B1C)

    /** Akan sıvının dört rengi. */
    val liquid: List<State<Color>> = listOf(Teal, Blue, Violet, Mint).map { mutableStateOf(it) }

    /** Kart ve düğme zemini. */
    val sweep = Brush.linearGradient(listOf(Color(0xFF0F8F86), Color(0xFF1B55D9), Color(0xFF4A22BE)))
}

/**
 * DJ'in yüzü: nane yeşilinden mora akan bir küre, ortasında ağzı olan ışıklı çizgi, çevresinde halkalar. Susarken çizgi
 * hafif bir gülümsemedir; konuşurken her sözcükle ses dalgası gibi titrer, itki halkalara sırayla geçer. Müzik çalarken
 * vuruşla kabarır. [mood] değişince küre büzülüp dışarı bir dalga salar. [word] söylenen sözcük sayısı.
 */
@Composable
internal fun DjOrb(playing: Boolean, talking: Boolean, working: Boolean, word: Int, mood: String?, beat: BeatFlow, side: Dp) {
    val running = playing || talking || working
    var time by remember { mutableFloatStateOf(0f) }
    val said = remember { FloatArray(WORDS) { -10f } }
    val voice by animateFloatAsState(if (talking) 1f else 0f, tween(if (talking) 260 else 800), label = "ses")
    val alive by animateFloatAsState(if (running) 1f else 0f, tween(800), label = "canlı")
    val busy by animateFloatAsState(if (working) 1f else 0f, tween(400), label = "hazırlanıyor")
    val burst = remember { Animatable(1f) }
    val squeeze = remember { Animatable(1f) }
    LaunchedEffect(running) {
        if (!Motion.enabled) return@LaunchedEffect
        var last = withFrameMillis { it }
        while (running || alive > 0.01f || voice > 0.01f) withFrameMillis { at ->
            time += (at - last).coerceIn(0, 50) / 1000f * (0.25f + 0.75f * alive)
            last = at
        }
    }
    LaunchedEffect(word, talking) {
        while (talking && Motion.enabled) {
            said[said.indices.minBy { said[it] }] = time
            // Ses motoru sözcükleri bildirmiyorsa ağzı yine de oynasın.
            kotlinx.coroutines.delay(430)
        }
    }
    var known by remember { mutableStateOf(mood) }
    LaunchedEffect(mood) {
        if (mood == null || mood == known || !Motion.enabled) return@LaunchedEffect
        known = mood
        squeeze.animateTo(0.82f, tween(200, easing = FastOutSlowInEasing))
        burst.snapTo(0f)
        squeeze.animateTo(1f, Motion.defaultSpatial())
    }
    LaunchedEffect(burst.value == 0f) { if (burst.value == 0f) burst.animateTo(1f, tween(1_100, easing = LinearOutSlowInEasing)) }
    val path = remember { Path() }
    val mouth = remember { Path() }

    /** Sözcüklerin itkisi, [late] saniye gecikmeli: hızla yükselir, yavaş iner. */
    fun push(late: Float): Float {
        var sum = 0f
        for (at in said) {
            val age = time - at - late
            if (age in 0f..1.2f) sum += (age / 0.06f).coerceAtMost(1f) * exp(-age / 0.26f)
        }
        return (0.18f + sum.coerceAtMost(1.15f)) * voice
    }
    Box(
        Modifier.size(side).drawBehind {
            val half = size.minDimension / 2
            val breath = 0.5f + 0.5f * sin(time * 1.5f)
            val thump = beat.pulse.floatValue
            val glow = 0.42f + 0.22f * push(0.05f) + 0.16f * thump
            drawCircle(Brush.radialGradient(0.30f to DjLook.Blue.copy(alpha = glow.coerceAtMost(0.8f)), 0.68f to DjLook.Violet.copy(alpha = 0.16f), 1f to Color.Transparent, center = center, radius = half), half)
            // Halkalar gerçek daire: dıştaki en soluk, itki içten dışa yürür.
            for (i in RINGS downTo 1) {
                val swell = push(0.075f * i)
                val radius = (half * squeeze.value * (CORE + i * (0.072f + 0.010f * breath * alive + 0.018f * thump + 0.050f * swell))).coerceAtMost(half * 0.985f)
                val color = androidx.compose.ui.graphics.lerp(DjLook.Mint, DjLook.Blue, i / (RINGS + 0.5f))
                drawCircle(color.copy(alpha = (0.26f + 0.14f * swell) / i), radius)
                drawCircle(Color.White.copy(alpha = (0.20f + 0.25f * swell) / i), radius, style = Stroke(half * 0.006f))
            }
            val out = burst.value
            if (out < 1f) drawCircle(DjLook.Mint.copy(alpha = 0.7f * (1 - out)), half * (CORE + (0.98f - CORE) * out), style = Stroke(half * 0.05f * (1 - out)))
        }.drawWithContent {
            val half = size.minDimension / 2
            val swell = push(0f)
            val radius = half * squeeze.value * (CORE + 0.022f * beat.pulse.floatValue + 0.045f * swell)
            blob(path, center, radius, 0.005f * alive + 0.016f * swell, time, 0f)
            clipPath(path) {
                this@drawWithContent.drawContent()
                sphere(center, radius, time)
            }
            mouth(mouth, center, radius, swell, beat.pulse.floatValue * alive, busy, time)
        },
    ) { LiquidGround(DjLook.liquid, rememberCoverClock(running), beat) { 0.55f } }
}

/** Küre: ağır ağır dönen renkler, sol üstten vuran ışık, sağ altta mor kenar. */
private fun DrawScope.sphere(center: Offset, radius: Float, time: Float) {
    val turn = time * 0.45f
    fun at(angle: Float, far: Float) = center + Offset(cos(angle) * radius * far, sin(angle) * radius * far)
    drawCircle(Brush.linearGradient(listOf(DjLook.Teal, DjLook.Blue, DjLook.Violet), at(turn - 2.3f, 1f), at(turn + 0.84f, 1f)), radius * 1.1f, center, alpha = 0.78f)
    drawCircle(Brush.radialGradient(listOf(DjLook.Mint, Color.Transparent), at(turn * 1.3f - 2.0f, 0.55f), radius * 0.95f), radius * 1.1f, center)
    drawCircle(Brush.radialGradient(listOf(DjLook.Violet.copy(alpha = 0.85f), Color.Transparent), at(turn * 0.8f + 0.9f, 0.75f), radius * 0.85f), radius * 1.1f, center)
    drawCircle(Brush.radialGradient(0f to Color.White.copy(alpha = 0.55f), 1f to Color.Transparent, center = center + Offset(-radius * 0.36f, -radius * 0.50f), radius = radius * 0.72f), radius * 1.1f, center)
    drawCircle(Brush.radialGradient(0.80f to Color.Transparent, 1f to Color.White.copy(alpha = 0.30f), center = center, radius = radius), radius, center)
}

/** Ağız: susunca gülümser, konuşunca ses dalgası olur, hazırlanırken içinden bir tepe geçer. */
private fun DrawScope.mouth(path: Path, center: Offset, radius: Float, talk: Float, beat: Float, busy: Float, time: Float) {
    path.rewind()
    val wide = radius * 0.50f
    for (i in 0..MOUTH) {
        val x = i / MOUTH.toFloat() * 2 - 1
        // Uçlar yerinde kalır, ortası oynar.
        val window = cos(x * PI.toFloat() / 2).let { it * it }
        val smile = 0.15f * (1 - x * x) * (1 - 0.7f * talk.coerceAtMost(1f)) - 0.05f
        val wave = 0.34f * talk * (0.60f * sin(x * 8.5f + time * 15f) + 0.40f * sin(x * 14f - time * 21f)) + 0.10f * beat * sin(x * 7f + time * 9f)
        val passing = 0.30f * busy * exp(-((x - (time * 1.6f % 2.8f - 1.4f)) / 0.22f).let { it * it })
        val y = radius * (smile + (wave - passing) * window)
        if (i == 0) path.moveTo(center.x + x * wide, center.y + y) else path.lineTo(center.x + x * wide, center.y + y)
    }
    drawPath(path, Color.White.copy(alpha = 0.22f), style = Stroke(radius * 0.21f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(path, Color.White, style = Stroke(radius * 0.085f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** Oynatıcıda DJ'in söylediği. */
data class DjSaying(val line: String, val word: Int)

/** Söylenen sözcükler parlak, sırası gelmeyenler soluk. Ses motoru sözcükleri bildirmiyorsa hepsi parlak. */
@Composable
internal fun SpokenLine(line: String, word: Int, talking: Boolean, style: TextStyle, modifier: Modifier = Modifier, align: TextAlign = TextAlign.Center) {
    val text = remember(line, word, talking) {
        if (!talking || word <= 0) buildAnnotatedString { append(line) }
        else buildAnnotatedString {
            line.split(' ').forEachIndexed { i, part ->
                if (i > 0) append(' ')
                withStyle(SpanStyle(Color.White.copy(alpha = if (i < word) 1f else 0.42f))) { append(part) }
            }
        }
    }
    Text(text, modifier, Color.White, style = style, textAlign = align)
}

/** Tam ekran oynatıcıda, konuşma sürerken kapağın yerinde: küre ve altında söz. [shown] 0-1. */
@Composable
internal fun DjStage(saying: DjSaying, talking: Boolean, side: Dp, shown: State<Float>, modifier: Modifier) = Column(
    modifier.graphicsLayer {
        alpha = shown.value
        (0.9f + 0.1f * shown.value).let { scaleX = it; scaleY = it }
    }.padding(horizontal = 24.dp),
    Arrangement.spacedBy(8.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
) {
    DjOrb(playing = true, talking, working = false, saying.word, saying.line, remember { BeatFlow() }, side)
    SpokenLine(saying.line, saying.word, talking, MaterialTheme.typography.titleLarge)
}

/** Kenarı [wobble] oranında kıpırdayan yuvarlak. */
private fun blob(path: Path, center: Offset, radius: Float, wobble: Float, time: Float, seed: Float) {
    path.rewind()
    for (i in 0 until POINTS) {
        val angle = (2 * PI * i / POINTS).toFloat()
        val r = radius * (1 + wobble * (0.55f * sin(3 * angle + time * 2.1f + seed) + 0.45f * sin(2 * angle - time * 1.6f + seed * 2) + 0.30f * sin(5 * angle + time * 3.3f - seed)))
        val x = center.x + r * cos(angle)
        val y = center.y + r * sin(angle)
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
}

private const val CORE = 0.62f
private const val RINGS = 3
private const val WORDS = 6
private const val POINTS = 120
private const val MOUTH = 48
