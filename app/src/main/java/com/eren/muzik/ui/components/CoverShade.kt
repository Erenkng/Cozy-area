package com.eren.muzik.ui.components

import android.graphics.RuntimeShader
import androidx.compose.animation.animateColorAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.theme.ReadableColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Bütün geçişlerin ortak parçası. Renkler ekranın RGB'sinde değil, gözün algıladığı uzayda (OKLab'ın LMS'i) karışır:
 * mavi ile turuncunun ortası gri çamur olmaz, ışık da eşit iner. [grain] bir tonun altında gürültüdür; geniş koyu
 * geçişte görünen basamakları kırar.
 */
internal const val SHADE = """
float3 toEye(half3 c) {
    float3 l = float3(c) * float3(c);
    return pow(max(float3(dot(l, float3(0.4122, 0.5363, 0.0515)), dot(l, float3(0.2119, 0.6807, 0.1074)), dot(l, float3(0.0883, 0.2817, 0.6300))), float3(0.0)), float3(0.33333));
}
half3 fromEye(float3 e) {
    float3 m = e * e * e;
    float3 l = float3(dot(m, float3(4.0767, -3.3077, 0.2310)), dot(m, float3(-1.2685, 2.6098, -0.3413)), dot(m, float3(-0.0042, -0.7034, 1.7076)));
    return half3(sqrt(clamp(l, 0.0, 1.0)));
}
float grain(float2 p) { return (fract(sin(dot(p, float2(12.9898, 78.233))) * 43758.5453) - 0.5) / 170.0; }
"""

/** Kapağın renkleri, üstünde beyaz yazı okunacak koyulukta; kapak değişince akar. */
@Composable
fun rememberCoverShade(coverKey: String?, coverColor: Int?): List<Color> {
    val covers = LocalCovers.current
    val plain = remember(coverColor) { coverColor?.let { color -> List(4) { ReadableColor.vivid(color) } } }
    val found by produceState(plain, coverKey, plain) {
        value = coverKey?.let { withContext(Dispatchers.IO) { CoverPalette.read(covers.small(it)) } }?.map(ReadableColor::vivid) ?: plain
    }
    return List(4) { animateColorAsState(found?.get(it)?.let(::Color) ?: Color(0xFF26262A), Motion.colorFlow(), label = "ışık").value }
}

/** Ekranın tepesinden inen, çalan kapağın renklerinde ışık. [top] ışığın başladığı yer; null ise çizilmez. */
@Composable
fun Modifier.coverGlow(colors: List<Color>, ground: Color, top: () -> Float? = { 0f }): Modifier {
    val shader = remember { RuntimeShader(GLOW) }
    val brush = remember(shader) { ShaderBrush(shader) }
    return drawBehind {
        val start = top() ?: return@drawBehind
        val height = 540.dp.toPx()
        shader.setFloatUniform("size", size.width, height)
        colors.take(3).forEachIndexed { i, color -> shader.setColorUniform("c$i", color.toArgb()) }
        shader.setColorUniform("ground", ground.toArgb())
        translate(0f, start) { drawRect(brush, Offset.Zero, Size(size.width, height)) }
    }
}

/** Kartın zemini: kapağın renkleri köşeden köşeye. */
@Composable
fun Modifier.cardShade(colors: ListColors): Modifier {
    val shader = remember { RuntimeShader(CARD) }
    val brush = remember(shader) { ShaderBrush(shader) }
    return drawBehind {
        shader.setFloatUniform("size", size.width, size.height)
        colors.mesh.take(3).forEachIndexed { i, color -> shader.setColorUniform("c$i", ReadableColor.vivid(color.toArgb())) }
        shader.setColorUniform("ground", colors.ground.toArgb())
        drawRect(brush)
    }
}

private const val GLOW = SHADE + """
uniform float2 size;
layout(color) uniform half4 c0;
layout(color) uniform half4 c1;
layout(color) uniform half4 c2;
layout(color) uniform half4 ground;

half4 main(float2 p) {
    float2 uv = p / size;
    float x = uv.x + 0.10 * sin(uv.y * 3.1 + 0.6);
    float3 color = mix(toEye(c0.rgb), toEye(c1.rgb), smoothstep(0.15, 1.0, x));
    color = mix(color, toEye(c2.rgb), 0.55 * smoothstep(0.25, 0.75, uv.y) * smoothstep(1.0, 0.1, x));
    // Yavaş başlar, yavaş biter; sınırı görünmez.
    float down = smoothstep(0.0, 1.0, uv.y + 0.05 * sin(uv.x * 2.6 + 0.4));
    return half4(fromEye(mix(color, toEye(ground.rgb), 0.12 + 0.88 * down)) + half(grain(p)), 1.0);
}
"""

private const val CARD = SHADE + """
uniform float2 size;
layout(color) uniform half4 c0;
layout(color) uniform half4 c1;
layout(color) uniform half4 c2;
layout(color) uniform half4 ground;

half4 main(float2 p) {
    float2 uv = p / size;
    float2 a = uv - float2(0.05, 0.0);
    float2 b = uv - float2(1.05, 0.25);
    float3 color = mix(toEye(c0.rgb), toEye(c1.rgb), smoothstep(0.95, 0.1, length(b)));
    color = mix(color, toEye(c2.rgb), 0.6 * smoothstep(0.4, 1.2, length(a)));
    return half4(fromEye(mix(color, toEye(ground.rgb), 0.5 * smoothstep(0.35, 1.0, uv.y))) + half(grain(p)), 1.0);
}
"""
