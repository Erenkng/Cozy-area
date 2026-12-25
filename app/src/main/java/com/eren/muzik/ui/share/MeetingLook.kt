package com.eren.muzik.ui.share

import androidx.compose.runtime.derivedStateOf
import kotlin.math.pow
import kotlin.math.cos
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
 * Telefonlar değince: ışık telefonların değdiği üst kenarda birikir, ekrandaki her şey oraya doğru çekilir, sonra
 * bırakılır ve dalga aşağı iner. Dalganın sırtı iki telefonun kapak renklerinde parlar, ardında parıltılar kalır.
 * [meeting] değişince bir kez oynar.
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
            shader.setFloatUniform("t", t)
            shader.setFloatUniform("dp", 1.dp.toPx())
            shader.setColorUniform("a", theirs.toArgb())
            shader.setColorUniform("b", mine.toArgb())
            RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
        }
    }
}

const val WAVE_MS = 3_800

/** Çekilen ekranın bırakıldığı an; titreşim de o andadır. */
const val RELEASE_MS = 530L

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
uniform float t;
uniform float dp;
layout(color) uniform half4 a;
layout(color) uniform half4 b;

half4 main(float2 at) {
    float reach = length(size);
    // Telefonlar üst kenardan değer; her şey oradan doğar. Merkez ekranın biraz üstündedir ki dalga yay gibi insin.
    float2 from = float2(size.x * 0.5, -size.x * 0.28);
    float2 away = at - from;
    float r = length(away);
    float2 way = away / max(r, 1.0);
    float x = (at.x - from.x) / size.x;
    float y = at.y / size.y;

    // Önce ekran değen yere doğru çekilir, 0.16'da bırakılır ve sönerek yaylanır.
    float pull = smoothstep(0.0, 0.13, t) * (1.0 - smoothstep(0.14, 0.24, t));
    float back = smoothstep(0.15, 0.24, t) * exp(-(t - 0.15) * 9.0) * sin((t - 0.15) * 26.0);
    float hold = exp(-y * 3.4) * exp(-x * x * 3.0);
    float stretch = (pull * 105.0 - back * 60.0) * hold * dp;

    // Bırakılınca iki dalga iner; ikincisi ince ve geç.
    float go = clamp((t - 0.14) / 0.86, 0.0, 1.0);
    float one = (1.0 - pow(1.0 - go, 2.1)) * reach * 1.32;
    float two = (1.0 - pow(1.0 - clamp(go - 0.10, 0.0, 1.0), 2.0)) * reach * 1.18;
    float wideOne = size.x * mix(0.16, 0.46, go);
    float wideTwo = size.x * mix(0.08, 0.20, go);
    float live = smoothstep(0.0, 0.05, go) * (1.0 - smoothstep(0.55, 1.0, go));
    float u = (r - one) / wideOne;
    float v = (r - two) / wideTwo;
    float first = exp(-u * u * 3.0) * live;
    float second = exp(-v * v * 3.0) * live * smoothstep(0.10, 0.18, go);
    float bend = (first * sin(clamp(u, -1.0, 1.0) * 3.14159) * 21.0 + second * sin(clamp(v, -1.0, 1.0) * 3.14159) * 9.0) * dp + stretch;
    float2 low = float2(0.5);
    float2 high = size - 0.5;
    half4 color = content.eval(clamp(at + way * stretch - way * (bend - stretch), low, high));
    float split = 0.14 * abs(bend - stretch) + 0.035 * abs(stretch);
    color.r = content.eval(clamp(at + way * stretch - way * (bend - stretch + split), low, high)).r;
    color.b = content.eval(clamp(at + way * stretch - way * (bend - stretch - split), low, high)).b;

    // İki telefonun rengi yan yana doğar, dalgada birbirine sarılır.
    float turn = 0.5 + 0.5 * sin(x * 5.2 + r / size.x * 3.1 - t * 7.0);
    half3 tint = mix(a.rgb, b.rgb, half(turn));
    // Üst kenarda biriken ışık: çekilirken büyür, bırakılınca patlayıp söner.
    float gather = smoothstep(0.0, 0.14, t) * (1.0 - smoothstep(0.16, 0.62, t));
    float lens = exp(-length(float2(x * 1.35, y * 2.1)) * mix(9.0, 3.0, smoothstep(0.02, 0.24, t)));
    float edge = exp(-at.y / (7.0 * dp)) * exp(-x * x * mix(26.0, 4.0, smoothstep(0.0, 0.16, t)));
    float bloom = gather * (lens * 1.45 + edge * 1.1);
    // Dalganın sırtı ince ve keskin, ardı geniş ve yumuşak; ışık dalganın arkasında kuyruk bırakır.
    float ridge = exp(-u * u * 34.0) * live;
    float tail = exp(min(u, 0.0) * 1.5) * step(u, 0.0) * live;
    float glow = clamp(bloom + first * 0.5 + ridge * 0.45 + tail * 0.42 + second * 0.34, 0.0, 1.0);
    float hot = clamp(bloom * bloom * 0.42 + ridge * 0.42 + second * 0.2, 0.0, 1.0);
    half3 light = mix(tint, half3(1.0), half(hot)) * half(glow);

    float2 drift = at - way * go * 90.0 * dp;
    float dust = first + second * 0.8 + bloom * 0.5 + tail * 0.45;
    float shine = (spark(drift, 32.0 * dp, 2.2 * dp, t * 9.0) + spark(drift + 113.0, 20.0 * dp, 1.2 * dp, t * 13.0) * 0.8) * clamp(dust, 0.0, 1.0);
    light += mix(half3(1.0), tint, 0.25) * half(shine);
    color.rgb = half3(1.0) - (half3(1.0) - color.rgb) * (half3(1.0) - clamp(light, half3(0.0), half3(1.0)));
    return color;
}
"""

/** Buluşma ekranının zemini: plakların arkasında duran, nefes alan ışık ve içinde yanıp sönen taneler. [cheer] bağlanınca ve bitince bir kez parlar. [open] 0-1: zemin, inen dalganın ardından yukarıdan aşağı açılır. */
@Composable
fun Modifier.meetingAura(mine: Color, theirs: Color, ground: Color, cheer: Any?, open: () -> Float): Modifier {
    val shader = remember { RuntimeShader(AURA) }
    val brush = remember(shader) { ShaderBrush(shader) }
    val clock = if (!Motion.enabled) null else rememberInfiniteTransition(label = "ışık").animateFloat(0f, 1f, infiniteRepeatable(tween(60_000, easing = LinearEasing)), label = "zaman")
    val burst = remember { Animatable(0f) }
    LaunchedEffect(cheer) {
        if (cheer == null || !Motion.enabled) return@LaunchedEffect
        burst.animateTo(1f, tween(320))
        burst.animateTo(0f, tween(2_600))
    }
    return drawBehind {
        shader.setFloatUniform("size", size.width, size.height)
        shader.setFloatUniform("from", size.width / 2, size.height * 0.33f)
        shader.setFloatUniform("time", (clock?.value ?: 0.1f) * 60f)
        shader.setFloatUniform("burst", burst.value)
        shader.setFloatUniform("open", open())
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
uniform float open;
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
    float run = open * reach * 1.45;
    float mask = open > 0.999 ? 1.0 : 1.0 - smoothstep(run - size.x * 0.55, run, length(at - float2(size.x * 0.5, -size.x * 0.28)));
    return half4((shown + half3(half(shine * clamp(dust, 0.0, 1.0))) + half(grain(at))) * half(mask), half(mask));
}
"""

