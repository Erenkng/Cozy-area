package com.eren.muzik.ui.onboarding

import android.graphics.RuntimeShader
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eren.muzik.ui.components.RECORD_HUB
import com.eren.muzik.ui.components.SHADE
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.motion.lerp
import com.eren.muzik.ui.motion.segment
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin

/** Karşılamanın sahneleri, sırasıyla. */
internal enum class Scene { HELLO, SEARCH, SWIPE, LISTS, WORDS, FINALE }

/** Plağın ve kameranın bir andaki yeri. Yer piksel; [tilt] geriye yatma, [roll] ekranda dönme, derece; [power] ışığın gücü. */
private class Shot {
    var x = 0f; var y = 0f; var r = 1f; var tilt = 0f; var roll = 0f; var light = 0f; var power = 1f; var eclipse = 0f
    fun set(o: Shot) { x = o.x; y = o.y; r = o.r; tilt = o.tilt; roll = o.roll; light = o.light; power = o.power; eclipse = o.eclipse }
    fun toward(o: Shot, k: Float) {
        x = lerp(x, o.x, k); y = lerp(y, o.y, k); r = lerp(r, o.r, k); tilt = lerp(tilt, o.tilt, k); roll = lerp(roll, o.roll, k)
        light = lerp(light, o.light, k); power = lerp(power, o.power, k); eclipse = lerp(eclipse, o.eclipse, k)
    }
}

/**
 * Gösterinin saati ve olup bitenler. Saat yalnız çizimde okunur, ekran yeniden kurulmaz. Sahne değişince kamera kesilmez:
 * o an neredeyse oradan yeni yerine süzülür.
 */
