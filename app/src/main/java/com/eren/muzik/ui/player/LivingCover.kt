package com.eren.muzik.ui.player

import com.eren.muzik.ui.components.LocalDepth
import kotlinx.coroutines.delay
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.eren.muzik.ui.motion.Motion
import kotlin.math.cos
import kotlin.math.sin

/**
 * Çalarken işleyen saat, saniye. Durunca donar, yeniden çalınca kaldığı yerden sürer ki kapak sıçramasın. [restMs] iki
 * adım arasındaki bekleme: ağır akan küçük yüzey ekranın her karesinde yeniden çizilmesin.
 */
@Composable
internal fun rememberCoverClock(running: Boolean, restMs: Long = 0): State<Float> {
    val seconds = remember { mutableFloatStateOf(0f) }
    val depth = LocalDepth.current
    LaunchedEffect(running) {
        if (!running || !Motion.enabled) return@LaunchedEffect
        var last = withFrameMillis { it }
        while (true) {
            if (depth.open > 0) {
                depth.clear()
                last = withFrameMillis { it }
            }
            withFrameMillis { now ->
                seconds.floatValue += (now - last) / 1000f
                last = now
            }
            if (restMs > 0) delay(restMs)
        }
    }
    return seconds
}

/** Kapağın canlanma payı: çalınca yavaşça uyanır, durunca yavaşça durulur. */
@Composable
internal fun rememberLife(alive: Boolean): State<Float> =
    animateFloatAsState(if (alive && Motion.enabled) 1f else 0f, tween(1_600), label = "canlı kapak")

/**
 * Canlı kapak: resim suya bakıyormuş gibi çok hafif dalgalanır, yavaşça yaklaşıp uzaklaşır, üstünden arada ince bir
 * ışık geçer. Yüzler ve yazılar bozulmayacak kadar az. [life] 0 iken hiçbir etkisi yoktur.
 */
@Composable
internal fun Modifier.livingCover(clock: State<Float>, life: State<Float>): Modifier {
    val shader = remember { RuntimeShader(WATER) }
    return graphicsLayer {
        val amount = life.value
        if (amount <= 0.01f) return@graphicsLayer
        val time = clock.value
        val breath = 1f + amount * (0.035f + 0.02f * sin(time * 0.32f))
        scaleX = breath
        scaleY = breath
        translationX = amount * 5.dp.toPx() * sin(time * 0.21f)
        translationY = amount * 4.dp.toPx() * cos(time * 0.17f)
        shader.setFloatUniform("size", size.width, size.height)
        shader.setFloatUniform("time", time)
        shader.setFloatUniform("reach", 2.4f * density * amount)
        shader.setFloatUniform("shine", 0.08f * amount)
        renderEffect = RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
        clip = true
    }
}

/** Bulanık zemin yavaşça döner; renkler akıyormuş gibi görünür. */
internal fun Modifier.driftingAmbient(clock: State<Float>, life: State<Float>): Modifier = graphicsLayer {
    val amount = life.value
    if (amount <= 0.01f) return@graphicsLayer
    val time = clock.value
    // Dönerken köşeler boş kalmasın.
    val scale = 1f + 0.75f * amount
    scaleX = scale
    scaleY = scale
    rotationZ = amount * 24f * sin(time * 0.13f)
    translationX = amount * size.width * 0.08f * sin(time * 0.19f)
}

private const val WATER = """
uniform shader content;
uniform float2 size;
uniform float time;
uniform float reach;
uniform float shine;

half4 main(float2 at) {
    float2 uv = at / size;
    float2 push = float2(
        sin(uv.y * 5.1 + time * 0.62) + 0.5 * sin(uv.y * 9.7 - time * 0.41 + uv.x * 3.0),
        cos(uv.x * 4.3 - time * 0.53) + 0.5 * cos(uv.x * 8.9 + time * 0.37 + uv.y * 2.0));
    // Kenarlar sabit kalsın; boşluk görünmesin.
    float2 hold = smoothstep(float2(0.0), float2(0.12), uv) * smoothstep(float2(0.0), float2(0.12), 1.0 - uv);
    half4 color = content.eval(clamp(at + push * reach * 0.66 * hold.x * hold.y, float2(0.5), size - 0.5));
    // On iki saniyede bir geçen eğik ışık.
    float sweep = fract(time / 12.0) * 2.6 - 0.6;
    float away = (uv.x + uv.y * 0.45 - sweep) * 5.0;
    float band = exp(-away * away);
    return color + half4(half3(half(band * shine)), 0.0) * color.a;
}
"""
