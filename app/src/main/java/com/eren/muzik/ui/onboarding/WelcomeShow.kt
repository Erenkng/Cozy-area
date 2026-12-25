package com.eren.muzik.ui.onboarding

import android.graphics.RuntimeShader
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eren.muzik.ui.components.RECORD_HUB
import com.eren.muzik.ui.components.SHADE
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.motion.lerp
import com.eren.muzik.ui.motion.segment
import com.eren.muzik.ui.theme.Brand
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin

/** Karşılamanın sahneleri, sırasıyla. */
internal enum class Scene { HELLO, SEARCH, SWIPE, LISTS, WORDS, PARTY }

/** Dokunuşta ya da jestte saçılan şey. */
internal enum class Bits { CONFETTI, NOTES, HEARTS }

private class Burst(val at: Float, val x: Float, val y: Float, val bits: Bits, val seed: Int, val count: Int)

/** Plağın bir andaki duruşu. Yer piksel, açı derece; [lid] göz kapağı, [joy] gülen göz, [bite] açık ağız, hepsi 0-1. */
private class Pose {
    var x = 0f; var y = 0f; var r = 1f; var turn = 0f; var tilt = 0f
    var sx = 1f; var sy = 1f
    var lookX = 0f; var lookY = 0f; var lid = 0f; var joy = 0f; var bite = 0f
    /** Yüzün göbekten yukarı kayması: ağız açılacaksa yer açar. */
    var up = 0f
    var hub = FACE
    fun set(o: Pose) { x = o.x; y = o.y; r = o.r; turn = o.turn; tilt = o.tilt; sx = o.sx; sy = o.sy; lookX = o.lookX; lookY = o.lookY; lid = o.lid; joy = o.joy; bite = o.bite; hub = o.hub; up = o.up }
    fun toward(o: Pose, k: Float) {
        x = lerp(x, o.x, k); y = lerp(y, o.y, k); r = lerp(r, o.r, k); turn = lerp(turn, o.turn, k); tilt = lerp(tilt, o.tilt, k); sx = lerp(sx, o.sx, k); sy = lerp(sy, o.sy, k)
        lookX = lerp(lookX, o.lookX, k); lookY = lerp(lookY, o.lookY, k); lid = lerp(lid, o.lid, k); joy = lerp(joy, o.joy, k); bite = lerp(bite, o.bite, k); hub = lerp(hub, o.hub, k); up = lerp(up, o.up, k)
    }
    /** Yere değince yassılır; alt kenarı yerinde kalır. */
    fun squash(q: Float) { sx *= 1 + 0.55f * q; sy *= 1 - 0.7f * q; y += r * 0.7f * q }
}

/**
 * Gösterinin saati ve olup bitenler. Saat yalnız çizimde okunur, ekran yeniden kurulmaz. Sahne değişince plak o an
 * neredeyse oradan yeni yerine zıplar.
 */
@Stable
internal class ShowState {
    var time by mutableFloatStateOf(0f)
        private set
    var scene by mutableIntStateOf(0)
        private set
    private var before = 0
    private var changed = 0f
    private val from = Pose()
    private val now = Pose()
    private val bursts = ArrayList<Burst>()
    private var tapped = -9f
    private var taps = 0
    private var dizzy = -9f
    private var touchX = 0f
    private var touchY = 0f
    private var touched = -9f
    private var scratch = 0f
    private var spin = 0f
    private var left = -1f
    private var liked = -9f

    /** Titreşim ister; güçlü ya da hafif. */
    var onHit: (strong: Boolean) -> Unit = {}

    /** Sahnenin kendi saati; animasyonlar kapalıyken her sahnenin güzel bir anında durur. */
    val local: Float get() = if (Motion.enabled) time - changed else STILL[scene]

    fun go(to: Int) {
        if (to == scene) return
        from.set(now)
        before = scene
        scene = to
        changed = time
    }

    fun leave() { if (left < 0) left = time }

    fun celebrate(like: Boolean) {
        if (like) liked = time
        burst(now.x, now.y - now.r, if (like) Bits.HEARTS else Bits.NOTES, 22)
        tapped = time
    }

    private fun burst(x: Float, y: Float, bits: Bits, count: Int) {
        if (!Motion.enabled) return
        if (bursts.size > 9) bursts.removeAt(0)
        bursts += Burst(time, x, y, bits, (time * 997).toInt(), count)
    }

    fun tap(at: Offset) {
        taps = if (time - tapped < 0.7f) taps + 1 else 1
        tapped = time
        look(at)
        if (taps >= 6 && time - dizzy > 5) { dizzy = time; taps = 0; spin = 1_300f; onHit(true) } else onHit(false)
        burst(at.x, at.y, Bits.entries[(taps - 1).mod(3)], 16)
    }

    fun look(at: Offset) { touchX = at.x; touchY = at.y; touched = time }

    /** Parmak plağı çevirir; bırakınca hızıyla dönmeyi sürdürür. */
    fun drag(at: Offset, by: Offset) {
        look(at)
        val x = at.x - now.x
        val y = at.y - now.y
        val away = x * x + y * y
        if (away < now.r * now.r * 2.2f && away > 1) {
            val degrees = (x * by.y - y * by.x) / maxOf(away, now.r * now.r * 0.12f) * 57.3f
            val old = scratch
            scratch += degrees
            spin = spin * 0.6f + degrees * 60 * 0.4f
            if (floor(old / 24) != floor(scratch / 24)) onHit(false)
        }
    }

    internal fun step(seconds: Float) {
        val old = local
        time += seconds
        if (time - touched > 0.05f) {
            scratch += spin * seconds
            spin *= exp(-seconds * 1.7f)
        }
        val new = local
        if (scene == 0) IMPACTS.forEachIndexed { i, it -> if (old < it && new >= it) onHit(i == 0) }
        if (scene > 0 && old < HOP && new >= HOP) onHit(true)
    }

    private fun DrawScope.pose(level: Float): Pose {
        val u = unit()
        val goal = Pose()
        posed(goal, scene, local, u, level)
        val k = if (Motion.enabled && changed > 0f) segment(time - changed, 0f, HOP) else 1f
        if (k < 1f) {
            now.set(from)
            now.toward(goal, smooth(k))
            now.y -= u * 0.34f * 4 * k * (1 - k)
            now.sx = 1 - 0.12f * sin(PI.toFloat() * k)
            now.sy = 1 + 0.16f * sin(PI.toFloat() * k)
            now.turn += (if (scene > before) 360 else -360) * smooth(k)
            now.joy = 0f; now.lid = 0f
        } else {
            now.set(goal)
            if (changed > 0f && Motion.enabled) now.squash(ring(time - changed - HOP, 0.3f))
        }
        if (Motion.enabled) {
            // Dokununca hoplar; üst üste çok dokununca başı döner.
            val hop = segment(time - tapped, 0f, 0.5f)
            if (hop < 1f) now.y -= u * 0.13f * 4 * hop * (1 - hop)
            now.squash(ring(time - tapped - 0.5f, 0.16f))
            now.turn += scratch
            val watching = 1 - segment(time - touched, 1.1f, 1.7f)
            if (watching > 0f) {
                val far = hypot(touchX - now.x, touchY - now.y).coerceAtLeast(1f)
                now.lookX = lerp(now.lookX, (touchX - now.x) / far, watching)
                now.lookY = lerp(now.lookY, (touchY - now.y) / far, watching)
                now.joy *= 1 - watching * 0.6f
            }
            if (time - liked < 1.6f) now.joy = 1f
        }
        // Son: çömelir, ortaya sıçrar ve deliğinden içeri girilir.
        if (left >= 0) {
            val t = time - left
            now.squash(0.42f * sin(PI.toFloat() * segment(t, 0f, 0.34f)))
            val k2 = smooth(segment(t, 0.26f, 0.95f))
            now.x = lerp(now.x, size.width / 2, k2)
            now.y = lerp(now.y, size.height / 2, k2)
            now.joy = 1f
            now.turn += 420 * k2
            now.r *= (hypot(size.width, size.height) / (now.r * FACE)).pow(smooth(segment(t, 0.42f, 1.1f)).pow(1.6f))
        }
        return now
    }