@Stable
internal class ShowState {
    var time by mutableFloatStateOf(0f)
        private set
    var scene by mutableIntStateOf(0)
        private set
    private var before = 0
    private var changed = 0f
    private val from = Shot()
    private val now = Shot()
    private var pulsed = -9f
    private var leanX = 0f
    private var leanY = 0f
    private var wantX = 0f
    private var wantY = 0f
    private var touched = -9f
    private var angle = 0f
    private var spin = 0f
    private var left = -1f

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
        pulsed = time
    }

    fun leave() { if (left < 0) left = time }

    /** Oluklardan bir ışık halkası geçer. */
    fun pulse() { pulsed = time }

    fun tap() { pulse(); onHit(false) }

    /** Parmak plağı çevirir ve kamerayı hafifçe yatırır; bırakınca plak hızıyla dönmeyi sürdürür. */
    fun drag(at: Offset, by: Offset, width: Float, height: Float) {
        touched = time
        wantX = (at.x / width - 0.5f) * 2
        wantY = (at.y / height - 0.5f) * 2
        val x = at.x - now.x
        val y = at.y - now.y
        val degrees = (x * by.y - y * by.x) / maxOf(x * x + y * y, now.r * now.r * 0.16f) * 57.3f
        val old = angle
        angle += degrees
        spin = spin * 0.6f + degrees * 60 * 0.4f
        if (floor(old / 18) != floor(angle / 18)) onHit(false)
    }

    internal fun step(seconds: Float) {
        time += seconds
        val free = time - touched > 0.05f
        angle += (28f + if (free) spin else 0f) * seconds
        if (free) spin *= exp(-seconds * 1.1f)
        if (time - touched > 0.4f) { wantX = 0f; wantY = 0f }
        val k = 1 - exp(-seconds * 5)
        leanX += (wantX - leanX) * k
        leanY += (wantY - leanY) * k
    }

    private fun DrawScope.aim(): Shot {
        val goal = Shot()
        shot(goal, Scene.entries[scene], local)
        val k = if (Motion.enabled && changed > 0f) ease(segment(time - changed, 0f, MOVE)) else 1f
        if (k < 1f) { now.set(from); now.toward(goal, k) } else now.set(goal)
        now.tilt = (now.tilt - leanY * 14).coerceIn(-70f, 78f)
        now.roll += leanX * 9
        now.light += leanX * 40
        // Son: kamera plağın deliğinden içeri girer.
        if (left >= 0) {
            val t = time - left
            val near = ease(segment(t, 0f, 0.7f))
            now.x = lerp(now.x, size.width / 2, near); now.y = lerp(now.y, size.height / 2, near)
            now.tilt *= 1 - near; now.eclipse *= 1 - near
            now.light += 160 * near
            now.r *= (hypot(size.width, size.height) * 0.62f / (now.r * LABEL * RECORD_HUB)).pow(segment(t, 0.1f, 1.15f).pow(2.4f))
        }
        return now
    }

    /** Zemin ve plağın arkasında kalanlar. Kameranın yerini de bu hesaplar, [drawFront] aynısını kullanır. */
    internal fun DrawScope.drawBack(look: ShowLook) {
        val at = aim()
        sky(look, at)
        eachScene { scene, t, shown -> props(scene, t, shown, look, at, front = false) }
    }

    internal fun DrawScope.drawFront(look: ShowLook) {
        record(look, now)
        eachScene { scene, t, shown -> props(scene, t, shown, look, now, front = true) }
    }

    /** Giden sahne sönerken gelen belirir. */
    private inline fun eachScene(draw: (Scene, Float, Float) -> Unit) {
        val gone = if (left < 0) 1f else 1 - segment(time - left, 0f, 0.35f)
        if (Motion.enabled && changed > 0f) {
            val out = 1 - segment(time - changed, 0f, 0.45f)
            if (out > 0f) draw(Scene.entries[before], STILL[before] + time - changed, out)
        }
        draw(Scene.entries[scene], local, gone * if (Motion.enabled && changed > 0f) smooth(segment(time - changed, 0.25f, 1.1f)) else gone)
    }

    private fun paint(look: ShowLook, i: Int): Color {
        val k = if (Motion.enabled && changed > 0f) smooth(segment(time - changed, 0f, 1.3f)) else 1f
        val found = look.colors.getOrNull(i).takeIf { scene == Scene.SEARCH.ordinal && look.level > 0f } ?: LIGHTS[scene][i]
        return androidx.compose.ui.graphics.lerp(LIGHTS[before][i], found, k)
    }

    private fun DrawScope.sky(look: ShowLook, at: Shot) = with(look.sky) {
        setFloatUniform("size", size.width, size.height)
        setFloatUniform("time", if (Motion.enabled) time else 4f)
        setFloatUniform("hero", at.x, at.y)
        setFloatUniform("power", at.power * if (left < 0) 1f else 1 - segment(time - left, 0.5f, 1.05f))
        setColorUniform("ground", look.ground.toArgb())
        for (i in 0..2) setColorUniform("c$i", paint(look, i).toArgb())
        drawRect(ShaderBrush(this))
    }

    private fun DrawScope.record(look: ShowLook, at: Shot) = with(look.vinyl) {
        setFloatUniform("center", at.x, at.y)
        setFloatUniform("radius", at.r)
        setFloatUniform("tilt", at.tilt / 57.29578f)
        setFloatUniform("roll", at.roll / 57.29578f)
        setFloatUniform("spin", (if (Motion.enabled) angle else 20f) / 57.29578f)
        setFloatUniform("light", at.light / 57.29578f)
        setFloatUniform("power", at.power)
        setFloatUniform("eclipse", at.eclipse)
        setFloatUniform("level", look.level)
        val beat = if (!Motion.enabled) 9f else minOf(time - pulsed, (local - 0.9f).let { if (it < 0) 9f else it.mod(BEAT[scene]) })
        setFloatUniform("pulse", 0.34f + beat * 0.62f)
        setColorUniform("ground", look.ground.toArgb())
        for (i in 0..2) setColorUniform("c$i", paint(look, i).toArgb())
        // Yalnız plağın çevresi boyanır.
        val far = at.r * 1.35f
        val box = Rect(at.x - far, at.y - far, at.x + far, at.y + far).intersect(Rect(Offset.Zero, size))
        if (!box.isEmpty) drawRect(ShaderBrush(this), box.topLeft, box.size)
    }
}

/** Sahnenin dışarıdan aldıkları. [level] kütüphanenin ne kadarı bulundu, [colors] ve [pictures] bulunan kapaklar. */
@Stable
internal class ShowLook(val sky: RuntimeShader, val vinyl: RuntimeShader, val ground: Color, val texts: TextMeasurer, val words: List<Pair<String, String>>, val searches: List<String>) {
    var level = 0f
    var colors: List<Color> = emptyList()
    var pictures: List<ImageBitmap> = emptyList()
    lateinit var style: TextStyle
    private val measured = HashMap<Pair<String, Int>, TextLayoutResult>()
    fun text(value: String, sp: Int) = measured.getOrPut(value to sp) { texts.measure(value, style.copy(fontSize = sp.sp, lineHeight = (sp * 1.2f).sp, letterSpacing = (-0.02f * sp).sp), maxLines = 1) }
}

/**
 * Karşılamanın gösterisi: karanlıkta tek bir plak ve çevresinde dolaşan kamera. Plağın kendisi, oluklarındaki yansıma ve
 * zemindeki ışık gölgelendiricide hesaplanır; her şey zamanın fonksiyonudur. [between] zeminle plağın arasında durur.
 * Dokununca oluklardan ışık geçer, sürükleyince plak döner; ikisi de yalnız süs.
 */
