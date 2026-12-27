package com.eren.muzik.ui.dj

import com.eren.muzik.ui.motion.flowFrame
import androidx.compose.ui.graphics.Shadow
import com.eren.muzik.ui.components.SPARK
import android.graphics.RuntimeShader
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eren.muzik.ui.components.SHADE
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.player.BeatFlow
import com.eren.muzik.ui.player.eye
import com.eren.muzik.ui.player.rememberMeshColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.exp

/**
 * DJ'in kendisi bir nesne değil, ışıktır: ekranın üstü kapağın renkleriyle aydınlanır, aşağı doğru geceye karışır.
 * Konuşurken salon hafifçe kararır, tepeden dört spot iner ve her sözcükte parlar; müzik çalarken ışık vuruşla kabarır. [mood] değişince renkler hızla akıp
 * yeni düzene girer. [word] söylenen sözcük sayısı. [edge] ışığın indiği yer; 2 ise bütün alan aydınlıktır.
 */
@Composable
internal fun DjHorizon(coverKey: String?, coverColor: Int?, playing: Boolean, talking: Boolean, working: Boolean, word: Int, mood: String?, beat: BeatFlow, modifier: Modifier, edge: Float = 0.52f) {
    val running = playing || talking || working
    var time by remember { mutableFloatStateOf(4f) }
    val said = remember { FloatArray(WORDS) { -10f } }
    val voice by animateFloatAsState(if (talking) 1f else 0f, tween(if (talking) 260 else 800), label = "ses")
    val alive by animateFloatAsState(if (running) 1f else 0f, tween(800), label = "canlı")
    val busy by animateFloatAsState(if (working) 1f else 0f, tween(500), label = "hazırlanıyor")
    val spin = remember { Animatable(0f) }
    val kick = remember { Animatable(0f) }
    LaunchedEffect(running) {
        if (!Motion.enabled) return@LaunchedEffect
        var last = withFrameMillis { it }
        while (running || alive > 0.01f || voice > 0.01f) flowFrame { at ->
            // Hazırlanırken hızlı akar: beklendiği anlaşılır.
            time += (at - last).coerceIn(0, 50) / 1000f * (0.35f + 0.65f * alive + 2.5f * busy)
            last = at
        }
    }
    LaunchedEffect(word, talking) {
        while (talking && Motion.enabled) {
            said[said.indices.minBy { said[it] }] = time
            // Ses motoru sözcükleri bildirmiyorsa ışık yine de oynasın.
            delay(430)
        }
    }
    var known by remember { mutableStateOf(mood) }
    LaunchedEffect(mood) {
        if (mood == null || mood == known || !Motion.enabled) return@LaunchedEffect
        known = mood
        launch { kick.snapTo(1f); kick.animateTo(0f, tween(3_400)) }
        launch { spin.animateTo(spin.value + 5f, tween(1_600, easing = FastOutSlowInEasing)) }
    }

    /** Sözcüklerin itkisi: hızla yükselir, yavaş iner. */
    fun push(): Float {
        var sum = 0f
        for (at in said) {
            val age = time - at
            if (age in 0f..1.6f) sum += (age / 0.08f).coerceAtMost(1f) * exp(-age / 0.34f)
        }
        return (0.3f + 0.7f * sum.coerceAtMost(1f)) * voice
    }
    val colors = rememberMeshColors(coverKey, coverColor ?: IDLE, exact = true)
    val night = MaterialTheme.colorScheme.background
    val shader = remember { RuntimeShader(HORIZON) }
    Spacer(
        modifier.drawBehind {
            shader.setFloatUniform("size", size.width, size.height)
            shader.setFloatUniform("time", time + spin.value)
            shader.setFloatUniform("talk", push())
            shader.setFloatUniform("voice", voice)
            shader.setFloatUniform("beat", beat.pulse.floatValue)
            shader.setFloatUniform("edge", edge)
            shader.setFloatUniform("kick", kick.value)
            shader.setFloatUniform("dp", 1.dp.toPx())
            for (i in 0..3) eye(colors[i].value).let { shader.setFloatUniform("c$i", it[0], it[1], it[2]) }
            eye(night).let { shader.setFloatUniform("night", it[0], it[1], it[2]) }
            drawRect(ShaderBrush(shader))
        },
    )
}

