package com.eren.muzik.ui.player

import com.eren.muzik.ui.theme.Skin
import androidx.compose.foundation.background
import com.eren.muzik.ui.motion.Power
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import com.eren.muzik.ui.motion.coarse
import com.eren.muzik.ui.motion.Effects
import com.eren.muzik.ui.motion.flowFrame
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import kotlin.random.Random
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.ui.geometry.Offset
import androidx.compose.runtime.snapshotFlow
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Animatable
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
 * ve ileri iter. Şarkı değişince yeni renkler bir noktadan patlar, girdap gibi dönerek eskisini yutar ([LiquidShift]).
 */
@Composable
internal fun LiquidGround(colors: List<State<Color>>, /** Renklerin sahibi: patlama yalnız bu değişince olur. */ song: Any?, clock: State<Float>, beat: BeatFlow, amount: () -> Float) {
    if (Power.saver.black) return Spacer(Modifier.fillMaxSize().graphicsLayer { alpha = amount() }.background(Color.Black))
    // Düz görünüşte sıvı yoktur; altındaki düz renk görünür.
    if (Skin.flat) return
    val liquid = remember { Liquid() }
    val mixing = LocalMixing.current
    val shift = remember { LiquidShift(colors.map { it.value }) }
    val live by rememberUpdatedState(colors)
    // İlk açılışta ve aynı şarkıda kapağın renkleri sonradan okunur; o zaman geçiş oynamaz, renkler yerine oturur.
    var shown by remember { mutableStateOf(song) }
    val owner by rememberUpdatedState(song)
    LaunchedEffect(song) {
        if (song != shown) {
            // Yeni kapağın renkleri okunsun.
            delay(110)
            shown = song
            // Şarkılar karışıyorsa renkler de onlarla birlikte, ağır ağır karışır.
            shift.run(live.map { it.value }, if (!Motion.enabled || amount() < 0.05f) 0 else if (mixing.on) 5_600 else 2_900)
        }
    }
    LaunchedEffect(Unit) { snapshotFlow { if (shown == owner) live.map { it.value } else null }.collect { if (it != null) shift.recolor(it) } }
    Spacer(Modifier.fillMaxSize().graphicsLayer { alpha = amount() }.coarse(Effects.level.coarse).drawBehind { liquid.draw(this, Rect(0f, 0f, size.width, size.height), 0f, colors, clock.value, beat, shift = shift) })
}

/** Bir şarkının renklerinden ötekininkine geçiş. [go] 0-1; 1 iken hiçbir şey sürmüyordur. */
@Stable
internal class LiquidShift(first: List<Color>) {
    var before = first
        private set
    var now by mutableStateOf(first)
        private set
    private val move = Animatable(1f)
    val go: Float get() = move.value

    /** Patladığı yer; her şarkıda başka. */
    var from = Offset(0.5f, 0.5f)
        private set
    var way = 1f
        private set

    /** Süren geçiş kesilmez, vardığı renkler düzelir. */
    fun recolor(colors: List<Color>) { now = colors }

    suspend fun run(colors: List<Color>, duration: Int) {
        // Aynı albümün şarkısı: geçecek bir şey yok.
        if (colors == now) return
        // Önceki geçiş yarıdaysa kaldığı yerden değil, o an çoğunlukta olan renkten başlanır.
        before = if (go < 0.5f) before else now
        now = colors
        from = Offset(0.22f + 0.56f * Random.nextFloat(), 0.24f + 0.40f * Random.nextFloat())
        way = if (Random.nextBoolean()) 1f else -1f
        if (duration == 0) { move.snapTo(1f); return }
        move.snapTo(0f)
        move.animateTo(1f, tween(duration, easing = LinearEasing))
    }
}

/** Akan sıvının kendisi: istenen yere, istenen köşeyle çizilir. Mini oynatıcının zemini de budur. */
@Stable
internal class Liquid {
    private val shader = RuntimeShader(LIQUID_GROUND)

