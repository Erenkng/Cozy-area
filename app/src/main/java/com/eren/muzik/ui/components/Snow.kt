package com.eren.muzik.ui.components

import com.eren.muzik.ui.motion.EffectsLevel
import com.eren.muzik.ui.motion.Effects
import com.eren.muzik.ui.motion.flowFrame
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import kotlin.random.Random
import java.time.LocalDate
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.eren.muzik.ui.motion.Motion
import java.time.Month
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Kar ne zaman yağsın? */
enum class SnowMode {
    WINTER, ALWAYS, NEVER;

    fun falls(month: Month) = this == ALWAYS || this == WINTER && month in setOf(Month.DECEMBER, Month.JANUARY, Month.FEBRUARY)

    /** Ağaç ve ışık dizileri: aralık başından yılbaşı haftasının sonuna. "Hep" seçiliyse onlar da durur. */
    fun festive(day: LocalDate) = this == ALWAYS || this == WINTER && (day.month == Month.DECEMBER || day.month == Month.JANUARY && day.dayOfMonth <= 7)
}

/** Üstünde kar biriken bir kenar. */
private class Ledge {
    var at = Rect.Zero
    var shaken = -9f
    var hidden = false
    val hits = ArrayList<Offset>()
}

/** Savrulan tane: atılır, havada yavaşlar, süzülerek düşer. Hızlar saniyede piksel. */
private class Bit(var x: Float, var y: Float, var vx: Float, var vy: Float, val size: Float, val seed: Float, /** Ağaçtan döküldü; yalnız ana sayfada görünür. */ val tree: Boolean = false) { var age = 0f }

/**
 * Yağan kar ve biriktiği yerler. Taneler zamanın fonksiyonudur, yalnız konup konmadıkları hatırlanır. Kenardaki örtü
 * dakikalar içinde kalınlaşır, dokununca silkelenir ve yeniden birikir.
 */
@Stable
class Snow internal constructor() {
    internal var time by mutableFloatStateOf(0f)
    internal var on by mutableStateOf(false)

    /** Yılbaşı zamanı: ağaç, ışıklar ve ufak süsler görünür. Kar durmuşsa da kıpırdamadan dururlar. */
    var festive by mutableStateOf(false)

    /** Kullanıcının seçtikleri. */
    var look by mutableStateOf(WinterLook())

    /** Ana sayfa önde, üstünde başka sayfa ya da oynatıcı yok: ağaç yalnız o zaman kar döker. */
    var home by mutableStateOf(true)
    internal val falling get() = on && look.has(WinterItem.SNOW)
    internal val piles get() = falling && look.has(WinterItem.PILES)

    /** Süs yılbaşı zamanı ve kullanıcı istiyorsa görünür. */
    fun shows(item: WinterItem) = festive && look.has(item)

    /** Yağışın kendi saati: hız değişince taneler yerinden sıçramaz. */
    private var fallen = 0f

    /** Çalan şarkının o anki vuruşu, 0-1; ışıklar bununla parlar. */
    var pulse: () -> Float = { 0f }
    private val ledges = HashMap<Int, Ledge>()
    private val landed = BooleanArray(MOST_FLAKES)
    private val turnOf = IntArray(MOST_FLAKES) { -1 }
    private val bits = ArrayList<Bit>()
    private var dp = 1f
    private var tall = 1f

    /** Yükselen kenarın üstünde kalan, henüz savrulmamış taneler. */
    private var load = 0f
    private var from = Rect.Zero

    /** Sayfaların bugüne dek kaydığı toplam yol; süsler bunun değişmesinden savrulur. */
    internal var rolled = Offset.Zero
        private set

    /** Parmağın yeri ve hızı (saniyede piksel), [fingerAt] son görüldüğü an. */
    internal var finger = Offset.Zero
        private set
    internal var fingerSpeed = Offset.Zero
        private set
    internal var fingerAt = -9f
        private set

    /** Süslerin en son kıpırdatıldığı an. */
    internal var stirred by mutableFloatStateOf(-9f)
        private set

