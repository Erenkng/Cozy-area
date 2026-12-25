package com.eren.muzik.ui.share

import com.eren.muzik.ui.components.SHADE
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.draw.drawBehind
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.eren.muzik.ui.components.drawRecord
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.motion.lerp
import com.eren.muzik.ui.motion.segment
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.sin

/**
 * Telefonlar değince ekranın ortasından açılan dalga: ekrandaki her şey geçerken suyun altındaymış gibi bükülür, dalganın sırtı
 * iki telefonun kapak renklerinde parlar, ardında parıltılar kalır. [meeting] değişince bir kez oynar.
 */
@Composable
fun Modifier.meetingWave(meeting: Any?, mine: Color, theirs: Color): Modifier {
    if (!Motion.enabled) return this
    val wave = remember { Animatable(1f) }
    LaunchedEffect(meeting) {
        if (meeting == null) return@LaunchedEffect
        wave.snapTo(0f)
        wave.animateTo(1f, tween(WAVE_MS, easing = LinearEasing))
    }
    val shader = remember { RuntimeShader(WAVE) }
    return graphicsLayer {
        val t = wave.value
        renderEffect = if (t <= 0f || t >= 1f) null else {
            shader.setFloatUniform("size", size.width, size.height)
            shader.setFloatUniform("from", size.width / 2, size.height / 2)
            shader.setFloatUniform("t", t)
            shader.setFloatUniform("dp", 1.dp.toPx())
            shader.setColorUniform("a", theirs.toArgb())
            shader.setColorUniform("b", mine.toArgb())
            RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
        }
    }
}

const val WAVE_MS = 2_100

/** Yıldız gibi yanıp sönen taneler: ortası nokta, kolları ince. [cell] tanelerin aralığı, [grow] boyu. */
private const val SPARK = """
float chance(float2 p) { return fract(sin(dot(p, float2(41.31, 289.17))) * 45758.5453); }
float spark(float2 p, float cell, float grow, float time) {
    float2 id = floor(p / cell);
    float seed = chance(id);
    float2 spot = (float2(chance(id + 7.1), chance(id + 19.7)) - 0.5) * 0.6;
    float2 d = abs((fract(p / cell) - 0.5 - spot) * cell) / grow;
    float blink = pow(max(0.0, sin(time * (1.6 + 3.0 * seed) + seed * 40.0)), 6.0);
    float star = exp(-dot(d, d) * 2.2) + 0.55 * exp(-d.x * 0.55 - d.y * 5.0) + 0.55 * exp(-d.y * 0.55 - d.x * 5.0);
    return star * blink * step(0.42, seed);
}
"""

internal const val WAVE = SPARK + """
uniform shader content;
uniform float2 size;
uniform float2 from;
uniform float t;
uniform float dp;
layout(color) uniform half4 a;
layout(color) uniform half4 b;

float crest(float r, float run, float wide) { float x = (r - run) / wide; return exp(-x * x * 3.0); }
float slope(float r, float run, float wide) { float x = clamp((r - run) / wide, -1.0, 1.0); return sin(x * 3.14159); }

half4 main(float2 at) {
    // Ortadan köşeye.
    float reach = length(size) * 0.62;
    float2 away = at - from;
    float r = length(away);
    float2 way = away / max(r, 1.0);
    float left = (1.0 - smoothstep(0.45, 1.0, t)) * smoothstep(0.0, 0.04, t);
    // Birinci dalga hızlı çıkar, ikincisi arkasından gelir ve daha incedir.
    float one = 1.0 - pow(1.0 - t, 2.4);
    float two = 1.0 - pow(1.0 - clamp(t - 0.13, 0.0, 1.0), 2.2);
    float wideOne = reach * mix(0.10, 0.24, one);
    float wideTwo = reach * mix(0.05, 0.12, two);
    float first = crest(r, one * reach * 1.25, wideOne) * left;
    float second = crest(r, two * reach * 1.1, wideTwo) * left * smoothstep(0.13, 0.2, t);
    // Değen yerde ekran bir damla gibi içeri çekilir, sonra geri yaylanır.
    float dent = exp(-r * r / (reach * reach * 0.05)) * sin(min(t * 3.4, 1.0) * 3.14159) * (1.0 - t);
    float bend = (first * slope(r, one * reach * 1.25, wideOne) * 24.0 + second * slope(r, two * reach * 1.1, wideTwo) * 11.0 + dent * 34.0) * dp;
    float2 low = float2(0.5);
    float2 high = size - 0.5;
    half4 color = content.eval(clamp(at - way * bend, low, high));
    // Camın kenarı gibi renkler hafifçe ayrılır.
    color.r = content.eval(clamp(at - way * bend * 1.15, low, high)).r;
    color.b = content.eval(clamp(at - way * bend * 0.85, low, high)).b;
    float turn = 0.5 + 0.5 * sin((at.x - at.y) / reach * 7.0 + r / reach * 4.0 - t * 5.0);
    half3 tint = mix(a.rgb, b.rgb, half(turn));
    // Işığın ortası bembeyaz, kenara doğru kapağın rengi.
    float bloom = exp(-r / (reach * mix(0.05, 0.26, one))) * (1.0 - smoothstep(0.1, 0.85, t)) * smoothstep(0.0, 0.05, t);
    float hot = clamp(bloom * bloom * 1.6 + second * 0.35, 0.0, 1.0);
    float glow = clamp(first * 0.72 + second * 0.5 + bloom * 1.15, 0.0, 1.0);
    half3 light = mix(tint, half3(1.0), half(hot)) * half(glow);
    // Parıltılar dalganın geçtiği yerde belirir, dışarı sürüklenir.
    float2 drift = at - way * t * 70.0 * dp;
    float dust = (first + second * 0.8 + bloom * 0.6 + 0.35 * smoothstep(one * reach * 1.25, 0.0, r) * left);
    float shine = (spark(drift, 30.0 * dp, 2.4 * dp, t * 9.0) + spark(drift * 1.0 + 113.0, 19.0 * dp, 1.3 * dp, t * 13.0) * 0.8) * clamp(dust, 0.0, 1.0);
    light += mix(half3(1.0), tint, 0.25) * half(shine);
    color.rgb = half3(1.0) - (half3(1.0) - color.rgb) * (half3(1.0) - clamp(light, half3(0.0), half3(1.0)));
    return color;
}
"""

