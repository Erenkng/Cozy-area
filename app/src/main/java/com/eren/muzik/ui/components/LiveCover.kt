package com.eren.muzik.ui.components

import android.graphics.RuntimeShader
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eren.muzik.data.MixKind
import com.eren.muzik.ui.motion.Motion

/**
 * Hareketli kapağın deseni ve kendi renkleri: koyu zemin, iki ana renk, ışık. Sıra gölgelendiricideki sayıdır.
 * [ARTIST] renklerini sanatçının kapaklarından alır.
 */
enum class CoverStyle(dark: Long, one: Long, two: Long, light: Long) {
    /** Suyun üstünde doğan güneş. */
    SUNRISE(0xFF2A0F3D, 0xFFE4406B, 0xFFFF8A3C, 0xFFFFE0A0),

    /** Gökte dalgalanan perde. */
    AURORA(0xFF07122B, 0xFF1C5BD8, 0xFF22C7A9, 0xFFC9FFE8),

    /** Birbirine ters dönen halkalar. */
    RINGS(0xFF1A0B33, 0xFF6A35F0, 0xFFF04FA0, 0xFFFFC7E6),

    /** Birleşip ayrılan cıva damlaları. */
    DROPS(0xFF3A0618, 0xFFE3174F, 0xFFFF6B4A, 0xFFFFD0C0),

    /** Üst üste kayan ipek katları. */
    SILK(0xFF0A1C38, 0xFF2F6FB8, 0xFF7FB7D8, 0xFFE4F3FA),

    /** Merkezden vuran ışın demetleri. */
    RAYS(0xFF4A1300, 0xFFFF5A1F, 0xFFFFB81C, 0xFFFFF3B8),

    /** Yivli camın arkasından geçen renkler. */
    GLASS(0xFF0B1030, 0xFF3F5BFF, 0xFFFF4F9A, 0xFFFFD9A8),

    /** Yavaş yavaş biçim değiştiren eş yükselti çizgileri. */
    CONTOUR(0xFF06231F, 0xFF0F8C74, 0xFFB4DE4C, 0xFFF3FFD6),

    /** İçine çeken girdap. */
    VORTEX(0xFF1B1408, 0xFF9A6A2A, 0xFFE8B765, 0xFFFFF0CF),

    /** Dalga geçtikçe büyüyüp küçülen noktalar. */
    DOTS(0xFF101014, 0xFF4B4DDB, 0xFF9C8CFF, 0xFFFFFFFF),

    /** Yükselen sütunlar. */
    COLUMNS(0xFF04241F, 0xFF0B9A8D, 0xFF5EE0B0, 0xFFEBFFF4),

    /** Kapakların renginde akan sıvı. */
    ARTIST(0xFF17171B, 0xFF6C6A66, 0xFF9B9892, 0xFFF1EFEA),

    /** Çizgili güneş ve ufka uzanan ızgara. */
    RETRO(0xFF1C0638, 0xFFC02BC6, 0xFFFF6F59, 0xFFFFD36E),

    /** Yarım saatte bir tur atan ışık. */
    SWEEP(0xFF08202B, 0xFF0E7C9B, 0xFF5BD3E6, 0xFFFFFFFF),

    /** Akşam vakti altından akan yol. */
    ROAD(0xFF0D0B22, 0xFF54307E, 0xFFFF7D54, 0xFFFFD9A0);

    val colors = listOf(dark, one, two, light).map { Color(it) }

    /** Listenin sayfası da kapağın renginde olsun. */
    fun listColors(): ListColors = ListColors(listOf(colors[1], colors[2], colors[3], colors[0]), androidx.compose.ui.graphics.lerp(Color(0xFF0E0E11), colors[0], 0.62f), listOf(colors[2], colors[3]))
}

val MixKind.cover: CoverStyle get() = when (this) {
    MixKind.DAILY -> CoverStyle.SUNRISE
    MixKind.HOURS -> CoverStyle.AURORA
    MixKind.REPEAT -> CoverStyle.RINGS
    MixKind.LIKED -> CoverStyle.DROPS
    MixKind.CHILL -> CoverStyle.SILK
    MixKind.ENERGY -> CoverStyle.RAYS
    MixKind.ARTIST -> CoverStyle.ARTIST
    MixKind.CAPSULE -> CoverStyle.VORTEX
    MixKind.UNHEARD -> CoverStyle.DOTS
    MixKind.ADDED -> CoverStyle.COLUMNS
    MixKind.DECADE -> CoverStyle.RETRO
    MixKind.SHORT -> CoverStyle.SWEEP
    MixKind.LONG -> CoverStyle.ROAD
}