    fun draw(scope: DrawScope, at: Rect, corner: Float, colors: List<State<Color>>, time: Float, beat: BeatFlow, alpha: Float = 1f, shift: LiquidShift? = null, /** Sağa doğru eriyip altındaki cama bırakır. */ melts: Boolean = false) = with(scope) {
        if (at.width < 1f || at.height < 1f) return@with
        if (Skin.flat) return@with drawRoundRect(colors[0].value, at.topLeft, at.size, CornerRadius(corner), alpha = alpha)
        shader.setFloatUniform("size", at.width, at.height)
        shader.setFloatUniform("time", time + beat.push.floatValue)
        shader.setFloatUniform("pulse", beat.pulse.floatValue)
        val go = shift?.go ?: 1f
        shader.setFloatUniform("go", go)
        shader.setFloatUniform("melts", if (melts) 1f else 0f)
        shader.setFloatUniform("from", (shift?.from?.x ?: 0.5f), (shift?.from?.y ?: 0.5f) * at.height / at.width)
        shader.setFloatUniform("way", shift?.way ?: 1f)
        for (i in 0..3) {
            eye(shift?.now?.get(i) ?: colors[i].value).let { shader.setFloatUniform("c$i", it[0], it[1], it[2]) }
            eye(if (go < 1f) shift!!.before[i] else Color.Black).let { shader.setFloatUniform("o$i", it[0], it[1], it[2]) }
        }
        translate(at.left, at.top) { drawRoundRect(ShaderBrush(shader), size = at.size, cornerRadius = CornerRadius(corner), alpha = alpha) }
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
    val on = running && percent > 0 && Motion.enabled && Power.saver.beats
    DisposableEffect(on) {
        if (on) meter.use()
        onDispose { if (on) meter.release() }
    }
    LaunchedEffect(on, percent) {
        // Kulak gibi: az yüzde de fark edilsin, çoğu patlamasın.
        val strength = (percent / 100f).pow(0.6f)
        var last = withFrameMillis { it }
        while (on || flow.pulse.floatValue > 0.002f) depth.clear().also { flowFrame(restMs) { now ->
            // Adım seyrekleşince vuruş geç kalmasın: iki kareye bir adım yerine o kadar adım.
            val steps = ((now - last + 8) / 16).coerceIn(1, 4).toInt()
            val dt = (now - last).coerceAtMost(50) / 1000f
            last = now
            val target = if (on) meter.pulse(SystemClock.elapsedRealtime()) * strength else 0f
            val ease = if (target > flow.pulse.floatValue) 0.55f else 0.16f
            repeat(steps) { flow.pulse.floatValue += (target - flow.pulse.floatValue) * ease }
            flow.push.floatValue += flow.pulse.floatValue * dt * 7f
        } }
    }
    return flow
}

internal const val LIQUID_GROUND = SHADE + """
uniform float2 size;
uniform float time;
uniform float pulse;
uniform float3 c0;
uniform float3 c1;
uniform float3 c2;
uniform float3 c3;
uniform float3 o0;
uniform float3 o1;
uniform float3 o2;
uniform float3 o3;
uniform float go;
uniform float melts;
uniform float2 from;
uniform float way;

half4 main(float2 at) {
    // Şarkı değişimi: patlama noktasının çevresinde bütün sıvı burulur, sonra çözülür.
    float2 d = at / size.x - from;
    float r = length(d);
    float run = go < 1.0 ? go : 0.0;
    float storm = run <= 0.0 ? 0.0 : smoothstep(0.0, 0.16, run) * pow(1.0 - run, 1.35) * 1.55;
    if (storm > 0.001) {
        float spin = way * storm * (6.2 * exp(-r * 2.1) + 1.1 * exp(-r * 0.7));
        float cs = cos(spin);
        float sn = sin(spin);
        d = float2(cs * d.x - sn * d.y, sn * d.x + cs * d.y);
        // Şok halkaları sıvıyı dalgalandırır.
        float shock = r - run * 2.7;
        d *= 1.0 + 0.34 * storm * exp(-shock * shock * 30.0) * sin(shock * 26.0) - 0.16 * storm * exp(-r * 3.0);
        at = (d + from) * size.x;
    }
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
    float3 fresh = mix(mix(c0, c1, a), mix(c2, c3, a), b);
    float heat = 0.0;
    if (run > 0.0) {
        float3 old = mix(mix(o0, o1, a), mix(o2, o3, a), b);
        // Yeni rengin sınırı düz bir daire değil, sıvının kıvrımlarını izleyen dil dil bir alev.
        float tongue = 0.24 * sin(p.x * 3.1 + p.y * 2.3 + time * 0.6) + 0.15 * sin(p.y * 6.4 - p.x * 4.7 - time * 0.9) + 0.08 * sin(p.x * 11.0 + p.y * 9.0);
        float reach = -0.42 + 3.1 * pow(run, 1.25);
        float edge = reach - r + tongue * smoothstep(0.0, 0.25, run);
        float taken = smoothstep(-0.05, 0.09, edge);
        // Öncü damlalar sınırın önünden gider.
        float drops = smoothstep(0.80, 0.94, 0.5 + 0.5 * sin(p.x * 13.0 + time) * sin(p.y * 12.0 - time * 1.2)) * smoothstep(-0.46, -0.06, edge);
        taken = max(taken, drops);
        fresh = mix(old, fresh, taken);
        // Sınır kor gibi yanar: içi beyaza yakın, dışı yeni renk.
        float near = (edge - 0.02) * 15.0;
        float rim = exp(-near * near);
        float wide = (edge + 0.06) * 4.6;
        float halo = exp(-wide * wide);
        float fade = smoothstep(0.0, 0.05, run) * (1.0 - smoothstep(0.72, 1.0, run));
        heat = (0.72 * rim + 0.26 * halo + 0.5 * drops * (1.0 - smoothstep(0.0, 0.1, edge))) * fade;
        // İlk an: noktada ışık patlar.
        float early = max(1.0 - run * 2.6, 0.0);
        float burst = smoothstep(0.0, 0.05, run) * early * early * exp(-r * 4.6);
        float3 hot = mix(mix(c1, c2, 0.5 + 0.5 * sin(r * 14.0 - run * 30.0)) * 1.22, float3(1.0), 0.58 * rim + 0.6 * burst);
        fresh = mix(fresh, min(hot, float3(1.0)), clamp(heat + burst, 0.0, 0.92));
    }
    half3 color = fromEye(fresh);
    // Renk kapağınkiyle aynı kalsın diye ışık az oynar.
    float light = 0.90 + 0.09 * sin(p.x * 1.3 - p.y * 1.7 + t) + 0.12 * pulse;
    half3 shown = color * half(light) + half(grain(at));
    if (melts < 0.5) return half4(shown, 1.0);
    // Mini oynatıcı: renk yarıda erir; sınırı sıvıyla birlikte oynar, gerisi altındaki camdır.
    float x = at.x / size.x + 0.055 * sin(p.y * 2.6 + time * 0.35) + 0.03 * sin(p.x * 3.4 - time * 0.27) + 0.03 * pulse;
    float left = 1.0 - smoothstep(0.24, 0.74, x);
    left *= left * (3.0 - 2.0 * left);
    return half4(shown * half(left), half(left));
}
"""

/** Gölgelendiricideki toEye'ın aynısı. */
internal fun eye(color: Color): FloatArray {
    val r = color.red * color.red
    val g = color.green * color.green
    val b = color.blue * color.blue
    return floatArrayOf(cbrt(0.4122f * r + 0.5363f * g + 0.0515f * b), cbrt(0.2119f * r + 0.6807f * g + 0.1074f * b), cbrt(0.0883f * r + 0.2817f * g + 0.63f * b))
}
