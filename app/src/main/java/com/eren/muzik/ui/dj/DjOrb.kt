package com.eren.muzik.ui.dj

import kotlinx.coroutines.launch
import com.eren.muzik.ui.theme.ReadableColor
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.foundation.layout.Spacer
import androidx.compose.animation.animateColorAsState
import android.graphics.RuntimeShader
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.graphics.Color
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
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/**
 * DJ'in kendisi: koyu camdan bir misket. İçinde kapağın renginde mermer damarları ağır ağır döner, ışığı gerçek cam gibi
 * kırar. Konuşurken içinden her sözcükle kabaran renkli bir ses dalgası geçer; müzik çalarken vuruşla hafifçe büyür.
 * [mood] değişince hızla döner, damarları başka bir düzene girer. [word] söylenen sözcük sayısı.
 */
@Composable
internal fun DjOrb(coverColor: Int?, playing: Boolean, talking: Boolean, working: Boolean, word: Int, mood: String?, beat: BeatFlow, side: Dp) {
    val running = playing || talking || working
    var time by remember { mutableFloatStateOf(3f) }
    val said = remember { FloatArray(WORDS) { -10f } }
    val voice by animateFloatAsState(if (talking) 1f else 0f, tween(if (talking) 260 else 800), label = "ses")
    val alive by animateFloatAsState(if (running) 1f else 0f, tween(800), label = "canlı")
    val busy by animateFloatAsState(if (working) 1f else 0f, tween(500), label = "hazırlanıyor")
    val tint by animateColorAsState(Color(ReadableColor.vivid(coverColor ?: IDLE)), Motion.colorFlow(), label = "damar")
    val spin = remember { Animatable(0f) }
    val squeeze = remember { Animatable(1f) }
    LaunchedEffect(running) {
        if (!Motion.enabled) return@LaunchedEffect
        var last = withFrameMillis { it }
        while (running || alive > 0.01f || voice > 0.01f) withFrameMillis { at ->
            // Hazırlanırken hızlı döner: beklendiği anlaşılır.
            time += (at - last).coerceIn(0, 50) / 1000f * (0.3f + 0.7f * alive + 3.5f * busy)
            last = at
        }
    }
    LaunchedEffect(word, talking) {
        while (talking && Motion.enabled) {
            said[said.indices.minBy { said[it] }] = time
            // Ses motoru sözcükleri bildirmiyorsa dalga yine de oynasın.
            kotlinx.coroutines.delay(430)
        }
    }
    var known by remember { mutableStateOf(mood) }
    LaunchedEffect(mood) {
        if (mood == null || mood == known || !Motion.enabled) return@LaunchedEffect
        known = mood
        launch { spin.animateTo(spin.value + 9f, tween(1_300, easing = FastOutSlowInEasing)) }
        squeeze.animateTo(0.88f, tween(220, easing = FastOutSlowInEasing))
        squeeze.animateTo(1f, Motion.defaultSpatial())
    }

    /** Sözcüklerin itkisi: hızla yükselir, yavaş iner. */
    fun push(): Float {
        var sum = 0f
        for (at in said) {
            val age = time - at
            if (age in 0f..1.2f) sum += (age / 0.06f).coerceAtMost(1f) * exp(-age / 0.26f)
        }
        return (0.25f + 0.75f * sum.coerceAtMost(1f)) * voice
    }
    val shader = remember { RuntimeShader(MARBLE) }
    val brush = remember(shader) { ShaderBrush(shader) }
    Spacer(
        Modifier.size(side).graphicsLayer { squeeze.value.let { scaleX = it; scaleY = it } }.drawBehind {
            shader.setFloatUniform("size", size.width, size.height)
            shader.setFloatUniform("time", time + spin.value)
            shader.setFloatUniform("talk", push())
            shader.setFloatUniform("beat", beat.pulse.floatValue)
            shader.setFloatUniform("life", alive)
            shader.setFloatUniform("tint", tint.red, tint.green, tint.blue)
            drawRect(brush)
        },
    )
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
internal fun DjStage(saying: DjSaying, talking: Boolean, coverColor: Int?, side: Dp, shown: State<Float>, modifier: Modifier) = Column(
    modifier.graphicsLayer {
        alpha = shown.value
        (0.9f + 0.1f * shown.value).let { scaleX = it; scaleY = it }
    }.padding(horizontal = 24.dp),
    Arrangement.spacedBy(8.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
) {
    DjOrb(coverColor, playing = true, talking, working = false, saying.word, saying.line, remember { BeatFlow() }, side)
    SpokenLine(saying.line, saying.word, talking, MaterialTheme.typography.titleLarge)
}

private const val WORDS = 6

/** Hiç şarkı yokken: sıcak kehribar. */
private val IDLE = 0xFFFF9E33.toInt()

private const val MARBLE = """
uniform float2 size;
uniform float time;
uniform float talk;
uniform float beat;
uniform float life;
uniform float3 tint;

// Üç boyutta kıvrılan ince tabakalar: misketin içindeki damarlar.
float3 bend(float3 p) {
    p += 0.55 * sin(p.yzx * 1.7 + float3(0.0, 1.3, 2.1) + time * 0.21);
    p += 0.20 * sin(p.zxy * 3.4 + float3(2.4, 0.4, 1.1) - time * 0.17);
    return p;
}

half4 main(float2 at) {
    float half1 = min(size.x, size.y) * 0.5;
    float2 uv = (at - size * 0.5) / (half1 * 0.80);
    // Konuşurken kenar sıvı gibi hafifçe dalgalanır.
    float ang = atan(uv.y, uv.x);
    float edge = 1.0 + 0.020 * beat + talk * (0.007 * sin(ang * 3.0 + time * 5.0) + 0.005 * sin(ang * 5.0 - time * 7.0));
    float r = length(uv) / edge;
    float px = 1.5 / (half1 * 0.80);
    // Altına düşen gölge ve camdan geçen renkli ışık.
    float2 below = uv - float2(0.0, 0.10);
    float fall = smoothstep(1.24, 0.80, length(below));
    float3 caustic = mix(tint, float3(1.0, 0.72, 0.42), 0.4);
    float spill = smoothstep(1.24, 0.95, length(uv - float2(0.0, 0.05))) * smoothstep(-0.1, 1.0, uv.y);
    float4 outside = float4(caustic * spill * (0.12 + 0.12 * talk), fall * 0.46);
    if (r > 1.0 + px) return half4(outside);

    float2 n2 = uv / edge;
    float z = sqrt(max(0.0, 1.0 - min(r, 1.0) * min(r, 1.0)));
    float3 n = float3(n2, z);
    float3 ray = refract(float3(0.0, 0.0, -1.0), n, 0.70);
    float turn = time * 0.16;
    float c = cos(turn);
    float s = sin(turn);
    float3 sum = float3(0.0);
    float clear = 1.0;
    // Kırılan ışın içeride on iki adım ilerler; öndeki tabaka arkadakini örter.
    float far = -2.0 * dot(ray, n);
    // Adımlar her noktada biraz kaydırılır; basamak izi yerine ipeksi geçiş kalır.
    float grain = fract(52.9829 * fract(dot(at, float2(0.06711, 0.00584))));
    for (int i = 0; i < 12; i++) {
        float k = (float(i) + 0.25 + 0.5 * grain) / 12.0;
        float3 p = n + ray * far * k;
        p = float3(c * p.x + s * p.z, p.y, c * p.z - s * p.x);
        float3 q = bend(p * 1.15);
        float sheet = sin(q.x * 3.1 + q.y * 2.3 + q.z * 1.2);
        float vein = smoothstep(0.56, 0.0, abs(sheet));
        float milk = smoothstep(0.24, 0.0, abs(sin(q.y * 1.9 - q.z * 1.5 + 1.0)));
        float hue = 0.5 + 0.5 * sin(q.z * 1.7 + q.x * 1.1 + 0.6);
        float3 ink = mix(float3(0.96, 0.90, 0.80), tint, smoothstep(0.35, 0.75, hue));
        ink = mix(ink, float3(0.98, 0.42, 0.26), smoothstep(0.70, 1.0, 0.5 + 0.5 * sin(q.y * 2.1 - 1.2)));
        ink = mix(ink, float3(0.04, 0.50, 0.50), smoothstep(0.72, 1.0, 0.5 + 0.5 * sin(q.x * 1.9 + 2.6)));
        // İçerideki ışık yukarıdan gelir.
        float lit = 0.62 + 0.75 * smoothstep(0.9, -0.9, p.y) + 0.35 * talk + 0.10 * life;
        ink = mix(ink, float3(0.99, 0.95, 0.88), milk * (1.0 - vein) );
        float body = vein * vein * 0.40 + milk * milk * 0.16;
        sum += clear * body * ink * lit;
        clear *= 1.0 - body * 0.85;
    }
    float3 color = sum + clear * float3(0.022, 0.020, 0.026);
    // Kenara doğru cam koyulaşır, en kenarda ışığı yakalar.
    color *= mix(0.30, 1.0, smoothstep(0.0, 0.62, z));
    float rim = pow(1.0 - z, 4.0);
    color += rim * mix(float3(0.55, 0.60, 0.66), tint, 0.35) * (0.25 + 0.55 * smoothstep(0.2, -0.9, n2.y) + 0.45 * smoothstep(0.3, 1.0, n2.y));

    // Konuşunca içinden renkli ses dalgası geçer.
    if (talk > 0.01) {
        float window = smoothstep(0.92, 0.10, abs(n2.x));
        float3 wave = float3(0.0);
        for (int i = 0; i < 3; i++) {
            float o = float(i);
            float y = talk * window * (0.26 * sin(n2.x * (5.2 + o * 1.3) + time * (7.0 + o * 1.7) + o * 2.1) + 0.12 * sin(n2.x * 11.0 - time * 9.0 + o));
            float3 light = i == 0 ? float3(1.0, 0.45, 0.25) : (i == 1 ? float3(1.0, 0.82, 0.45) : float3(0.25, 0.85, 0.78));
            wave += light * (0.020 / (abs(n2.y - y) + 0.014)) * window;
        }
        color = color * (1.0 - 0.45 * talk * window) + wave * min(talk * 1.4, 1.0) * 0.62;
    }
    // Yansıyan pencere, küçük parıltı ve altta toplanan ışık.
    float2 w = (n2 - float2(-0.34, -0.56)) * float2(1.0, 1.9);
    float2 wr = float2(0.86 * w.x + 0.50 * w.y, -0.50 * w.x + 0.86 * w.y);
    color += 0.62 * smoothstep(0.36, 0.06, length(wr)) * float3(1.0, 0.98, 0.95);
    color += 0.95 * smoothstep(0.055, 0.02, length(n2 - float2(0.42, -0.60)));
    color += 0.30 * smoothstep(0.42, 0.0, length((n2 - float2(0.16, 0.74)) * float2(0.8, 2.2))) * mix(caustic, float3(1.0), 0.3);
    color = color / (1.0 + 0.28 * color);
    float cover = 1.0 - smoothstep(1.0 - px, 1.0 + px, r);
    return half4(half3(mix(outside.rgb, color, cover)), mix(outside.a, 1.0, cover));
}
"""
