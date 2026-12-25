package com.eren.muzik.ui.share

import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.CubicBezierEasing
import kotlinx.coroutines.delay
import kotlin.math.ceil
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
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

/**
 * Buluşma ekranının zemini: iki telefonun renginde, ortanın çevresinde dönen bulut, ışık demetleri ve iki derinlikte
 * toz. [cheer] değişince (bağlanınca, bitince) ışık yükselip söner. [open] 0-1: zemin, inen dalganın ardından yukarıdan
 * aşağı açılır. Bulutun ayrıntısı az olduğu için yarım boyda çizilip büyütülür; iş dörtte bire iner.
 */
@Composable
fun Modifier.meetingAura(mine: Color, theirs: Color, ground: Color, cheer: Any?, open: () -> Float): Modifier {
    val shader = remember { RuntimeShader(AURA) }
    val brush = remember(shader) { ShaderBrush(shader) }
    val half = rememberGraphicsLayer()
    val clock = if (!Motion.enabled) null else rememberInfiniteTransition(label = "ışık").animateFloat(0f, 1f, infiniteRepeatable(tween(60_000, easing = LinearEasing)), label = "zaman")
    val burst = remember { Animatable(0f) }
    LaunchedEffect(cheer) {
        if (cheer == null || !Motion.enabled) return@LaunchedEffect
        delay(CHEER_MS)
        burst.animateTo(1f, tween(700))
        burst.animateTo(0f, tween(2_800))
    }
    return drawBehind {
        val shown = open()
        if (shown <= 0f) return@drawBehind
        val small = Size(size.width / 2, size.height / 2)
        shader.setFloatUniform("size", small.width, small.height)
        shader.setFloatUniform("from", small.width / 2, small.height * 0.33f)
        shader.setFloatUniform("time", (clock?.value ?: 0.1f) * 60f)
        shader.setFloatUniform("burst", burst.value)
        shader.setFloatUniform("open", shown)
        shader.setFloatUniform("dp", 0.5.dp.toPx())
        shader.setColorUniform("a", theirs.toArgb())
        shader.setColorUniform("b", mine.toArgb())
        shader.setColorUniform("ground", ground.toArgb())
        half.record(IntSize(ceil(small.width).toInt(), ceil(small.height).toInt())) { drawRect(brush) }
        half.compositingStrategy = CompositingStrategy.Offscreen
        scale(2f, Offset.Zero) { drawLayer(half) }
    }
}

internal const val AURA = SHADE + SPARK + """
uniform float2 size;
uniform float2 from;
uniform float time;
uniform float burst;
uniform float dp;
uniform float open;
layout(color) uniform half4 a;
layout(color) uniform half4 b;
layout(color) uniform half4 ground;

half4 main(float2 at) {
    float reach = length(size);
    float2 q = (at - from) / size.x;
    float r = length(q);
    // Bir turu 60 saniye; katsayılar tam sayı ki başa dönerken sıçramasın.
    float slow = time * 0.10472;
    // İki rengin bulutu ortanın çevresinde döner; içe yaklaştıkça hızlanır ve birbirine sarılır.
    float turn = 1.5 * exp(-r * 1.6) + 0.35 * sin(slow * 2.0);
    float2 p = float2(q.x * cos(turn) - q.y * sin(turn), q.x * sin(turn) + q.y * cos(turn)) * 2.1;
    float2 w = p;
    for (int i = 0; i < 5; i++) {
        float f = float(i) + 1.0;
        w += float2(0.62 / f * sin(f * 1.45 * w.y + slow * (4.0 + f) + f * 1.3), 0.56 / f * cos(f * 1.35 * w.x - slow * (3.0 + f) + f * 2.1));
    }
    float cloud = 0.5 + 0.5 * sin(w.x * 1.7 + w.y * 1.1);
    float vein = pow(1.0 - abs(sin(w.x * 1.3 - w.y * 1.6)), 5.0);
    float side = smoothstep(-0.55, 0.55, p.x * 0.75 + 0.45 * sin(w.y * 1.2));
    float3 ea = toEye(a.rgb);
    float3 eb = toEye(b.rgb);
    float3 color = mix(eb, ea, side);
    color = mix(color, float3(1.0), 0.16 * vein);
    float light = exp(-r * mix(1.75, 1.15, burst)) * (0.50 + 0.62 * cloud) + 0.20 * vein * exp(-r * 1.9);
    // Ortadan çıkan ışık demetleri.
    float around = atan(q.y, q.x);
    float beams = pow(0.5 + 0.5 * sin(around * 7.0 + slow * 6.0 + 1.4 * sin(around * 3.0 - slow * 4.0)), 3.0) * exp(-r * 2.3);
    light += beams * (0.16 + 0.42 * burst);
    light *= 1.0 - 0.35 * smoothstep(0.7, 2.0, r);
    color = mix(color, float3(1.0), clamp(0.42 * exp(-r * 6.5) + 0.22 * burst * exp(-r * 2.4), 0.0, 1.0));
    half3 shown = fromEye(mix(toEye(ground.rgb), color, clamp(light, 0.0, 1.0)));
    // İki derinlikte toz: yakındaki iri ve hızlı.
    float2 rise = at - from;
    float dust = smoothstep(1.7, 0.1, r) * (0.6 + burst);
    float shine = spark(rise + float2(sin(slow * 6.0) * 9.0, 0.0) * dp, 38.0 * dp, 2.6 * dp, time) + 0.7 * spark(rise + 71.0, 21.0 * dp, 1.1 * dp, time * 1.3);
    shown += mix(half3(1.0), fromEye(color), 0.35) * half(shine * clamp(dust, 0.0, 1.0));
    float run = open * reach * 1.45;
    float mask = open > 0.999 ? 1.0 : 1.0 - smoothstep(run - size.x * 0.55, run, length(at - float2(size.x * 0.5, -size.x * 0.28)));
    return half4((shown + half(grain(at))) * half(mask), half(mask));
}
"""