    /** Zemin ve plağın arkasında kalanlar. O anki duruşu da bu hesaplar, [drawFront] aynısını kullanır. */
    internal fun DrawScope.drawBack(look: ShowLook) {
        val t = local
        val hero = pose(look.level)
        val gone = if (left < 0) 0f else segment(time - left, 0.1f, 0.5f)
        sky(look, hero)
        if (Motion.enabled && changed > 0f) {
            val out = segment(time - changed, 0f, 0.42f)
            if (out < 1f) props(Scene.entries[before], STILL[before] + (time - changed), 1 - out, look, hero, front = false)
        }
        props(Scene.entries[scene], t, 1 - gone, look, hero, front = false)
    }

    internal fun DrawScope.drawFront(look: ShowLook) {
        val t = local
        val u = unit()
        val hero = now
        val gone = if (left < 0) 0f else segment(time - left, 0.1f, 0.5f)
        shadow(hero, u, 1 - gone)
        hero(hero, look, dizzy = time - dizzy)
        props(Scene.entries[scene], t, 1 - gone, look, hero, front = true)
        bursts.forEach { drawBurst(it.seed, time - it.at, it.x, it.y, it.bits, it.count, u) }
        if (time - dizzy < 2.8f) stars(hero, time, segment(time - dizzy, 0f, 0.3f) * (1 - segment(time - dizzy, 2.3f, 2.8f)))
    }

    private fun DrawScope.sky(look: ShowLook, hero: Pose) {
        val k = if (Motion.enabled && changed > 0f) smooth(segment(time - changed, 0f, 1.1f)) else 1f
        val shader = look.sky
        shader.setFloatUniform("size", size.width, size.height)
        shader.setFloatUniform("time", if (Motion.enabled) time else 4f)
        shader.setFloatUniform("hero", hero.x, hero.y)
        shader.setColorUniform("ground", look.ground.toArgb())
        for (i in 0..2) {
            val a = SKIES[before][i]
            val b = if (scene == Scene.SEARCH.ordinal && look.colors.isNotEmpty()) look.colors[i % look.colors.size] else SKIES[scene][i]
            shader.setColorUniform("c$i", androidx.compose.ui.graphics.lerp(a, b, k).toArgb())
        }
        drawRect(ShaderBrush(shader))
    }
}

/** Sahnenin dışarıdan aldıkları. [level] kütüphanenin ne kadarı bulundu, [colors] bulunan kapakların renkleri. */
@Stable
internal class ShowLook(val sky: RuntimeShader, val fill: RuntimeShader, val ground: Color, val texts: TextMeasurer, val words: List<Pair<String, String>>, val searches: List<String>) {
    var level = 0f
    var colors: List<Color> = emptyList()
    private val measured = HashMap<Pair<String, Int>, TextLayoutResult>()
    fun text(value: String, sp: Int, style: androidx.compose.ui.text.TextStyle) = measured.getOrPut(value to sp) { texts.measure(value, style.copy(fontSize = sp.sp, lineHeight = (sp * 1.2f).sp), maxLines = 1) }
    lateinit var style: androidx.compose.ui.text.TextStyle
}

/**
 * Karşılamanın gösterisi: logonun plağı canlanır ve her adımda başka bir oyun oynar. Hepsi zamanın
 * fonksiyonu olarak çizilir; [between] zeminle plağın arasında durur. Dokununca hoplar, sürükleyince döner; ikisi de yalnız eğlence.
 */
@Composable
internal fun WelcomeShow(show: ShowState, step: Int, level: () -> Float, colors: List<Int>, words: List<Pair<String, String>>, searches: List<String>, modifier: Modifier = Modifier, between: @Composable () -> Unit = {}) {
    val floor = MaterialTheme.colorScheme.background
    val texts = rememberTextMeasurer(0)
    val look = remember(floor, words, searches) { ShowLook(RuntimeShader(SKY), RuntimeShader(LIQUID), floor, texts, words, searches) }
    look.style = MaterialTheme.typography.titleLarge
    look.colors = remember(colors) { colors.map(::Color) }
    LaunchedEffect(step) { show.go(step) }
    if (Motion.enabled) LaunchedEffect(show) {
        var last = withFrameNanos { it }
        // Ekran arkaya gidip gelince saat sıçramasın.
        while (true) withFrameNanos { now -> show.step(((now - last) / 1e9f).coerceIn(0f, 0.05f)); last = now }
    }
    Box(modifier.fillMaxSize()) {
        // İkisi de saati okur, her karede sırayla çizilir.
        Box(Modifier.fillMaxSize().drawBehind { look.level = level(); with(show) { drawBack(look) } })
        between()
        Box(Modifier.fillMaxSize().drawBehind { if (show.time >= 0f) with(show) { drawFront(look) } })
    }
}

/** Gösterinin dokunma alanı: yazıların ve düğmelerin üstüne taşmaz. */
@Composable
internal fun ShowTouch(show: ShowState, part: Float) = Box(
    Modifier.fillMaxWidth().fillMaxHeight(part).pointerInput(show) {
        awaitEachGesture {
            val down = awaitFirstDown()
            show.look(down.position)
            var moved = 0f
            while (true) {
                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) break
                val by = change.positionChange()
                moved += by.getDistance()
                if (moved > viewConfiguration.touchSlop) show.drag(change.position, by)
                change.consume()
            }
            if (moved <= viewConfiguration.touchSlop) show.tap(down.position)
        }
    },
)

/** Başlık kelime kelime sıçrayarak gelir. Ekran okuyucu bütün cümleyi bir kerede okur. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun JumpingWords(title: String, style: TextStyle, modifier: Modifier = Modifier) {
    val clock = remember { Animatable(if (Motion.enabled) 0f else 9f) }
    LaunchedEffect(Unit) { if (Motion.enabled) clock.animateTo(2.4f, tween(2_400, easing = LinearEasing)) }
    FlowRow(modifier.clearAndSetSemantics { contentDescription = title; heading() }) {
        title.split(' ').forEachIndexed { i, word ->
            Text(
                word, Modifier.padding(end = 11.dp).graphicsLayer {
                    val t = clock.value - 0.12f - i * 0.11f
                    val k = pop(segment(t, 0f, 0.5f))
                    translationY = (1 - k) * 56.dp.toPx()
                    rotationZ = (1 - k) * (if (i % 2 == 0) -14 else 12)
                    transformOrigin = TransformOrigin(0.2f, 1f)
                    alpha = segment(t, 0f, 0.16f)
                },
                color = Color.White, style = style,
            )
        }
    }
}

// Zamanlar, saniye.
private const val HOP = 0.75f
private val IMPACTS = floatArrayOf(0.5f, 1.0f, 1.36f, 1.56f)
private val STILL = floatArrayOf(8.2f, 3f, 2.2f, 3.1f, 1.9f, 3.35f)

/** Yüzün büyüklüğü: göbek logodakinden geniş açılır ki gözler okunsun. */
private const val FACE = 0.44f