/** Oynatıcıda DJ'in söylediği. */
data class DjSaying(val line: String, val word: Int)

/** Söylenen sözcükler parlak, sırası gelmeyenler soluk. Ses motoru sözcükleri bildirmiyorsa hepsi parlak. */
@Composable
internal fun SpokenLine(line: String, word: Int, talking: Boolean, style: TextStyle, modifier: Modifier = Modifier) {
    // Sıra sözcükten sözcüğe akar, atlamaz.
    val said by animateFloatAsState(if (talking && word > 0) word.toFloat() else 0f, tween(if (word <= 1) 0 else 240), label = "sözcük")
    val text = remember(line, said, talking) {
        if (!talking || said <= 0f) buildAnnotatedString { append(line) }
        else buildAnnotatedString {
            line.split(' ').forEachIndexed { i, part ->
                if (i > 0) append(' ')
                val lit = (said - i).coerceIn(0f, 1f)
                // Tam o an söylenen, arkasında yumuşak bir ışık taşır.
                val now = (1f - kotlin.math.abs(said - i - 1f)).coerceIn(0f, 1f)
                withStyle(SpanStyle(Color.White.copy(alpha = 0.40f + 0.60f * lit), shadow = Shadow(Color.White.copy(alpha = 0.55f * now), blurRadius = 1f + 26f * now))) { append(part) }
            }
        }
    }
    Text(text, modifier, Color.White, style = style)
}

/** Sözün boyu uzunluğuna göre: kısa söz ekranı doldurur, uzunu sığar. */
@Composable
internal fun stageStyle(line: String): TextStyle {
    val size = if (line.length > 90) 26 else if (line.length > 52) 31 else 37
    return MaterialTheme.typography.headlineLarge.copy(fontSize = size.sp, lineHeight = (size * 1.13f).sp, letterSpacing = (-0.7).sp)
}

/** Tam ekran oynatıcıda, konuşma sürerken kapağın yerinde: ışığın üstünde büyük söz. [shown] 0-1. */
@Composable
internal fun DjStage(saying: DjSaying, talking: Boolean, shown: State<Float>, modifier: Modifier) = Box(
    modifier.graphicsLayer {
        alpha = shown.value
        translationY = (1f - shown.value) * 24.dp.toPx()
    }.padding(horizontal = 24.dp),
    Alignment.CenterStart,
) { SpokenLine(saying.line, saying.word, talking, stageStyle(saying.line)) }

private const val WORDS = 6

/** Hiç şarkı yokken: sıcak kehribar. */
private val IDLE = 0xFFFF7A1F.toInt()

