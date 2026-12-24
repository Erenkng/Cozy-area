package com.eren.muzik.ui.player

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
import com.eren.muzik.ui.components.LocalCovers
import com.eren.muzik.ui.theme.ReadableColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

/** Kapağın dört köşesinden birer renk. Hepsi, üstünde beyaz yazı okunacak koyuluktadır. */
object MeshColors {
    fun of(pixels: IntArray, width: Int, height: Int): List<Int> = List(4) { corner ->
        val left = if (corner % 2 == 0) 0 else width / 2
        val top = if (corner < 2) 0 else height / 2
        var red = 0.0
        var green = 0.0
        var blue = 0.0
        var total = 0.0
        for (y in top until top + height / 2) for (x in left until left + width / 2) {
            val color = pixels[y * width + x]
            val r = color shr 16 and 0xFF
            val g = color shr 8 and 0xFF
            val b = color and 0xFF
            val high = max(r, max(g, b))
            // Canlı renkler ağır basar; düz ortalama çamur rengi verir.
            val vivid = if (high == 0) 0.0 else (high - min(r, min(g, b))).toDouble() / high * high / 255
            val weight = 0.02 + vivid * vivid
            red += r * weight
            green += g * weight
            blue += b * weight
            total += weight
        }
        fun channel(sum: Double) = (sum / total).toInt().coerceIn(0, 255)
        ReadableColor.background((0xFF shl 24) or (channel(red) shl 16) or (channel(green) shl 8) or channel(blue))
    }
}

/** Çalan kapağın ağ renkleri; şarkı değişince birbirine akar. */
@Composable
internal fun rememberMeshColors(coverKey: String?, coverColor: Int?): List<State<Color>> {
    val covers = LocalCovers.current
    val plain = remember(coverColor) { List(4) { ReadableColor.background(coverColor ?: 0xFF5B6B9A.toInt()) } }
    val colors by produceState(plain, coverKey, plain) {
        value = (if (coverKey == null) null else withContext(Dispatchers.IO) { read(covers.small(coverKey).path) }) ?: plain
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

private const val MESH = """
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
    half3 color = half3((c0.rgb * w0 + c1.rgb * w1 + c2.rgb * w2 + c3.rgb * w3) / (w0 + w1 + w2 + w3));
    float up = 1.0 - p.y / size.y;
    float crest = 0.82 + 0.09 * sin(uv.x * 4.2 + time * 0.55) + 0.05 * sin(uv.x * 9.0 - time * 0.42);
    float full = 1.0 - smoothstep(crest - 0.62, crest, up);
    return half4(color * full, full);
}
"""