private fun DrawScope.unit() = minOf(size.width, size.height * 0.62f)
private fun smooth(x: Float) = x.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
private fun pop(x: Float) = x.coerceIn(0f, 1f).let { val p = it - 1; 1 + 2.7f * p * p * p + 1.7f * p * p }
private fun hash(i: Int) = sin(i * 127.1f + 11.7f).let { (it * 43758.547f).let { v -> v - floor(v) } }
private fun wave(x: Float) = sin(x * 2 * PI.toFloat())

/** Çarpmadan [t] saniye sonra yassılma: hızla söner, bir iki kez geri yaylanır. */
private fun ring(t: Float, force: Float) = if (t < 0 || t > 1.2f) 0f else force * exp(-t * 7) * cos(t * 21)

private fun blink(t: Float) = (t.mod(3.3f)).let { if (it in 1.2f..1.36f) sin((it - 1.2f) / 0.16f * PI.toFloat()) else 0f }

/** Müziğe uyar gibi: saniyede iki vuruş, hafif çömelip kalkma ve sağa sola yaslanma. */
private fun Pose.dance(t: Float, u: Float, much: Float) {
    val beat = abs(sin(t * 2 * PI.toFloat()))
    y -= u * 0.035f * much * beat
    squash(0.10f * much * (1 - beat).pow(3))
    tilt += 7 * much * wave(t / 2)
}

private fun DrawScope.posed(p: Pose, scene: Int, t: Float, u: Float, level: Float) {
    val w = size.width
    val h = size.height
    p.lid = blink(t)
    when (Scene.entries[scene]) {
        Scene.HELLO -> {
            p.x = w / 2; p.y = h * 0.285f; p.r = u * 0.27f
            val (a, b, c, d) = IMPACTS
            p.y -= when {
                t < a -> (1 - (t / a).pow(2)) * (p.y + p.r * 1.3f)
                t < b -> segment(t, a, b).let { 4 * it * (1 - it) } * h * 0.15f
                t < c -> segment(t, b, c).let { 4 * it * (1 - it) } * h * 0.055f
                t < d -> segment(t, c, d).let { 4 * it * (1 - it) } * h * 0.016f
                else -> 0f
            }
            if (t < a) { p.sx = 0.92f; p.sy = 1.1f }
            p.squash(ring(t - a, 0.5f) + ring(t - b, 0.28f) + ring(t - c, 0.12f))
            p.turn = -200 * (1 - segment(t, 0f, d))
            // Uyanır, sağa sola bakar, seni görünce sevinir.
            p.hub = lerp(RECORD_HUB, FACE, pop(segment(t, 1.8f, 2.2f)))
            p.lid = maxOf(1 - segment(t, 2.15f, 2.35f), if (t in 2.55f..2.7f) 1f else 0f, if (t > 4.6f) blink(t) else 0f)
            p.lookX = -smooth(segment(t, 2.8f, 2.95f)) * (1 - smooth(segment(t, 3.4f, 3.5f))) + smooth(segment(t, 3.4f, 3.55f)) * (1 - smooth(segment(t, 4.0f, 4.15f)))
            p.tilt = p.lookX * 9
            val jump = segment(t, 4.35f, 5.0f)
            p.y -= h * 0.1f * 4 * jump * (1 - jump)
            p.squash(0.4f * sin(PI.toFloat() * segment(t, 4.15f, 4.35f)) + ring(t - 5.0f, 0.34f))
            p.turn += 720 * smooth(jump)
            p.joy = smooth(segment(t, 4.2f, 4.35f)) * (1 - smooth(segment(t, 6.2f, 6.4f)))
            if (t > 5.2f) {
                val v = t - 5.2f
                p.dance(v, u, segment(v, 0f, 0.6f))
                p.turn += v * 46
                val s = v.mod(11f)
                p.lookX += 0.7f * wave(v / 5.3f) * (1 - p.joy)
                // Arada bir gösteri: yüksekten çift takla.
                val flip = segment(s, 7f, 7.9f)
                p.y -= h * 0.12f * 4 * flip * (1 - flip)
                p.turn += 1080 * smooth(flip)
                p.squash(0.4f * sin(PI.toFloat() * segment(s, 6.75f, 7f)) + ring(s - 7.9f, 0.34f))
                if (s in 6.8f..9.4f) p.joy = 1f
            }
        }
        Scene.SEARCH -> {
            p.x = w / 2; p.y = h * 0.29f; p.r = u * 0.19f
            if (level <= 0.001f) {
                val (x, y) = beam(t)
                p.lookX = x; p.lookY = y
                p.tilt = x * 8
                p.y -= u * 0.012f * wave(t / 2.4f)
            } else {
                p.turn = t * (60 + 200 * level * (1 - segment(level, 0.97f, 1f)))
                p.dance(t, u, 0.4f + 0.6f * segment(level, 0.97f, 1f))
                p.joy = segment(level, 0.97f, 1f)
                p.lookX = 0.8f * wave(t / 2)
            }
        }
        Scene.SWIPE -> {
            val edge = 20.dp.toPx()
            val end = minOf(w - edge, edge + 560.dp.toPx())
            p.r = u * 0.13f
            val a = edge + p.r * 1.5f
            val b = end - p.r * 1.5f
            // Kartın üstünde yuvarlanır: sağa, dur, sola, dur. Kaymaz, döner.
            val s = t.mod(6.4f)
            val k = smooth(segment(s, 0.5f, 2.3f)) - smooth(segment(s, 3.7f, 5.5f))
            p.x = lerp(a, b, k)
            p.y = h * 0.36f - p.r
            p.turn = (p.x - a) / p.r * 57.3f
            val right = segment(s, 2.5f, 3.1f)
            val back = segment(s, 5.6f, 6.2f)
            p.y -= u * 0.13f * 4 * (right * (1 - right) + back * (1 - back))
            p.squash(ring(s - 3.1f, 0.3f) + ring(s - 6.2f, 0.3f))
            p.lookX = if (s < 3.4f) 0.8f else -0.8f
            p.joy = if (s in 2.4f..3.5f || s > 5.6f) 1f else 0f
        }
        Scene.LISTS -> {
            p.r = u * 0.165f
            p.x = w * 0.5f - u * 0.3f; p.y = h * 0.215f
            p.hub = 0.3f; p.up = 1f
            val s = t.mod(ROW * 4)
            val gulp = segment(s, ROW * 3.45f, ROW * 3.95f)
            p.bite = if (t < 0.9f) 0f else (0.5f - 0.5f * cos(t / ROW * 4 * PI.toFloat())) * (1 - smooth(gulp * 3))
            p.lookX = 0.7f
            p.squash(-0.16f * sin(PI.toFloat() * gulp))
            p.joy = if (gulp > 0.15f) 1f else 0f
            p.y -= u * 0.012f * abs(wave(t / ROW))
        }
        Scene.WORDS -> {
            p.r = u * 0.145f
            p.x = w / 2; p.y = h * 0.165f
            val s = t.mod(WORD)
            val turn = segment(s, 0.9f, 1.4f)
            p.lookX = if (s < 1.0f) -0.9f else if (s < 2.3f) 0.9f else 0f
            p.tilt = p.lookX * 8
            p.y -= u * 0.06f * 4 * turn * (1 - turn)
            p.squash(ring(s - 1.4f, 0.22f))
            p.turn = 360 * (floor(t / WORD) + smooth(turn))
            p.joy = if (s in 1.5f..2.4f) 1f else 0f
        }
        Scene.PARTY -> {
            p.r = u * 0.2f
            p.x = w / 2; p.y = h * 0.245f
            val s = t.mod(TYPE)
            p.lookY = if (s < 1.9f) 0.9f else 0f
            p.lookX = if (s < 1.9f) lerp(-0.6f, 0.6f, segment(s, 0.3f, 1.8f)) else 0f
            val jump = segment(s, 2.1f, 2.9f)
            p.squash(0.45f * sin(PI.toFloat() * segment(s, 1.88f, 2.1f)) + ring(s - 2.9f, 0.34f))
            p.y -= h * 0.075f * 4 * jump * (1 - jump)
            p.turn = 720 * (floor(t / TYPE) + smooth(jump))
            p.joy = if (s > 1.95f) 1f else 0f
            if (s > 3f) p.dance(s - 3f, u, 1f - segment(s, TYPE - 0.5f, TYPE))
        }
    }
}