    internal val rolls = object : NestedScrollConnection {
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            if (on && consumed != Offset.Zero) { rolled += consumed; if (time - stirred > 0.2f) stirred = time }
            return Offset.Zero
        }
    }

    internal fun touch(at: Offset, speed: Offset) {
        if (!on) return
        finger = at; fingerSpeed = speed; fingerAt = time
        if (time - stirred > 0.2f) stirred = time
    }

    /** Sarsılan süsten kar dökülür. */
    internal fun shed(at: Rect, many: Int) { if (home && falling) repeat(many) { throwOne(at, at.top + at.height * Random.nextFloat(), 40 * dp, tree = true) } }

    internal fun ledge(seed: Int, at: Rect) {
        val own = ledges.getOrPut(seed) { Ledge() }
        // Ekran dışına kayan öğenin üstüne kar konmaz.
        own.at = at
    }

    /** Sayfadan giden öğe; sabit yerlerin (100'den küçük) karı saklanır. */
    internal fun leave(seed: Int) { if (seed >= CARDS) ledges.remove(seed) else ledges[seed]?.at = Rect.Zero }

    private var cards = CARDS
    internal fun next() = cards++

    /** Tam ekran oynatıcı açık: altında kalan öğelere tane konmaz. */
    var covered = false
    private fun open(seed: Int, own: Ledge) = !own.hidden && own.at.width > 0 && (!covered || seed == PLAYER)

    /** Örtü ağır büyür: yeni tane konmuş ya da silkelenmişse her karede, yoksa saniyede altı kez çizilir. */
    internal fun beat(seed: Int): Int {
        val now = time
        val own = ledges[seed] ?: return 0
        val moving = now - own.shaken < 0.6f || own.hits.lastOrNull()?.let { now - it.y < 0.5f } == true
        return (now * (if (moving) 60 else if (Effects.level == EffectsLevel.LIGHT) 2 else 6)).toInt()
    }

    /** Dokunuldu: üstündeki kar dökülür. */
    fun shake(seed: Int) {
        val own = ledges[seed] ?: return
        if (!piles || time - own.shaken < 1.5f) return
        val thick = thick(own)
        own.shaken = time
        own.hits.clear()
        repeat((8 + 18 * thick).toInt()) { throwOne(own.at, own.at.top, 60 * dp) }
    }

    private fun throwOne(edge: Rect, y: Float, up: Float, tree: Boolean = false) {
        val a = Random.nextFloat()
        val b = Random.nextFloat()
        bits += Bit(edge.left + edge.width * (0.05f + 0.90f * Random.nextFloat()), y - 4 * dp * a, (a - 0.5f) * 130 * dp, -up * (0.45f + 0.85f * b), 0.7f + 1.9f * Random.nextFloat(), a * 40, tree)
        while (bits.size > MOST) bits.removeAt(0)
    }

    /** Görünmeyen öğenin üstüne tane konmaz. */
    fun hide(seed: Int, hidden: Boolean) { ledges.getOrPut(seed) { Ledge() }.hidden = hidden }

    /** Öğe yerinden kalkıyor: üstündeki kar bundan sonra [carry] ile savrulur. */
    fun lift(seed: Int) {
        val own = ledges[seed] ?: return
        if (!piles) return
        load = 26 + 84 * thick(own)
        from = own.at
        own.shaken = time
        own.hits.clear()
    }

    /** Kenar şimdi [top]'ta ve [speed] hızıyla yükseliyor; kar o hızla yukarı atılır, hızlandıkça çok dökülür. */
    fun carry(top: Float, speed: Float, seconds: Float) {
        if (load < 1f || speed <= 0f) return
        val go = minOf(load, load * (speed * seconds / (170 * dp)).coerceIn(0.02f, 1f) + 0.6f)
        load -= go
        repeat(go.toInt().coerceAtLeast(1)) { throwOne(from, top, (speed * 0.75f).coerceIn(300 * dp, 1_500 * dp)) }
    }

    /** Havadaki taneler: ağırlık ile hava direnci. Hızlı atılan çabuk yavaşlar, sonra herkes kendi hızıyla süzülür. */
    internal fun move(seconds: Float) {
        fallen += seconds * look.pace
        if (bits.isEmpty()) return
        if (!home) bits.removeAll { it.tree }
        val each = bits.iterator()
        while (each.hasNext()) {
            val bit = each.next()
            bit.age += seconds
            val drag = 3.4f - 0.5f * bit.size
            val calm = (46 + 34 * bit.size) * dp * look.pace
            bit.vy += (calm - bit.vy) * drag * seconds
            // Süzülürken sağa sola salınır.
            val sway = sin(bit.age * (1.6f + bit.size * 0.4f) + bit.seed) * 22 * dp
            bit.vx += (sway - bit.vx) * 1.7f * seconds
            val before = bit.y
            bit.x += bit.vx * seconds
            bit.y += bit.vy * seconds
            val rest = if (bit.vy <= 0) null else ledges.entries.firstOrNull { (seed, own) -> open(seed, own) && bit.x > own.at.left + 8 * dp && bit.x < own.at.right - 8 * dp && before <= own.at.top && bit.y > own.at.top }?.value
            if (rest != null) {
                rest.hits += Offset(bit.x - rest.at.left, time)
                if (rest.hits.size > 14) rest.hits.removeAt(0)
            }
            if (rest != null || bit.y > tall || bit.age > 14f) each.remove()
        }
    }

    /** 0 çıplak, 1 kalın. Açılışta ince bir örtü vardır, üç dakikada dolar; sonradan açılan sayfada da o kadardır. */
    private fun thick(own: Ledge): Float {
        val since = time - maxOf(0f, own.shaken)
        val grown = 1 - exp(-since / 75)
        return if (own.shaken > 0f) lerpTo(0f, 1f, grown) else 0.20f + 0.80f * grown
    }

    internal fun DrawScope.fall(alpha: Float) {
        if (!falling || alpha <= 0.01f) return
        val dp = 1.dp.toPx()
        this@Snow.dp = dp
        this@Snow.tall = size.height + 8 * dp
        val tall = size.height + 24 * dp
        for (i in 0 until (FLAKES * look.share * Effects.level.dust).toInt().coerceAtMost(MOST_FLAKES)) {
            val near = hash(i * 3 + 1)
            val speed = (13 + 30 * near) * dp
            val path = fallen * speed + hash(i * 5 + 2) * tall
            val lap = floor(path / tall).toInt()
            val y = path - lap * tall - 12 * dp
            if (turnOf[i] != lap) { turnOf[i] = lap; landed[i] = false }
            if (landed[i]) continue
            val wind = (5 + 9 * near) * dp
            val drift = hash(i * 11 + lap * 7) * size.width + time * wind * 0.45f + sin(time * (0.35f + 0.5f * hash(i + 40)) + i) * 13 * dp
            val x = drift - floor(drift / size.width) * size.width
            // Yakın taneler kenara konar; uzaktakiler arkadan geçer.
            if (near > 0.45f) for ((seed, own) in ledges) {
                val at = own.at
                if (open(seed, own) && x > at.left + 10 * dp && x < at.right - 10 * dp && y >= at.top && y - speed * look.pace * 0.06f < at.top) {
                    landed[i] = true
                    own.hits += Offset(x - at.left, time)
                    if (own.hits.size > 10) own.hits.removeAt(0)
                }
            }
            val r = (0.55f + 1.25f * near * near) * dp
            // Birkaç tane merceğe çok yakındır: iri ve bulanık.
            if (i % 19 == 0) {
                drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.26f * alpha), Color.Transparent), Offset(x, y), 5.5f * dp), 5.5f * dp, Offset(x, y))
                continue
            }
            val ink = Color.White.copy(alpha = (0.34f + 0.56f * near) * alpha)
            drawCircle(ink, r, Offset(x, y))
            // Tam yuvarlak değil, ufalanmış.
            if (near > 0.6f) drawCircle(ink, r * 0.62f, Offset(x + r * (hash(i) - 0.5f) * 1.7f, y + r * (hash(i + 9) - 0.5f) * 1.7f))
        }
    }

    internal fun DrawScope.loose() {
        if (!falling) return
        val dp = 1.dp.toPx()
        for (bit in bits) {
            val ink = Color.White.copy(alpha = 0.92f * minOf(1f, bit.age / 0.05f))
            val r = bit.size * 0.85f * dp
            drawCircle(ink, r, Offset(bit.x, bit.y))
            if (bit.size > 1.4f) drawCircle(ink, r * 0.6f, Offset(bit.x + r * 0.8f, bit.y - r * 0.5f))
        }
    }

    /** Kenarın üstündeki örtü. [at] öğenin yeri, [corner] köşesi, [most] en kalın hali. */
    internal fun DrawScope.cap(seed: Int, shape: Int, at: Rect, corner: Float, most: Float) {
        val own = ledges[seed] ?: return
        if (!piles) return
        val dp = 1.dp.toPx()
        val fall = ((time - own.shaken) / 0.35f).coerceIn(0f, 1f)
        val thick = if (fall < 1f) 0.5f * (1 - fall) else thick(own)
        if (thick < 0.02f || at.width < 24 * dp) return
        val round = minOf(corner, at.height / 2)
        val start = at.left + round * 0.24f
        val end = at.right - round * 0.24f
        fun ground(x: Float): Float {
            val inside = minOf(x - at.left, at.right - x)
            return at.top + if (inside >= round) 0f else round - sqrt((round * round - (round - inside).pow(2)).coerceAtLeast(0f))
        }
        val steps = ((end - start) / (4 * dp)).toInt().coerceIn(8, 220)
        val high = FloatArray(steps + 1) { i ->
            val x = start + (end - start) * i / steps
            val far = (x - start) / dp
            val mound = smooth((noise(far / 62f + shape * 3.7f) - 0.42f) / 0.5f)
            val rough = noise(far / 17f + shape * 9.1f)
            var h = most * (0.20f + 0.16f * rough + 0.78f * mound * mound) * thick
            // İnceyken yer yer açık kalır.
            h -= most * 0.16f * (1 - thick) * (1 - mound)
            for (hit in own.hits) {
                val away = (x - at.left - hit.x) / (6.5f * dp)
                val age = time - hit.y
                if (abs(away) < 3 && age < 9) h += 1.5f * dp * exp(-away * away) * exp(-age / 3.2f) * minOf(1f, age / 0.15f)
            }
            val side = minOf(x - start, end - x) / (13 * dp)
            h.coerceAtLeast(0f) * smooth(side)
        }
        val line = Path()
        val body = Path()
        for (i in 0..steps) {
            val x = start + (end - start) * i / steps
            val y = ground(x) - high[i]
            if (i == 0) { line.moveTo(x, y); body.moveTo(x, ground(x) + dp) } else line.lineTo(x, y)
            body.lineTo(x, y)
        }
        for (i in steps downTo 0) {
            val x = start + (end - start) * i / steps
            // Alt kenarı da dümdüz değil: örtü öğeye biraz taşar.
            val hang = if (high[i] < 0.6f * dp) 0f else (0.5f + 1.7f * noise((x - start) / dp / 23f + shape)) * dp * thick
            body.lineTo(x, ground(x) + hang)
        }
        body.close()
        drawPath(body, Brush.verticalGradient(0f to Color(0xFFFBFCFE), 0.55f to Color(0xFFE9EEF6), 1f to Color(0xFFC3CEE1), startY = at.top - most, endY = at.top + 3 * dp))
        // Tepeden vuran ışık ve ufak pütürler.
        drawPath(line, Color.White.copy(alpha = 0.75f), style = Stroke(0.9f * dp))
        for (i in 0 until steps / 2) {
            val k = (hash(i * 23 + shape) * steps).toInt()
            if (high[k] < 3 * dp) continue
            val x = start + (end - start) * k / steps
            drawCircle(Color(0xFF9FAFC9).copy(alpha = 0.34f), 0.45f * dp, Offset(x, ground(x) - high[k] * (0.12f + 0.62f * hash(i * 29 + shape))))
        }
    }

    private companion object {
        const val FLAKES = 84
        const val MOST_FLAKES = 210
        const val MOST = 170
        const val CARDS = 100
        const val PLAYER = 14
        fun hash(i: Int) = sin(i * 127.1f + 3.1f).let { (it * 43758.547f).let { v -> v - floor(v) } }
        fun smooth(x: Float) = x.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
        fun lerpTo(a: Float, b: Float, k: Float) = a + (b - a) * k
        fun noise(x: Float): Float {
            val i = floor(x).toInt()
            return lerpTo(hash(i), hash(i + 1), smooth(x - i))
        }
    }
}