/** [flow] şarkıların yönü: 1 karşıya gider, -1 karşıdan gelir, 0 durur. */
class DiscLook(val mine: List<Color>, val theirs: List<Color>, val ground: Color, val linked: Boolean, val flow: Int, val progress: Float)

/**
 * İki plak: karşıdakinin plağı telefonların değdiği üst kenardan iner, bu telefonunki alttan çıkar; birbirinin çevresinde
 * dönerek yan yana gelirler. İkisini de kendi renginde bir sıvı sarar, yaklaşınca sıvılar birleşir. Bağlanınca plaklar
 * birbirine geçer ve ortadan bir halka açılır; şarkılar giderken sıvıdan damlalar kopup karşı plağa akar.
 */
@Composable
fun MeetingDiscs(look: DiscLook, modifier: Modifier) {
    val enter = remember { Animatable(if (Motion.enabled) 0f else 1f) }
    LaunchedEffect(Unit) { enter.animateTo(1f, spring(dampingRatio = 0.78f, stiffness = 11f)) }
    // Bağlantı çabuk kurulsa da plaklar önce yan yana gelir, sonra kenetlenir.
    val met by remember { derivedStateOf { enter.value > 0.93f } }
    val linked = look.linked && met
    val close by animateFloatAsState(if (linked) 1f else 0f, spring(dampingRatio = 0.5f, stiffness = 60f), label = "kenetlenme")
    val filled by animateFloatAsState(look.progress, tween(300), label = "dolma")
    val kick = remember { Animatable(0f) }
    LaunchedEffect(linked) {
        if (!linked || !Motion.enabled) return@LaunchedEffect
        kick.snapTo(1f)
        kick.animateTo(0f, tween(2_200))
    }
    val clock = if (!Motion.enabled) null else rememberInfiniteTransition(label = "plaklar").animateFloat(0f, 1f, infiniteRepeatable(tween(9_000, easing = LinearEasing)), label = "tur")
    val shader = remember { RuntimeShader(LIQUID_PAIR) }
    val brush = remember(shader) { ShaderBrush(shader) }
    Canvas(modifier) {
        val time = clock?.value ?: 0f
        val radius = minOf(size.width * 0.21f, size.height * 0.27f)
        val come = enter.value
        val left = (1f - come).coerceIn(0f, 1f)
        // Üstten sağa doğru çeyrek turdan biraz fazla; yay hafif aşınca plaklar da salınıp yerine oturur.
        val angle = -PI.toFloat() / 2 * 1.25f * (1f - come)
        val breath = if (linked) 0f else sin(time * 2 * PI.toFloat() * 4) * 0.03f
        val away = radius * (lerp(1.12f, 0.8f, close) + breath) + size.height * 1.1f * left.pow(2.2f)
        val arm = Offset(cos(angle), sin(angle)) * away
        val theirs = center + arm
        val mine = center - arm
        val shown = segment(come, 0f, 0.2f)
        shader.setFloatUniform("mine", mine.x, mine.y)
        shader.setFloatUniform("theirs", theirs.x, theirs.y)
        shader.setFloatUniform("radius", radius)
        shader.setFloatUniform("sticky", lerp(1f, 1.3f, close.coerceIn(0f, 1f)))
        // Bir tur dokuz saniye; katsayılarla çarpılınca başa dönüşte sıçramasın diye 20 pi.
        shader.setFloatUniform("time", time * 20 * PI.toFloat())
        shader.setFloatUniform("dp", 1.dp.toPx())
        shader.setFloatUniform("shown", shown)
        shader.setFloatUniform("kick", kick.value)
        shader.setColorUniform("a", look.theirs[0].toArgb())
        shader.setColorUniform("b", look.mine[0].toArgb())
        repeat(4) { i -> drop(if (look.flow == 0) null else (time * 7 + i / 4f) % 1f, if (look.flow > 0) mine else theirs, if (look.flow > 0) theirs else mine, radius).let { shader.setFloatUniform("d$i", it[0], it[1], it[2]) } }
        // Işık tuvalin dışına da taşar.
        drawRect(brush, Offset(-size.width, -size.height), size * 3f)
        disc(mine, radius, look.mine, look.ground, time * 360f, shown)
        // Bağlanınca iki plak zincir gibi geçer: karşıdakinin yarısı üstte, yarısı altta görünsün diye ince bir hare.
        drawCircle(look.ground, radius * 1.03f, theirs, alpha = shown * segment(close, 0.2f, 0.8f))
        disc(theirs, radius, look.theirs, look.ground, 40f - time * 360f, shown)
        if (look.flow != 0) ring(if (look.flow > 0) theirs else mine, radius, filled)
    }
}