private const val ROW = 0.9f
private const val WORD = 3.0f
private const val TYPE = 5.6f

/** Karanlıkta duran kapakların yeri, plağın çevresinde; ekran enine göre. */
private val HIDDEN = listOf(Offset(-0.34f, -0.2f), Offset(0.33f, -0.24f), Offset(0.38f, 0.1f), Offset(-0.38f, 0.12f), Offset(0.02f, -0.36f), Offset(0.2f, 0.3f), Offset(-0.2f, 0.3f))
private val ORDER = intArrayOf(0, 4, 1, 2, 5, 6, 3)
private const val LAMP = 1.5f

/** El fenerinin baktığı yön; kapaktan kapağa gezer, her birinde biraz durur. */
private fun beam(t: Float): Pair<Float, Float> {
    val i = floor(t / LAMP).toInt()
    val k = smooth(segment(t.mod(LAMP), 0f, 0.7f))
    val a = HIDDEN[ORDER[(i + ORDER.size - 1).mod(ORDER.size)]]
    val b = HIDDEN[ORDER[i.mod(ORDER.size)]]
    val from = atan2(a.y, a.x)
    var way = atan2(b.y, b.x) - from
    if (way > PI) way -= 2 * PI.toFloat()
    if (way < -PI) way += 2 * PI.toFloat()
    val angle = from + way * k
    return cos(angle) to sin(angle)
}

private val PAINTS = listOf(0xFFFF8A1F, 0xFF2FB5E0, 0xFFFF3D77, 0xFF35C48F, 0xFF9A6BFF, 0xFFFFD23F).map { Color(it) }
private val SKIES = listOf(
    listOf(0xFFFF8A1F, 0xFFE0286E, 0xFF5A2BD0), listOf(0xFF2447C8, 0xFF14A3A0, 0xFF6A35D8), listOf(0xFFFF3B6B, 0xFFFF8A3D, 0xFF8A2BD0),
    listOf(0xFFF0A81E, 0xFF22A565, 0xFF1C74C8), listOf(0xFF6A45FF, 0xFF1FA2EA, 0xFFE0408E), listOf(0xFFFF2F72, 0xFFFFB01F, 0xFF4454FF),
).map { row -> row.map { Color(it) } }

// ---- Plak ----

private fun DrawScope.shadow(p: Pose, u: Float, shown: Float) {
    if (shown <= 0f) return
    drawCircle(Brush.radialGradient(0f to Color.Black.copy(alpha = 0.34f * shown), 0.62f to Color.Black.copy(alpha = 0.26f * shown), 1f to Color.Transparent, center = Offset(p.x, p.y + u * 0.03f), radius = p.r * 1.3f), p.r * 1.3f, Offset(p.x, p.y + u * 0.03f))
}

private fun DrawScope.hero(p: Pose, look: ShowLook, dizzy: Float) {
    val at = Offset(p.x, p.y)
    val r = p.r
    withTransform({ rotate(p.tilt, at); scale(p.sx, p.sy, at) }) {
        val hub = r * p.hub
        val eaten = smooth(p.bite * 4)
        val face = Offset(at.x + r * 0.04f * p.up, at.y - r * 0.44f * p.up)
        fun body() {
            drawCircle(Brand, r, at)
            if (look.level > 0.001f && p.up < 0.5f) {
                look.fill.setFloatUniform("center", at.x, at.y)
                look.fill.setFloatUniform("radius", r)
                look.fill.setFloatUniform("level", look.level)
                look.fill.setFloatUniform("time", p.turn / 57.3f * 0.2f)
                for (i in 0..3) look.fill.setColorUniform("c$i", (look.colors.getOrNull(i) ?: look.colors.firstOrNull() ?: PAINTS[i]).toArgb())
                drawCircle(ShaderBrush(look.fill), r, at)
            }
            rotate(p.turn, at) {
                for (k in GROOVES) {
                    val g = r * (lerp(p.hub, FACE, p.up) + (1 - lerp(p.hub, FACE, p.up)) * k)
                    drawArc(look.ground, -90f, 180f, false, at - Offset(g, g), Size(g * 2, g * 2), style = Stroke(r * 0.085f))
                }
            }
        }
        if (eaten > 0.01f) {
            val open = 38 * p.bite
            val mouth = Path().apply { moveTo(at.x - r * 0.12f, at.y + r * 0.06f); arcTo(Rect(at, r * 1.3f), -open, 2 * open, false); close() }
            clipPath(mouth, ClipOp.Difference) { body() }
        } else {
            body()
        }
        drawCircle(look.ground, hub, face)
        eyes(face, hub, p, dizzy)
    }
}

private val GROOVES = floatArrayOf(0.62f, 0.27f)

private fun DrawScope.eyes(at: Offset, hub: Float, p: Pose, dizzy: Float) {
    val shown = segment(p.hub, RECORD_HUB - 0.01f, RECORD_HUB)
    if (shown <= 0f || p.lid >= 0.98f && p.hub <= RECORD_HUB + 0.02f) return
    val c = at + Offset(p.lookX * hub * 0.26f, p.lookY * hub * 0.24f)
    for (side in intArrayOf(-1, 1)) {
        // Yana bakınca öteki göz biraz küçülür: yüz yuvarlaktır.
        val near = 1 + 0.13f * side * p.lookX
        val eye = c + Offset(side * hub * 0.33f, 0f)
        val w = hub * 0.27f * near
        val tall = hub * 0.62f * near
        if (dizzy in 0f..2.8f) {
            rotate(dizzy * 520 * side, eye) {
                for (k in 0..1) rotate(45f + 90 * k, eye) { drawLine(Brand, eye - Offset(w * 0.8f, 0f), eye + Offset(w * 0.8f, 0f), hub * 0.11f, StrokeCap.Round) }
            }
            continue
        }
        val smile = segment(p.joy, 0.5f, 1f)
        if (p.joy > 0.5f) {
            val box = Size(w * 1.7f, tall * 0.85f * smile)
            drawArc(Brand, 200f, 140f, false, Offset(eye.x - box.width / 2, eye.y - box.height * 0.42f), box, style = Stroke(hub * 0.13f, cap = StrokeCap.Round))
        } else {
            val high = (tall * (1 - p.lid) * (1 - 2 * p.joy)).coerceAtLeast(hub * 0.07f)
            drawRoundRect(Brand, Offset(eye.x - w / 2, eye.y - high / 2), Size(w, high), CornerRadius(w / 2))
        }
    }
}

private fun DrawScope.stars(p: Pose, t: Float, shown: Float) = repeat(5) { i ->
    val a = t * 4 + i * 2 * PI.toFloat() / 5
    val at = Offset(p.x + cos(a) * p.r * 1.05f, p.y - p.r * 0.95f + sin(a) * p.r * 0.22f)
    star(at, p.r * (0.11f + 0.04f * sin(a)), t * 120, PAINTS[5].copy(alpha = shown))
}

// ---- Sahnelerin eşyaları ----