/** Buluşma ekranının zemini: plakların arkasında duran, nefes alan ışık ve içinde yanıp sönen taneler. [cheer] bağlanınca ve bitince bir kez parlar. */
@Composable
fun Modifier.meetingAura(mine: Color, theirs: Color, ground: Color, cheer: Any?): Modifier {
    val shader = remember { RuntimeShader(AURA) }
    val brush = remember(shader) { ShaderBrush(shader) }
    val clock = if (!Motion.enabled) null else rememberInfiniteTransition(label = "ışık").animateFloat(0f, 1f, infiniteRepeatable(tween(60_000, easing = LinearEasing)), label = "zaman")
    val burst = remember { Animatable(0f) }
    LaunchedEffect(cheer) {
        if (cheer == null || !Motion.enabled) return@LaunchedEffect
        burst.animateTo(1f, tween(180))
        burst.animateTo(0f, tween(1_500))
    }
    return drawBehind {
        shader.setFloatUniform("size", size.width, size.height)
        shader.setFloatUniform("from", size.width / 2, size.height * 0.33f)
        shader.setFloatUniform("time", (clock?.value ?: 0.1f) * 60f)
        shader.setFloatUniform("burst", burst.value)
        shader.setFloatUniform("dp", 1.dp.toPx())
        shader.setColorUniform("a", theirs.toArgb())
        shader.setColorUniform("b", mine.toArgb())
        shader.setColorUniform("ground", ground.toArgb())
        drawRect(brush)
    }
}

internal const val AURA = SHADE + SPARK + """
uniform float2 size;
uniform float2 from;
uniform float time;
uniform float burst;
uniform float dp;
layout(color) uniform half4 a;
layout(color) uniform half4 b;
layout(color) uniform half4 ground;

half4 main(float2 at) {
    float reach = length(size);
    float2 q = (at - from) / reach;
    float r = length(q);
    // Bir turu 60 saniye; katsayılar tam sayı ki başa dönerken sıçramasın.
    float slow = time * 0.10472;
    float sway = 0.06 * sin(q.x * 7.0 + slow * 5.0) + 0.05 * sin(q.y * 6.0 - slow * 7.0);
    float light = exp(-(r + sway) * mix(3.0, 2.0, burst)) * (0.95 + 0.08 * sin(slow * 12.0) + 0.3 * burst);
    float side = smoothstep(-0.35, 0.35, -q.x * 1.2 + sway * 2.0);
    float3 color = mix(toEye(a.rgb), toEye(b.rgb), side);
    color = mix(color, float3(1.0), 0.35 * exp(-r * 9.0) + 0.14 * burst * exp(-r * 4.0));
    half3 shown = fromEye(mix(toEye(ground.rgb), color, clamp(light, 0.0, 1.0)));
    float2 rise = at + float2(sin(slow * 6.0) * 5.0, 0.0) * dp;
    float dust = smoothstep(0.62, 0.05, r) * (0.55 + burst);
    float shine = spark(rise, 34.0 * dp, 2.1 * dp, time) + 0.7 * spark(rise + 71.0, 22.0 * dp, 1.1 * dp, time * 1.3);
    return half4(shown + half3(half(shine * clamp(dust, 0.0, 1.0))) + half(grain(at)), 1.0);
}
"""

/** [flow] şarkıların yönü: 1 karşıya gider, -1 karşıdan gelir, 0 durur. */
class DiscLook(val mine: List<Color>, val theirs: List<Color>, val ground: Color, val linked: Boolean, val flow: Int, val progress: Float)