/** Yoldaki damlanın yeri ve boyu; [t] null ise yok. */
private fun drop(t: Float?, from: Offset, to: Offset, radius: Float): FloatArray {
    if (t == null) return FloatArray(3)
    val high = sin(t * PI.toFloat())
    val at = lerpOffset(from, to, FastOutSlowInEasing.transform(t)) - Offset(0f, high * radius * 1.62f)
    return floatArrayOf(at.x, at.y, radius * 0.17f * high)
}

private fun DrawScope.disc(at: Offset, radius: Float, colors: List<Color>, ground: Color, turn: Float, alpha: Float) =
    drawRecord(at, radius, ground, turn, alpha, paint = Brush.linearGradient(colors, at - Offset(radius, radius), at + Offset(radius, radius)))

/** Alan plağın çevresinde dolan halka. */
private fun DrawScope.ring(at: Offset, radius: Float, filled: Float) {
    val ring = radius * 0.94f
    val box = Size(ring * 2, ring * 2)
    val stroke = Stroke(4.dp.toPx(), cap = StrokeCap.Round)
    drawArc(Color.White, -90f, 360f, false, at - Offset(ring, ring), box, 0.25f, stroke)
    drawArc(Color.White, -90f, 360f * filled, false, at - Offset(ring, ring), box, style = stroke)
}

