package com.eren.muzik.ui.player

import com.eren.muzik.ui.components.SHADE
import android.graphics.BitmapFactory
import android.graphics.RuntimeShader
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.toArgb
import com.eren.muzik.ui.components.CoverPalette
import com.eren.muzik.ui.components.LocalCovers
import com.eren.muzik.ui.components.MeshColors
import com.eren.muzik.ui.theme.ReadableColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Çalan kapağın ağ renkleri; şarkı değişince birbirine akar. [exact] kapağın renkleri olduğu gibi: sözlerin zemini. */
@Composable
internal fun rememberMeshColors(coverKey: String?, coverColor: Int?, exact: Boolean = false): List<State<Color>> {
    val covers = LocalCovers.current
    val plain = remember(coverColor) { (coverColor ?: 0xFF4A4946.toInt()).let { color -> List(4) { if (exact) ReadableColor.behindLyrics(color) else ReadableColor.background(color) } } }
    val colors by produceState(plain, coverKey, plain) {
        value = (if (coverKey == null) null else withContext(Dispatchers.IO) { covers.small(coverKey).let { if (exact) CoverPalette.read(it)?.map(ReadableColor::behindLyrics) else read(it.path) } }) ?: plain
    }
    return List(4) { animateColorAsState(Color(colors[it]), tween(900), label = "ağ rengi") }
}

private fun read(path: String): List<Int>? {
    val bitmap = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = 8 }) ?: return null
    val pixels = IntArray(bitmap.width * bitmap.height)
    bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
    val size = bitmap.width to bitmap.height
    bitmap.recycle()
    return if (size.first < 2 || size.second < 2) null else MeshColors.of(pixels, size.first, size.second)
}

/** Alttan yükselen renk ağı: dalgalı tepesi yazının üstünde erir, en üste hiç ulaşmaz. */
@Composable
internal fun Modifier.risingMesh(colors: List<State<Color>>, clock: State<Float>): Modifier {
    val shader = remember { RuntimeShader(MESH) }
    val brush = remember(shader) { ShaderBrush(shader) }
    return drawBehind {
        shader.setFloatUniform("size", size.width, size.height)
        shader.setFloatUniform("time", clock.value)
        colors.forEachIndexed { i, color -> shader.setColorUniform("c$i", color.value.toArgb()) }
        drawRect(brush)
    }
}

private const val MESH = SHADE + """
uniform float2 size;
uniform float time;
layout(color) uniform half4 c0;
layout(color) uniform half4 c1;
layout(color) uniform half4 c2;
layout(color) uniform half4 c3;

float near(float2 uv, float2 at) {
    float2 d = (uv - at) * float2(1.0, 0.55);
    return 1.0 / (dot(d, d) * 9.0 + 0.10);
}
half4 main(float2 p) {
    float2 uv = p / size;
    uv += 0.05 * float2(sin(uv.y * 5.0 + time * 0.6), cos(uv.x * 6.0 - time * 0.5));
    float w0 = near(uv, float2(0.06 + 0.10 * sin(time * 0.31), 0.70 + 0.25 * cos(time * 0.27)));
    float w1 = near(uv, float2(0.38 + 0.13 * cos(time * 0.23), 0.95 + 0.20 * sin(time * 0.35)));
    float w2 = near(uv, float2(0.68 + 0.12 * sin(time * 0.29 + 2.0), 0.65 + 0.30 * cos(time * 0.21)));
    float w3 = near(uv, float2(0.96 + 0.08 * cos(time * 0.33), 0.90 + 0.25 * sin(time * 0.25 + 1.0)));
    half3 color = fromEye((toEye(c0.rgb) * w0 + toEye(c1.rgb) * w1 + toEye(c2.rgb) * w2 + toEye(c3.rgb) * w3) / (w0 + w1 + w2 + w3));
    float up = 1.0 - p.y / size.y;
    float crest = 0.82 + 0.09 * sin(uv.x * 4.2 + time * 0.55) + 0.05 * sin(uv.x * 9.0 - time * 0.42);
    float full = 1.0 - smoothstep(crest - 0.62, crest, up);
    return half4(color * full, full);
}
"""
