package com.eren.muzik.ui.components

import com.eren.muzik.ui.motion.Effects
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.eren.muzik.ui.motion.Motion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private val INKS = listOf(Color(0xFFFFC65C), Color(0xFFFF5B6E), Color(0xFF6FD6FF), Color(0xFFFF8AD0), Color(0xFF8CF0A0), Color(0xFFC9A6FF))
private val GOLD = Color(0xFFFFD98A)

/** Havai fişekler: roket yükselir, tepede patlar, kıvılcımlar hava direnciyle yavaşlayıp düşer. Gökyüzü boşken saati durur. */
@Stable
class Fireworks {
    private class Rocket(var x: Float, var y: Float, var vx: Float, var vy: Float, var fuse: Float, var wait: Float, val kind: Int, val ink: Color)
    private class Spark(var x: Float, var y: Float, var vx: Float, var vy: Float, val ink: Color, val life: Float, val drag: Float, val heavy: Float, val size: Float, val twinkle: Boolean) { var age = 0f }
    private class Flash(val at: Offset, val ink: Color) { var age = 0f }

    private val rockets = ArrayList<Rocket>()
    private val sparks = ArrayList<Spark>()
    private val flashes = ArrayList<Flash>()
    private val dice = Random(System.nanoTime())
    internal var alive by mutableStateOf(false)
        private set
    internal var time by mutableFloatStateOf(0f)
        private set
    internal var size = Size.Zero
    internal var dp = 1f

    /** [many] roket, arka arkaya; [at] doluysa ilki oraya gider. */
    fun launch(many: Int = 1, at: Offset? = null) {
        if (!Motion.enabled || size.width < 1f) return
        repeat(many) { i ->
            val to = at?.takeIf { i == 0 } ?: Offset(size.width * (0.16f + 0.68f * dice.nextFloat()), size.height * (0.13f + 0.32f * dice.nextFloat()))
            val x = to.x + (dice.nextFloat() - 0.5f) * 90 * dp
            val rise = (0.62f + 0.22f * dice.nextFloat())
            // Tepede hızı biter: yol = hız x süre / 2.
            rockets += Rocket(x, size.height, (to.x - x) / rise, -2 * (size.height - to.y) / rise, rise, i * 0.22f, dice.nextInt(4), INKS[dice.nextInt(INKS.size)])
        }
        alive = true
    }

    /** Hediye kutusundan yukarı saçılan altın tozu. */
    fun fountain(at: Offset, many: Int = 54) {
        if (!Motion.enabled) return
        repeat(many) {
            val a = -PI.toFloat() / 2 + (dice.nextFloat() - 0.5f) * 1.1f
            val v = (120 + 330 * dice.nextFloat()) * dp
            add(Spark(at.x, at.y, cos(a) * v, sin(a) * v, lerp(GOLD, Color.White, dice.nextFloat() * 0.6f), 0.9f + 0.9f * dice.nextFloat(), 1.5f, 420f, 0.9f + dice.nextFloat(), dice.nextBoolean()))
        }
        alive = true
    }

    fun clear() { rockets.clear(); sparks.clear(); flashes.clear() }

    private fun add(one: Spark) { sparks += one; if (sparks.size > MOST * Effects.level.dust) sparks.removeAt(0) }

    private fun burst(rocket: Rocket) {
        flashes += Flash(Offset(rocket.x, rocket.y), rocket.ink)
        val other = INKS[dice.nextInt(INKS.size)]
        val power = (190 + 110 * dice.nextFloat()) * dp
        when (rocket.kind) {
            // Halka: yana yatık bir çember.
            1 -> {
                val lean = dice.nextFloat() * PI.toFloat()
                val flat = 0.35f + 0.5f * dice.nextFloat()
                repeat(46) { i ->
                    val a = i * 2 * PI.toFloat() / 46
                    val u = cos(a) * power * 1.1f
                    val v = sin(a) * power * 1.1f * flat
                    add(Spark(rocket.x, rocket.y, u * cos(lean) - v * sin(lean), u * sin(lean) + v * cos(lean), rocket.ink, 1.5f + 0.3f * dice.nextFloat(), 1.7f, 90f, 1.5f, false))
                }
                ball(rocket, 24, power * 0.45f, other, 1.2f, 1.9f, 90f, false)
            }
            // Söğüt: ağır altın saçaklar.
            2 -> ball(rocket, 74, power * 0.95f, GOLD, 2.6f, 1.9f, 150f, true)
            else -> { ball(rocket, 62, power, rocket.ink, 1.7f, 1.7f, 100f, rocket.kind == 3); ball(rocket, 26, power * 0.5f, other, 1.4f, 1.8f, 100f, true) }
        }
    }