/** [shown] sahne giderken 1'den 0'a iner. [front] plağın önünde kalanlar. */
private fun DrawScope.props(scene: Scene, t: Float, shown: Float, look: ShowLook, p: Pose, front: Boolean) {
    if (shown <= 0f) return
    val u = unit()
    val slide = u * 0.25f * (1 - shown) * (1 - shown)
    translate(0f, slide) {
        when (scene) {
            Scene.HELLO -> if (!front) hello(t, u, shown) else { }
            Scene.SEARCH -> if (!front) search(t, u, shown * (1 - segment(look.level, 0f, 0.06f)), p)
            Scene.SWIPE -> swipe(t, u, shown, front)
            Scene.LISTS -> lists(t, u, shown, front)
            Scene.WORDS -> if (!front) words(t, u, shown, look)
            Scene.PARTY -> party(t, u, shown, look, front)
        }
    }
}

/** Yere her çarpışta halka ve toz, uyanınca çevresinde dans eden çubuklar ve uçan notalar. */
private fun DrawScope.hello(t: Float, u: Float, shown: Float) {
    val x = size.width / 2
    val y = size.height * 0.285f
    val r = u * 0.27f
    IMPACTS.forEachIndexed { i, at ->
        val k = segment(t, at, at + 0.9f)
        if (k > 0f && k < 1f) {
            val big = r * (0.7f + 1.5f * (1 - (1 - k).pow(3))) * (1 - i * 0.2f)
            drawOval(Color.White.copy(alpha = 0.5f * (1 - k) * shown), Offset(x - big, y + r - big * 0.16f), Size(big * 2, big * 0.32f), style = Stroke(u * 0.012f * (1 - k) + 1))
        }
        if (i < 2) drawBurst(i * 31 + 5, t - at, x, y + r, Bits.CONFETTI, 26 - i * 12, u * 0.8f)
    }
    drawBurst(77, t - 5.0f, x, y + r * 0.5f, Bits.CONFETTI, 46, u * 1.25f)
    val v = t - 5.0f
    if (v > 0) {
        val grow = pop(segment(v, 0f, 0.7f)) * shown
        val bars = 64
        for (i in 0 until bars) {
            val a = i * 360f / bars
            val m = if (i < bars / 2) i else bars - i
            val loud = (0.35f + 0.65f * abs(sin(v * 2 * PI.toFloat() + m * 0.09f)).pow(2)) * (0.45f + 0.55f * abs(sin(m * 0.71f + v * 3.1f) * cos(m * 0.33f - v * 1.7f)))
            val from = r * 1.12f
            rotate(a + v * 9, Offset(x, y)) {
                drawLine(androidx.compose.ui.graphics.lerp(PAINTS[5], Color.White, 0.25f + 0.5f * loud).copy(alpha = 0.92f * shown), Offset(x, y - from), Offset(x, y - from - u * 0.135f * loud * grow - 1), u * 0.0135f, StrokeCap.Round)
            }
        }
        rising(v, u, x, y, r, shown)
    }
}

/** Plağın çevresinden yükselen notalar. */
private fun DrawScope.rising(t: Float, u: Float, x: Float, y: Float, r: Float, shown: Float) = repeat(9) { i ->
    val span = 3.4f
    val s = t + i * span / 9
    if (s < i * span / 9 + 0.2f) return@repeat
    val k = (s / span).mod(1f)
    val lap = floor(s / span).toInt()
    val side = if (hash(i + lap * 9) > 0.5f) 1 else -1
    val at = Offset(x + side * (r * (0.9f + 0.55f * hash(i * 3 + lap)) + u * 0.04f * wave(k * 1.5f + i)), y + r * 0.7f - k * u * 0.75f)
    note(at, u * 0.055f * pop(segment(k, 0f, 0.15f)), 14 * wave(k * 1.3f + i * 0.3f), Color.White.copy(alpha = 0.85f * (1 - segment(k, 0.65f, 1f)) * shown), i % 2 == 0)
}

/** Fener karanlıktaki kapakları tarar; ışık değen kapak renklenir ve kıpırdar. */
private fun DrawScope.search(t: Float, u: Float, shown: Float, p: Pose) {
    if (shown <= 0f) return
    val c = Offset(size.width / 2, size.height * 0.29f)
    drawRect(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.5f * shown), 0.5f to Color.Black.copy(alpha = 0.35f * shown), 0.62f to Color.Transparent))
    val (bx, by) = beam(t)
    val angle = atan2(by, bx) * 57.3f
    val far = u * 0.62f
    val on = segment(t, 0.8f, 1.1f).let { if (t in 0.9f..0.97f) 0.2f else it } * shown
    val cone = Path().apply { moveTo(c.x, c.y); arcTo(Rect(c, far), angle - 19, 38f, false); close() }
    drawPath(cone, Brush.radialGradient(0.2f to Color(0xFFFFF0C2).copy(alpha = 0.62f * on), 1f to Color(0xFFFFF0C2).copy(alpha = 0f), center = c, radius = far), blendMode = BlendMode.Screen)
    HIDDEN.forEachIndexed { i, spot ->
        val at = c + Offset(spot.x * u, spot.y * u)
        val way = hypot(spot.x, spot.y)
        val lit = smooth(segment((spot.x * bx + spot.y * by) / way, 0.93f, 0.985f)) * on
        val side = u * (0.17f + 0.04f * hash(i)) * pop(segment(t, 0.1f + i * 0.07f, 0.6f + i * 0.07f)) * (1 + 0.16f * lit)
        rotate((hash(i + 4) - 0.5f) * 26 + 5 * lit * wave(t * 2.5f), at) {
            sleeve(at, side, i, shown, androidx.compose.ui.graphics.lerp(Color(0xFF05060C).copy(alpha = 0.6f), Color.Transparent, lit))
        }
        if (lit > 0.5f) rotate(t * 60, at) { star(at + Offset(side * 0.62f, -side * 0.5f), u * 0.03f * lit, 0f, PAINTS[5].copy(alpha = shown)) }
    }
}

/** Sağ uçta notalar, sol uçta kalpler; arkasından yavru plaklar yürür. */
private fun DrawScope.swipe(t: Float, u: Float, shown: Float, front: Boolean) {
    val edge = 20.dp.toPx()
    val end = minOf(size.width - edge, edge + 560.dp.toPx())
    val r = u * 0.13f
    val top = size.height * 0.36f
    val lap = floor(t / 6.4f).toInt()
    val s = t.mod(6.4f)
    if (front) {
        drawBurst(lap * 7 + 1, s - 2.75f, end - r * 1.5f, top - r * 2.6f, Bits.NOTES, 14, u * 0.8f)
        drawBurst(lap * 7 + 2, s - 5.85f, edge + r * 1.5f, top - r * 2.6f, Bits.HEARTS, 18, u * 0.85f)
        return
    }
    // Yavrular bir an sonra aynı yolu izler, hoplaya hoplaya.
    val a = edge + r * 1.5f
    val b = end - r * 1.5f
    for (i in 1..4) {
        val v = (t - 0.18f * i).coerceAtLeast(0f).mod(6.4f)
        val going = smooth(segment(v, 0.5f, 2.3f))
        val coming = smooth(segment(v, 3.7f, 5.5f))
        val small = r * (0.36f - 0.03f * i)
        val gap = r * 1.02f + i * small * 1.75f
        val x = lerp(a, b, going - coming) + (if (coming > 0f) lerp(-1f, 1f, smooth(segment(v, 3.4f, 4.4f))) else lerp(1f, -1f, smooth(segment(v, 0.2f, 1.2f)))) * gap
        val moving = (going in 0.01f..0.99f) || (coming in 0.01f..0.99f)
        val up = if (moving) abs(wave(v * 1.9f + i * 0.17f)) * small * 1.1f else 0f
        val grown = pop(segment(t, 0.6f + i * 0.13f, 1f + i * 0.13f)) * shown
        if (x > -small && x < size.width + small) tiny(Offset(x, top - small * grown - up), small * grown, x / small * 57.3f, PAINTS[(i + 1) % 6])
    }
}

