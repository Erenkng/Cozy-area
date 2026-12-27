package com.eren.muzik.ui.dj

import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.draw.drawWithContent
import android.graphics.RuntimeShader
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.eren.muzik.ui.components.SPARK
import com.eren.muzik.ui.motion.Motion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * DJ çalışırken ekran olduğu gibi durur; kenarlarında şarkının renginde bir ışık dolaşır, alttan ağır bir ışıma yükselir.
 * Arama uzarsa ışık yavaşça sakinleşir. Yenisi bulununca kenardaki ışık ortadan yumuşak bir dalga olarak yayılır. Söze
 * girerken aynısının hafifi olur.
 *
 * [shown] sahne ekranda mı; değilse hiçbir şey oynamaz. [color] ve [other] çalan şarkının renkleri. [onHit] titreşim ister.
 */
@Composable
fun Modifier.djGlow(working: Boolean, talking: Boolean, shown: Boolean, color: Color, other: Color, center: Float = 0.38f, onHit: (strong: Boolean) -> Unit = {}): Modifier {
    if (!Motion.enabled) return this
    val hold = remember { Animatable(0f) }
    val go = remember { Animatable(1f) }
    var power by remember { mutableFloatStateOf(1f) }
    var before by remember { mutableStateOf(color) }
    var time by remember { mutableFloatStateOf(0f) }
    var since by remember { mutableFloatStateOf(0f) }
    var released by remember { mutableFloatStateOf(-20f) }
    val now by rememberUpdatedState(color)
    val beside by rememberUpdatedState(other)
    val hit by rememberUpdatedState(onHit)

    suspend fun release(strength: Float) = kotlinx.coroutines.coroutineScope {
        power = strength
        released = time
        hit(strength > 0.8f)
        launch { hold.animateTo(0f, tween(900, easing = FastOutSlowInEasing)) }
        go.snapTo(0f)
        go.animateTo(1f, tween(if (strength > 0.8f) 2_400 else 1_900, easing = LinearEasing))
    }
    LaunchedEffect(working, shown) {
        if (working && shown) {
            before = now
            since = time
            hit(false)
            hold.animateTo(1f, tween(700, easing = FastOutSlowInEasing))
        } else if (hold.value > 0.02f && power != 0.5f || hold.value > 0.6f) {
            // Çok çabuk bulunduysa da ışık bir an görülsün.
            if (shown && hold.value < 0.7f) hold.animateTo(0.7f, tween(((0.7f - hold.value) * 500).toInt(), easing = FastOutSlowInEasing))
            release(if (shown) 1f else 0f)
        }
    }
    LaunchedEffect(talking) {
        // Değiştirmenin dalgası yeni geçtiyse söz onun içindedir.
        if (!talking || !shown || working || time - released < 7f) return@LaunchedEffect
        before = now
        since = time
        power = 0.5f
        hold.animateTo(0.55f, tween(500, easing = FastOutSlowInEasing))
        release(0.5f)
    }
    val moving = working || hold.isRunning || go.isRunning || talking
    LaunchedEffect(moving) {
        var last = withFrameMillis { it }
        while (moving) withFrameMillis { time += (it - last).coerceIn(0, 50) / 1_000f; last = it }
    }
    val shader = remember { RuntimeShader(GLOW_ROUND) }
    return drawWithContent {
        drawContent()
        val held = hold.value
        val t = go.value
        if (t >= 1f && held < 0.002f || size.width < 1f) return@drawWithContent
        // Uzun aramada göz yormasın.
        val calm = 1f - 0.45f * ((time - since - 3f) / 5f).coerceIn(0f, 1f)
        shader.setFloatUniform("size", size.width, size.height)
        shader.setFloatUniform("center", size.width * 0.5f, size.height * center)
        shader.setFloatUniform("hold", held * calm)
        shader.setFloatUniform("go", if (t >= 1f) 0f else t)
        shader.setFloatUniform("power", if (t >= 1f) 0f else power)
        shader.setFloatUniform("time", time)
        shader.setFloatUniform("dp", 1.dp.toPx())
        shader.setColorUniform("a", before.toArgb())
        shader.setColorUniform("b", now.toArgb())
        shader.setColorUniform("c", beside.toArgb())
        drawRect(ShaderBrush(shader), blendMode = BlendMode.Screen)
    }
}