/** [flow] şarkıların yönü: 1 karşıya gider, -1 karşıdan gelir, 0 durur. [leaving]: ekran kapanıyor, plaklar geldikleri yere döner. */
class DiscLook(val mine: Color, val theirs: Color, val ground: Color, val linked: Boolean, val flow: Int, val progress: Float, val cheer: Any?, val leaving: Boolean)

/**
 * İki renkli plak, cam gibi bir sıvının içinde. Karşıdakinin plağı telefonların değdiği üst kenardan damla gibi süzülüp
 * kopar, bu telefonunki alttan yükselir; birbirinin çevresinde bir tur dönerek yan yana gelir, sıvıları birleşir.
 * Bağlanınca plaklar üst üste geçer ve ortadan ışık halkaları açılır; şarkılar giderken sıvıdan damlalar kopup karşı
 * plağa akar.
 */
@Composable
fun MeetingDiscs(look: DiscLook, modifier: Modifier) {
    val enter = remember { Animatable(if (Motion.enabled) 0f else 1f) }
    LaunchedEffect(look.leaving) {
        if (!Motion.enabled) return@LaunchedEffect
        if (look.leaving) enter.animateTo(0f, tween(LEAVE_MS, easing = FastOutLinearInEasing)) else enter.animateTo(1f, tween(ENTER_MS, easing = CubicBezierEasing(0.45f, 0.05f, 0.3f, 1f)))
    }
    // Bağlantı çabuk kurulsa da plaklar önce yan yana gelir, sonra kenetlenir.
    val met by remember { derivedStateOf { enter.value > 0.985f } }
    val linked = look.linked && met && !look.leaving
    val close by animateFloatAsState(if (linked) 1f else 0f, spring(dampingRatio = 0.62f, stiffness = 26f), label = "kenetlenme")
    val filled by animateFloatAsState(look.progress, tween(600), label = "dolma")
    val go = remember { Animatable(1f) }
    LaunchedEffect(linked, look.cheer) {
        if (!linked || !Motion.enabled) return@LaunchedEffect
        delay(CHEER_MS)
        go.snapTo(0f)
        go.animateTo(1f, tween(3_200, easing = LinearOutSlowInEasing))
    }
    val clock = if (!Motion.enabled) null else rememberInfiniteTransition(label = "plaklar").animateFloat(0f, 1f, infiniteRepeatable(tween(9_000, easing = LinearEasing)), label = "tur")
    val shader = remember { RuntimeShader(LIQUID_PAIR) }
    val brush = remember(shader) { ShaderBrush(shader) }
    Canvas(modifier) {
        val time = clock?.value ?: 0f
        val come = enter.value
        val left = 1f - come
        val grown = segment(come, 0f, 0.8f).let { it * it * (3 - 2 * it) }
        val radius = minOf(size.width * 0.20f, size.height * 0.25f) * lerp(0.42f, 1f, grown)
        // Üstten başlar, bir turu biraz aşıp yan yana durur.
        val angle = PI.toFloat() * (-0.5f + 0.5f * come + 2f * (((come - 0.12f).coerceAtLeast(0f)) / 0.88f).pow(1.6f))
        val breath = if (linked) 0f else sin(time * 2 * PI.toFloat() * 3) * 0.03f
        val away = radius * (lerp(1.22f, 0.72f, close) + breath) + size.height * 0.62f * left.pow(1.9f)
        // Dönerken ekranın yanından taşmaz.
        val aside = minOf(away, size.width / 2 - radius * 1.2f)
        val arm = Offset(cos(angle) * aside, sin(angle) * away)
        val theirs = center + arm
        val mine = center - arm + Offset(0f, size.height * 0.66f * left.pow(2.4f))
        val hang = 1f - segment(come, 0.04f, 0.40f).let { it * it * (3 - 2 * it) }
        shader.setFloatUniform("mine", mine.x, mine.y)
        shader.setFloatUniform("theirs", theirs.x, theirs.y)
        shader.setFloatUniform("radius", radius)
        shader.setFloatUniform("sticky", lerp(0.9f, 1.3f, close.coerceIn(0f, 1f)))
        // Bir tur dokuz saniye; katsayılarla çarpılınca başa dönüşte sıçramasın diye 20 pi.
        shader.setFloatUniform("time", time * 20 * PI.toFloat())
        shader.setFloatUniform("turn", time * 2 * PI.toFloat())
        shader.setFloatUniform("dp", 1.dp.toPx())
        shader.setFloatUniform("shown", segment(come, 0f, 0.03f))
        shader.setFloatUniform("go", go.value)
        shader.setFloatUniform("hang", hang)
        shader.setColorUniform("a", look.theirs.toArgb())
        shader.setColorUniform("b", look.mine.toArgb())
        shader.setColorUniform("ground", look.ground.toArgb())
        repeat(4) { i -> drop(if (look.flow == 0) null else (time * 5 + i / 4f) % 1f, if (look.flow > 0) mine else theirs, if (look.flow > 0) theirs else mine, radius).let { shader.setFloatUniform("d$i", it[0], it[1], it[2]) } }
        // Işık patlarken ve sıvı sarkarken tuvalin dışına da taşar; öteki zamanlarda yalnız çevresi çizilir.
        if (hang > 0f || go.value < 1f) drawRect(brush, Offset(-size.width, -size.height), size * 3f)
        else Rect(minOf(mine.x, theirs.x), minOf(mine.y, theirs.y), maxOf(mine.x, theirs.x), maxOf(mine.y, theirs.y)).inflate(radius * 3f).let { drawRect(brush, it.topLeft, it.size) }
        if (look.flow != 0) ring(if (look.flow > 0) theirs else mine, radius, filled)
    }
}