@Composable
internal fun WelcomeShow(show: ShowState, step: Int, level: () -> Float, colors: List<Int>, pictures: List<ImageBitmap>, words: List<Pair<String, String>>, searches: List<String>, modifier: Modifier = Modifier, between: @Composable () -> Unit = {}) {
    val ground = MaterialTheme.colorScheme.background
    val texts = rememberTextMeasurer(0)
    val look = remember(ground, words, searches) { ShowLook(RuntimeShader(SKY), RuntimeShader(VINYL), ground, texts, words, searches) }
    look.style = MaterialTheme.typography.headlineLarge
    look.colors = remember(colors) { colors.map(::Color) }
    look.pictures = pictures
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
            var moved = 0f
            while (true) {
                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) break
                val by = change.positionChange()
                moved += by.getDistance()
                if (moved > viewConfiguration.touchSlop) show.drag(change.position, by, size.width.toFloat(), size.height.toFloat())
                change.consume()
            }
            if (moved <= viewConfiguration.touchSlop) show.tap()
        }
    },
)

/** Başlık kelime kelime, alttan süzülerek belirir. Ekran okuyucu bütün cümleyi bir kerede okur. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RisingWords(title: String, style: TextStyle, modifier: Modifier = Modifier, wait: Float = 0.15f) {
    val clock = remember { Animatable(if (Motion.enabled) 0f else 9f) }
    LaunchedEffect(Unit) { if (Motion.enabled) clock.animateTo(4f, tween(4_000, easing = LinearEasing)) }
    FlowRow(modifier.clearAndSetSemantics { contentDescription = title; heading() }) {
        title.split(' ').forEachIndexed { i, word ->
            Text(
                word, Modifier.padding(end = 11.dp).graphicsLayer {
                    val k = settle(segment(clock.value - wait - i * 0.09f, 0f, 1.1f))
                    translationY = (1 - k) * 30.dp.toPx()
                    alpha = segment(clock.value - wait - i * 0.09f, 0f, 0.6f)
                },
                color = Color.White, style = style,
            )
        }
    }
}

/** İlk çekim bitmeden yazılar gelmez: önce yalnız plak, saniye. */
internal const val OPENING = 3.2f

/** Kameranın bir sahneden ötekine süzülmesi, saniye. */
private const val MOVE = 1.5f

/** Animasyonlar kapalıyken gösterilen anlar ve ışık halkasının aralığı. */
private val STILL = floatArrayOf(9f, 4f, 3f, 4f, 1.6f, 3.4f)
private val BEAT = floatArrayOf(4.2f, 5f, 3.6f, 1.5f, 3.6f, 5.6f)

/** Etiketin yarıçapı, plağınkine göre; gölgelendiricideki sayıyla aynı. */
private const val LABEL = 0.36f

private fun DrawScope.unit() = minOf(size.width, size.height * 0.62f)
private fun smooth(x: Float) = x.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

/** Yavaş kalkar, uzun uzun durur: ağır bir kameranın hareketi. */
private fun ease(x: Float) = x.coerceIn(0f, 1f).let { if (it < 0.36f) 0.36f * (it / 0.36f).pow(3) * 0.92f else 1 - (1 - 0.36f * 0.92f) * ((1 - it) / 0.64f).pow(3.4f) }
private fun settle(x: Float) = 1 - (1 - x.coerceIn(0f, 1f)).pow(4)
private fun hash(i: Int) = sin(i * 127.1f + 11.7f).let { (it * 43758.547f).let { v -> v - floor(v) } }
private fun wave(x: Float) = sin(x * 2 * PI.toFloat())

private fun DrawScope.shot(s: Shot, scene: Scene, t: Float) {
    val u = unit()
    val w = size.width
    val h = size.height
    when (scene) {
        Scene.HELLO -> {
            // Önce karanlıkta plağın kenarı: ışık oluklarda gezer. Sonra kamera geri çekilir.
            val back = ease(segment(t, 1.7f, 4.4f))
            s.r = lerp(u * 1.75f, u * 0.40f, back)
            s.x = lerp(w * 1.12f, w * 0.5f, back)
            s.y = lerp(h * 0.66f, h * 0.285f, back)
            s.tilt = lerp(56f, 30f, back) + 9 * wave(t / 13) * back
            s.roll = lerp(-34f, -14f, back) + 7 * wave(t / 17 + 0.2f) * back
            s.light = lerp(150f, 262f, smooth(segment(t, 0.1f, 4.2f))) + 26 * wave(t / 9) * back
            s.power = smooth(segment(t, 0.05f, 1.5f)) * lerp(1.15f, 1f, back)
        }
        Scene.SEARCH -> {
            s.r = u * 0.40f; s.x = w / 2; s.y = h * 0.335f
            s.tilt = 68f; s.roll = 4 * wave(t / 14)
            s.light = 250 + 40 * wave(t / 11)
            s.power = 0.9f
        }
        Scene.SWIPE -> {
            s.r = u * 0.62f; s.x = w / 2 + u * 0.34f; s.y = h * 0.10f
            s.tilt = 16 + 5 * wave(t / 12); s.roll = 18f
            s.light = 236 + 34 * wave(t / 10)
        }
        Scene.LISTS -> {
            s.r = u * 0.25f; s.x = w / 2 - u * 0.2f; s.y = h * 0.20f
            s.tilt = 50f; s.roll = -20 + 4 * wave(t / 12)
            s.light = 235 + 30 * wave(t / 9)
        }
        Scene.WORDS -> {
            s.r = u * 0.37f; s.x = w / 2; s.y = h * 0.145f
            s.tilt = 0f; s.light = 270 + 60 * wave(t / 12)
            s.power = 0.62f; s.eclipse = 1f
        }
        Scene.FINALE -> {
            s.r = u * 0.235f; s.x = w / 2; s.y = h * 0.235f
            s.tilt = 12 + 8 * wave(t / 11); s.roll = 10 * wave(t / 15)
            s.light = 260 + 50 * wave(t / 8)
        }
    }
}