    /** Küre biçiminde patlama: yönler uzayda eşit dağılır, ekrana düşünce kenarı dolgun görünür. */
    private fun ball(from: Rocket, many: Int, power: Float, ink: Color, life: Float, drag: Float, heavy: Float, twinkle: Boolean) = repeat(many) {
        val z = dice.nextFloat() * 2 - 1
        val a = dice.nextFloat() * 2 * PI.toFloat()
        val flat = sqrt(1 - z * z) * power * (0.86f + 0.2f * dice.nextFloat())
        add(Spark(from.x, from.y, cos(a) * flat + from.vx * 0.2f, sin(a) * flat, ink, life * (0.75f + 0.45f * dice.nextFloat()), drag, heavy, 1.1f + 0.7f * dice.nextFloat(), twinkle))
    }

    internal fun step(dt: Float) {
        time += dt
        val up = rockets.iterator()
        val done = ArrayList<Rocket>()
        while (up.hasNext()) {
            val one = up.next()
            // Sırası gelmeyen yerde bekler.
            if (one.wait > 0f) { one.wait -= dt; continue }
            one.fuse -= dt
            one.vy += (-one.vy / one.fuse.coerceAtLeast(0.02f)) * dt
            one.x += one.vx * dt
            one.y += one.vy * dt
            sparks += Spark(one.x, one.y, (dice.nextFloat() - 0.5f) * 26 * dp, 40 * dp, GOLD, 0.35f + 0.2f * dice.nextFloat(), 3f, 60f, 0.8f, false)
            if (one.fuse <= 0.02f) { up.remove(); done += one }
        }
        done.forEach(::burst)
        val each = sparks.iterator()
        while (each.hasNext()) {
            val one = each.next()
            one.age += dt
            if (one.age >= one.life) { each.remove(); continue }
            val slow = exp(-one.drag * dt)
            one.vx *= slow
            one.vy = one.vy * slow + one.heavy * dp * dt
            one.x += one.vx * dt
            one.y += one.vy * dt
        }
        flashes.forEach { it.age += dt }
        flashes.removeAll { it.age > 0.45f }
        if (rockets.isEmpty() && sparks.isEmpty() && flashes.isEmpty()) alive = false
    }

    internal fun DrawScope.draw() {
        for (one in flashes) {
            val k = 1 - one.age / 0.45f
            drawCircle(Brush.radialGradient(0f to one.ink.copy(alpha = 0.34f * k * k), 1f to Color.Transparent, center = one.at, radius = 190 * dp), 190 * dp, one.at, blendMode = BlendMode.Plus)
        }
        for (one in sparks) {
            val left = 1 - one.age / one.life
            var glow = if (left > 0.4f) 1f else left / 0.4f
            // Sönmeden önce titrer.
            if (one.twinkle && left < 0.6f) glow *= 0.35f + 0.65f * (0.5f + 0.5f * sin(one.age * 52f + one.life * 90f))
            val ink = lerp(one.ink, Color.White, (1 - one.age * 5f).coerceIn(0f, 0.85f)).copy(alpha = glow.coerceIn(0f, 1f))
            val at = Offset(one.x, one.y)
            // Hızlıyken uzun iz bırakır, yavaşlayınca noktaya döner; çevresinde kendi renginde geniş, soluk bir iz.
            val tail = Offset(one.x - one.vx * 0.075f, one.y - one.vy * 0.075f)
            drawLine(one.ink.copy(alpha = ink.alpha * 0.20f), tail, at, one.size * 4.2f * dp, StrokeCap.Round, blendMode = BlendMode.Plus)
            drawLine(ink.copy(alpha = ink.alpha * 0.55f), tail, at, one.size * dp, StrokeCap.Round, blendMode = BlendMode.Plus)
            drawLine(ink, Offset(one.x - one.vx * 0.02f, one.y - one.vy * 0.02f), at, one.size * 1.15f * dp, StrokeCap.Round, blendMode = BlendMode.Plus)
        }
    }

    private companion object { const val MOST = 620 }
}

val LocalFireworks = staticCompositionLocalOf<Fireworks?> { null }

/** Her şeyin üstünde, dokunuşu almaz. Gökyüzü boşken ne çizer ne de saat işletir. */
@Composable
fun FireworksLayer(sky: Fireworks, modifier: Modifier) {
    LaunchedEffect(sky.alive) {
        var last = withFrameMillis { it }
        while (sky.alive) withFrameMillis { now -> sky.step((now - last).coerceIn(0, 50) / 1_000f); last = now }
    }
    Spacer(modifier.graphicsLayer().drawBehind {
        sky.size = size
        sky.dp = 1.dp.toPx()
        if (sky.alive && sky.time >= 0f) with(sky) { draw() }
    })
}
