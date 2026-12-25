package com.eren.muzik.ui.dj

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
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
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.eren.muzik.ui.components.SPARK
import com.eren.muzik.ui.motion.Motion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * DJ'in eli plağa değer: "Havayı değiştir" denince bütün ekran bir plak gibi geriye sarılır ve DJ yenisini bulana dek
 * gergin durur; bulununca boşalır, iki şarkının renginde dalga yayılır. Söze girerken aynısının hafifi olur. Telefon
 * dokundurmanın akrabasıdır (çek, bırak, dalga) ama çekilme değil dönmedir ve ortadan doğar.
 *
 * [shown] sahne ekranda mı; değilse hiçbir şey oynamaz. [color] çalan şarkının rengi. [onHit] titreşim ister.
 */
@Composable
fun Modifier.djTurn(working: Boolean, talking: Boolean, shown: Boolean, color: Color, center: Float = 0.38f, onHit: (strong: Boolean) -> Unit = {}): Modifier {
    if (!Motion.enabled) return this
    val hold = remember { Animatable(0f) }
    val go = remember { Animatable(1f) }
    var power by remember { mutableFloatStateOf(1f) }
    var before by remember { mutableStateOf(color) }
    var time by remember { mutableFloatStateOf(0f) }
    var released by remember { mutableFloatStateOf(-20f) }
    val now by rememberUpdatedState(color)
    val hit by rememberUpdatedState(onHit)

    suspend fun release(strength: Float) = kotlinx.coroutines.coroutineScope {
        power = strength
        released = time
        hit(strength > 0.8f)
        // Yay gibi boşalır: biraz öteki yana da döner.
        launch { hold.animateTo(0f, spring(dampingRatio = 0.34f, stiffness = 95f)) }
        go.snapTo(0f)
        go.animateTo(1f, tween(if (strength > 0.8f) 3_100 else 2_300, easing = LinearEasing))
    }
    LaunchedEffect(working, shown) {
        if (working && shown) {
            before = now
            hit(false)
            hold.animateTo(1f, tween(620, easing = FastOutSlowInEasing))
        } else if (hold.value > 0.02f && power != 0.5f || hold.value > 0.6f) {
            // Çok çabuk bulunduysa da sarılma görülsün.
            if (shown && hold.value < 0.9f) hold.animateTo(1f, tween(((1 - hold.value) * 500).toInt(), easing = FastOutSlowInEasing))
            delay(90)
            release(1f)
        }
    }
    LaunchedEffect(talking) {
        // Değiştirmenin dalgası yeni geçtiyse söz onun içindedir.
        if (!talking || !shown || working || time - released < 7f) return@LaunchedEffect
        before = now
        power = 0.5f
        hold.animateTo(0.42f, tween(400, easing = FastOutSlowInEasing))
        release(0.5f)
    }
    val moving = working || hold.isRunning || go.isRunning || talking
    LaunchedEffect(moving) {
        var last = withFrameMillis { it }
        while (moving) withFrameMillis { time += (it - last).coerceIn(0, 50) / 1_000f; last = it }
    }
    val shader = remember { RuntimeShader(TURN) }
    return graphicsLayer {
        val pulled = hold.value
        val t = go.value
        renderEffect = if (t >= 1f && kotlin.math.abs(pulled) < 0.002f || size.width < 1f) null else {
            shader.setFloatUniform("size", size.width, size.height)
            shader.setFloatUniform("center", size.width * 0.5f, size.height * center)
            shader.setFloatUniform("hold", pulled)
            shader.setFloatUniform("go", if (t >= 1f) 0f else t)
            shader.setFloatUniform("power", if (t >= 1f) 0f else power)
            shader.setFloatUniform("time", time)
            shader.setFloatUniform("dp", 1.dp.toPx())
            shader.setColorUniform("a", before.toArgb())
            shader.setColorUniform("b", now.toArgb())
            RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
        }
    }
}