/** Her sahnenin üç ışığı: ana, yan ve arka. */
private val LIGHTS = listOf(
    listOf(0xFFFFB673, 0xFFE8436C, 0xFF5A3DE0), listOf(0xFF8FB6FF, 0xFF3D5BFF, 0xFF20C9BC), listOf(0xFFFFA0A8, 0xFFFF4F9A, 0xFF7A4DFF),
    listOf(0xFFFFD79A, 0xFF2FB583, 0xFF2C78DC), listOf(0xFFCBBEFF, 0xFF5C68FF, 0xFFE565BB), listOf(0xFFFFA273, 0xFFFF3A78, 0xFF6654FF),
).map { row -> row.map { Color(it) } }

// ---- Plağın çevresindekiler ----

private fun DrawScope.props(scene: Scene, t: Float, shown: Float, look: ShowLook, at: Shot, front: Boolean) {
    if (shown <= 0f) return
    when (scene) {
        Scene.HELLO, Scene.SWIPE -> if (!front) halo(t, shown, at)
        Scene.SEARCH -> carousel(t, shown * (1 - segment(look.level, 0f, 0.05f)), look, at, front)
        Scene.LISTS -> stream(t, shown, look, at, front)
        Scene.WORDS -> if (front) meanings(t, shown, look, at)
        Scene.FINALE -> if (front) searchLine(t, shown, look) else depths(t, shown, look, at)
    }
}

/** Plaktan yayılan çok ince ses halkaları, plakla aynı düzlemde. */
private fun DrawScope.halo(t: Float, shown: Float, at: Shot) = repeat(4) { i ->
    val k = ((t - 3.6f) / 5.6f - i / 4f).let { if (t < 3.6f) return@repeat else it.mod(1f) }
    val r = at.r * (1.02f + 0.9f * k)
    val flat = cos(at.tilt / 57.3f)
    withTransform({ rotate(at.roll, Offset(at.x, at.y)); scale(1f, flat, Offset(at.x, at.y)) }) {
        drawCircle(Color.White.copy(alpha = 0.17f * sin(k * PI.toFloat()) * (1 - k) * shown * segment(t, 3.6f, 5.5f)), r, Offset(at.x, at.y), style = Stroke(1.2.dp.toPx()))
    }
}

/** Henüz bulunmamış kapaklar: plağın çevresinde dik duran, sırayla ışık alan cam levhalar. */
private fun DrawScope.carousel(t: Float, shown: Float, look: ShowLook, at: Shot, front: Boolean) {
    if (shown <= 0f) return
    val u = unit()
    for (i in 0 until 7) {
        val a = i * 2 * PI.toFloat() / 7 + t * 0.32f
        val near = sin(a)
        if (near >= 0 != front) continue
        val rise = settle(segment(t, 0.2f + i * 0.1f, 1.6f + i * 0.1f))
        val big = u * 0.2f * (0.82f + 0.26f * near)
        val c = Offset(at.x + cos(a) * u * 0.42f, at.y - u * 0.13f + near * u * 0.12f + u * 0.1f * (1 - rise))
        // Işık kapıdan kapıya dolaşan bir bakış gibi gezer.
        val lit = exp(-((((t * 0.9f) - i).mod(7f) - 1f) * 1.6f).pow(2))
        pane(c, big, cos(a) * 0.55f, shown * rise * (0.34f + 0.4f * lit + 0.2f * (near + 1) / 2), LIGHTS[1][i % 3], LIGHTS[1][(i + 1) % 3], lit, null)
    }
}