/**
 * İki plak: ortada tek plak gibi belirir, ikiye ayrılır. Bağlanırken aralarında nabız atar, bağlanınca
 * birbirine geçer; şarkılar giderken aralarında noktalar akar ve alan plağın çevresi dolar.
 */
@Composable
fun MeetingDiscs(look: DiscLook, modifier: Modifier) {
    val enter = remember { Animatable(if (Motion.enabled) 0f else 1f) }
    LaunchedEffect(Unit) { enter.animateTo(1f, spring(dampingRatio = 0.78f, stiffness = 42f)) }
    val close by animateFloatAsState(if (look.linked) 1f else 0f, spring(dampingRatio = 0.52f, stiffness = 130f), label = "kenetlenme")
    val filled by animateFloatAsState(look.progress, tween(300), label = "dolma")
    val clock = if (!Motion.enabled) null else rememberInfiniteTransition(label = "plaklar").animateFloat(0f, 1f, infiniteRepeatable(tween(9_000, easing = LinearEasing)), label = "tur")
    Canvas(modifier) {
        val time = clock?.value ?: 0f
        val radius = minOf(size.width * 0.21f, size.height * 0.27f)
        val center = Offset(size.width / 2, size.height / 2)
        val breath = if (look.linked) 0f else sin(time * 2 * PI.toFloat() * 4) * 0.04f
        val gap = radius * (lerp(1.12f, 0.8f, close) + breath)
        val theirs = lerpOffset(center, center + Offset(gap, 0f), enter.value)
        val mine = lerpOffset(center, center - Offset(gap, 0f), enter.value)
        val shown = segment(enter.value, 0f, 0.35f)
        if (!look.linked) pulse(theirs, mine, radius, time, look.theirs[0], shown)
        disc(mine, radius * lerp(0.7f, 1f, shown), look.mine, look.ground, time * 360f, shown)
        // Bağlanınca iki plak zincir gibi geçer: karşıdakinin yarısı üstte, yarısı altta görünsün diye ince bir hare.
        drawCircle(look.ground, radius * 1.045f * lerp(0.7f, 1f, shown), theirs, alpha = shown)
        disc(theirs, radius * lerp(0.7f, 1f, shown), look.theirs, look.ground, 40f - time * 360f, shown)
        if (look.flow != 0) flow(if (look.flow > 0) mine else theirs, if (look.flow > 0) theirs else mine, radius, time, filled)
    }
}

private fun DrawScope.disc(at: Offset, radius: Float, colors: List<Color>, ground: Color, turn: Float, alpha: Float) =
    drawRecord(at, radius, ground, turn, alpha, paint = Brush.linearGradient(colors, at - Offset(radius, radius), at + Offset(radius, radius)))

/** Bağlanırken iki plağın çevresinden yayılan halkalar. */
private fun DrawScope.pulse(a: Offset, b: Offset, radius: Float, time: Float, color: Color, alpha: Float) = repeat(2) { i ->
    val t = (time * 5 + i * 0.5f) % 1f
    listOf(a, b).forEach { drawCircle(color, radius * lerp(1f, 1.5f, t), it, alpha * 0.5f * (1f - t), Stroke(2.dp.toPx())) }
}

private fun DrawScope.flow(from: Offset, to: Offset, radius: Float, time: Float, filled: Float) {
    repeat(6) { i ->
        val t = (time * 7 + i / 6f) % 1f
        val eased = FastOutSlowInEasing.transform(t)
        val at = lerpOffset(from, to, eased) - Offset(0f, sin(t * PI.toFloat()) * radius * 1.18f)
        drawCircle(Color.White, lerp(3f, 5.5f, sin(t * PI.toFloat())).dp.toPx(), at, alpha = sin(t * PI.toFloat()))
    }
    val ring = radius + 9.dp.toPx()
    val box = Size(ring * 2, ring * 2)
    val stroke = Stroke(4.dp.toPx(), cap = StrokeCap.Round)
    drawArc(Color.White, -90f, 360f, false, to - Offset(ring, ring), box, 0.18f, stroke)
    drawArc(Color.White, -90f, 360f * filled, false, to - Offset(ring, ring), box, style = stroke)
}

private fun lerpOffset(from: Offset, to: Offset, amount: Float) = Offset(lerp(from.x, to.x, amount), lerp(from.y, to.y, amount))

/** Kapağı olmayan telefonun rengi; [rgb] varsa ondan iki ton. */
fun discColors(rgb: Int?, plain: Color): List<Color> {
    val base = rgb?.let(::Color) ?: plain
    val high = max(base.red, max(base.green, base.blue)).coerceAtLeast(0.01f)
    // Çok koyu renk zeminde kaybolmasın.
    val lift = if (high < 0.55f) 0.55f / high else 1f
    fun tone(k: Float) = Color((base.red * lift * k).coerceIn(0f, 1f), (base.green * lift * k).coerceIn(0f, 1f), (base.blue * lift * k).coerceIn(0f, 1f))
    return listOf(tone(1.15f), tone(0.72f))
}