/** Başka uygulamadaki listenin satırları ağza akar; dört satırda bir bitmiş liste çıkar. */
private fun DrawScope.lists(t: Float, u: Float, shown: Float, front: Boolean) {
    val r = u * 0.165f
    val x = size.width * 0.5f - u * 0.3f
    val y = size.height * 0.215f
    val mouth = x + r * 0.25f
    val speed = u * 0.36f
    if (!front) {
        for (i in 0..7) {
            // Satırlar ağza tam sıkıştıkları anda varır.
            val index = floor(t / ROW).toInt() - 2 + i
            val left = mouth + (index * ROW + 1.8f - t) * speed / ROW
            if (index < 0 || index * ROW + 1.8f < t - 0.2f || left > size.width + u * 0.3f) continue
            val w = u * 0.3f
            val tall = u * 0.095f
            val near = 1 - segment(left, mouth, mouth + r * 1.1f)
            val size = 1 - 0.55f * near
            val at = Offset(left + w / 2 * size, y + r * 0.06f + u * 0.012f * wave(t + index * 0.4f))
            if (near < 1f) scale(size, size, at) {
                clipPath(Path().apply { addRect(Rect(mouth, 0f, this@lists.size.width + w, this@lists.size.height)) }) {
                    drawRoundRect(Color.Black.copy(alpha = 0.42f * shown), Offset(at.x - w / 2, at.y - tall / 2), Size(w, tall), CornerRadius(tall * 0.32f))
                    drawRoundRect(PAINTS[index.mod(6)].copy(alpha = shown), Offset(at.x - w / 2 + tall * 0.14f, at.y - tall * 0.36f), Size(tall * 0.72f, tall * 0.72f), CornerRadius(tall * 0.2f))
                    drawRoundRect(Color.White.copy(alpha = 0.9f * shown), Offset(at.x - w / 2 + tall * 1.08f, at.y - tall * 0.24f), Size(w * (0.34f + 0.2f * hash(index)), tall * 0.17f), CornerRadius(tall))
                    drawRoundRect(Color.White.copy(alpha = 0.45f * shown), Offset(at.x - w / 2 + tall * 1.08f, at.y + tall * 0.1f), Size(w * 0.28f, tall * 0.13f), CornerRadius(tall))
                }
            }
        }
        return
    }
    val lap = floor(t / ROW).toInt()
    for (i in maxOf(2, lap - 1)..lap) crumbs(i, t - i * ROW, mouth + r * 0.5f, y + r * 0.1f, u)
    // Biten liste kafasından fırlar, süzülür.
    val round = floor(t / (ROW * 4)).toInt()
    for (k in maxOf(1, round)..round + 1) {
        val v = t - k * ROW * 4 + 0.3f
        if (v < 0f || v > 3.2f) continue
        val up = 1 - (1 - segment(v, 0f, 0.8f)).pow(3)
        val away = segment(v, 2.4f, 3.2f)
        val at = Offset(x + u * 0.36f * smooth(segment(v, 0.05f, 0.9f)), y - r * 0.6f - u * 0.15f * up - u * 0.1f * away)
        val side = u * 0.19f * pop(segment(v, 0f, 0.4f))
        rotate(-10 + 14 * up + 3 * wave(v * 0.7f), at) {
            mosaic(at, side, k, shown * (1 - away))
        }
        val tick = pop(segment(v, 0.7f, 1f)) * (1 - away)
        if (tick > 0f) {
            val c = at + Offset(side * 0.48f, side * 0.42f)
            val q = u * 0.036f * tick
            drawCircle(Color.White, q, c, shown)
            drawPath(Path().apply { moveTo(c.x - q * 0.42f, c.y + q * 0.02f); lineTo(c.x - q * 0.08f, c.y + q * 0.36f); lineTo(c.x + q * 0.46f, c.y - q * 0.3f) }, Color(0xFF14854E), shown, Stroke(q * 0.26f, cap = StrokeCap.Round))
        }
    }
}

private fun DrawScope.crumbs(seed: Int, t: Float, x: Float, y: Float, u: Float) {
    if (t !in 0f..0.7f) return
    repeat(9) { i ->
        val a = (hash(seed * 13 + i) - 0.5f) * 2.6f
        val v = u * (0.35f + 0.4f * hash(seed * 7 + i))
        drawCircle(PAINTS[(seed + i) % 6].copy(alpha = 1 - segment(t, 0.4f, 0.7f)), u * 0.011f * (1 - t), Offset(x + cos(a) * v * t, y + sin(a) * v * t + u * 1.1f * t * t))
    }
}

/** Soldaki balon yabancı kelimeyi söyler, plak döner, sağdaki balon Türkçesini. */
private fun DrawScope.words(t: Float, u: Float, shown: Float, look: ShowLook) {
    if (look.words.isEmpty()) return
    val lap = floor(t / WORD).toInt()
    val s = t.mod(WORD)
    val (theirs, ours) = look.words[lap.mod(look.words.size)]
    val y = size.height * 0.155f
    val out = 1 - segment(s, 2.55f, 2.9f)
    bubble(theirs, look, Offset(size.width / 2 - u * 0.2f, y - u * 0.03f), left = true, pop(segment(s, 0f, 0.4f)) * out, letters = 1f, s, u, shown, PAINTS[(lap * 2 + 4).mod(6)])
    bubble(ours, look, Offset(size.width / 2 + u * 0.2f, y + u * 0.02f), left = false, pop(segment(s, 1.25f, 1.6f)) * out, segment(s, 1.35f, 1.95f), s - 1.35f, u, shown, Color.White)
    // Harfler bir balondan ötekine uçar.
    repeat(7) { i ->
        val k = segment(s, 0.75f + i * 0.05f, 1.35f + i * 0.05f)
        if (k > 0f && k < 1f) drawCircle(Color.White.copy(alpha = shown * sin(k * PI.toFloat())), u * 0.012f, Offset(lerp(size.width / 2 - u * 0.24f, size.width / 2 + u * 0.24f, smooth(k)), y - u * (0.2f + 0.02f * i) * sin(k * PI.toFloat())))
    }
}

private fun DrawScope.bubble(value: String, look: ShowLook, at: Offset, left: Boolean, grown: Float, letters: Float, t: Float, u: Float, shown: Float, paint: Color) {
    if (grown <= 0.01f) return
    val text = look.text(value, 20, look.style)
    val pad = u * 0.045f
    val w = text.size.width + pad * 2
    val h = text.size.height + pad * 1.1f
    val x = if (left) at.x - w else at.x
    // Dar ekranda balon kenardan taşmasın.
    val fit = grown * minOf(1f, (size.width / 2 - u * 0.2f - 10.dp.toPx()) / w)
    scale(fit, fit, at) {
        rotate((if (left) -4 else 4) + 2 * wave(t * 0.6f), at) {
            drawRoundRect(paint.copy(alpha = shown), Offset(x, at.y - h / 2), Size(w, h), CornerRadius(h * 0.42f))
            val tip = if (left) -1 else 1
            drawPath(Path().apply { moveTo(at.x + tip * h * 0.1f, at.y - h * 0.12f); lineTo(at.x - tip * h * 0.26f, at.y + h * 0.22f); lineTo(at.x + tip * h * 0.3f, at.y + h * 0.3f); close() }, paint.copy(alpha = shown))
            val dark = if (paint.red + paint.green + paint.blue > 1.55f) Color(0xFF17130E) else Color.White
            clipPath(Path().apply { addRect(Rect(x, at.y - h, x + pad + text.size.width * letters + pad * letters, at.y + h)) }) {
                drawText(text, dark.copy(alpha = shown), Offset(x + pad, at.y - text.size.height / 2))
            }
        }
    }
}

