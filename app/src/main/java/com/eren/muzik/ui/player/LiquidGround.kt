package com.eren.muzik.ui.player

import android.graphics.RuntimeShader
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints

/**
 * Sözlerin arkasında kapağın renkleri: birbirinin içine ağır ağır akan sıvı. Sekizde bir boyda çizilip büyütülür;
 * geçişler zaten yumuşak olduğu için fark edilmez, ekran kartının işi 64'te bire iner. [clock] durunca o da durur.
 */
@Composable
internal fun LiquidGround(colors: List<State<Color>>, clock: State<Float>, amount: () -> Float) {
    val shader = remember { RuntimeShader(LIQUID_GROUND) }
    val brush = remember(shader) { ShaderBrush(shader) }
    Spacer(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = amount() }
            .layout { measurable, limits ->
                val small = measurable.measure(Constraints.fixed(limits.maxWidth / SHRINK + 1, limits.maxHeight / SHRINK + 1))
                layout(limits.maxWidth, limits.maxHeight) {
                    small.placeWithLayer(0, 0) {
                        scaleX = SHRINK.toFloat()
                        scaleY = SHRINK.toFloat()
                        transformOrigin = TransformOrigin(0f, 0f)
                    }
                }
            }
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawBehind {
                shader.setFloatUniform("size", size.width, size.height)
                shader.setFloatUniform("time", clock.value)
                colors.forEachIndexed { i, color -> shader.setColorUniform("c$i", color.value.toArgb()) }
                drawRect(brush)
            },
    )
}

private const val SHRINK = 8

private const val LIQUID_GROUND = """
uniform float2 size;
uniform float time;
layout(color) uniform half4 c0;
layout(color) uniform half4 c1;
layout(color) uniform half4 c2;
layout(color) uniform half4 c3;

half4 main(float2 at) {
    float2 p = at / size.x * 1.5;
    float t = time * 0.16;
    // Üç kez kendi üstüne bükülür; sıvı gibi kıvrılır.
    p += 0.55 * float2(sin(p.y * 1.7 + t), cos(p.x * 1.5 - t * 0.8));
    p += 0.32 * float2(sin(p.y * 2.9 - t * 1.3 + 1.0), cos(p.x * 2.6 + t * 1.1));
    p += 0.18 * float2(sin(p.y * 4.7 + t * 1.6), cos(p.x * 4.3 - t * 1.4 + 2.0));
    float a = smoothstep(0.08, 0.92, 0.5 + 0.5 * sin(p.x * 1.9 + t * 0.7));
    float b = smoothstep(0.08, 0.92, 0.5 + 0.5 * cos(p.y * 1.4 - t * 0.5));
    half3 color = mix(mix(c0.rgb, c1.rgb, half(a)), mix(c2.rgb, c3.rgb, half(a)), half(b));
    float light = 0.52 + 0.16 * sin(p.x * 1.3 - p.y * 1.7 + t);
    return half4(color * half(light), 1.0);
}
"""