private const val HORIZON = SHADE + SPARK + """
uniform float2 size;
uniform float time;
uniform float talk;
uniform float voice;
uniform float beat;
uniform float edge;
uniform float kick;
uniform float dp;
uniform float3 c0;
uniform float3 c1;
uniform float3 c2;
uniform float3 c3;
uniform float3 night;

half4 main(float2 at) {
    float x = at.x / size.x;
    float y = at.y / size.y;
    float t = time * 0.45;
    float2 p = at / size.x * 1.35 + 3.0;
    // Renkler birbirinin içine kıvrılır.
    for (int i = 0; i < 4; i++) {
        float f = float(i) + 1.0;
        p += float2(0.55 / f * sin(f * 1.5 * p.y + t + f * 1.7), 0.50 / f * cos(f * 1.4 * p.x - t * 0.85 + f * 2.3));
    }
    float a = 0.5 + 0.5 * sin(p.x * 1.6 + p.y * 0.8);
    float b = 0.5 + 0.5 * cos(p.y * 1.7 - p.x * 0.5 + 1.0);
    float c = 0.5 + 0.5 * sin(p.x * 1.1 - p.y * 1.3 + 2.0);
    // İki ana renk alanı kaplar; ötekiler yalnız dokunur, yoksa karışıp çamurlaşır. Tepede ana rengin aydınlığı parlar.
    float3 glow = mix(c0, c1, smoothstep(0.15, 0.85, a));
    glow = mix(glow, mix(c2, c3, smoothstep(0.3, 0.7, c)), smoothstep(0.70, 1.0, b) * 0.45);
    glow = mix(glow, c0 * 1.13, smoothstep(0.60, 1.0, 1.0 - b) * 0.8);
    glow *= 1.0 + 0.05 * talk + 0.035 * beat;
    // Ufuk çizgisi ağır ağır salınır; söz ve vuruş onu yukarıdan aşağı doğru genişletir.
    float line = edge + 0.030 * sin(x * 3.0 + time * 0.7) + 0.020 * sin(x * 5.0 - time * 0.4) + 0.020 * beat;
    float m = smoothstep(line + 0.24, line - 0.36, y - 0.03 * voice);
    // Konuşma başlayınca salonun ışığı kısılır; spotlar ve yazı öne çıkar.
    glow *= 1.0 - 0.28 * voice;
    // Kapağın rengi bütün ekranı kaplayınca göz yorar: doygunluğu ve ışığı kısılır.
    glow = mix(float3(dot(glow, float3(0.2126, 0.7152, 0.0722))), glow, 0.68) * 0.76;
    float3 color = mix(night, glow, m * m);

    // Spotlar: tepedeki dört lamba ağır ağır salınır. Demet aşağı doğru genişler ve söner, indiği yerde ışık birikir.
    float show = clamp(0.62 * voice + 0.38 * talk + 0.8 * kick, 0.0, 1.0);
    float tall = size.y / size.x;
    float2 q = float2(x, y * tall);
    float floorAt = min(edge, 1.0) * tall;
    float lit = 0.0;
    for (int i = 0; i < 4; i++) {
        float n = float(i);
        float2 lamp = float2(0.11 + 0.26 * n, -0.10);
        float angle = (0.5 - lamp.x) * 0.75 + (0.26 + 0.22 * kick) * sin(time * (0.42 + 0.09 * n) + n * 2.1);
        float2 way = float2(sin(angle), cos(angle));
        float2 v = q - lamp;
        float along = max(dot(v, way), 0.0);
        float side = abs(v.x * way.y - v.y * way.x);
        float wide = 0.022 + along * 0.15;
        float r = side / wide;
        // Kenarı belli ama yumuşak bir koni ve ortasında sıcak bir çekirdek.
        float cone = smoothstep(1.25, 0.35, r) * 0.55 + exp(-r * r * 5.0) * 0.55;
        float haze = 0.86 + 0.14 * sin(along * 9.0 - time * 1.1 + n * 1.7 + 4.0 * r);
        float beam = cone * haze * exp(-along * 1.25 / max(floorAt, 0.4));
        float landX = lamp.x + way.x / way.y * (floorAt - lamp.y);
        float2 pool = float2((x - landX) / 0.115, (q.y - floorAt + 0.05) / 0.04);
        beam += 0.5 * exp(-dot(pool, pool));
        // Lambalar sırayla öne çıkar; hepsi birden aynı parlaklıkta durmaz.
        beam *= show * (0.72 + 0.28 * sin(time * 0.9 + n * 1.6));
        float3 tint = mix(i == 0 ? c0 : (i == 1 ? c1 : (i == 2 ? c2 : c0)), float3(1.0, 0.96, 0.88), 0.36 + 0.34 * exp(-r * r * 5.0) * exp(-along * 1.6));
        color += tint * beam * 0.46;
        lit += beam;
    }

    half3 shown = fromEye(color);
    // Işığın içinde yüzen toz.
    float2 drift = float2(at.x + 6.0 * dp * sin(time * 0.6 + y * 9.0), at.y + time * 9.0 * dp);
    float shine = spark(drift, 34.0 * dp, 1.6 * dp, time * 1.7) + 0.7 * spark(drift + 57.0, 21.0 * dp, 1.0 * dp, time * 2.3);
    shown += half3(half(shine * clamp(lit * 0.75, 0.0, 0.8)));
    return half4(shown + half3(grain(at)), 1.0);
}
"""
