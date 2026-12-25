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
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.eren.muzik.R
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.player.BeatFlow
import com.eren.muzik.ui.player.LiquidGround
import com.eren.muzik.ui.player.rememberCoverClock
import com.eren.muzik.ui.player.rememberMeshColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/**
 * DJ'in yüzü: kapağın renkleriyle dolu, akan bir küre ve çevresinde üç yumuşak halka. Dururken ağır nefes alır,
 * çalarken vuruşla kabarır. Konuşurken her sözcük küreyi iter, itki halkalara sırayla geçer. [mood] değişince küre
 * büzülüp dışarı bir dalga salar. [word] söylenen sözcük sayısı.
 */
@Composable
internal fun DjOrb(coverKey: String?, coverColor: Int?, playing: Boolean, talking: Boolean, working: Boolean, word: Int, mood: String?, beat: BeatFlow, side: Dp) {
    val running = playing || talking || working
    var time by remember { mutableFloatStateOf(0f) }
    val said = remember { FloatArray(WORDS) { -10f } }
    val voice by animateFloatAsState(if (talking) 1f else 0f, tween(if (talking) 260 else 800), label = "ses")
    val alive by animateFloatAsState(if (running) 1f else 0f, tween(800), label = "canlı")
    val burst = remember { Animatable(1f) }
    val squeeze = remember { Animatable(1f) }
    LaunchedEffect(running) {
        if (!Motion.enabled) return@LaunchedEffect
        var last = withFrameMillis { it }
        while (running || alive > 0.01f || voice > 0.01f) withFrameMillis { at ->
            time += (at - last).coerceIn(0, 50) / 1000f * (0.25f + 0.75f * alive) * if (working) 2.4f else 1f
            last = at
        }
    }
    LaunchedEffect(word, talking) {
        while (talking && Motion.enabled) {
            said[said.indices.minBy { said[it] }] = time
            // Ses motoru sözcükleri bildirmiyorsa küre yine de konuşsun.
            kotlinx.coroutines.delay(430)
        }
    }
    var known by remember { mutableStateOf(mood) }
    LaunchedEffect(mood) {
        if (mood == null || mood == known || !Motion.enabled) return@LaunchedEffect
        known = mood
        squeeze.animateTo(0.80f, tween(200, easing = FastOutSlowInEasing))
        burst.snapTo(0f)
        squeeze.animateTo(1f, Motion.defaultSpatial())
    }
    LaunchedEffect(burst.value == 0f) { if (burst.value == 0f) burst.animateTo(1f, tween(1_100, easing = LinearOutSlowInEasing)) }
    val colors = rememberMeshColors(coverKey, coverColor ?: IDLE)
    val path = remember { Path() }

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
            val light = Array(HALOS) { lerp(colors[it % colors.size].value, Color.White, 0.30f) }
            // Halkaların ardında renkli ışık.
            val glow = 0.34f + 0.20f * push(0.05f) + 0.12f * thump
            drawCircle(Brush.radialGradient(0.35f to light[0].copy(alpha = glow.coerceAtMost(0.7f)), 1f to Color.Transparent, center = center, radius = half), half)
            for (i in HALOS downTo 1) {
                val swell = push(0.07f * i)
                val radius = half * squeeze.value * (CORE + i * (0.030f + 0.014f * breath * alive + 0.020f * thump + 0.082f * swell))
                blob(path, center, radius.coerceAtMost(half * 0.97f), 0.012f * alive + 0.045f * swell, time, i * 1.7f)
                drawPath(path, light[(i - 1)].copy(alpha = 0.40f / i + 0.10f * swell / i))
            }
            val out = burst.value
            if (out < 1f) {
                blob(path, center, half * (CORE + (1 - CORE) * out), 0.05f * (1 - out), time, 9f)
                drawPath(path, light[0].copy(alpha = 0.45f * (1 - out)))
            }
        },
        Alignment.Center,
    ) {
        Box(
            Modifier.fillMaxSize().drawWithContent {
                val half = size.minDimension / 2
                val swell = push(0f)
                blob(path, center, half * squeeze.value * (CORE + 0.018f * beat.pulse.floatValue + 0.045f * swell), 0.008f * alive + 0.030f * swell, time, 0f)
                clipPath(path) {
                    this@drawWithContent.drawContent()
                    // Üstten vuran ışık küre hissi verir.
                    drawRect(Brush.radialGradient(0f to Color.White.copy(alpha = 0.34f), 1f to Color.Transparent, center = center + Offset(-half * 0.20f, -half * 0.30f), radius = half * 0.62f))
                }
            },
        ) { LiquidGround(colors, rememberCoverClock(running), beat) { 1f } }
        Icon(
            painterResource(R.drawable.ic_smart), null,
            Modifier.size(side * 0.17f).graphicsLayer { (squeeze.value * (1 + 0.12f * push(0f))).let { scaleX = it; scaleY = it } }, tint = Color.White,
        )
    }
}

/** Oynatıcıda DJ'in söylediği. */
data class DjSaying(val line: String, val word: Int)

/** Tam ekran oynatıcıda, konuşma sürerken kapağın yerinde: küre ve altında söz. [shown] 0-1. */
@Composable
internal fun DjStage(saying: DjSaying, talking: Boolean, coverKey: String?, coverColor: Int?, side: Dp, shown: State<Float>, modifier: Modifier) = Column(
    modifier.graphicsLayer {
        alpha = shown.value
        (0.9f + 0.1f * shown.value).let { scaleX = it; scaleY = it }
    }.padding(horizontal = 24.dp),
    Arrangement.spacedBy(6.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
) {
    DjOrb(coverKey, coverColor, playing = true, talking, working = false, saying.word, saying.line, remember { BeatFlow() }, side)
    Text(saying.line, style = MaterialTheme.typography.titleLarge, color = Color.White, textAlign = TextAlign.Center)
}

/** Kenarı [wobble] oranında kıpırdayan yuvarlak; az ve geniş boğumlu ki yumuşak dursun. */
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

private const val CORE = 0.60f
private const val HALOS = 3
private const val WORDS = 6
private const val POINTS = 120

/** Hiç şarkı yokken: gece rengi. */
private val IDLE = 0xFF3A3344.toInt()
