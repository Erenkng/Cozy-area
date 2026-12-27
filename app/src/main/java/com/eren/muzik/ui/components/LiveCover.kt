package com.eren.muzik.ui.components

import android.graphics.RuntimeShader
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.motion.flowFrame
import com.eren.muzik.ui.theme.CoverShape

/** Kapağı seçilmemiş listelerde hazır kapak mı durur, şarkıların kapakları mı? Ayardan. */
val LocalReadyCovers = compositionLocalOf { true }

fun CoverRecipe.paint(): List<Color> = colors.map { Color(it) }

/** Sayfa da kapağın renginde olsun. [paint] kapağın dört rengi. */
fun readyListColors(paint: List<Color>): ListColors = ListColors(listOf(paint[1], paint[2], paint[3], paint[0]), lerp(Color(0xFF0E0E11), paint[0], 0.62f), listOf(paint[2], paint[3]))

/** Saniye. Bütün hareketler bu sürede kendi başına döner ki başa sarınca sıçramasın; animasyonlar kapalıyken ve [moving] değilken durur. */
@Composable
private fun rememberCoverClock(moving: Boolean): State<Float> {
    val clock = remember { mutableFloatStateOf(if (moving && Motion.enabled) System.nanoTime() / 1_000_000 % (LOOP * 1_000).toLong() / 1_000f else STILL) }
    // Saat telefonun kendi saatidir: yan yana duran kapaklar aynı karede yenilenir.
    LaunchedEffect(moving) { while (moving && Motion.enabled) flowFrame(33) { clock.floatValue = it % (LOOP * 1_000).toLong() / 1_000f } }
    return clock
}

/** Çözülmesi zaman aldığından tektir; ölçüleri her çizimden hemen önce verilir. Yalnız ekran iş parçacığında kullanılır. */
private val shared by lazy { RuntimeShader(READY) }

/** İlk kapak takılmadan gelsin diye önden çözülür. */
fun warmReadyCovers() {
    shared
}

/**
 * [recipe] kapağını çizer. [titled]: sol üstte ad yazacak, öğe sağ altta durur ve ad her birleşimde okunur kalır.
 * [fade] verilirse alt kısım o renge iner. [small]: küçük karede çizgi ve parçacık karalama gibi durur, çizilmez.
 */
fun DrawScope.drawReady(recipe: CoverRecipe, paint: List<Color>, time: Float = STILL, titled: Boolean = false, fade: Color? = null, small: Boolean = false) {
    val shader = shared
    shader.setFloatUniform("size", size.width, size.height)
    shader.setFloatUniform("turn", time / LOOP * TAU)
    shader.setFloatUniform("titled", if (titled) 1f else 0f)
    shader.setFloatUniform("melt", if (fade == null) 0f else 1f)
    fun kind(index: Int, families: Int) = if (index < 0) -1f else (index % families).toFloat()
    shader.setFloatUniform("kinds", kind(recipe.ground, CoverRecipe.FAMILIES), if (small) -1f else kind(recipe.line, CoverRecipe.FAMILIES), kind(recipe.element, CoverRecipe.ELEMENTS), if (small) -1f else kind(recipe.speck, CoverRecipe.FAMILIES))
    fun part(name: String, index: Int, families: Int) {
        val m = CoverRecipe.measures(index.coerceAtLeast(0), families)
        shader.setFloatUniform("${name}0", m[0], m[1], m[2], m[3])
        shader.setFloatUniform("${name}1", m[4], m[5], m[6], m[7])
    }
    part("g", recipe.ground, CoverRecipe.FAMILIES)
    part("l", recipe.line, CoverRecipe.FAMILIES)
    part("e", recipe.element, CoverRecipe.ELEMENTS)
    part("s", recipe.speck, CoverRecipe.FAMILIES)
    shader.setColorUniform("ground", (fade ?: Color.Black).toArgb())
    for (i in 0..3) shader.setColorUniform("c$i", paint[i].toArgb())
    drawRect(ShaderBrush(shader))
}

@Composable
fun Modifier.readyCover(recipe: CoverRecipe, paint: List<Color> = remember(recipe) { recipe.paint() }, titled: Boolean = false, fade: Color? = null, moving: Boolean = true, small: Boolean = false): Modifier {
    val clock = rememberCoverClock(moving)
    // Duran kapak bir kez çizilir, kaydırırken yeniden hesaplanmaz.
    return (if (moving) this else graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }).drawBehind { drawReady(recipe, paint, clock.value, titled, fade, small) }
}

/** Resmi olmayan şeyin adından çıkan kapağı. [moving] yalnız büyük karelerde; satırdaki küçük kare durur. */
@Composable
fun ReadyArt(name: String, modifier: Modifier = Modifier, shape: Shape = CoverShape, moving: Boolean = false, heart: Boolean = false) {
    val recipe = remember(name, heart) { CoverRecipe.of(name).let { if (heart) it.shaped(CoverRecipe.HEART) else it } }
    Spacer(modifier.clip(shape).readyCover(recipe, moving = moving, small = !moving))
}

/** Adı üstünde yazan kapak: desen ve sol üstte adı. [picture] sanatçınınki; sağ altta yuvarlak durur, o zaman öğe çizilmez. */
@Composable
fun LiveCover(name: String, modifier: Modifier = Modifier, paint: List<Color>? = null, corner: Int = 24, picture: (@Composable (Modifier) -> Unit)? = null) {
    val recipe = remember(name, picture == null) { CoverRecipe.of(name).let { if (picture == null) it else it.copy(element = CoverRecipe.OFF) } }
    BoxWithConstraints(modifier.clip(RoundedCornerShape(corner.dp)).readyCover(recipe, paint ?: remember(recipe) { recipe.paint() }, titled = true)) {
        val part = maxWidth / 212.dp
        if (picture != null) Box(Modifier.align(Alignment.BottomEnd).padding(14.dp * part).size(maxWidth * 0.5f)) { picture(Modifier.fillMaxSize().clip(CircleShape)) }
        Text(
            name, Modifier.padding(16.dp * part, 13.dp * part), Color.White, maxLines = 3, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.headlineLarge.copy(fontSize = (25 * part).sp, lineHeight = (27 * part).sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp),
        )
    }
}