/** Saniye. Bütün hareketler bu sürede kendi başına döner ki başa sarınca sıçramasın; animasyonlar kapalıyken durur. */
@Composable
private fun rememberCoverClock(): State<Float> =
    if (Motion.enabled) rememberInfiniteTransition(label = "kapak").animateFloat(0f, LOOP, infiniteRepeatable(tween((LOOP * 1_000).toInt(), easing = LinearEasing), RepeatMode.Restart), label = "kapak saati")
    else remember { mutableFloatStateOf(7f) }

/** [style] desenini çizer. [fade] verilirse alt kısım o renge iner: listenin sayfasında başlığın arkası. */
@Composable
fun Modifier.liveCover(style: CoverStyle, colors: List<Color> = style.colors, fade: Color? = null): Modifier {
    val clock = rememberCoverClock()
    val shader = remember { RuntimeShader(COVER) }
    return drawBehind {
        shader.setFloatUniform("size", size.width, size.height)
        shader.setFloatUniform("turn", clock.value / LOOP * TAU)
        shader.setFloatUniform("mode", style.ordinal.toFloat())
        shader.setFloatUniform("melt", if (fade == null) 0f else 1f)
        shader.setColorUniform("ground", (fade ?: Color.Black).toArgb())
        for (i in 0..3) shader.setColorUniform("c$i", colors[i].toArgb())
        drawRect(ShaderBrush(shader))
    }
}

/** Kapağın kendisi: desen ve sol üstte adı. [picture] sanatçınınki; sağ altta yuvarlak durur. */
@Composable
fun LiveCover(name: String, style: CoverStyle, modifier: Modifier = Modifier, colors: List<Color> = style.colors, corner: Int = 24, picture: (@Composable (Modifier) -> Unit)? = null) = BoxWithConstraints(modifier.clip(RoundedCornerShape(corner.dp)).liveCover(style, colors)) {
    val part = maxWidth / 212.dp
    if (picture != null) Box(Modifier.align(Alignment.BottomEnd).padding(14.dp * part).size(maxWidth * 0.5f)) { picture(Modifier.matchParentSize().clip(androidx.compose.foundation.shape.CircleShape)) }
    Text(
        name, Modifier.padding(16.dp * part, 13.dp * part), Color.White, maxLines = 3, overflow = TextOverflow.Ellipsis,
        style = MaterialTheme.typography.headlineLarge.copy(fontSize = (25 * part).sp, lineHeight = (27 * part).sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp),
    )
    // Logonun iki oluğu: kapağın bizden olduğu belli olsun.
    Box(Modifier.align(Alignment.BottomStart).padding(16.dp * part).size(18.dp * part).drawBehind { drawRecord(Offset(size.width / 2, size.height / 2), size.width / 2, Color.Black.copy(alpha = 0.55f), -40f, alpha = 0.92f, hub = 0f) })
}

/** Bir döngü, saniye. */
private const val LOOP = 48f
private const val TAU = 6.2831855f