val LocalSnow = staticCompositionLocalOf<Snow?> { null }

/** Uygulama açık kaldıkça örtü durur; sayfa değişince baştan birikmez. [falls] değilse hiçbir şey çizilmez, saat de işlemez. */
@Composable
fun rememberSnow(falls: Boolean): Snow {
    val snow = remember { Snow() }
    val going by rememberUpdatedState(falls && Motion.enabled)
    SideEffect { snow.on = going }
    LaunchedEffect(going) {
        var last = withFrameMillis { it }
        while (going) {
            // Ağır ağır düşen tanelere bu kadar kare yeter; pil de dayanır.
            flowFrame(25) { now ->
                val passed = (now - last).coerceIn(0, 100) / 1_000f
                last = now
                snow.move(passed)
                snow.time += passed
            }
        }
    }
    return snow
}

/** Yağan taneler ve savrulanlar; dokunuşu almaz. [alpha] yalnız yağanlara. */
@Composable
fun Snowfall(snow: Snow, modifier: Modifier, alpha: () -> Float = { 1f }) = Spacer(modifier.graphicsLayer().drawBehind { if (snow.time >= 0f) with(snow) { fall(alpha()); loose() } })

/** Parmağı ve kaymayı izler, hiçbirini almaz; süsler bunlarla savrulur. Bütün sayfaları saran öğeye konur. */
fun Modifier.stirs(snow: Snow): Modifier = nestedScroll(snow.rolls).pointerInput(snow) {
    awaitPointerEventScope {
        while (true) {
            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.pressed } ?: continue
            val passed = (change.uptimeMillis - change.previousUptimeMillis).coerceAtLeast(1) / 1_000f
            snow.touch(change.position, if (change.previousPressed) (change.position - change.previousPosition) / passed else Offset.Zero)
        }
    }
}