/** Bir döngü, saniye. */
private const val LOOP = 48f
private const val TAU = 6.2831855f

/** Durduğunda gösterilen an. */
private const val STILL = 7f

/** `turn` 0'dan 2π'ye bir kez döner; her hız onun tam katıdır, bu yüzden döngünün eki görünmez. */
internal const val READY = SHADE + """
uniform float2 size;
uniform float turn;
uniform float titled;
uniform float melt;
uniform float4 kinds;
uniform float4 g0;
uniform float4 g1;
uniform float4 l0;
uniform float4 l1;
uniform float4 e0;
uniform float4 e1;
uniform float4 s0;
uniform float4 s1;
layout(color) uniform half4 ground;
layout(color) uniform half4 c0;
layout(color) uniform half4 c1;
layout(color) uniform half4 c2;
layout(color) uniform half4 c3;

const float TAU = 6.2831853;

float dice(float2 p) { float3 q = fract(p.xyx * 0.1031); q += dot(q, q.yzx + 33.33); return fract((q.x + q.y) * q.z); }
float bell(float x) { return exp(-x * x); }
float2 spin(float2 p, float a) { float s = sin(a); float c = cos(a); return float2(c * p.x - s * p.y, s * p.x + c * p.y); }
// Hızlar tam sayıdır: döngünün eki görünmez.
float pace(float u, float most) { return floor(u * most * 0.999) + 1.0; }
float side(float u) { return u < 0.5 ? -1.0 : 1.0; }
float3 tone(float v, float3 a, float3 b, float3 c, float3 d) {
    return mix(mix(a, b, smoothstep(0.0, 0.40, v)), mix(c, d, smoothstep(0.72, 1.05, v)), smoothstep(0.30, 0.78, v));
}
float field(float2 p, float bend) {
    float2 q = p + bend * float2(sin(p.y * 2.1 + turn * 2.0), cos(p.x * 1.9 - turn));
    q += 0.5 * bend * float2(sin(q.y * 4.3 - turn * 2.0), cos(q.x * 3.7 + turn * 3.0));
    return 0.5 * (sin(q.x * 2.7 + turn) + cos(q.y * 3.1 - turn * 2.0));
}

// ZEMİN: akan geçişler ve dalgalar.
float3 groundOf(float2 p, float3 a, float3 b, float3 c, float3 d) {
    float k = kinds.x;
    if (k < -0.5) return mix(a, b, 0.55);
    float way = side(g1.w);
    float run = turn * way;
    float2 q = spin(p, (g0.x - 0.5) * 2.4);
    if (k < 0.5) {
        // Eğilip bükülen geçiş.
        float v = 0.46 + q.y * mix(0.7, 1.25, g0.y) + mix(0.10, 0.30, g0.z) * field(q * mix(0.8, 1.9, g0.w) + g1.x * 6.0, 0.35);
        return tone(v, a, b, c, d);
    } else if (k < 1.5) {
        // Gezinen ışıklar.
        float3 color = mix(a, b, 0.10);
        for (int i = 0; i < 4; i++) {
            float n = float(i);
            float2 o = mix(0.30, 0.52, dice(float2(n, g0.y * 50.0))) * float2(sin(run * (1.0 + mod(n, 2.0)) + n * 1.9 + g0.x * 6.0), cos(run * (1.0 + mod(n + 1.0, 2.0)) + n * 2.3 + g0.w * 6.0));
            float wide = mix(5.0, 11.0, dice(float2(g1.x * 50.0, n)));
            float3 lamp = n < 0.5 ? b : (n < 1.5 ? c : (n < 2.5 ? mix(b, c, 0.5) : mix(c, d, 0.6)));
            color = mix(color, lamp, exp(-wide * dot(p - o, p - o)) * (n < 2.5 ? 0.95 : 0.80));
        }
        return color;
    } else if (k < 2.5) {
        // Üst üste kayan ipek katları.
        float3 color = tone(0.86 - 0.5 * (q.y + 0.5), a, b, c, d);
        float gap = mix(0.13, 0.22, g0.y);
        for (int i = 0; i < 6; i++) {
            float n = float(i);
            float line = -0.36 + gap * n + mix(0.03, 0.09, g0.z) * sin(q.x * mix(1.8, 4.2, g0.w) + run * (1.0 + mod(n, 2.0)) + n * 1.4 + g1.x * 6.0) + 0.022 * sin(q.x * 6.3 - run * 2.0 + n * 2.2);
            float under = q.y - line;
            float3 fold = mix(mix(c, b, min((n + 1.0) / 3.5, 1.0)), a, smoothstep(2.5, 6.0, n) * 0.85);
            fold = mix(fold, d, 0.30 * exp(-under * 18.0) * step(0.0, under));
            color *= 1.0 - 0.16 * exp(under * 14.0) * (1.0 - step(0.0, under));
            color = mix(color, fold, smoothstep(-0.003, 0.003, under));
        }
        return color;
    } else if (k < 3.5) {
        // Kuzey ışığı.
        float glow = 0.0;
        float hue = 0.0;
        for (int i = 0; i < 3; i++) {
            float n = float(i);
            float x = q.x * mix(1.2, 2.6, g0.y) + 0.30 * sin(q.y * 1.7 + run * (1.0 + mod(n, 2.0)) + n * 2.1) + n * 1.7 + g1.x * 9.0;
            float edge = mix(0.02, 0.20, g0.z) + 0.12 * sin(x * 2.3 + run) + 0.05 * sin(x * 6.1 - run * 2.0) + 0.12 * (n - 1.0);
            float high = edge - q.y;
            float veil = smoothstep(-0.03, 0.05, high) * exp(-mix(2.2, 4.4, g0.w) * max(high, 0.0)) * (0.75 + 0.25 * sin(x * mix(14.0, 34.0, g1.y) + run * 3.0));
            glow += veil * 0.60;
            hue += veil * (0.10 + 0.34 * n);
        }
        float3 color = mix(a, mix(b, c, clamp(hue, 0.0, 1.0)), clamp(glow, 0.0, 1.0));
        return mix(color, d, 0.35 * smoothstep(0.8, 1.6, glow));
    } else if (k < 4.5) {
        // Dönen yelpaze.
        float2 o = 0.30 * float2(g0.y - 0.5, g0.z - 0.5);
        float r = length(p - o);
        float arms = pace(g0.w, 3.0);
        float v = 0.5 + 0.5 * sin(atan(p.y - o.y, p.x - o.x) * arms + run * pace(g1.x, 2.0) + r * mix(1.0, 7.0, g1.y));
        v = mix(0.45, v, smoothstep(0.0, 0.22, r));
        return tone(v * 0.92, a, b, c, d);
    } else if (k < 5.5) {
        // Mermer.
        float2 m = p * mix(1.1, 2.3, g0.y) + g0.x * 7.0;
        float2 w = float2(field(m, 0.4), field(m.yx + 3.1, 0.4));
        float v = 0.5 + 0.5 * sin(3.0 * (m.x * g0.z + m.y * (1.0 - g0.z)) + mix(1.4, 3.0, g0.w) * (w.x + w.y) + run);
        return tone(v * 0.94, a, b, c, d);
    } else if (k < 6.5) {
        // Halka halka yayılan dalga.
        float2 o = float2(mix(-0.5, 0.5, g0.x), mix(-0.1, 0.55, g0.y));
        float r = length(p - o) + 0.05 * field(p * 2.0, 0.3);
        float v = 0.5 + 0.5 * sin(r * mix(7.0, 16.0, g0.z) - turn * pace(g1.x, 3.0) * 2.0);
        return tone(mix(0.12, 0.95, v * mix(0.95, 0.45, smoothstep(0.1, 0.95, r))), a, b, c, d);
    } else if (k < 7.5) {
        // Yivli camın arkası.
        float many = mix(5.0, 13.0, g0.y);
        float f = fract(q.x * many) - 0.5;
        float2 w = float2((floor(q.x * many) + 0.5) / many - f * mix(0.25, 0.55, g0.z), q.y);
        float2 o1 = 0.30 * float2(sin(run + g0.w * 6.0), cos(run * 2.0));
        float2 o2 = 0.30 * float2(cos(run * 2.0 + 1.0), sin(run + g1.x * 6.0));
        float one = exp(-5.0 * dot(w - o1, w - o1));
        float two = exp(-6.0 * dot(w + o2, w + o2));
        float3 color = mix(mix(mix(a, b, 0.25 + 0.75 * one), c, two), d, 0.6 * one * two);
        return color * (0.92 + 0.14 * (0.5 - f));
    } else if (k < 8.5) {
        // Ufuk ve su.
        float sea = mix(0.06, 0.24, g0.y);
        float2 sun = float2(mix(-0.22, 0.24, g0.z), sea - mix(0.02, 0.18, g0.w) + 0.012 * sin(run));
        float3 sky = tone(clamp((p.y + 0.62) / (sea + 0.62), 0.0, 1.0) * 0.72, a, b, c, d);
        sky = mix(sky, mix(c, d, 0.6), 0.75 * exp(-7.0 * length(p - sun)));
        float deep = max(p.y - sea, 0.0) / 0.45;
        float ripple = sin(p.y * 210.0 / (0.7 + 1.6 * deep) - turn * 14.0) + 0.7 * sin(p.x * 17.0 + p.y * 60.0 + turn * 5.0);
        float glint = bell((p.x - sun.x) / (0.12 + 0.24 * deep)) * smoothstep(0.1, 0.7, ripple);
        float3 water = mix(mix(b, a, 0.35 + 0.55 * deep), mix(c, d, 0.5), 0.70 * glint * (1.0 - 0.6 * deep));
        return mix(sky, water, smoothstep(sea - 0.003, sea + 0.003, p.y));
    }
    // Kapitone: ışığı üstünde gezen yumuşak kareler.
    float many = mix(2.4, 5.2, g0.y);
    float2 u = q * many;
    float2 f = fract(u) - 0.5;
    float hill = cos(f.x * 3.14159) * cos(f.y * 3.14159);
    float2 lean = float2(sin(f.x * 3.14159) * cos(f.y * 3.14159), cos(f.x * 3.14159) * sin(f.y * 3.14159));
    float lit = 0.5 + 0.5 * dot(lean, float2(cos(run + g0.z * 6.0), sin(run + g0.z * 6.0)));
    float v = 0.22 + 0.34 * (0.5 + 0.5 * field(floor(u) * 0.35 + g0.w * 5.0, 0.3)) + 0.40 * lit;
    return tone(v, a, b, c, d) * mix(0.70, 1.0, smoothstep(0.0, 0.45, hill));
}

// ÇİZGİ: 0-1 örtme.
float lineOf(float2 p, float soft) {
    float k = kinds.y;
    float wide = max(mix(0.0016, 0.0062, l1.x), soft * 0.8);
    float way = side(l1.w);
    float run = turn * way;
    float2 q = spin(p, (l0.x - 0.5) * 2.2);
    float dist = 1.0;
    float veil = 1.0;
    if (k < 0.5) {
        // Teller: ortada şişen, uçta toplanan dalga demeti.
        float many = floor(mix(3.0, 9.0, l0.y));
        for (int i = 0; i < 9; i++) {
            float n = float(i);
            if (n < many) {
                float at = n / max(many - 1.0, 1.0) - 0.5;
                float f = mix(3.0, 8.0, l0.z);
                float body = (at * mix(0.10, 0.42, l0.w) + 0.07 * sin(q.x * f + run * 2.0 + at * 3.0)) * (0.35 + 0.65 * cos(q.x * 2.0));
                dist = min(dist, abs(q.y - 0.12 * (l1.y - 0.5) - body) / sqrt(1.0 + 0.0049 * f * f));
            }
        }
        veil = 0.45 + 0.55 * smoothstep(0.62, 0.1, abs(q.x));
    } else if (k < 1.5) {
        // Köşeden açılan yaylar.
        float2 o = float2(side(l0.x) * 0.52, mix(-0.1, 0.54, l0.y));
        float gap = mix(0.045, 0.115, l0.z);
        float r = length(p - o);
        dist = abs(fract(r / gap - turn / TAU * pace(l0.w, 6.0) * way) - 0.5) * gap;
        veil = smoothstep(0.05, 0.16, r) * (1.0 - smoothstep(mix(0.45, 0.75, l1.y), 0.95, r)) * (0.55 + 0.45 * sin(atan(p.y - o.y, p.x - o.x) * 2.0 + run));
    } else if (k < 2.5) {
        // Yükselti çizgileri.
        float2 m = p * mix(0.9, 1.7, l0.y) + l0.z * 9.0;
        float many = mix(3.0, 7.0, l0.w);
        float v = field(m, 0.35) * many;
        float2 slope = float2(field(m + float2(0.01, 0.0), 0.35), field(m + float2(0.0, 0.01), 0.35)) * many - v;
        dist = abs(fract(v) - 0.5) / max(length(slope) * 100.0 * mix(0.9, 1.7, l0.y), 1.2);
        veil = smoothstep(0.4, 2.0, length(slope) * 100.0);
    } else if (k < 3.5) {
        // Işınlar.
        float2 o = float2(mix(-0.3, 0.3, l0.y), mix(0.0, 0.5, l0.z));
        float many = floor(mix(12.0, 40.0, l0.w));
        float r = length(p - o);
        float g = atan(p.y - o.y, p.x - o.x) / TAU + turn / TAU * way;
        float id = mod(floor(g * many), many);
        dist = abs(fract(g * many) - 0.5) * TAU / many * r;
        float from = mix(0.16, 0.30, dice(float2(id, l0.x)));
        float to = from + mix(0.10, 0.42, dice(float2(id, l0.z))) * (0.75 + 0.25 * sin(turn * 4.0 + id));
        veil = smoothstep(from - 0.02, from + 0.02, r) * (1.0 - smoothstep(to - 0.10, to, r));
    } else if (k < 4.5) {
        // Bükülen kafes.
        float gap = mix(0.07, 0.16, l0.y);
        float2 m = q + mix(0.01, 0.05, l0.z) * float2(sin(q.y * 7.0 + run), cos(q.x * 6.0 - run * 2.0));
        float2 f = abs(fract(m / gap) - 0.5) * gap;
        dist = l0.w < 0.6 ? min(f.x, f.y) : f.y;
        float2 o = 0.3 * float2(sin(run), cos(run + l1.y * 6.0));
        veil = 0.18 + 0.82 * exp(-5.0 * dot(p - o, p - o));
    } else if (k < 5.5) {
        // Sarmal.
        float2 o = float2(mix(-0.2, 0.25, l0.x), mix(-0.05, 0.3, l0.y));
        float r = length(p - o) + 0.0001;
        float arms = pace(l0.z, 4.0);
        float tight = mix(6.0, 15.0, l0.w);
        float v = way * atan(p.y - o.y, p.x - o.x) / TAU * arms + r * tight - turn / TAU * pace(l1.y, 5.0);
        dist = abs(fract(v) - 0.5) / sqrt(tight * tight + pow(arms / (TAU * r), 2.0));
        veil = smoothstep(0.03, 0.14, r) * (1.0 - smoothstep(0.35, 0.85, r));
    } else if (k < 6.5) {
        // Ses dalgası.
        float many = floor(mix(14.0, 34.0, l0.y));
        float s = (p.x + 0.5) * many;
        float id = floor(s);
        float tall = 0.012 + mix(0.05, 0.17, l0.z) * pow(0.5 + 0.5 * sin(id * mix(0.25, 0.8, l0.w) + run * 3.0) * sin(id * 0.37 - run * 2.0 + l0.x * 6.0), 1.6) * (0.3 + 0.7 * sin((id + 0.5) / many * 3.14159));
        float2 b = float2((fract(s) - 0.5) / many, p.y - mix(0.14, 0.34, l1.y));
        wide = clamp(0.22 / many, 0.004, 0.012);
        dist = length(float2(b.x, max(abs(b.y) - tall, 0.0)));
    } else if (k < 7.5) {
        // Yörüngeler; üstlerinde gezen birer ışık.
        float many = floor(mix(2.0, 5.99, l0.y));
        for (int i = 0; i < 5; i++) {
            float n = float(i);
            if (n < many) {
                float2 m = spin(p - float2(0.06, 0.08), l0.x * 3.0 + n * mix(0.25, 0.8, l0.z) + 0.12 * sin(run + n));
                float2 ab = float2(mix(0.30, 0.44, l1.y), mix(0.09, 0.24, l0.w)) * (1.0 + 0.10 * n);
                float2 u = m / ab;
                float len = length(u);
                dist = min(dist, abs(len - 1.0) * len / max(length(u / ab), 0.001));
                float g = run * (2.0 + mod(n, 3.0)) + n * 2.1;
                dist = min(dist, max(length(m - ab * float2(cos(g), sin(g))) - 0.010, 0.0));
            }
        }
    } else if (k < 8.5) {
        // İç içe açan çiçek eğrileri.
        float2 o = float2(0.06, 0.08);
        float r = length(p - o);
        float g = atan(p.y - o.y, p.x - o.x);
        float petals = floor(mix(3.0, 9.0, l0.y));
        for (int i = 0; i < 6; i++) {
            float n = float(i);
            float base = mix(0.12, 0.20, l0.z) + 0.052 * n;
            float bend = mix(0.12, 0.34, l0.w) * base;
            float x = g * petals + run * (1.0 + mod(n, 2.0)) + n * mix(0.0, 0.34, l1.y);
            dist = min(dist, abs(r - base - bend * cos(x)) / sqrt(1.0 + pow(bend * petals * sin(x) / max(r, 0.05), 2.0)));
        }
    } else {
        // Akan kesik çizgiler.
        float gap = mix(0.045, 0.10, l0.y);
        float row = floor(q.y / gap);
        float long1 = mix(0.35, 0.75, l0.z);
        float x = q.x / long1 + dice(float2(row, l0.w)) + turn / TAU * (1.0 + floor(3.0 * dice(float2(row, 3.0 + l0.w)))) * way * 3.0;
        float half1 = mix(0.08, 0.34, dice(float2(row, 7.0))) * long1;
        dist = length(float2(max(abs((fract(x) - 0.5) * long1) - half1, 0.0), (fract(q.y / gap) - 0.5) * gap));
        wide *= 1.25;
        veil = 0.35 + 0.65 * dice(float2(row, 11.0));
    }
    return (1.0 - smoothstep(wide - soft * 0.7, wide + soft * 0.9, dist)) * clamp(veil, 0.0, 1.0);
}

// ÖĞE: işaretli uzaklık. Boyu yaklaşık 1.
float box2(float2 p, float2 b, float r) { float2 d = abs(p) - b + r; return length(max(d, 0.0)) + min(max(d.x, d.y), 0.0) - r; }
float seg(float2 p, float2 a, float2 b) { float2 v = b - a; return length(p - a - v * clamp(dot(p - a, v) / dot(v, v), 0.0, 1.0)); }
float melted(float a, float b, float k) { float h = clamp(0.5 + 0.5 * (b - a) / k, 0.0, 1.0); return mix(b, a, h) - k * h * (1.0 - h); }
// Tek kolu merkezin çevresinde [many] kez yineler.
float2 slice(float2 p, float many) { float w = TAU / many; float g = atan(p.x, -p.y); float at = g - w * floor(g / w + 0.5); return length(p) * float2(sin(at), -cos(at)); }
float shapeOf(float2 p, float k) {
    if (k < 0.5) return length(p) - 0.80;
    if (k < 1.5) return abs(length(p) - 0.62) - 0.25;
    if (k < 2.5) return box2(p, float2(0.70), 0.24);
    if (k < 3.5) return seg(spin(p, 0.7), float2(0.0, -0.52), float2(0.0, 0.52)) - 0.33;
    if (k < 4.5) {
        float2 q = float2(abs(p.x), 0.62 - p.y) * 0.80;
        if (q.y + q.x > 1.0) return (length(q - float2(0.25, 0.75)) - 0.35355) * 1.25 - 0.09;
        float2 m = q - 0.5 * max(q.x + q.y, 0.0);
        return sqrt(min(dot(q - float2(0.0, 1.0), q - float2(0.0, 1.0)), dot(m, m))) * sign(q.x - q.y) * 1.25 - 0.09;
    }
    if (k < 5.5) {
        // Yıldız.
        float2 q = slice(p, 5.0);
        q.x = abs(q.x);
        q -= float2(0.0, -0.86);
        float2 w = float2(0.2645, 0.4950);
        float2 m = q - w * clamp(dot(q, w) / dot(w, w), 0.0, 1.0);
        return length(m) * sign(q.x * w.y - q.y * w.x) - 0.07;
    }
    if (k < 6.5) { float2 q = slice(p, 6.0); return melted(length(q - float2(0.0, -0.48)) - 0.36, length(p) - 0.52, 0.16); }
    if (k < 7.5) {
        float2 q = float2(abs(p.x), p.y - 0.12);
        return max(q.x * 0.866 - q.y * 0.5, q.y) - 0.40;
    }
    if (k < 8.5) { float2 q = abs(p); return max(q.x * 0.866 + q.y * 0.5, q.y) - 0.76; }
    if (k < 9.5) return melted(box2(p, float2(0.76, 0.22), 0.20), box2(p, float2(0.22, 0.76), 0.20), 0.14);
    if (k < 10.5) return max(length(p) - 0.80, 0.62 - length(p - float2(0.38, -0.18)));
    if (k < 11.5) { float y = clamp((p.y + 0.78) / 1.16, 0.0, 1.0); return melted(length(p - float2(0.0, 0.26)) - 0.52, seg(p, float2(0.0, -0.72), float2(0.0, 0.1)) - 0.07 - 0.42 * y, 0.12); }
    if (k < 12.5) {
        float d = min(length((p - float2(-0.44, 0.52)) * float2(0.9, 1.1)) - 0.24, length((p - float2(0.42, 0.38)) * float2(0.9, 1.1)) - 0.24);
        d = min(d, min(seg(p, float2(-0.26, 0.50), float2(-0.26, -0.58)), seg(p, float2(0.60, 0.36), float2(0.60, -0.72))) - 0.075);
        return melted(d, seg(p, float2(-0.26, -0.52), float2(0.60, -0.66)) - 0.14, 0.05);
    }
    if (k < 13.5) {
        // Şimşek: altı köşeli çokgen.
        float2 q = p * 1.02;
        float up = max(max(-q.y - 0.88, q.y - 0.16), max(dot(q - float2(0.40, -0.88), float2(0.906, 0.423)), dot(q - float2(-0.56, 0.16), float2(-0.906, -0.423))));
        float low = max(max(-q.y - 0.16, dot(q - float2(0.56, -0.16), float2(0.75, 0.661))), dot(q - float2(-0.36, 0.90), float2(-0.906, -0.423)));
        return min(up, low) - 0.05;
    }
    if (k < 14.5) return melted(abs(length(p - float2(-0.41, 0.0)) - 0.38) - 0.14, abs(length(p - float2(0.41, 0.0)) - 0.38) - 0.14, 0.12);
    if (k < 15.5) {
        // Mikrofon.
        float cup = abs(length(p - float2(0.0, -0.10)) - 0.56) - 0.075;
        cup = max(cup, -0.10 - p.y);
        float d = min(seg(p, float2(0.0, -0.52), float2(0.0, -0.08)) - 0.33, cup);
        return min(d, min(seg(p, float2(0.0, 0.50), float2(0.0, 0.76)) - 0.075, seg(p, float2(-0.30, 0.78), float2(0.30, 0.78)) - 0.085));
    }
    if (k < 16.5) {
        float d = 9.0;
        for (int i = 0; i < 4; i++) { float n = float(i); float h = 0.20 + 0.42 * (0.5 + 0.5 * sin(turn * (4.0 + n) + n * 1.9)); d = min(d, seg(p, float2(-0.60 + 0.40 * n, 0.62), float2(-0.60 + 0.40 * n, 0.62 - 2.0 * h)) - 0.15); }
        return d;
    }
    if (k < 17.5) { float2 q = p - float2(0.06, 0.0); float tri = max(-q.x - 0.24, 0.5 * q.x + 0.866 * abs(q.y) - 0.24) - 0.07; return min(abs(length(p) - 0.70) - 0.13, tri); }
    if (k < 18.5) {
        float d = length(p - 0.30 * float2(sin(turn * 2.0), cos(turn * 3.0))) - 0.48;
        d = melted(d, length(p - 0.42 * float2(sin(turn * 3.0 + 2.0), cos(turn * 2.0 + 1.0))) - 0.38, 0.40);
        return melted(d, length(p - 0.48 * float2(sin(turn * 2.0 + 4.0), cos(turn * 4.0 + 3.0))) - 0.32, 0.40);
    }
    if (k < 19.5) return max(length(p) - 0.86, 0.10 - length(p));
    if (k < 20.5) { float d = melted(length(p - float2(-0.34, 0.12)) - 0.34, length(p - float2(0.06, -0.14)) - 0.44, 0.10); d = melted(d, length(p - float2(0.46, 0.14)) - 0.30, 0.10); return melted(d, box2(p - float2(0.04, 0.28), float2(0.66, 0.18), 0.17), 0.08); }
    if (k < 21.5) return max(melted(length(p) - 0.62, box2(slice(p, 9.0) - float2(0.0, -0.68), float2(0.115, 0.18), 0.07), 0.06), 0.27 - length(p));
    if (k < 22.5) { float d = 9.0; for (int i = 0; i < 3; i++) d = min(d, abs(length((p - float2(0.0, 0.44 * (float(i) - 1.0))) * float2(1.0, 1.9)) - 0.62) * 0.72 - 0.10); return d; }
    if (k < 23.5) { float2 q = abs(p); return max(q.y * 0.866 + q.x * 0.5, q.x) - 0.74; }
    // Kulaklık.
    float band = max(abs(length(p - float2(0.0, 0.02)) - 0.68) - 0.085, p.y - 0.10);
    float d = min(band, min(box2(p - float2(-0.60, 0.36), float2(0.20, 0.36), 0.18), box2(p - float2(0.60, 0.36), float2(0.20, 0.36), 0.18)));
    return d;
}

// İnce biçimin kenarı ortasına kadar yuvarlanır; daha genişi ortada kırışır.
float thick(float k) {
    if (k < 0.5) return 0.80;
    if (k < 1.5) return 0.25;
    if (k > 11.5 && k < 12.5) return 0.075;
    if (k > 13.5 && k < 14.5) return 0.14;
    if (k > 14.5 && k < 15.5) return 0.075;
    if (k > 15.5 && k < 16.5) return 0.15;
    if (k > 16.5 && k < 17.5) return 0.13;
    if (k > 21.5 && k < 22.5) return 0.10;
    if (k > 23.5) return 0.085;
    if (k > 5.5 && k < 6.5) return 0.22;
    if (k > 20.5 && k < 21.5) return 0.11;
    return 0.40;
}

// PARÇACIK: x örtme, y rengi.
float2 specksOf(float2 p, float soft) {
    float k = kinds.w;
    float cells = mix(5.0, 12.0, s0.x);
    float2 best = float2(0.0);
    for (int i = 0; i < 2; i++) {
        float n = float(i);
        float many = floor(cells * (1.0 + 0.55 * n));
        float2 q = p + n * 0.137;
        if (k > 5.5 && k < 7.5) {
            // Dönen ya da merkezden saçılan.
            float2 o = p - float2(0.08, 0.10);
            float ring = k < 6.5 ? length(o) : log(length(o) + 0.04) * 0.42;
            float around = floor(many * 1.6);
            q = float2(fract(atan(o.y, o.x) / TAU) * around / many, ring);
        }
        float go = pace(s0.y, 4.0) * (1.0 + n);
        float2 dir = k < 0.5 ? float2(0.0, 1.0) : (k < 1.5 ? float2(0.0, 0.0) : (k < 2.5 ? float2(0.0, 1.0) : (k < 3.5 ? float2(0.0, -2.0) : (k < 4.5 ? float2(0.0, -1.0) : (k < 5.5 ? float2(side(s0.w), 0.0) : (k < 6.5 ? float2(1.0, 0.0) : (k < 7.5 ? float2(0.0, -1.0) : float2(0.0, 0.0))))))));
        if (k > 2.5 && k < 3.5) q = spin(q, 0.5 * (s0.w - 0.5));
        float2 u = q * many + dir * go * turn / TAU * (k > 5.5 && k < 6.5 ? floor(many * 1.6) / go : 6.0);
        float loop1 = k > 5.5 && k < 6.5 ? floor(many * 1.6) : 6.0 * go * (k > 2.5 && k < 3.5 ? 2.0 : 1.0);
        float2 id = floor(u);
        if (abs(dir.x) > 0.5) id.x = mod(id.x, loop1);
        if (abs(dir.y) > 0.5) id.y = mod(id.y, loop1);
        if (k > 6.5 && k < 7.5) id.x = mod(id.x, floor(many * 1.6));
        float seed = dice(id + n * 17.0 + s1.x * 31.0);
        float seed2 = dice(id + 5.7 + s1.x * 13.0);
        float2 spot = (float2(seed2, dice(id + 9.3)) - 0.5) * 0.56;
        float2 f = fract(u) - 0.5 - spot;
        float big = mix(0.07, 0.21, s0.z) * mix(0.45, 1.0, seed2);
        float edge = soft * many * 1.2;
        float on = step(mix(0.62, 0.86, s1.y), seed);
        float blink = 0.55 + 0.45 * sin(turn * (3.0 + floor(seed2 * 6.0)) + seed * 40.0);
        float body = 0.0;
        if (k < 0.5) body = (1.0 - smoothstep(0.0, big * 1.25, length(f))) * 0.85;
        else if (k < 1.5) { float2 g = abs(f) / (big * 1.1); body = min(exp(-dot(g, g) * 7.0) + 0.65 * exp(-g.x * 1.9 - g.y * 14.0) + 0.65 * exp(-g.y * 1.9 - g.x * 14.0), 1.0) * blink * smoothstep(0.25, 0.18, max(abs(f.x), abs(f.y))); }
        else if (k < 2.5) { float r = length(f); body = (1.0 - smoothstep(0.0, edge + 0.014, abs(r - big))) * 0.85 + 0.16 * (1.0 - smoothstep(big - edge, big, r)) + 0.9 * (1.0 - smoothstep(0.0, big * 0.30, length(f + big * 0.42))); }
        else if (k < 3.5) body = (1.0 - smoothstep(0.012, 0.012 + edge, seg(f, float2(0.0, -big), float2(0.0, big)))) * smoothstep(-big, big, -f.y);
        else if (k < 4.5) { float2 g = spin(f, turn * (2.0 + floor(seed * 5.0)) + seed * 9.0); g.y /= max(abs(cos(turn * (5.0 + floor(seed2 * 5.0)) + seed2 * 9.0)), 0.18); body = 1.0 - smoothstep(-edge, edge, box2(g, float2(big * 0.75, big * 0.45), big * 0.16)); }
        else if (k < 5.5) body = min(exp(-pow(length(f) / (big * 0.55), 2.0)) + 0.35 * exp(-length(f) / big * 2.2) * smoothstep(0.25, 0.12, length(f)), 1.0) * blink;
        else if (k < 6.5) body = 1.0 - smoothstep(big * 0.55 - edge, big * 0.55 + edge, length(f));
        else if (k < 7.5) body = 1.0 - smoothstep(0.02, 0.02 + edge, seg(f, float2(0.0, -big * 0.8), float2(0.0, big * 0.8)));
        else if (k < 8.5) { f = fract(u) - 0.5; float w = 0.5 + 0.5 * sin(length(id / many - (s0.w - 0.5)) * mix(9.0, 18.0, s1.z) - turn * 5.0); on = 1.0 - n; body = (1.0 - smoothstep(big * w * 1.15 - edge, big * w * 1.15 + edge, length(f))) * smoothstep(0.05, 0.5, w); }
        else { float2 g = s1.z < 0.5 ? spin(f, 0.785) : f; float kind1 = s1.z < 0.5 ? box2(g, float2(big * 0.55), big * 0.12) : min(box2(g, float2(big * 0.8, big * 0.17), big * 0.1), box2(g, float2(big * 0.17, big * 0.8), big * 0.1)); body = (1.0 - smoothstep(-edge, edge, kind1)) * blink; }
        body *= on * (1.0 - 0.35 * n);
        if (body > best.x) best = float2(body, seed2);
    }
    if (k > 5.5 && k < 7.5) best.x *= smoothstep(0.06, 0.20, length(p - float2(0.08, 0.10)));
    return best;
}

// Beyaz ad her birleşimde okunur: durduğu yerde aydınlık bir sınırı aşamaz.
float3 held(float3 color, float zone) { return color * mix(1.0, min(1.0, 0.63 / max(dot(color, float3(0.2105, 0.7936, -0.0041)), 0.001)), zone); }

float3 painted(float2 p, float zone, float soft, float3 a, float3 b, float3 c, float3 light) {
    // Adın altında ışık yerine ana renk: kısılan beyaz griye döner.
    float3 d = mix(light, mix(c, b, 0.12), zone);
    float3 color = groundOf(p, a, b, c, d);
    // Dokulu zeminle sık çizgi birlikte kalabalık durur; çizgi geri çekilir.
    bool busy = kinds.x == 2.0 || kinds.x == 5.0 || kinds.x == 7.0 || kinds.x == 9.0;
    bool dense = kinds.y == 1.0 || kinds.y == 2.0 || kinds.y == 4.0 || kinds.y == 5.0 || kinds.y == 8.0;
    float calm = busy && dense ? 0.42 : (busy || dense ? 0.80 : 1.0);
    float thread = kinds.y < -0.5 ? 0.0 : lineOf(p, soft);
    float3 bright = mix(d, float3(1.0), 0.25 * (1.0 - zone));
    color = mix(color, mix(bright, c, 0.35 * l1.z), thread * mix(0.42, 0.80, l1.z) * calm * (1.0 - 0.35 * zone));
    float2 dust = kinds.w < -0.5 ? float2(0.0) : specksOf(p, soft);
    float3 dye = mix(bright, dust.y < 0.35 ? c : d, 0.55);
    bool under = s1.w < 0.6 || kinds.w == 8.0;
    if (under) color = mix(color, dye, clamp(dust.x, 0.0, 1.0) * mix(0.6, 0.95, s1.w) * mix(1.0, calm, 0.5));

    color = held(color, zone);

    if (kinds.z > -0.5) {
        float shape = floor(kinds.z + 0.5);
        float stuff = floor(e0.x * 4.999);
        // Adın altında, sağda; ad yoksa ortada.
        float2 o = mix(float2(mix(-0.05, 0.05, e0.y), mix(-0.03, 0.05, e0.z)), float2(mix(0.10, 0.17, e0.y), mix(0.19, 0.23, e0.z)), titled);
        o = mix(o, float2(0.0, -0.06), melt);
        float big = mix(mix(0.32, 0.38, e0.w), mix(0.225, 0.255, e0.w), titled);
        float move = floor(e1.x * 3.999);
        float s = sin(turn * pace(e1.y, 3.0));
        if (move > 1.5 && move < 2.5) o.y += 0.014 * s;
        float pulse = move > 2.5 ? 1.0 + 0.035 * s : 1.0;
        float tilt = (e1.z - 0.5) * 0.5 + (move < 1.5 ? 0.14 * s : 0.0);
        // Dönen simetrik biçimler tam tur atar.
        if (move < 0.5 && (shape == 5.0 || shape == 6.0 || shape == 8.0 || shape == 21.0 || shape == 9.0)) tilt = turn * side(e1.w);
        float2 m = spin(p - o, tilt) / (big * pulse);
        // Hafifçe yana dönen bir cisim gibi enine daralır.
        float yaw = move > 0.5 && move < 1.5 ? 0.90 + 0.10 * cos(turn * 2.0) : 1.0;
        m.x /= yaw;
        float px = soft / big;
        if (max(abs(m.x), abs(m.y)) < 1.9) {
            float d0 = shapeOf(m, shape);
            float2 drop = spin(float2(0.05, 0.17), tilt);
            float shade = exp(-5.0 * max(shapeOf(m - drop, shape), 0.0));
            color = mix(color, a * 0.62, 0.55 * shade * smoothstep(-px, px * 2.0, d0) * smoothstep(1.9, 1.3, max(abs(m.x), abs(m.y))));
            d = light;
            float3 body = mix(c, d, clamp(0.42 - 0.55 * spin(m, -tilt).y, 0.0, 1.0));
            if (stuff > 2.5 && stuff < 3.5) {
                // Kalınlığı olan kesme biçim: yan yüzü koyu.
                float deep = 9.0;
                float2 push = spin(float2(0.030, 0.048), tilt);
                for (int i = 1; i < 6; i++) deep = min(deep, shapeOf(m - push * float(i), shape));
                color = mix(color, mix(b, a, 0.45), 1.0 - smoothstep(-px, px, deep));
            }
            float inside = 1.0 - smoothstep(-px, px, d0);
            if (d0 < px) {
                float h = 0.02;
                float2 slope = float2(shapeOf(m + float2(h, 0.0), shape), shapeOf(m + float2(0.0, h), shape)) - d0;
                slope = spin(slope / max(length(slope), 0.0001), -tilt);
                float brim = stuff > 2.5 && stuff < 3.5 ? min(0.07, thick(shape)) : (shape < 0.5 ? 0.80 : min(thick(shape), mix(0.24, 0.40, e1.w)));
                float t = clamp(1.0 + d0 / brim, 0.0, 1.0);
                float3 nor = normalize(float3(slope * t, sqrt(max(1.0 - t * t, 0.0)) + 0.12));
                float3 lamp = normalize(float3(-0.50, -0.68, 0.62));
                float lit = clamp(dot(nor, lamp), 0.0, 1.0);
                float shine = pow(clamp(dot(reflect(-lamp, nor), float3(0.0, 0.0, 1.0)), 0.0, 1.0), 26.0);
                float rim = pow(1.0 - clamp(nor.z, 0.0, 1.0), 2.0);
                float3 made = body;
                if (stuff < 0.5) {
                    made = mix(mix(b, a, 0.25), mix(c, d, 0.30), smoothstep(0.0, 0.62, lit));
                    made = mix(made, d, 0.85 * smoothstep(0.62, 1.0, lit));
                    made = mix(made, c, 0.35 * rim * smoothstep(-0.2, 0.8, nor.y));
                    made = mix(made, float3(1.0), 0.85 * shine);
                } else if (stuff < 1.5) {
                    // Yivli zemin camın içinde karışır; onun yerine düz geçiş kırılır.
                    float3 behind = kinds.x == 7.0 || kinds.x == 9.0 || kinds.x == 2.0 ? tone(0.50 + 0.55 * (nor.y * t - spin(m, -tilt).y * 0.5), a, b, c, d) : groundOf(p + nor.xy * 0.16 * (0.3 + t), a, b, c, d);
                    made = mix(behind, d, 0.22 + 0.26 * lit);
                    made = mix(made, float3(1.0), 0.85 * smoothstep(0.35, 0.95, rim) * (0.45 + 0.55 * smoothstep(0.3, -0.7, nor.x + nor.y)) + 0.8 * shine);
                } else if (stuff < 2.5) {
                    float env = 0.5 + 0.5 * sin(nor.y * 5.2 + nor.x * 2.1 + 0.6 + 0.6 * sin(turn * 2.0));
                    made = tone(0.12 + 0.86 * env, mix(a, b, 0.5), b, c, mix(d, float3(1.0), 0.35));
                    made = mix(made, float3(1.0), 0.75 * shine);
                } else if (stuff < 3.5) {
                    made = mix(mix(body, d, 0.25), float3(1.0), 0.45 * smoothstep(0.2, 0.0, abs(t - 0.75)) * lit);
                } else {
                    float hue = 0.5 + 0.5 * sin(nor.x * 2.6 - nor.y * 3.0 + turn * 2.0);
                    made = mix(mix(b, c, hue), d, 0.25 + 0.60 * lit * lit);
                    made = mix(made, mix(b, c, 1.0 - hue), 0.65 * rim);
                    made = mix(made, float3(1.0), 0.65 * shine);
                }
                if (shape == 19.0) {
                    // Plağın yivleri ve üstünde dönen ışık.
                    float r = length(m);
                    float beam = pow(abs(cos(atan(m.y, m.x) + 0.8 + 0.25 * s)), 9.0);
                    float3 wax = mix(mix(a, float3(0.0), 0.35), d, 0.42 * beam + 0.06 * sin(r * 85.0) * smoothstep(px * 40.0, px * 8.0, 0.35));
                    made = mix(made, wax, smoothstep(0.36 - px, 0.36 + px, r));
                    made = mix(made, d, 0.5 * (1.0 - smoothstep(px, px * 2.5, abs(r - 0.84))));
                } else if (shape == 23.0) {
                    // Küp: üç yüzü üç ayrı aydınlıkta.
                    float3 top = mix(c, d, 0.75);
                    float3 left = mix(b, c, 0.70);
                    float3 right = mix(a, b, 0.75);
                    float up = m.y + abs(m.x) * 0.577;
                    made = mix(top, mix(left, right, smoothstep(-px, px, m.x)), smoothstep(-px, px, up));
                    made = mix(made, float3(1.0), 0.10 * (1.0 - smoothstep(0.0, px * 3.0, abs(up))));
                }
                color = mix(color, made, inside);
            }
        }
    }
    if (!under) color = mix(color, dye, clamp(dust.x, 0.0, 1.0) * mix(0.35, 0.95, s1.w) * mix(1.0, calm, 0.5));
    return color;
}

half4 main(float2 at) {
    float unit = min(size.x, size.y);
    // Geniş başlıkta desen yukarıda ve ortada durur.
    float2 p = (at - float2(mix(0.5 * size.x, size.x - 0.5 * unit, titled), mix(0.5 * size.y, 0.40 * size.y, melt))) / unit;
    float2 corner = at / size;
    float zone = max(titled * (1.0 - smoothstep(0.42, 0.88, corner.y)), melt * (1.0 - smoothstep(0.42, 0.60, corner.y)));
    float3 color = painted(p, zone, 1.5 / unit, toEye(c0.rgb), toEye(c1.rgb), toEye(c2.rgb), toEye(c3.rgb));

    color *= 1.0 - 0.26 * zone * exp(-2.4 * dot(corner * float2(0.8, 1.25), corner * float2(0.8, 1.25)));
    // Öğenin tepesi adın son satırına değebilir.
    color = held(color, max(titled * (1.0 - smoothstep(0.42, 0.50, corner.y)), melt * (1.0 - smoothstep(0.42, 0.50, corner.y))));
    color = mix(color, toEye(ground.rgb), melt * smoothstep(0.34, 0.92, corner.y));
    return half4(fromEye(color) + half(grain(at)) * 1.4, 1.0);
}
"""
