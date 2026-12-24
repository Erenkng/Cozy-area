package com.eren.muzik.ui.player

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.motion.lerp
import com.eren.muzik.ui.motion.segment
import kotlinx.coroutines.delay

/**
 * İki kapağın birbirine karışması. [page] beliren kapak, -1 ise karışma yok; [amount] 0-1. Şarkının son saniyelerinde
 * konumla birlikte ilerler: durdurunca durur, geri sarınca geri gider. Düğmeyle geçince kısa bir animasyonla biter.
 */
@Stable
class CoverMix {
    var page by mutableIntStateOf(-1)
        private set
    var amount by mutableFloatStateOf(0f)
        private set

    /** Beliren kapağın resmi yüklendi. */
    var ready by mutableStateOf(false)

    internal fun follow(target: Int, value: Float) {
        if (page != target) ready = false
        page = target
        amount = value
    }

    fun clear() {
        page = -1
        amount = 0f
    }

    /** Kaldığı yerden tamamlar; [onCovered] beliren kapak her yeri kaplayınca. */
    internal suspend fun finish(target: Int, onCovered: suspend () -> Unit) {
        if (page != target) follow(target, 0f)
        // Resim gelmeden başlarsa geçişin yarısı boş kapakla geçer.
        withTimeoutOrNull(READY_MS) { snapshotFlow { ready }.first { it } }
        val start = amount
        val length = lerp(1_250f, 420f, start)
        var passed = 0f
        var last = withFrameMillis { it }
        while (passed < length) withFrameMillis { now ->
            // Yeni şarkı kurulurken bir kare gecikirse hareket atlamaz, kaldığı yerden sürer.
            passed += (now - last).coerceAtMost(MAX_STEP_MS)
            last = now
            amount = lerp(start, 1f, FastOutSlowInEasing.transform((passed / length).coerceIn(0f, 1f)))
        }
        onCovered()
        // Alttaki sayfa çizilsin, sonra kaldır; arada boş kare görünmez.
        repeat(2) { withFrameMillis {} }
        clear()
    }
}

/** Şarkı biterken karışmayı başlatır. [next] yoksa ya da [allowed] değilse hiçbir şey yapmaz. */
@Composable
internal fun FollowSongEnd(mix: CoverMix, next: Int, durationMs: Long, isPlaying: Boolean, allowed: Boolean, liveMs: () -> Long) {
    val live by rememberUpdatedState(liveMs)
    LaunchedEffect(next, durationMs, isPlaying, allowed) {
        if (!allowed || next < 0 || durationMs < MIX_MS * 4 || !Motion.enabled) {
            if (mix.page == next) mix.clear()
            return@LaunchedEffect
        }
        while (true) {
            val left = durationMs - live()
            if (left < MIX_MS) {
                withFrameMillis {
                    val t = 1f - ((durationMs - live()).toFloat() / MIX_MS).coerceIn(0f, 1f)
                    if (t > 0f) mix.follow(next, t * t * (3 - 2 * t))
                }
            } else {
                // Geri sarıldı.
                if (mix.page == next) mix.clear()
                delay(minOf(left - MIX_MS, 400L).coerceAtLeast(16))
            }
            if (!isPlaying) return@LaunchedEffect
        }
    }
}

private const val MIX_MS = 5_500L
private const val READY_MS = 350L
private const val MAX_STEP_MS = 28L

/**
 * Beliren kapak: sınırı düz değil, dalgalı bir sıvı gibi ilerler; sınıra yakın yerler kırılarak akar. Gidenin üstünde
 * çizilir.
 */
@Composable
internal fun Modifier.liquidReveal(amount: () -> Float): Modifier {
    val shader = remember { RuntimeShader(LIQUID) }
    return graphicsLayer {
        val t = amount()
        val scale = lerp(1.14f, 1f, segment(t, 0f, 1f))
        scaleX = scale
        scaleY = scale
        if (t >= 1f) {
            renderEffect = null
        } else {
            shader.setFloatUniform("size", size.width, size.height)
            shader.setFloatUniform("t", t)
            shader.setFloatUniform("wave", 46.dp.toPx())
            renderEffect = RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
        }
    }
}

/** Giden kapak hafifçe büyüyüp geride kalır. */
internal fun Modifier.sinkBehind(amount: () -> Float): Modifier = graphicsLayer {
    val t = amount()
    val scale = lerp(1f, 1.07f, t)
    scaleX = scale
    scaleY = scale
}

private const val LIQUID = """
uniform shader content;
uniform float2 size;
uniform float t;
uniform float wave;

float hash(float2 p) { return fract(sin(dot(p, float2(127.1, 311.7))) * 43758.5453); }
float noise(float2 p) {
    float2 i = floor(p);
    float2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + float2(1, 0)), f.x), mix(hash(i + float2(0, 1)), hash(i + float2(1, 1)), f.x), f.y);
}
half4 main(float2 at) {
    float2 uv = at / size;
    float n = noise(uv * 3.2 + float2(t * 0.9, -t * 0.6)) * 0.65 + noise(uv * 7.5 - t) * 0.35;
    // Sağ alttan sol üste ilerler.
    float front = (1.0 - uv.x) * 0.38 + (1.0 - uv.y) * 0.62;
    float field = front * 0.62 + n * 0.38;
    float edge = t * 1.34 - 0.17;
    float open = 1.0 - smoothstep(edge - 0.17, edge + 0.17, field);
    float bend = open * (1.0 - open) * 4.0;
    float2 push = float2(noise(uv * 5.0 + 9.0) - 0.5, n - 0.5) * wave * (1.0 - open);
    half4 color = content.eval(clamp(at + push * bend, float2(0.5), size - 0.5));
    // Sınırda ince bir ışık.
    return color * half(open) + half4(half3(0.10 * bend * open), 0.0) * color.a;
}
"""