internal const val TURN = SPARK + """
uniform shader content;
uniform float2 size;
uniform float2 center;
uniform float hold;
uniform float go;
uniform float power;
uniform float time;
uniform float dp;
layout(color) uniform half4 a;
layout(color) uniform half4 b;

const float TAU = 6.2831853;

float2 spun(float2 d, float angle) { float c = cos(angle); float s = sin(angle); return float2(c * d.x - s * d.y, s * d.x + c * d.y); }

half4 main(float2 at) {
    float wide = min(size.x, size.y);
    float2 d = at - center;
    float r = length(d);
    float q = r / wide;
    float2 way = d / max(r, 1.0);
    float pull = clamp(hold, -1.0, 1.0);
    float near = exp(-q * q * 1.9);

    // Geriye sarılma: orta çok, kenar az döner; ince oluklar kendi başına kayar.
    float twist = -pull * 1.35 * near;
    twist += pull * 0.016 * sin(r / (9.0 * dp)) * near;
    // Gergin plak titrer.
    twist += max(pull, 0.0) * 0.012 * sin(time * 34.0 + q * 9.0) * near;
    float inward = 1.0 + 0.20 * pull * near;

    // Bırakılınca ortadan iki halka açılır.
    float reach = length(size) * 0.80;
    float one = (1.0 - pow(1.0 - go, 2.3)) * reach;
    float two = (1.0 - pow(1.0 - clamp(go - 0.10, 0.0, 1.0), 2.0)) * reach * 0.86;
    float live = smoothstep(0.0, 0.04, go) * (1.0 - smoothstep(0.50, 1.0, go)) * power;
    float u = (r - one) / (wide * mix(0.10, 0.40, go));
    float v = (r - two) / (wide * mix(0.05, 0.16, go));
    float first = exp(-u * u * 3.0) * live;
    float second = exp(-v * v * 3.0) * live * smoothstep(0.08, 0.18, go);
    float bend = (first * sin(clamp(u, -1.0, 1.0) * 3.14159) * 24.0 + second * sin(clamp(v, -1.0, 1.0) * 3.14159) * 10.0) * dp;
    // Halkanın geçtiği yer bir an döner.
    twist += (first * 0.16 - second * 0.08) * (1.0 - smoothstep(0.0, 1.4, q));

    float2 low = float2(0.5);
    float2 high = size - 0.5;
    float2 from = center + spun(d * inward, twist) - way * bend;
    // Renkler dönüş yönünde ayrılır.
    float split = 0.030 * abs(twist) + 0.0008 * abs(bend) / dp;
    half4 color = content.eval(clamp(from, low, high));
    color.r = content.eval(clamp(center + spun(d * inward, twist + split) - way * bend * 1.12, low, high)).r;
    color.b = content.eval(clamp(center + spun(d * inward, twist - split) - way * bend * 0.88, low, high)).b;

    // Gerilirken çevre kararır, göz ortaya gider.
    float strain = clamp(pull, 0.0, 1.0);
    color.rgb *= half(1.0 - 0.52 * strain * smoothstep(0.10, 0.95, q));

    half3 light = half3(0.0);
    // İki ışık kolu plağın çevresinde döner, arkalarında kuyruk bırakır.
    float g = atan(d.y, d.x);
    float ring = 0.335 + 0.018 * sin(g * 3.0 + time * 2.0);
    float band = (q - ring) / 0.020;
    float glow = (q - ring) / 0.105;
    // Kolun başı da yumuşak biter; yoksa keskin bir çizgi döner.
    float fa = fract((g - time * 5.2) / TAU);
    float fb = fract(fa + 0.5);
    float armA = pow(fa, 3.5) * (1.0 - smoothstep(0.945, 1.0, fa)) * 1.25;
    float armB = pow(fb, 3.5) * (1.0 - smoothstep(0.945, 1.0, fb)) * 1.25;
    float arc = exp(-band * band) + 0.42 * exp(-glow * glow);
    light += (a.rgb * half(armA) + b.rgb * half(armB)) * half(arc * strain * 1.15);
    light += half3(half(exp(-band * band * 2.2) * (armA * armA + armB * armB) * strain * 0.55));
    // Oluklarda gezen ince parıltı.
    float groove = pow(0.5 + 0.5 * sin(r / (3.2 * dp) - time * 7.0), 8.0) * exp(-pow((q - 0.22) * 6.0, 2.0) * 1.0);
    light += mix(a.rgb, b.rgb, half(0.5 + 0.5 * sin(g + time * 3.0))) * half(groove * strain * 0.34);

    // Boşalma anı: ortada patlayan ışık, sonra eski rengin arkasından gelen yenisi.
    float flash = power * smoothstep(0.0, 0.03, go) * (1.0 - smoothstep(0.03, 0.30, go)) * exp(-q * 3.6);
    half3 tint = mix(b.rgb, a.rgb, half(smoothstep(-0.7, 0.6, u)));
    float ridge = exp(-u * u * 32.0) * live;
    float tail = exp(min(u, 0.0) * 1.35) * step(u, 0.0) * live;
    light += tint * half(clamp(first * 0.42 + ridge * 0.62 + tail * 0.40 + second * 0.30, 0.0, 1.0));
    light += mix(b.rgb, half3(1.0), 0.45) * half(flash * 0.95) + half3(half(ridge * 0.34));
    float2 dust = spun(d, -twist * 0.6) + way * -go * 60.0 * dp;
    float shine = spark(dust, 34.0 * dp, 2.1 * dp, time * 2.4) + 0.7 * spark(dust + 90.0, 21.0 * dp, 1.1 * dp, time * 3.1);
    light += half3(half(shine * clamp(first + tail * 0.6 + strain * exp(-glow * glow * 0.5) * 0.7, 0.0, 1.0)));
    color.rgb = half3(1.0) - (half3(1.0) - color.rgb) * (half3(1.0) - clamp(light, half3(0.0), half3(1.0)));
    return color;
}
"""