/** Sahne ışıkları, yazılan arama ve patlayan kapaklar; aşağıda zıplayan kalabalık. */
private fun DrawScope.party(t: Float, u: Float, shown: Float, look: ShowLook, front: Boolean) {
    val lap = floor(t / TYPE).toInt()
    val s = t.mod(TYPE)
    val x = size.width / 2
    val y = size.height * 0.245f
    val pill = size.height * 0.43f
    if (!front) {
        for (i in 0..3) {
            val foot = Offset(size.width * (0.08f + 0.28f * i), -u * 0.05f)
            val a = 90 + 24 * wave(t * 0.23f + i * 0.27f) + (1.5f - i) * 13
            val lit = 0.20f + 0.14f * abs(wave(t + i * 0.25f))
            drawPath(Path().apply { moveTo(foot.x, foot.y); arcTo(Rect(foot, size.height * 0.62f), a - 7, 14f, false); close() }, Brush.radialGradient(0f to PAINTS[(i * 2 + 5) % 6].copy(alpha = lit * 2 * shown), 1f to Color.Transparent, center = foot, radius = size.height * 0.6f), blendMode = BlendMode.Screen)
        }
        // Aramadan çıkan kapaklar.
        val v = s - 2.35f
        if (v > 0f && v < 2.9f) for (i in 0..7) {
            val a = (i / 8f + hash(lap * 8 + i) * 0.05f) * 2 * PI.toFloat() - 1.2f
            val k = 1 - (1 - segment(v, i * 0.03f, 0.9f + i * 0.03f)).pow(3)
            val fall = segment(v, 1.7f, 2.9f)
            val at = Offset(x + cos(a) * u * 0.40f * k, y + sin(a) * u * 0.34f * k + size.height * 0.5f * fall * fall)
            rotate((hash(i + lap) - 0.5f) * 40 * k + 200 * fall * (hash(i) - 0.5f), at) { sleeve(at, u * 0.17f * pop(k), i + lap * 3, shown * (1 - segment(fall, 0.5f, 1f)), Color.Transparent) }
        }
        return
    }
    drawBurst(lap + 60, s - 2.3f, x, y, Bits.CONFETTI, 60, u * 1.35f)
    // Arama kutusu.
    val text = look.searches.getOrNull(lap.mod(look.searches.size.coerceAtLeast(1))) ?: return
    val typed = text.take((segment(s, 0.3f, 1.75f) * text.length).toInt().coerceAtLeast(0)).let { if (s > TYPE - 0.45f) text.take((text.length * (1 - segment(s, TYPE - 0.45f, TYPE - 0.05f))).toInt()) else it }
    val laid = look.text(typed.ifEmpty { " " }, 18, look.style)
    val w = u * 0.8f
    val h = u * 0.15f
    val press = 1 - 0.07f * sin(PI.toFloat() * segment(s, 1.85f, 2.1f))
    val c = Offset(x, pill)
    scale(press * pop(segment(t, 0.2f, 0.7f)), c) {
        drawRoundRect(Color.White.copy(alpha = shown), Offset(x - w / 2, pill - h / 2), Size(w, h), CornerRadius(h / 2))
        val g = Offset(x - w / 2 + h * 0.52f, pill - h * 0.03f)
        drawCircle(Color(0xFF17130E), h * 0.14f, g, shown, Stroke(h * 0.055f))
        drawLine(Color(0xFF17130E).copy(alpha = shown), g + Offset(h * 0.1f, h * 0.1f), g + Offset(h * 0.21f, h * 0.21f), h * 0.06f, StrokeCap.Round)
        val room = w - h * 1.5f
        val start = x - w / 2 + h * 0.95f
        val fit = minOf(1f, room / laid.size.width.coerceAtLeast(1))
        scale(fit, fit, Offset(start, pill)) { drawText(laid, Color(0xFF17130E).copy(alpha = shown), Offset(start, pill - laid.size.height / 2)) }
        if (t.mod(0.9f) < 0.5f || s in 0.3f..1.8f) drawRoundRect(PAINTS[2].copy(alpha = shown), Offset(start + (if (typed.isEmpty()) 0f else laid.size.width * fit) + h * 0.05f, pill - h * 0.22f), Size(h * 0.045f, h * 0.44f), CornerRadius(h))
    }
}

// ---- Parçacıklar ve şekiller ----

/** [t] saniye önce saçılmış parçalar: yukarı fırlar, dönerek düşer. Her şey [seed]'den hesaplanır. */
private fun DrawScope.drawBurst(seed: Int, t: Float, x: Float, y: Float, bits: Bits, count: Int, u: Float) {
    if (t !in 0f..2.2f) return
    repeat(count) { i ->
        val k = seed * 57 + i
        val a = -PI.toFloat() / 2 + (hash(k) - 0.5f) * (if (bits == Bits.CONFETTI) 4.2f else 2.6f)
        val v = u * (0.45f + 0.95f * hash(k + 1000))
        val slow = (1 - exp(-t * 2.4f)) / 2.4f
        val fall = (if (bits == Bits.CONFETTI) 0.42f else 0.12f) * u * t * t
        val at = Offset(x + cos(a) * v * slow * 1.2f + u * 0.02f * wave(t * 1.4f + hash(k + 5)), y + sin(a) * v * slow * 1.35f + fall)
        // Yazıların üstüne inmeden söner.
        val alpha = (1 - segment(t, 1.3f + 0.5f * hash(k + 9), 2.2f)) * (1 - segment(at.y, size.height * 0.46f, size.height * 0.6f))
        val paint = PAINTS[(k * 7).mod(6)].copy(alpha = alpha)
        val big = u * (0.018f + 0.018f * hash(k + 3)) * pop(segment(t, 0f, 0.18f))
        when (bits) {
            Bits.CONFETTI -> rotate(360 * hash(k + 7) + t * 300 * (hash(k + 8) - 0.5f), at) {
                val flat = abs(cos(t * (5 + 6 * hash(k + 4)) + k))
                if (i % 3 == 0) drawCircle(paint, big * 0.6f, at) else drawRoundRect(paint, Offset(at.x - big, at.y - big * 0.6f * flat), Size(big * 2, big * 1.2f * flat), CornerRadius(big * 0.25f))
            }
            Bits.NOTES -> note(at, big * 2.4f, 22 * wave(t + hash(k)), paint, i % 2 == 0)
            Bits.HEARTS -> rotate(26 * wave(t * 0.8f + hash(k)), at) { heart(at, big * 2.1f, if (i % 3 == 0) Color.White.copy(alpha = alpha) else PAINTS[2].copy(alpha = alpha)) }
        }
    }
}

private fun DrawScope.note(at: Offset, s: Float, turn: Float, paint: Color, pair: Boolean) = rotate(turn, at) {
    val stem = s * 0.12f
    fun one(x: Float) {
        rotate(-20f, Offset(x, at.y + s * 0.38f)) { drawOval(paint, Offset(x - s * 0.24f, at.y + s * 0.2f), Size(s * 0.48f, s * 0.36f)) }
        drawLine(paint, Offset(x + s * 0.18f, at.y + s * 0.36f), Offset(x + s * 0.18f, at.y - s * 0.5f), stem, StrokeCap.Round)
    }
    if (pair) {
        one(at.x - s * 0.36f); one(at.x + s * 0.32f)
        drawLine(paint, Offset(at.x - s * 0.18f, at.y - s * 0.46f), Offset(at.x + s * 0.5f, at.y - s * 0.46f), stem * 2.1f, StrokeCap.Round)
    } else {
        one(at.x)
        drawPath(Path().apply { moveTo(at.x + s * 0.18f, at.y - s * 0.5f); quadraticTo(at.x + s * 0.3f, at.y - s * 0.2f, at.x + s * 0.52f, at.y - s * 0.08f) }, paint, style = Stroke(stem * 1.3f, cap = StrokeCap.Round))
    }
}

