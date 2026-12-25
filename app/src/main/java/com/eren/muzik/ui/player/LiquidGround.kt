package com.eren.muzik.ui.player

import com.eren.muzik.ui.components.LocalDepth
import kotlinx.coroutines.delay
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import kotlin.math.cbrt
import com.eren.muzik.ui.components.SHADE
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
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout

/**
 * Sözlerin arkasında kapağın renkleri: birbirinin içine ağır ağır akan sıvı. Ekranın kendi çözünürlüğünde çizilir:
 * küçük çizilip büyütülünce koyu renklerde 8 bitlik basamaklar iri kareler gibi görünüyordu. İşi hafif tutan, renklerin
 * her pikselde değil karede bir kez çevrilmesidir ([eye]). [clock] durunca o da durur. [beat] vuruşlarda sıvıyı kabartır
 * ve ileri iter.
 */
@Composable
internal fun LiquidGround(colors: List<State<Color>>, clock: State<Float>, beat: BeatFlow, amount: () -> Float) {
    val liquid = remember { Liquid() }
    Spacer(Modifier.fillMaxSize().graphicsLayer { alpha = amount() }.drawBehind { liquid.draw(this, Rect(0f, 0f, size.width, size.height), 0f, colors, clock.value, beat) })
}

/** Akan sıvının kendisi: istenen yere, istenen köşeyle çizilir. Mini oynatıcının zemini de budur. */
@Stable
internal class Liquid {
    private val shader = RuntimeShader(LIQUID_GROUND)
    private val brush = ShaderBrush(shader)

    fun draw(scope: DrawScope, at: Rect, corner: Float, colors: List<State<Color>>, time: Float, beat: BeatFlow, alpha: Float = 1f) = with(scope) {
        if (at.width < 1f || at.height < 1f) return@with
        shader.setFloatUniform("size", at.width, at.height)
        shader.setFloatUniform("time", time + beat.push.floatValue)
        shader.setFloatUniform("pulse", beat.pulse.floatValue)
        colors.forEachIndexed { i, color -> eye(color.value).let { shader.setFloatUniform("c$i", it[0], it[1], it[2]) } }
        translate(at.left, at.top) { drawRoundRect(brush, size = at.size, cornerRadius = CornerRadius(corner), alpha = alpha) }
    }
}

/** Vuruşun o anki kabarması ve o ana dek ittiği toplam yol. */
@Stable
internal class BeatFlow {
    val pulse = mutableFloatStateOf(0f)
    val push = mutableFloatStateOf(0f)
}

/** [percent] hassasiyet. Yalnız [running] iken ses ölçülür. */
@Composable
internal fun rememberBeatFlow(meter: BeatMeter, percent: Int, running: Boolean, restMs: Long = 0): BeatFlow {
    val flow = remember { BeatFlow() }
    val depth = LocalDepth.current
    val on = running && percent > 0 && Motion.enabled
    DisposableEffect(on) {
        if (on) meter.use()
        onDispose { if (on) meter.release() }
    }
    LaunchedEffect(on, percent) {
        // Kulak gibi: az yüzde de fark edilsin, çoğu patlamasın.
        val strength = (percent / 100f).pow(0.6f)
        var last = withFrameMillis { it }
        while (on || flow.pulse.floatValue > 0.002f) depth.clear().also { withFrameMillis { now ->
            val steps = if (restMs > 0) 2 else 1
            val dt = (now - last).coerceAtMost(50) / 1000f
            last = now
            val target = if (on) meter.pulse(SystemClock.elapsedRealtime()) * strength else 0f
            val ease = if (target > flow.pulse.floatValue) 0.55f else 0.16f
            repeat(steps) { flow.pulse.floatValue += (target - flow.pulse.floatValue) * ease }
            flow.push.floatValue += flow.pulse.floatValue * dt * 7f
        } }.also { if (restMs > 0) delay(restMs) }
    }
    return flow
}

private const val LIQUID_GROUND = SHADE + """
uniform float2 size;
uniform float time;
uniform float pulse;
uniform float3 c0;
uniform float3 c1;
uniform float3 c2;
uniform float3 c3;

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
    half3 color = fromEye(mix(mix(c0, c1, a), mix(c2, c3, a), b));
    // Renk kapağınkiyle aynı kalsın diye ışık az oynar.
    float light = 0.90 + 0.09 * sin(p.x * 1.3 - p.y * 1.7 + t) + 0.12 * pulse;
    return half4(color * half(light) + half(grain(at)), 1.0);
}
"""

/** Gölgelendiricideki toEye'ın aynısı. */
internal fun eye(color: Color): FloatArray {
    val r = color.red * color.red
    val g = color.green * color.green
    val b = color.blue * color.blue
    return floatArrayOf(cbrt(0.4122f * r + 0.5363f * g + 0.0515f * b), cbrt(0.2119f * r + 0.6807f * g + 0.1074f * b), cbrt(0.0883f * r + 0.2817f * g + 0.63f * b))
}