/** Liste, ışıktan bir ray üstünde akıp plağa karışır. */
private fun DrawScope.stream(t: Float, shown: Float, look: ShowLook, at: Shot, front: Boolean) {
    val u = unit()
    // Sağ dışarıdan gelip plağın üstüne süzülen yay.
    val p0 = Offset(size.width / 2 + u * 0.95f, at.y - u * 0.36f)
    val p1 = Offset(size.width / 2 + u * 0.42f, at.y + u * 0.16f)
    val p2 = Offset(size.width / 2 + u * 0.16f, at.y - u * 0.2f)
    val p3 = Offset(at.x, at.y)
    fun place(k: Float): Offset { val m = 1 - k; return p0 * (m * m * m) + p1 * (3 * m * m * k) + p2 * (3 * m * k * k) + p3 * (k * k * k) }
    if (!front) {
        for (line in -2..2) {
            val path = Path().apply {
                for (j in 0..40) { val k = j / 40f; val q = place(k) + Offset(0f, line * u * 0.03f * (1 - k)); if (j == 0) moveTo(q.x, q.y) else lineTo(q.x, q.y) }
            }
            drawPath(path, Brush.linearGradient(listOf(LIGHTS[3][0].copy(alpha = 0f), LIGHTS[3][0].copy(alpha = (0.34f - 0.1f * abs(line)) * shown)), p0, p3), style = Stroke(1.dp.toPx(), cap = StrokeCap.Round))
        }
        return
    }
    val every = 1.5f
    val ride = 6f
    val lap = floor(t / every).toInt()
    for (index in lap - 4..lap + 1) {
        val k = (t - index * every + 1.8f) / ride
        if (index < -2 || k !in 0f..1f) continue
        val e = k.pow(1.25f)
        val end = segment(e, 0.74f, 1f)
        val c = place(e)
        pane(c, u * lerp(0.23f, 0.05f, smooth(e)), lerp(-0.5f, 0.75f, e), shown * segment(k, 0f, 0.1f) * (1 - end * end), LIGHTS[3][index.mod(3)], LIGHTS[3][(index + 1).mod(3)], 0.4f + 0.6f * end, look.pictures.getOrNull(index.mod(look.pictures.size.coerceAtLeast(1))), lean = 6f * wave(k))
    }
}

/** Yabancı söz, plağın karanlık yüzünde Türkçesine döner. */
private fun DrawScope.meanings(t: Float, shown: Float, look: ShowLook, at: Shot) {
    if (look.words.isEmpty()) return
    val every = 3.6f
    val s = t.mod(every)
    val (theirs, ours) = look.words[floor(t / every).toInt().mod(look.words.size)]
    val shift = 26.dp.toPx()
    fun line(value: String, k: Float, out: Float, size: Int, color: Color) {
        if (k <= 0f || out >= 1f) return
        val text = look.text(value, size)
        val fit = minOf(1f, at.r * 1.72f / text.size.width)
        val y = at.y + shift * (1 - settle(k)) - shift * out * out
        val alpha = smooth(k) * (1 - out) * shown
        // Işık yazının üstünden soldan sağa geçer.
        val sweep = at.x - text.size.width * 0.9f + text.size.width * 2.4f * segment(s, 0f, every)
        val brush = Brush.horizontalGradient(0f to color.copy(alpha = 0.62f), 0.5f to Color.White, 1f to color.copy(alpha = 0.62f), startX = sweep - at.r * 0.9f - (at.x - text.size.width / 2), endX = sweep + at.r * 0.9f - (at.x - text.size.width / 2))
        scale(fit, fit, Offset(at.x, y)) { drawText(text, brush, Offset(at.x - text.size.width / 2, y - text.size.height / 2), alpha) }
    }
    line(theirs, segment(s, 0f, 0.8f), segment(s, 1.25f, 1.7f), 40, LIGHTS[4][0])
    line(ours, segment(s, 1.72f, 2.5f), segment(s, 3.1f, 3.6f), 40, Color.White)
}

/** Derinlikten süzülerek gelen kapaklar; arama bitince akış hızlanır. */
private fun DrawScope.depths(t: Float, shown: Float, look: ShowLook, at: Shot) {
    val u = unit()
    // Geçilen yol, hızın toplamı: her aramada bir kez yumuşakça atılır.
    val gone = t * 0.085f + (floor(t / TYPE) + smooth(segment(t.mod(TYPE), 2.0f, 4.4f))) * 0.42f
    val many = 16
    (0 until many).map { i -> i to (gone + i / many.toFloat()).let { it - floor(it) } }.sortedBy { it.second }.forEach { (i, z) ->
        val lap = floor(gone + i / many.toFloat()).toInt()
        val a = (i * 0.618f + hash(i + lap * 31) * 0.12f) * 2 * PI.toFloat()
        val near = 1 / (1.16f - z)
        val out = u * (0.12f + 0.05f * hash(i * 5 + lap)) * near
        val c = Offset(at.x + cos(a) * out, at.y + sin(a) * out * 0.92f)
        val side = u * 0.055f * near
        if (c.x < -side || c.x > size.width + side) return@forEach
        val alpha = segment(z, 0.03f, 0.35f) * (1 - segment(z, 0.86f, 1f)) * shown * (1 - segment(c.y + side * 0.4f, size.height * 0.345f, size.height * 0.40f))
        pane(c, side, cos(a) * 0.5f, alpha, LIGHTS[5][i % 3], LIGHTS[5][(i + 1) % 3], 0.25f, look.pictures.getOrNull((i + lap).mod(look.pictures.size.coerceAtLeast(1))))
    }
}