private fun DrawScope.heart(at: Offset, s: Float, paint: Color) = drawPath(
    Path().apply {
        moveTo(at.x, at.y + s * 0.5f)
        cubicTo(at.x - s * 0.95f, at.y - s * 0.1f, at.x - s * 0.5f, at.y - s * 0.72f, at.x, at.y - s * 0.22f)
        cubicTo(at.x + s * 0.5f, at.y - s * 0.72f, at.x + s * 0.95f, at.y - s * 0.1f, at.x, at.y + s * 0.5f)
        close()
    },
    paint,
)

private fun DrawScope.star(at: Offset, s: Float, turn: Float, paint: Color) = rotate(turn, at) {
    drawPath(
        Path().apply {
            for (i in 0..7) {
                val r = if (i % 2 == 0) s else s * 0.38f
                val a = i * PI.toFloat() / 4
                if (i == 0) moveTo(at.x + r, at.y) else lineTo(at.x + cos(a) * r, at.y + sin(a) * r)
            }
            close()
        },
        paint,
    )
}

private fun DrawScope.tiny(at: Offset, r: Float, turn: Float, paint: Color) {
    drawCircle(paint, r, at)
    rotate(turn, at) { drawArc(Color.Black.copy(alpha = 0.32f), -90f, 180f, false, at - Offset(r * 0.72f, r * 0.72f), Size(r * 1.44f, r * 1.44f), style = Stroke(r * 0.13f)) }
    drawCircle(Color(0xFF17130E), r * 0.46f, at)
    for (side in intArrayOf(-1, 1)) drawRoundRect(Color.White, Offset(at.x + side * r * 0.17f - r * 0.065f, at.y - r * 0.15f), Size(r * 0.13f, r * 0.3f), CornerRadius(r * 0.07f))
}

/** Hayali kapak: altı resimden biri. [dim] üstüne sürülen karanlık. */
private fun DrawScope.sleeve(at: Offset, side: Float, index: Int, alpha: Float, dim: Color) {
    if (side <= 1f || alpha <= 0f) return
    val o = Offset(at.x - side / 2, at.y - side / 2)
    val round = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(Rect(o, Size(side, side)), CornerRadius(side * 0.17f))) }
    val a = PAINTS[index.mod(6)]
    val b = PAINTS[(index + 2).mod(6)]
    val c = PAINTS[(index + 5).mod(6)]
    clipPath(round) {
        drawRect(a, o, Size(side, side), alpha)
        when (index.mod(4)) {
            0 -> { drawCircle(c, side * 0.27f, at + Offset(0f, side * 0.05f), alpha); drawRect(b, o + Offset(0f, side * 0.6f), Size(side, side * 0.4f), alpha) }
            1 -> for (k in 4 downTo 1) drawCircle(if (k % 2 == 0) b else c, side * 0.17f * k, o + Offset(side, side), alpha)
            2 -> { drawPath(Path().apply { moveTo(o.x, o.y + side); lineTo(o.x + side * 0.4f, o.y + side * 0.32f); lineTo(o.x + side * 0.62f, o.y + side * 0.66f); lineTo(o.x + side * 0.76f, o.y + side * 0.48f); lineTo(o.x + side, o.y + side); close() }, b, alpha); drawCircle(c, side * 0.11f, o + Offset(side * 0.76f, side * 0.24f), alpha) }
            else -> for (k in 0..4) drawRoundRect(if (k % 2 == 0) b else c, o + Offset(side * (0.12f + 0.16f * k), side * (0.5f - 0.32f * hash(index + k))), Size(side * 0.1f, side * 0.64f * hash(index + k) + side * 0.05f), CornerRadius(side * 0.05f), alpha = alpha)
        }
        if (dim.alpha > 0f) drawRect(dim.copy(alpha = dim.alpha * alpha), o, Size(side, side))
    }
}

/** Dört kapaktan bir liste kapağı. */
private fun DrawScope.mosaic(at: Offset, side: Float, index: Int, alpha: Float) {
    if (side <= 1f || alpha <= 0f) return
    val o = Offset(at.x - side / 2, at.y - side / 2)
    clipPath(Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(Rect(o, Size(side, side)), CornerRadius(side * 0.17f))) }) {
        for (i in 0..3) {
            val q = o + Offset(side / 2 * (i % 2), side / 2 * (i / 2))
            drawRect(PAINTS[(index + i * 2).mod(6)], q, Size(side / 2, side / 2), alpha)
            drawCircle(PAINTS[(index + i * 2 + 3).mod(6)], side * 0.15f, q + Offset(side * 0.25f, side * (0.25f + 0.12f * (i % 2))), alpha)
        }
    }
}

/** Sahnenin zemini: üç renk birbirine akar, plağın arkası parlar, aşağıda yazılar için karanlığa iner. */
internal const val SKY = SHADE + """
uniform float2 size;
uniform float time;
uniform float2 hero;
layout(color) uniform half4 ground;
layout(color) uniform half4 c0;
layout(color) uniform half4 c1;
layout(color) uniform half4 c2;

half4 main(float2 at) {
    float2 p = at / size.x;
    float down = at.y / size.y;
    float2 q = p + 0.16 * float2(sin(p.y * 3.1 + time * 0.55), cos(p.x * 3.7 - time * 0.45));
    q += 0.09 * float2(sin(q.y * 5.3 - time * 0.8), cos(q.x * 4.9 + time * 0.65));
    float a = smoothstep(0.05, 0.95, q.x + 0.18 * sin(time * 0.31));
    float b = smoothstep(0.1, 1.0, q.y + 0.15 * cos(time * 0.27));
    float3 color = mix(mix(toEye(c0.rgb), toEye(c1.rgb), a), toEye(c2.rgb), b);
    float glow = exp(-3.2 * length((at - hero) / size.x));
    color *= 0.80 + 0.26 * glow;
    float edge = down + 0.02 * sin(p.x * 5.0 + time * 0.7);
    color = mix(color, toEye(ground.rgb), smoothstep(0.30, 0.62, edge));
    return half4(fromEye(color) + half(grain(at)), 1.0);
}
"""

/** Yüzeyi dalgalı, içi kapakların renklerinde sıvı; plağın dairesine göre ölçülür. */
internal const val LIQUID = SHADE + """
uniform float2 center;
uniform float radius;
uniform float level;
uniform float time;
layout(color) uniform half4 c0;
layout(color) uniform half4 c1;
layout(color) uniform half4 c2;
layout(color) uniform half4 c3;

half4 main(float2 at) {
    float2 p = (at - center) / radius;
    float wave = 0.045 * sin(p.x * 4.0 + time * 3.0) + 0.03 * sin(p.x * 7.0 - time * 2.0);
    float top = 1.12 - 2.24 * level + wave * (1.0 - smoothstep(0.92, 1.0, level));
    float wet = smoothstep(top - 0.012, top + 0.012, p.y);
    float2 q = p + 0.35 * float2(sin(p.y * 2.3 + time), cos(p.x * 2.1 - time));
    float a = smoothstep(-0.9, 0.9, q.x);
    float b = smoothstep(-0.9, 0.9, q.y);
    float3 color = mix(mix(toEye(c0.rgb), toEye(c1.rgb), a), mix(toEye(c2.rgb), toEye(c3.rgb), a), b);
    return half4(fromEye(color) + half(grain(at)), 1.0) * half(wet);
}
"""