/** Yalnız ışık üretir, ekranın üstüne eklenir: altındaki sayfa ne döner ne bükülür. */
internal const val GLOW_ROUND = SPARK + """
uniform float2 size;
uniform float2 center;
uniform float hold;
uniform float go;
uniform float power;
uniform float time;
uniform float dp;
layout(color) uniform half4 a;
layout(color) uniform half4 b;
layout(color) uniform half4 c;

half4 main(float2 at) {
    // Ekranın yuvarlak köşeli kenarına uzaklık, içeride artı.
    float round1 = 30.0 * dp;
    float2 box = abs(at - size * 0.5) - size * 0.5 + round1;
    float inside = max(round1 - length(max(box, 0.0)) - min(max(box.x, box.y), 0.0), 0.0);
    float2 way = (at - size * 0.5) / size;
    float g = atan(way.y, way.x);

    // Kenarda ağır ağır dolaşan, yer yer kalınlaşan ışık.
    float swell = 0.5 + 0.28 * sin(g * 2.0 - time * 1.1) + 0.22 * sin(g * 3.0 + time * 0.8 + 1.3);
    float line = exp(-inside / (4.5 * dp)) * (0.35 + 0.65 * swell);
    float halo = exp(-inside / (mix(16.0, 46.0, swell) * dp)) * (0.30 + 0.50 * swell);
    // Alttan yükselen ışıma.
    float x = at.x / size.x;
    float high = (size.y - at.y) / size.y;
    float rise = 0.12 + 0.05 * sin(x * 5.0 + time * 0.9) + 0.035 * sin(x * 9.0 - time * 1.3);
    float dawn = exp(-high / rise) * 0.55;
    half3 paint = mix(a.rgb, mix(c.rgb, half3(1.0), 0.18), half(0.5 + 0.5 * sin(g * 2.0 + time * 0.7 + 1.5 * sin(x * 3.0 + time * 0.5))));
    half3 light = paint * half((halo * 0.62 + dawn) * hold) + mix(paint, half3(1.0), 0.32) * half(line * 0.70 * hold);
    float star = spark(at + float2(0.0, time * 26.0 * dp), 46.0 * dp, 1.5 * dp, time * 1.5);
    light += half3(half(star * clamp(dawn * 1.6 + halo * 0.5, 0.0, 1.0) * 0.55 * hold));

    // Bulununca ortadan yeni şarkının renginde yumuşak bir dalga.
    float wide = min(size.x, size.y);
    float r = length(at - center);
    float reach = length(size) * 0.85;
    float front = (1.0 - pow(1.0 - go, 2.0)) * reach;
    float live = smoothstep(0.0, 0.10, go) * (1.0 - smoothstep(0.45, 1.0, go)) * power;
    float u = (r - front) / (wide * mix(0.22, 0.55, go));
    float veil = exp(-u * u * 2.0) * live;
    float bloom = power * smoothstep(0.0, 0.08, go) * (1.0 - smoothstep(0.08, 0.42, go)) * exp(-r / wide * 2.8);
    light += mix(b.rgb, a.rgb, half(smoothstep(-0.5, 0.7, u))) * half(veil * 0.42) + mix(b.rgb, half3(1.0), 0.35) * half(bloom * 0.45);
    light += half3(half(spark(at - (at - center) * go * 0.12, 38.0 * dp, 1.5 * dp, time * 2.0) * veil * 0.7));
    return half4(clamp(light + half3(half((chance(at) - 0.5) / 160.0)) * half(step(0.01, hold + live)), half3(0.0), half3(1.0)), 1.0);
}
"""
