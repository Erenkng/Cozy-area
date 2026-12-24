package com.eren.muzik.ui.player

import android.os.SystemClock
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.withFrameMillis
import com.eren.muzik.player.BeatMeter
import com.eren.muzik.ui.motion.Motion
import kotlin.math.pow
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
 * [beat] vuruşlarda sıvıyı kabartır ve ileri iter.
 */
@Composable
internal fun LiquidGround(colors: List<State<Color>>, clock: State<Float>, beat: BeatFlow, amount: () -> Float) {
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
                shader.setFloatUniform("time", clock.value + beat.push.floatValue)
                shader.setFloatUniform("pulse", beat.pulse.floatValue)
                colors.forEachIndexed { i, color -> shader.setColorUniform("c$i", color.value.toArgb()) }
                drawRect(brush)
            },
    )
}

/** Vuruşun o anki kabarması ve o ana dek ittiği toplam yol. */
@Stable
internal class BeatFlow {
    val pulse = mutableFloatStateOf(0f)
    val push = mutableFloatStateOf(0f)
}

/** [percent] hassasiyet. Yalnız [running] iken ses ölçülür. */
@Composable
internal fun rememberBeatFlow(meter: BeatMeter, percent: Int, running: Boolean): BeatFlow {
    val flow = remember { BeatFlow() }
    val on = running && percent > 0 && Motion.enabled
    DisposableEffect(on) {
        meter.active = on
        onDispose { meter.active = false }
    }
    LaunchedEffect(on, percent) {
        // Kulak gibi: az yüzde de fark edilsin, çoğu patlamasın.
        val strength = (percent / 100f).pow(0.6f)
        var last = withFrameMillis { it }
        while (on || flow.pulse.floatValue > 0.002f) withFrameMillis { now ->
            val dt = (now - last).coerceAtMost(50) / 1000f
            last = now
            val target = if (on) meter.pulse(SystemClock.elapsedRealtime()) * strength else 0f
            val ease = if (target > flow.pulse.floatValue) 0.55f else 0.16f
            flow.pulse.floatValue += (target - flow.pulse.floatValue) * ease
            flow.push.floatValue += flow.pulse.floatValue * dt * 7f
        }
    }
    return flow
}

private const val SHRINK = 8

private const val LIQUID_GROUND = """
uniform float2 size;
uniform float time;
uniform float pulse;
layout(color) uniform half4 c0;
layout(color) uniform half4 c1;
layout(color) uniform half4 c2;
layout(color) uniform half4 c3;

half4 main(float2 at) {
    // Vuruşta ortadan dışa kabarır.
    float2 middle = float2(0.5, 0.45 * size.y / size.x);
    float2 p = middle * 1.5 + (at / size.x - middle) * (1.5 - 0.34 * pulse);
    float t = time * 0.16;
    // Üç kez kendi üstüne bükülür; sıvı gibi kıvrılır.
    p += 0.55 * float2(sin(p.y * 1.7 + t), cos(p.x * 1.5 - t * 0.8));
    p += 0.32 * float2(sin(p.y * 2.9 - t * 1.3 + 1.0), cos(p.x * 2.6 + t * 1.1));
    p += 0.18 * float2(sin(p.y * 4.7 + t * 1.6), cos(p.x * 4.3 - t * 1.4 + 2.0));
    float a = smoothstep(0.08, 0.92, 0.5 + 0.5 * sin(p.x * 1.9 + t * 0.7));
    float b = smoothstep(0.08, 0.92, 0.5 + 0.5 * cos(p.y * 1.4 - t * 0.5));
    half3 color = mix(mix(c0.rgb, c1.rgb, half(a)), mix(c2.rgb, c3.rgb, half(a)), half(b));
    // Renk kapağınkiyle aynı kalsın diye ışık az oynar.
    float light = 0.90 + 0.09 * sin(p.x * 1.3 - p.y * 1.7 + t) + 0.12 * pulse;
    return half4(color * half(light), 1.0);
}
"""