internal const val LIQUID_PAIR = SHADE + """
uniform float2 mine;
uniform float2 theirs;
uniform float radius;
uniform float sticky;
uniform float time;
uniform float dp;
uniform float shown;
uniform float kick;
uniform float3 d0;
uniform float3 d1;
uniform float3 d2;
uniform float3 d3;
layout(color) uniform half4 a;
layout(color) uniform half4 b;

float blend(float x, float y, float k) { float h = max(k - abs(x - y), 0.0) / k; return min(x, y) - h * h * k * 0.25; }

float drop(float d, float2 at, float3 one) { return one.z < 0.5 ? d : blend(d, length(at - one.xy) - one.z, radius * 0.42); }

half4 main(float2 at) {
    float2 m = at - mine;
    float2 h = at - theirs;
    // Yüzey nefes alır; köşeler plağın dışında ince bir film gibi kalır.
    float wm = sin(atan(m.y, m.x) * 3.0 + time * 0.3) + sin(atan(m.y, m.x) * 5.0 - time * 0.2) * 0.6;
    float wh = sin(atan(h.y, h.x) * 3.0 - time * 0.2) + sin(atan(h.y, h.x) * 5.0 + time * 0.3) * 0.6;
    float skin = radius * 0.055;
    float dm = length(m) - radius - skin * (1.0 + 0.55 * wm);
    float dh = length(h) - radius - skin * (1.0 + 0.55 * wh);
    float d = blend(dm, dh, radius * max(sticky, 0.01));
    d = drop(d, at, d0);
    d = drop(d, at, d1);
    d = drop(d, at, d2);
    d = drop(d, at, d3);
    float side = smoothstep(-0.55, 0.55, (dm - dh) / radius);
    float3 color = mix(toEye(b.rgb), toEye(a.rgb), side);
    // Kenarda ışık kırılır, ortası biraz koyudur; ikisinin karıştığı yer en parlak.
    float rim = exp(d / (4.0 * dp)) * step(d, 0.0);
    float meet = 1.0 - abs(side * 2.0 - 1.0);
    color = mix(color, float3(1.0), clamp(0.55 * rim + 0.22 * meet, 0.0, 0.8));
    float body = 1.0 - smoothstep(-dp, dp, d);
    float halo = exp(-max(d, 0.0) / (radius * (0.20 + 0.5 * kick))) * (0.42 + 0.5 * kick) * (1.0 - body);
    // Kenetlenince ortadan tek bir halka açılır.
    float ring = abs(length(at - (mine + theirs) * 0.5) - radius * (1.2 + (1.0 - kick) * 2.2));
    halo += exp(-ring * ring / (radius * radius * 0.006)) * kick * 0.55 * step(0.001, kick);
    float alpha = clamp(body + halo, 0.0, 1.0) * shown;
    return half4(fromEye(color) * half(alpha), half(alpha));
}
"""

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