private const val TYPE = 5.6f

/** Cam arama çubuğu ve yazılan söz. */
private fun DrawScope.searchLine(t: Float, shown: Float, look: ShowLook) {
    val text = look.searches.getOrNull(floor(t / TYPE).toInt().mod(look.searches.size.coerceAtLeast(1))) ?: return
    val s = t.mod(TYPE)
    val u = unit()
    val w = u * 0.82f
    val h = 56.dp.toPx()
    val o = Offset(size.width / 2 - w / 2, size.height * 0.435f - h / 2)
    val round = CornerRadius(h / 2)
    val sent = segment(s, 1.95f, 2.05f) * (1 - segment(s, 2.05f, 2.9f))
    drawRoundRect(Color(0xFF16161A).copy(alpha = 0.72f * shown), o, Size(w, h), round)
    drawRoundRect(Color.White.copy(alpha = (0.07f + 0.12f * sent) * shown), o, Size(w, h), round)
    drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = (0.38f + 0.5f * sent) * shown), Color.White.copy(alpha = 0.08f * shown)), o.y, o.y + h), o, Size(w, h), round, style = Stroke(1.dp.toPx()))
    val g = Offset(o.x + h * 0.5f, o.y + h * 0.47f)
    val ink = Color.White.copy(alpha = 0.9f * shown)
    drawCircle(ink, h * 0.115f, g, style = Stroke(1.8.dp.toPx()))
    drawLine(ink, g + Offset(h * 0.085f, h * 0.085f), g + Offset(h * 0.17f, h * 0.17f), 1.8.dp.toPx(), StrokeCap.Round)
    val laid = look.text(text, 18)
    val letters = (segment(s, 0.35f, 1.7f) * text.length).toInt()
    val clear = 1 - segment(s, TYPE - 0.5f, TYPE - 0.1f)
    val start = Offset(o.x + h * 0.92f, o.y + (h - laid.size.height) / 2)
    val edge = if (letters >= text.length) laid.size.width.toFloat() else laid.getHorizontalPosition(letters, true)
    clipPath(Path().apply { addRect(Rect(start.x, o.y, start.x + edge + 1, o.y + h)) }) { drawText(laid, Color.White.copy(alpha = shown * clear), start) }
    if (s < 1.95f && (s in 0.3f..1.75f || t.mod(1f) < 0.55f)) drawRoundRect(LIGHTS[5][0].copy(alpha = shown), Offset(start.x + edge + 2.dp.toPx(), o.y + h * 0.29f), Size(2.dp.toPx(), h * 0.42f), CornerRadius(h))
}

/** Uzayda duran kapak: [picture] varsa gerçek kapak, yoksa iki renkli cam. [turn] kendi ekseninde dönüşü, -1 ile 1 arası. */
private fun DrawScope.pane(at: Offset, side: Float, turn: Float, alpha: Float, a: Color, b: Color, lit: Float, picture: ImageBitmap?, lean: Float = 0f) {
    if (alpha <= 0.004f || side < 2f) return
    val narrow = cos(turn * 0.95f)
    withTransform({ rotate(lean, at); scale(narrow, 1f, at) }) {
        val o = Offset(at.x - side / 2, at.y - side / 2)
        val round = CornerRadius(side * 0.12f)
        // Yumuşak gölge: iki kat, büyüyerek söner.
        for (k in 1..3) drawRoundRect(Color.Black.copy(alpha = 0.10f * alpha), o + Offset(-side * 0.02f * k, side * 0.03f * k), Size(side * (1 + 0.04f * k), side * (1 + 0.04f * k)), CornerRadius(side * (0.12f + 0.03f * k)))
        clipPath(Path().apply { addRoundRect(RoundRect(Rect(o, Size(side, side)), round)) }) {
            if (picture != null) drawImage(picture, IntOffset.Zero, IntSize(picture.width, picture.height), IntOffset(o.x.toInt(), o.y.toInt()), IntSize(side.toInt() + 1, side.toInt() + 1), alpha, filterQuality = FilterQuality.Medium)
            else {
                drawRect(Color(0xFF131318), o, Size(side, side), alpha)
                drawRect(Brush.linearGradient(listOf(a.copy(alpha = 0.9f), b.copy(alpha = 0.55f), Color.Transparent), o, o + Offset(side, side * 1.1f)), o, Size(side, side), alpha * (0.45f + 0.55f * lit))
            }
            // Camın üstünden geçen yansıma.
            val x = side * (turn * 0.9f + 0.5f)
            drawRect(Brush.linearGradient(0f to Color.Transparent, 0.5f to Color.White.copy(alpha = 0.10f + 0.16f * lit), 1f to Color.Transparent, start = o + Offset(x - side * 0.5f, 0f), end = o + Offset(x + side * 0.3f, side * 0.5f)), o, Size(side, side), alpha)
        }
        drawRoundRect(Color.White.copy(alpha = (0.14f + 0.3f * lit) * alpha), o, Size(side, side), round, style = Stroke(1.dp.toPx()))
    }
}