/** Öğenin üst kenarında kar birikir. [seed] öğeye özgüdür: biçimi ondan çıkar. [aside] öğenin kendi iç kenar boşluğu. */
fun Modifier.snowy(seed: Int, corner: Dp, most: Dp = 10.dp, aside: Dp = 0.dp): Modifier = composed {
    val snow = LocalSnow.current
    if (snow == null || !snow.piles) this else holdsSnow(snow, seed, seed, corner, most, aside)
}

/** Kart, kapak, ayar kutusu: aynı kar, biçimi [name]'den. Dokununca (kaydırınca değil) silkelenir. */
fun Modifier.snowyCard(name: Any?, corner: Dp, most: Dp = 6.dp): Modifier = composed {
    val snow = LocalSnow.current
    if (snow == null || !snow.piles) return@composed this
    val seed = remember(snow) { snow.next() }
    holdsSnow(snow, seed, 100 + name.hashCode().mod(800), corner, most, 0.dp).pointerInput(seed) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, PointerEventPass.Initial)
            if (waitForUpOrCancellation(PointerEventPass.Initial) != null) snow.shake(seed)
        }
    }
}

@Composable
private fun Modifier.holdsSnow(snow: Snow, seed: Int, shape: Int, corner: Dp, most: Dp, aside: Dp): Modifier {
    DisposableEffect(seed) { onDispose { snow.leave(seed) } }
    val beat by remember(snow, seed) { derivedStateOf { snow.beat(seed) } }
    return onGloballyPositioned { place ->
        val at = place.boundsInRoot()
        // Üstü kesilmişse (listede yukarı kaymış) gerçek kenarı görünmüyordur; tane konmaz.
        snow.ledge(seed, if (at.top > place.positionInRoot().y + 1f) Rect.Zero else at)
    }.graphicsLayer().drawWithContent {
        drawContent()
        if (beat >= 0) with(snow) { cap(seed, shape, Rect(aside.toPx(), 0f, size.width - aside.toPx(), size.height), corner.toPx(), most.toPx()) }
    }
}