/** Plaklar kenetlenmeye başladıktan bu kadar sonra ışık açılır. */
private const val CHEER_MS = 420L
private const val ENTER_MS = 4_300
internal const val LEAVE_MS = 1_300

/** Yoldaki damlanın yeri ve boyu; [t] null ise yok. */
private fun drop(t: Float?, from: Offset, to: Offset, radius: Float): FloatArray {
    if (t == null) return FloatArray(3)
    val high = sin(t * PI.toFloat())
    val at = lerpOffset(from, to, FastOutSlowInEasing.transform(t)) - Offset(0f, high * radius * 1.85f)
    return floatArrayOf(at.x, at.y, radius * 0.19f * high)
}

/** Alan plağın çevresinde dolan halka. */
private fun DrawScope.ring(at: Offset, radius: Float, filled: Float) {
    val ring = radius * 0.95f
    val box = Size(ring * 2, ring * 2)
    val stroke = Stroke(4.dp.toPx(), cap = StrokeCap.Round)
    drawArc(Color.White, -90f, 360f, false, at - Offset(ring, ring), box, 0.22f, stroke)
    drawArc(Color.White, -90f, 360f * filled, false, at - Offset(ring, ring), box, style = stroke)
}

internal const val LIQUID_PAIR = SHADE + """
uniform float2 mine;
uniform float2 theirs;
uniform float radius;
uniform float sticky;
uniform float time;
uniform float turn;
uniform float dp;
uniform float shown;
uniform float go;
uniform float hang;
uniform float3 d0;
uniform float3 d1;
uniform float3 d2;
uniform float3 d3;
layout(color) uniform half4 a;
layout(color) uniform half4 b;
layout(color) uniform half4 ground;

float blend(float x, float y, float k) { float h = max(k - abs(x - y), 0.0) / k; return min(x, y) - h * h * k * 0.25; }
float drop(float d, float2 at, float3 one) { return one.z < 0.5 ? d : blend(d, length(at - one.xy) - one.z, radius * 0.42); }
float square(float x) { return x * x; }
float wave(float2 p, float way) { float g = atan(p.y, p.x); return sin(g * 3.0 + way * time * 0.3) + 0.6 * sin(g * 5.0 - way * time * 0.2); }

// Sıvının dış yüzeyi: iki plağı ve yoldaki damlaları saran tek beden.
float body(float2 at) {
    float skin = radius * 0.17;
    float d = blend(length(at - mine) - radius - skin * (1.0 + 0.22 * wave(at - mine, 1.0)), length(at - theirs) - radius - skin * (1.0 + 0.22 * wave(at - theirs, -1.0)), radius * max(sticky, 0.01));
    // Karşının sıvısı üst kenardan sarkar, damla gibi incelip kopar.
    if (hang > 0.001) d = blend(d, at.y - radius * (0.62 * hang - 0.42) * (1.0 + 0.10 * sin(at.x / radius * 2.3 + time * 0.3)) + square((at.x - theirs.x) / radius) * radius * 0.16, radius * 1.5 * hang + 0.01);
    d = drop(d, at, d0);
    d = drop(d, at, d1);
    d = drop(d, at, d2);
    return drop(d, at, d3);
}

// Renkli plak: ince yivler, ışığın yivlerde açtığı iki kanat, ortada etiket. rgb göz uzayında, a örtme.
float4 record(float2 p, float3 tone, float spin) {
    float r = length(p) / radius;
    float g = atan(p.y, p.x);
    float cover = 1.0 - smoothstep(1.0 - 1.2 * dp / radius, 1.0, r);
    float3 color = mix(tone * 0.80, tone * 0.62, smoothstep(0.35, 1.0, r));
    // Yivler; aralarda parça boşlukları.
    float line = 0.5 + 0.5 * sin(r * radius / (0.62 * dp));
    float gap = smoothstep(0.010, 0.0, abs(r - 0.56)) + smoothstep(0.010, 0.0, abs(r - 0.74)) + smoothstep(0.012, 0.0, abs(r - 0.92));
    float field = smoothstep(0.42, 0.45, r) * smoothstep(0.985, 0.96, r);
    color *= 1.0 - field * (0.10 * line + 0.16 * gap);
    // Yiv yönü ışığı kanat gibi yayar; plak dönse de ışık yerinde durur, yalnız titrer.
    float wing = pow(abs(cos(g - 0.95)), 26.0) + 0.55 * pow(abs(cos(g + 0.55)), 44.0);
    float shimmer = 0.80 + 0.20 * sin(r * 46.0 + g * 2.0 + spin * 3.0);
    color = mix(color, float3(1.0), clamp(field * wing * shimmer * 0.62, 0.0, 0.85));
    // Etiket, plakla döner: yarısı açık yarısı koyu; dönüşü ondan okunur.
    float2 q = float2(p.x * cos(spin) + p.y * sin(spin), -p.x * sin(spin) + p.y * cos(spin)) / radius;
    float label = 1.0 - smoothstep(0.385, 0.40, r);
    float3 paper = mix(mix(tone, float3(1.0), 0.72), mix(tone, float3(1.0), 0.30), smoothstep(-0.006, 0.006, q.x + 0.10 * sin(q.y * 9.0)));
    paper *= 1.0 - 0.10 * smoothstep(0.02, 0.0, abs(r - 0.33));
    color = mix(color, paper, label);
    color = mix(color, toEye(ground.rgb), 1.0 - smoothstep(0.065, 0.075, r));
    // Kenar pahı.
    color = mix(color, float3(1.0), 0.45 * smoothstep(0.965, 0.985, r) * smoothstep(1.0, 0.99, r) * (0.5 + 0.5 * sin(g - 2.2)));
    return float4(color, cover);
}

half4 main(float2 at) {
    // Kenetlenme ışığı: çabuk ama yumuşak yanar, ağır ağır söner.
    float kick = go <= 0.0 || go >= 1.0 ? 0.0 : smoothstep(0.0, 0.16, go) * pow(1.0 - go, 1.5);
    float d = body(at);
    float2 mid = (mine + theirs) * 0.5;
    float2 m = at - mine;
    float2 h = at - theirs;
    float side = smoothstep(-0.75, 0.75, (length(m) - length(h)) / radius);
    float3 ea = toEye(a.rgb);
    float3 eb = toEye(b.rgb);
    float3 tone = mix(eb, ea, side);

    // Dışarıda: yumuşak hale, kenetlenince açılan halkalar ve ışık çizgileri.
    float far = max(d, 0.0) / radius;
    float glow = exp(-far * mix(4.6, 2.2, kick)) * (0.50 + 0.38 * kick);
    float away = length(at - mid) / radius;
    // Kenetlenme: iki yumuşak halka ağır ağır açılır, aralarında ince ışık telleri uzayıp söner.
    float ring = exp(-square((away - 1.35 - go * 3.6) / (0.16 + 0.34 * go))) + 0.6 * exp(-square((away - 1.15 - go * 2.3) / (0.10 + 0.22 * go)));
    float ray = atan(at.y - mid.y, at.x - mid.x);
    float hair = pow(0.5 + 0.5 * sin(ray * 17.0 + 3.0 * sin(ray * 5.0) + go), 10.0) * exp(-square((away - 1.3 - go * 2.6) / (0.5 + go)));
    float flash = min(kick * 1.5, 1.0);
    glow += flash * (ring * 0.55 + hair * 0.45);
    float3 color = mix(tone, float3(1.0), clamp(0.35 * exp(-far * 9.0) + flash * (0.35 * ring + 0.5 * hair), 0.0, 1.0));
    float alpha = clamp(glow, 0.0, 1.0);

    if (d < dp) {
        // Sıvı kubbe gibi kabarıktır: kenarda dik, ortada düz. Eğimden ışığı ve kırılması çıkar.
        float e = 1.5 * dp;
        float2 slope = float2(body(at + float2(e, 0.0)) - body(at - float2(e, 0.0)), body(at + float2(0.0, e)) - body(at - float2(0.0, e))) / (2.0 * e);
        float deep = clamp(-d / (radius * 0.30), 0.0, 1.0);
        float tilt = 1.0 - deep;
        float3 n = normalize(float3(slope * tilt * tilt * 1.9, 0.55 + deep));
        // Altındaki plak camın kenarında kayık görünür.
        float2 bent = at - slope * tilt * tilt * radius * 0.16;
        float3 inside = mix(tone * 0.62, tone * 0.92, 0.5 + 0.5 * n.y);
        inside = mix(inside, float3(1.0), 0.16 * (1.0 - abs(side * 2.0 - 1.0)));
        float4 one = record(bent - mine, eb, turn);
        inside = mix(inside, one.rgb, one.a);
        float4 two = record(bent - theirs, ea, -turn + 0.7);
        // Üstteki plağın gölgesi alttakine düşer.
        float shade = (1.0 - smoothstep(0.0, 0.20, length(bent - theirs) / radius - 1.0)) * (1.0 - two.a);
        inside *= 1.0 - 0.28 * shade * one.a;
        inside = mix(inside, two.rgb, two.a);
        // Kenarda ince zar renkleri, iki ışık kaynağı ve parlak ağız.
        float rim = pow(1.0 - n.z, 1.6);
        float3 film = 0.5 + 0.5 * cos(6.2832 * (float3(0.0, 0.33, 0.67) + n.x * 0.55 + n.y * 0.35 + time * 0.03183));
        inside = mix(inside, toEye(half3(film)), 0.30 * rim);
        inside = mix(inside, float3(1.0), 0.34 * rim);
        float key = pow(max(dot(n, normalize(float3(-0.50, -0.78, 0.62))), 0.0), 30.0);
        float low = pow(max(dot(n, normalize(float3(0.62, 0.66, 0.60))), 0.0), 22.0);
        inside = mix(inside, float3(1.0), clamp(0.95 * key + 0.40 * low, 0.0, 1.0));
        inside = mix(inside, float3(1.0), 0.13 * kick * kick);
        float edge = 1.0 - smoothstep(-dp, dp, d);
        color = mix(color, inside, edge);
        alpha = mix(alpha, 1.0, edge);
    }
    alpha *= shown;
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