/** Karanlık oda: plağın arkasından vuran iki renkli ışık, havadaki ince pus ve film greni. */
internal const val SKY = SHADE + """
uniform float2 size;
uniform float time;
uniform float2 hero;
uniform float power;
layout(color) uniform half4 ground;
layout(color) uniform half4 c0;
layout(color) uniform half4 c1;
layout(color) uniform half4 c2;

half4 main(float2 at) {
    float2 p = (at - hero) / size.x;
    float2 q = p + 0.10 * float2(sin(p.y * 3.3 + time * 0.23), cos(p.x * 2.9 - time * 0.19));
    q += 0.05 * float2(sin(q.y * 6.1 - time * 0.31), cos(q.x * 5.3 + time * 0.27));
    // Üç ışık ayrı yerlerden vurur, birbirine karışır.
    float2 a = float2(cos(time * 0.13), sin(time * 0.17)) * 0.22;
    float one = exp(-6.0 * dot(q - float2(-0.32, -0.20) - a, q - float2(-0.32, -0.20) - a));
    float two = exp(-4.6 * dot(q - float2(0.36, 0.02) + a, q - float2(0.36, 0.02) + a));
    float three = exp(-3.4 * dot(q - float2(0.0, 0.34), q - float2(0.0, 0.34)));
    float down = 1.0 - smoothstep(0.34, 0.60, at.y / size.y);
    float3 base = toEye(ground.rgb);
    float3 color = base;
    color = mix(color, toEye(c2.rgb), 0.58 * three * down * power);
    color = mix(color, toEye(c1.rgb), 0.62 * two * down * power);
    color = mix(color, toEye(c0.rgb), 0.50 * one * down * power);
    return half4(fromEye(color) + half(grain(at + fract(time) * 61.0) * 1.8), 1.0);
}
"""

/**
 * Plak: ekrandaki noktadan çıkan ışın, uzayda yatık duran diskle kesiştirilir. Oluklar ışığı yalnız kendilerine dik
 * yansıtır; gerçek plaktaki dönen ışık huzmeleri bundan çıkar. Etiket logonun kendisidir.
 */