/** `turn` 0'dan 2π'ye bir kez döner; her hız onun tam katıdır, bu yüzden döngünün eki görünmez. */
internal const val COVER = SHADE + """
uniform float2 size;
uniform float turn;
uniform float mode;
uniform float melt;
layout(color) uniform half4 ground;
layout(color) uniform half4 c0;
layout(color) uniform half4 c1;
layout(color) uniform half4 c2;
layout(color) uniform half4 c3;

const float TAU = 6.2831853;

float bell(float x) { return exp(-x * x); }

// Katların arasında akan yumuşak alan; -1 ile 1 arası.
float field(float2 p) {
    float2 q = p + 0.35 * float2(sin(p.y * 2.1 + turn * 3.0), cos(p.x * 1.9 - turn * 2.0));
    q += 0.18 * float2(sin(q.y * 4.3 - turn * 4.0), cos(q.x * 3.7 + turn * 5.0));
    return 0.5 * (sin(q.x * 2.7 + turn * 2.0) + cos(q.y * 3.1 - turn * 3.0));
}

float3 blend4(float v, float3 a, float3 b, float3 c, float3 d) {
    return mix(mix(a, b, smoothstep(0.0, 0.36, v)), mix(c, d, smoothstep(0.66, 1.0, v)), smoothstep(0.26, 0.72, v));
}

half4 main(float2 at) {
    float unit = min(size.x, size.y);
    // Geniş başlıkta desen yukarıda ve ortada durur.
    float2 p = (at - float2(0.5 * size.x, mix(0.5 * size.y, 0.40 * size.y, melt))) / unit;
    float soft = 1.5 / unit;
    float r = length(p);
    float ang = atan(p.y, p.x);
    float3 a = toEye(c0.rgb);
    float3 b = toEye(c1.rgb);
    float3 c = toEye(c2.rgb);
    float3 d = toEye(c3.rgb);
    float3 color = a;

    if (mode < 0.5) {
        // Güneş ve su.
        float up = 0.02 * sin(turn * 3.0);
        float2 sun = float2(0.10, 0.04 - up);
        float sea = 0.16;
        float sky = clamp((p.y + 0.55) / 0.75, 0.0, 1.0);
        color = blend4(sky * 0.72, a, b, c, d);
        float3 disc = mix(d, c, smoothstep(-0.24, 0.24, p.y - sun.y));
        color = mix(color, c, 0.55 * exp(-4.5 * max(length(p - sun) - 0.23, 0.0)));
        color = mix(color, disc, 1.0 - smoothstep(0.23 - soft, 0.23 + soft, length(p - sun)));
        float deep = (p.y - sea) / 0.4;
        float ripple = sin(p.y * 90.0 / (0.6 + deep) - turn * 24.0) + 0.6 * sin(p.x * 13.0 + p.y * 40.0 + turn * 9.0);
        float glint = bell((p.x - sun.x) / (0.10 + 0.22 * deep)) * smoothstep(0.1, 0.9, ripple);
        float3 water = mix(mix(b, a, 0.45 + 0.5 * deep), d, 0.85 * glint * (1.0 - 0.6 * deep));
        color = mix(color, water, smoothstep(sea - soft, sea + soft, p.y));
    } else if (mode < 1.5) {
        // Kuzey ışığı.
        float glow = 0.0;
        float hue = 0.0;
        for (int i = 0; i < 4; i++) {
            float n = float(i);
            float x = p.x * (1.5 + 0.35 * n) + 0.30 * sin(p.y * 1.7 + turn * (1.0 + n) + n * 2.1) + n * 1.7;
            float edge = -0.02 + 0.13 * sin(x * 2.3 + turn * 2.0) + 0.06 * sin(x * 6.1 - turn * 3.0) + 0.08 * (n - 1.5);
            float high = edge - p.y;
            float veil = smoothstep(-0.02, 0.03, high) * exp(-3.6 * max(high, 0.0)) * (0.65 + 0.35 * sin(x * 38.0 + turn * 6.0) * sin(x * 17.0 - turn * 4.0));
            glow += veil * 0.52;
            hue += veil * (0.2 + 0.26 * n);
        }
        color = mix(a, mix(b, c, clamp(hue, 0.0, 1.0)), clamp(glow, 0.0, 1.0));
        color = mix(color, d, 0.45 * smoothstep(0.75, 1.5, glow));
        float2 cell = floor(at / unit * 46.0);
        float star = fract(sin(dot(cell, float2(12.98, 78.23))) * 43758.5);
        color = mix(color, d, step(0.985, star) * bell(length(fract(at / unit * 46.0) - 0.5) * 5.0) * (1.0 - clamp(glow, 0.0, 1.0)) * (0.5 + 0.5 * sin(turn * 16.0 + star * 900.0)));
    } else if (mode < 2.5) {
        // Halkalar.
        float2 q = p - float2(0.10, 0.10);
        float rr = length(q);
        float n = floor(rr * 11.0);
        float way = mod(n, 2.0) * 2.0 - 1.0;
        float g = atan(q.y, q.x) + turn * way * (2.0 + mod(n, 3.0)) + n * 1.9;
        float lit = pow(0.5 + 0.5 * cos(g), 1.7);
        float f = fract(rr * 11.0);
        float body = smoothstep(0.08, 0.08 + soft * 14.0, f) * (1.0 - smoothstep(0.92 - soft * 14.0, 0.92, f));
        float3 ring = blend4(lit, mix(a, b, 0.35), b, c, d);
        ring *= 0.86 + 0.20 * sin(f * 3.14159);
        color = mix(a * 0.8, ring, body);
    } else if (mode < 3.5) {
        // Damlalar.
        float sum = 0.0;
        float2 lean = float2(0.0);
        for (int i = 0; i < 6; i++) {
            float n = float(i);
            float2 o = float2(0.05, 0.10) + float2(sin(turn * (1.0 + mod(n, 3.0)) + n * 2.4), cos(turn * (2.0 - mod(n, 2.0)) * 2.0 + n * 1.7)) * (0.15 + 0.035 * n);
            float2 v = p - o;
            float k = (0.010 + 0.0028 * mod(n * 2.0, 5.0)) / (dot(v, v) + 0.002);
            sum += k;
            lean += v * k * k;
        }
        float body = smoothstep(0.92, 1.0, sum);
        float3 normal = normalize(float3(lean * 3.2 / max(sum * sum, 0.001), 0.42));
        float shade = clamp(dot(normal, normalize(float3(-0.5, -0.75, 0.6))), 0.0, 1.0);
        color = mix(a, b, 0.55 * smoothstep(0.1, 0.9, sum));
        color = mix(color, blend4(0.22 + 0.62 * shade, b, b, c, d), body);
        color = mix(color, d, body * 0.85 * pow(shade, 14.0));
    } else if (mode < 4.5) {
        // İpek.
        color = mix(d, c, smoothstep(-0.5, 0.1, p.y));
        for (int i = 0; i < 7; i++) {
            float n = float(i);
            float line = -0.34 + 0.135 * n + 0.070 * sin(p.x * (2.4 + 0.3 * n) + turn * (1.0 + mod(n, 2.0)) + n * 1.4) + 0.028 * sin(p.x * 5.3 - turn * (2.0 + mod(n, 3.0)) + n * 2.2);
            float under = p.y - line;
            float3 fold = mix(mix(c, b, (n + 1.0) / 5.0), a, smoothstep(3.0, 7.0, n));
            fold = mix(fold, d, 0.42 * exp(-under * 26.0) * step(0.0, under));
            color *= 1.0 - 0.20 * exp(under * 16.0) * (1.0 - step(0.0, under));
            color = mix(color, fold, smoothstep(-soft, soft, under));
        }
    } else if (mode < 5.5) {
        // Işınlar.
        float2 q = p - float2(0.12, 0.26);
        float rr = length(q);
        float g = atan(q.y, q.x);
        float beat = pow(0.5 + 0.5 * cos(turn * 48.0), 6.0);
        float fan = 0.5 + 0.5 * sin(g * 14.0 + turn * 3.0);
        float slim = 0.5 + 0.5 * sin(g * 9.0 - turn * 4.0 + 1.0);
        color = mix(b, c, smoothstep(0.35, 0.65, fan));
        color = mix(color, d, 0.42 * smoothstep(0.6, 1.0, slim) * exp(-rr * 1.6));
        color = mix(color, a, smoothstep(0.32, 1.05, rr) * 0.75);
        float core = 0.135 + 0.022 * beat;
        color = mix(color, d, exp(-max(rr - core, 0.0) * 9.0) * (0.55 + 0.25 * beat));
        color = mix(color, float3(1.0), 0.85 * (1.0 - smoothstep(core - soft, core + soft, rr)));
        float wave = fract(turn * 48.0 / TAU);
        color = mix(color, d, 0.5 * bell((rr - core - wave * 0.75) * 26.0) * (1.0 - wave));
    } else if (mode < 6.5) {
        // Yivli cam.
        float2 q = float2(p.x * 0.92 + p.y * 0.38, p.y * 0.92 - p.x * 0.38);
        float s = q.x * 11.0;
        float f = fract(s) - 0.5;
        float2 w = float2((floor(s) + 0.5) / 11.0 - f * 0.34, q.y);
        float one = exp(-5.5 * dot(w - 0.32 * float2(sin(turn * 2.0), cos(turn * 3.0)), w - 0.32 * float2(sin(turn * 2.0), cos(turn * 3.0))));
        float two = exp(-7.0 * dot(w + 0.30 * float2(cos(turn * 3.0 + 1.0), sin(turn * 2.0)), w + 0.30 * float2(cos(turn * 3.0 + 1.0), sin(turn * 2.0))));
        float three = exp(-14.0 * dot(w - float2(0.2 * sin(turn * 4.0), 0.22 * cos(turn * 2.0 + 2.0)), w - float2(0.2 * sin(turn * 4.0), 0.22 * cos(turn * 2.0 + 2.0))));
        color = mix(mix(mix(a, b, one), c, two), d, 0.9 * three);
        color *= 0.93 + 0.12 * (0.5 - f);
        color = mix(color, float3(1.0), 0.14 * smoothstep(0.40, 0.5, abs(f)) * (0.3 + one + two));
    } else if (mode < 7.5) {
        // Yükselti çizgileri.
        float v = 0.5 + 0.5 * field(p * 1.25 + 0.4);
        color = blend4(v * 0.92, a, b, c, d);
        float k = v * 13.0;
        float dist = abs(fract(k) - 0.5);
        float step1 = floor(k) / 13.0;
        color = mix(blend4(step1 * 0.92, a, b, c, d), color, 0.25);
        color = mix(color, d, 0.62 * (1.0 - smoothstep(0.02, 0.07, 0.5 - dist)));
    } else if (mode < 8.5) {
        // Girdap.
        float2 q = p - float2(0.08, 0.08);
        float rr = length(q) + 0.02;
        float g = atan(q.y, q.x);
        float arm = g * 3.0 + log(rr) * 6.0 + turn * 8.0;
        float v = 0.5 + 0.5 * sin(arm);
        v = mix(v, 0.5 + 0.5 * sin(arm * 2.0 + 1.3 - turn * 6.0), 0.35);
        color = blend4(v * (0.35 + 1.2 * exp(-rr * 2.6)), a, b, c, d);
        color = mix(color, d, exp(-rr * 13.0));
        float dust = fract(sin(dot(floor(float2(g * 40.0 + turn * 40.0 / TAU * 6.0, log(rr) * 26.0)), float2(12.98, 78.23))) * 43758.5);
        color = mix(color, d, 0.5 * step(0.982, dust) * smoothstep(0.05, 0.25, rr));
    } else if (mode < 9.5) {
        // Noktalar.
        float many = 13.0;
        float2 cell = (floor(p * many) + 0.5) / many;
        float w = 0.5 + 0.5 * sin(length(cell - float2(0.12, 0.14)) * 13.0 - turn * 10.0);
        w *= 0.55 + 0.45 * sin(cell.x * 5.0 + turn * 3.0) * cos(cell.y * 4.0 - turn * 2.0) + 0.2;
        float big = 0.06 + 0.42 * clamp(w, 0.0, 1.0);
        float dot1 = length(fract(p * many) - 0.5);
        float3 paint = blend4(clamp(w * 1.1, 0.0, 1.0), mix(a, b, 0.6), b, c, d);
        color = mix(mix(a, b, 0.10 + 0.12 * (p.y + 0.5)), paint, 1.0 - smoothstep(big - soft * many, big + soft * many, dot1));
    } else if (mode < 10.5) {
        // Sütunlar.
        float many = 8.0;
        float s = (p.x + 0.5) * many;
        float n = floor(s);
        float f = fract(s);
        float high = 0.10 + 0.30 * (0.5 + 0.5 * sin(turn * (3.0 + mod(n, 3.0)) + n * 1.9)) + 0.055 * n;
        float top = 0.5 - high;
        float in1 = smoothstep(top - soft, top + soft, p.y);
        float t = clamp((p.y - top) / max(high, 0.05), 0.0, 1.0);
        color = mix(a, b, 0.24 * smoothstep(-0.5, 0.5, p.y));
        float3 bar = blend4(1.0 - t, mix(a, b, 0.45), b, c, d);
        bar *= 0.90 + 0.16 * f;
        color = mix(color, bar, in1 * smoothstep(0.0, soft * many, f - 0.02) * (1.0 - smoothstep(0.98 - soft * many, 0.98, f)));
    } else if (mode < 11.5) {
        // Akan renk.
        float v = 0.5 + 0.5 * field(p * 1.05);
        float v2 = 0.5 + 0.5 * field(p.yx * 0.9 + 1.7);
        color = mix(mix(a, b, smoothstep(0.1, 0.8, v)), mix(c, d, 0.35 * v), smoothstep(0.35, 0.95, v2));
    } else if (mode < 12.5) {
        // Retro güneş ve ızgara.
        float sea = 0.14;
        color = blend4(clamp((p.y + 0.5) / 0.7, 0.0, 1.0) * 0.6, a, b, c, d);
        float2 q = p - float2(0.0, 0.02);
        float slot = fract((p.y * 15.0) + turn * 6.0 / TAU * 2.0);
        float cut = smoothstep(-0.06, 0.16, p.y) * 0.62;
        float sun = (1.0 - smoothstep(0.27 - soft, 0.27 + soft, length(q))) * smoothstep(cut - 0.06, cut + 0.02, slot);
        color = mix(color, c, 0.45 * exp(-6.0 * max(length(q) - 0.27, 0.0)));
        color = mix(color, mix(d, c, smoothstep(-0.25, 0.14, p.y)), sun);
        float z = 0.10 / max(p.y - sea, 0.002);
        float gx = abs(fract(p.x * z * 3.4 + 0.5) - 0.5) / (z * 3.4);
        float gz = abs(fract(z * 2.2 + turn * 24.0 / TAU) - 0.5) / (z * z * 22.0);
        float net = max(1.0 - smoothstep(0.0, 0.006, gx), 1.0 - smoothstep(0.0, 0.007, gz));
        float3 floor1 = mix(a, mix(b, d, 0.35), net * smoothstep(0.0, 0.10, p.y - sea) * 0.95);
        color = mix(color, floor1, smoothstep(sea - soft, sea + soft, p.y));
    } else if (mode < 13.5) {
        // Tur atan ışık.
        float2 q = p - float2(0.08, 0.10);
        float rr = length(q);
        float g = fract((atan(q.y, q.x) - turn * 6.0) / TAU);
        float trail = pow(g, 2.6);
        color = blend4(trail, a, b, c, d);
        float ticks = abs(fract(atan(q.y, q.x) / TAU * 30.0) - 0.5) / 30.0 * TAU * rr;
        color = mix(color, d, 0.55 * (1.0 - smoothstep(0.002, 0.005, ticks)) * smoothstep(0.30, 0.31, rr) * (1.0 - smoothstep(0.345, 0.355, rr)));
        color = mix(color, mix(a, b, 0.25), 1.0 - smoothstep(0.10 - soft, 0.10 + soft, rr));
        color = mix(color, a, smoothstep(0.42, 0.95, rr) * 0.7);
    } else {
        // Yol.
        float sea = 0.02;
        color = blend4(clamp((p.y + 0.52) / 0.56, 0.0, 1.0), a, b, c, d);
        float2 sun = float2(0.0, sea - 0.03);
        color = mix(color, float3(1.0), 0.75 * (1.0 - smoothstep(0.075 - soft, 0.075 + soft, length(p - sun))));
        float hill = sea - 0.035 - 0.05 * sin(p.x * 5.0 + 0.7) - 0.03 * sin(p.x * 11.0 + 2.0) + 0.14 * bell(p.x * 3.6);
        color = mix(color, mix(b, a, 0.55), smoothstep(hill - soft, hill + soft, p.y));
        float deep = max(p.y - sea, 0.001);
        float z = 0.12 / deep;
        float road = abs(p.x + 0.02 * sin(turn * 3.0) * (z - 0.25)) / deep;
        float3 land = mix(mix(a, b, 0.20), a, smoothstep(0.0, 0.5, deep));
        float run = turn * 72.0 / TAU;
        land = mix(land, a * 0.72, 1.0 - smoothstep(0.78, 0.80, road));
        land = mix(land, d, 0.80 * (1.0 - smoothstep(0.018, 0.026, abs(road - 0.72))));
        land = mix(land, d, (1.0 - smoothstep(0.022, 0.032, road)) * step(0.5, fract(z * 1.5 + run)));
        land = mix(land, c, 0.35 * exp(-deep * 9.0));
        color = mix(color, land, smoothstep(sea - soft, sea + soft, p.y));
    }

    // Adın durduğu köşe hafifçe koyulur ki beyaz yazı her desende okunsun.
    float2 corner = at / size;
    color *= 1.0 - 0.34 * (1.0 - melt) * exp(-2.4 * dot(corner * float2(0.8, 1.25), corner * float2(0.8, 1.25)));
    color = mix(color, color * 0.72, melt * (1.0 - smoothstep(0.0, 0.30, corner.y)) * 0.6);
    float3 page = toEye(ground.rgb);
    color = mix(color, page, melt * smoothstep(0.34, 0.92, corner.y));
    return half4(fromEye(color) + half(grain(at)) * 1.4, 1.0);
}
"""
