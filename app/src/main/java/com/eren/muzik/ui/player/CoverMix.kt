package com.eren.muzik.ui.player

import androidx.compose.ui.graphics.BlendMode
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.CubicBezierEasing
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

    /** Kapağı parmak tutuyor; şarkı sonu karışması araya girmez. */
    internal var grabbed by mutableStateOf(false)

    /** Beliren kapağın resmi yüklendi. */
    var ready by mutableStateOf(false)

    /** Şeritteki kapaklardan resmi çizilmeye hazır olanlar, sıra öğesinin kimliğiyle. */
    internal val landed = mutableStateMapOf<Long, Unit>()

    internal fun follow(target: Int, value: Float) {
        if (page != target) ready = false
        page = target
        amount = value
    }

    fun clear() {
        page = -1
        amount = 0f
    }

    /**
     * Kaldığı yerden tamamlar; [onCovered] beliren kapak her yeri kaplayınca şeridi oraya götürür. [itemId] beliren
     * öğe: üstteki, şeritteki aynı kapağın resmi çizilmeden kaldırılmaz.
     */
    internal suspend fun finish(target: Int, itemId: Long, onCovered: suspend () -> Unit) {
        if (page != target) follow(target, 0f)
        // Resim gelmeden başlarsa geçişin yarısı boş kapakla geçer.
        withTimeoutOrNull(READY_MS) { snapshotFlow { ready }.first { it } }
        run(1f, lerp(FULL_MS, 520f, amount), Ease)
        onCovered()
        withTimeoutOrNull(LAND_MS) { snapshotFlow { itemId in landed }.first { it } }
        // Alttaki sayfa çizilsin, sonra kaldır; arada boş kare görünmez.
        repeat(2) { withFrameMillis {} }
        clear()
    }

    /** Art arda atlanınca yarım kalan karışma: yakın olan uca hızla gider, sıçramaz. Tamamlandıysa true. */
    internal suspend fun hurry(): Boolean {
        val forward = amount > 0.45f
        run(if (forward) 1f else 0f, 190f, FastOutSlowInEasing)
        return forward
    }

    private suspend fun run(to: Float, length: Float, easing: Easing) {
        val start = amount
        var passed = 0f
        var last = withFrameMillis { it }
        while (passed < length) withFrameMillis { now ->
            // Yeni şarkı kurulurken bir kare gecikirse hareket atlamaz, kaldığı yerden sürer.
            passed += (now - last).coerceAtMost(MAX_STEP_MS)
            last = now
            amount = lerp(start, to, easing.transform((passed / length).coerceIn(0f, 1f)))
        }
    }

    private companion object {
        const val FULL_MS = 1_750f

        /** Hızı bütün yola yayılır; kapağın çoğu birkaç karede değişip gerisi boş geçmesin. */
        val Ease = CubicBezierEasing(0.33f, 0.06f, 0.6f, 0.96f)
    }
}

/** Şarkı biterken karışmayı başlatır. [nextId] sıradaki öğenin kimliği. [next] yoksa ya da [allowed] değilse hiçbir şey yapmaz. */
@Composable
internal fun FollowSongEnd(mix: CoverMix, next: Int, nextId: Long?, durationMs: Long, isPlaying: Boolean, allowed: Boolean, liveMs: () -> Long) {
    val live by rememberUpdatedState(liveMs)
    // Sesler karışıyorsa kapak da onlarla birlikte, şarkı değişene dek karışır.
    val mixing = LocalMixing.current
    LaunchedEffect(next, nextId, durationMs, isPlaying, allowed) {
        if (!allowed || next < 0 || durationMs < MIX_MS * 4 || !Motion.enabled) {
            if (mix.page == next) mix.clear()
            return@LaunchedEffect
        }
        while (true) {
            if (mix.grabbed) snapshotFlow { mix.grabbed }.first { !it }
            val left = durationMs - live()
            // Karışımın ortasında şarkı değişir; kalan yarısı yeni şarkının sıradakine geçişi değildir, onun kapağı görünmez.
            if (mixing.cover in 0f..1f && mixing.coming == nextId) {
                withFrameMillis { mixing.cover.coerceIn(0f, 1f).let { t -> mix.follow(next, t * t * (3 - 2 * t)) } }
            } else if (left < MIX_MS) {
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
private const val LAND_MS = 800L
private const val MAX_STEP_MS = 28L

/**
 * Karışan iki kapaktan biri. [coming] beliren, değilse giden. İkisi aynı dalgalı sınırı kullanır ve toplanarak çizilir
 * ([BlendMode.Plus]): sınırın bir yanında biri ne kadar açılıyorsa öteki o kadar kapanır. Üst üste konsaydı eriyen alt
 * kenarda giden kapak sonuna dek görünür, son karede birden yok olurdu. Büyüme de gölgelendiricinin içindedir ki sınır
 * ikisinde aynı yerde kalsın.
 */
@Composable
internal fun Modifier.mixes(coming: Boolean, amount: () -> Float): Modifier {
    val shader = remember { RuntimeShader(LIQUID) }
    return graphicsLayer {
        val t = amount()
        blendMode = BlendMode.Plus
        if (t <= 0f && !coming || t >= 1f && coming) {
            renderEffect = null
            return@graphicsLayer
        }
        shader.setFloatUniform("size", size.width, size.height)
        shader.setFloatUniform("t", t)
        shader.setFloatUniform("wave", 46.dp.toPx())
        shader.setFloatUniform("side", if (coming) 1f else 0f)
        shader.setFloatUniform("zoom", if (coming) lerp(1.10f, 1f, t) else lerp(1f, 1.06f, t))
        renderEffect = RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
    }
}

private const val LIQUID = """
uniform shader content;
uniform float2 size;
uniform float t;
uniform float wave;
uniform float side;
uniform float zoom;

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
    // Alanın değerleri 0,2 ile 0,78 arasında toplanır; sınır oradan geçer ki başta ve sonda bekleme olmasın.
    field = clamp((field - 0.20) / 0.58, 0.0, 1.0);
    float edge = t * 1.44 - 0.22;
    float open = 1.0 - smoothstep(edge - 0.22, edge + 0.22, field);
    float bend = open * (1.0 - open) * 4.0;
    float mine = mix(1.0 - open, open, side);
    float2 push = float2(noise(uv * 5.0 + 9.0) - 0.5, n - 0.5) * wave * (1.0 - mine);
    float2 from = (at - size * 0.5) / zoom + size * 0.5 + push * bend;
    half4 color = content.eval(clamp(from, float2(0.5), size - 0.5));
    // Sınırda ince bir ışık.
    return color * half(mine) + half4(half3(0.05 * bend * side), 0.0) * color.a;
}
"""