internal const val VINYL = SHADE + """
uniform float2 center;
uniform float radius;
uniform float tilt;
uniform float roll;
uniform float spin;
uniform float light;
uniform float power;
uniform float eclipse;
uniform float level;
uniform float pulse;
layout(color) uniform half4 ground;
layout(color) uniform half4 c0;
layout(color) uniform half4 c1;
layout(color) uniform half4 c2;

const float FAR = 3.4;

float peak(float x) { return exp(-x * x); }
float ring(float x) { return fract(sin(floor(x) * 12.9898) * 43758.5453); }

float2 onDisc(float2 p, float ct, float st, out float3 hit) {
    float3 way = float3(p, FAR);
    float s = ct * FAR / (ct * FAR - st * p.y);
    hit = float3(0.0, 0.0, -FAR) + s * way;
    return float2(hit.x, hit.y * ct + hit.z * st);
}

float beam(float3 along, float3 view, float a, float sharp) {
    float3 l = normalize(float3(cos(a), sin(a), -0.75));
    float d = dot(along, normalize(l + view));
    return pow(max(1.0 - d * d, 0.0), sharp);
}

half4 main(float2 at) {
    float2 p = (at - center) / radius;
    float cr = cos(roll);
    float sr = sin(roll);
    p = float2(cr * p.x + sr * p.y, -sr * p.x + cr * p.y);
    float ct = cos(tilt);
    float st = sin(tilt);
    float3 hit;
    float2 d = onDisc(p, ct, st, hit);
    float r = length(d);
    float soft = 1.6 / (radius * max(ct, 0.3));
    float inside = 1.0 - smoothstep(1.0 - soft, 1.0, r);
    // Kalınlık: diskin biraz altındaki eşi, yalnız ön kenarda görünür.
    float3 low;
    float edge = 1.0 - smoothstep(1.0 - soft, 1.0, length(onDisc(p - float2(0.0, 0.028 * st), ct, st, low)));
    float cover = max(inside, edge);
    if (cover <= 0.0) return half4(0.0);

    float turn = atan(d.y, d.x);
    float3 along = normalize(float3(-d.y, d.x * ct, d.x * st) + 1e-5);
    float3 view = normalize(float3(0.0, 0.0, -FAR) - hit);
    float a0 = light;
    // Oluklar: ince halkalar, her biri biraz farklı parlak; şarkı araları koyu.
    float fine = 0.74 + 0.26 * sin(r * 330.0);
    float tone = 0.60 + 0.40 * ring(r * 86.0) + 0.10 * sin(turn * 5.0 - spin * 5.0 + ring(r * 40.0) * 6.28);
    float gap = 1.0;
    gap *= 1.0 - 0.75 * peak((r - 0.52) * 170.0);
    gap *= 1.0 - 0.75 * peak((r - 0.665) * 170.0);
    gap *= 1.0 - 0.75 * peak((r - 0.83) * 170.0);
    float play = smoothstep(0.40, 0.43, r) * (1.0 - smoothstep(0.965, 0.985, r));
    float groove = mix(0.35, fine * tone * gap, play);

    float3 k0 = mix(float3(c0.rgb), float3(1.0), 0.35);
    float3 k1 = float3(c1.rgb);
    float3 k2 = float3(c2.rgb);
    float3 lit = float3(0.0);
    lit += k0 * (1.55 * beam(along, view, a0, 120.0) + 0.42 * beam(along, view, a0, 18.0));
    lit += k1 * (0.95 * beam(along, view, a0 + 1.05, 60.0) + 0.26 * beam(along, view, a0 + 1.05, 10.0));
    lit += k2 * (0.80 * beam(along, view, a0 - 1.15, 44.0) + 0.24 * beam(along, view, a0 - 1.15, 8.0));
    // Işığa yakın kenar daha parlak.
    lit *= 0.62 + 0.5 * dot(d, float2(cos(a0), sin(a0)));
    float3 color = float3(0.016, 0.016, 0.019) + lit * groove * 0.62 * (1.0 - 0.94 * eclipse);

    // Bulunan şarkılar olukları dıştan içe renklendirir.
    float front = 1.0 - 0.57 * level;
    float filled = smoothstep(front - 0.012, front + 0.012, r) * step(0.002, level) * play;
    float3 dye = mix(mix(k0, k1, 0.5 + 0.5 * sin(turn + spin)), k2, 0.5 + 0.5 * sin(r * 7.0 - turn * 2.0));
    color += dye * filled * groove * (0.85 + 0.9 * beam(along, view, a0, 6.0));
    color += k0 * peak((r - front) * 46.0) * step(0.002, level) * (1.0 - smoothstep(0.94, 1.0, level)) * play;

    // Oluklardan geçen ışık halkası.
    float away = (r - pulse) * 15.0;
    color += mix(k0, k1, 0.4) * exp(-away * away) * groove * 0.75 * play * (1.0 - smoothstep(0.7, 1.05, pulse));

    // Tutulma: yüz karanlık, yalnız kenarda ışık.
    float rim = pow(clamp(r, 0.0, 1.0), 42.0);
    float side = 0.35 + 0.65 * (0.5 + 0.5 * dot(d, float2(cos(a0), sin(a0))));
    color += (k0 * 1.5 + k1 * 0.5) * rim * side * mix(0.30, 1.6, eclipse);

    // Etiket: krem kâğıt, üstünde logonun olukları.
    float q = r / 0.36;
    float paper = 1.0 - smoothstep(1.0 - soft * 2.8, 1.0, q);
    float2 e = float2(cos(turn - spin), sin(turn - spin)) * q;
    float w = soft * 2.8;
    float bar = max(1.0 - smoothstep(0.048 - w, 0.048 + w, abs(q - 0.68)), 1.0 - smoothstep(0.048 - w, 0.048 + w, abs(q - 0.46))) * smoothstep(-w, w, e.x);
    float hole = 1.0 - smoothstep(0.3 - w, 0.3 + w, q);
    float day = (0.50 + 0.34 * dot(d / 0.36, float2(cos(a0), sin(a0))) + 0.18) * (1.0 - 0.9 * eclipse);
    float3 cream = float3(0.965, 0.945, 0.905) * mix(float3(1.0), k0, 0.25) * day;
    cream = mix(cream, float3(ground.rgb), max(bar, hole));
    color = mix(color, cream, paper);

    color = mix(float3(0.10) * k0 + 0.02, color, inside);
    // Parlak yerler yanmasın; ışık yokken de zeminden ayrılmaz.
    color = 1.0 - exp(-color * 1.55);
    color = mix(float3(ground.rgb), color, clamp(power * 1.4, 0.0, 1.0));
    return half4(half3(color) + half(grain(at)), 1.0) * half(cover);
}
"""
