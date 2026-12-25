package com.eren.muzik.ui.tablet

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.eren.muzik.data.PlayableSong
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.components.LocalCovers
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.motion.lerp
import com.eren.muzik.ui.motion.segment
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.sin

/** Çalan kapağın ekrandaki yeri. Dp: iki ekranın yoğunluğu farklı olabilir. */
internal data class CoverSpot(val center: DpOffset, val side: Dp) {
    /** Ekran değişince eski yerin yeni ekrandaki karşılığı: yatayda ortalanır, dikeyde oranı korunur. */
    fun movedTo(before: DpSize, after: DpSize): CoverSpot =
        copy(center = DpOffset(center.x + (after.width - before.width) / 2, center.y * (after.height / before.height)))
}

/**
 * Katlanabilir açılıp kapanırken düzenler arasındaki geçiş, 0'dan 1'e. Kapak plak gibi dönerek eski yerinden yenisine
 * uçar: açılınca oynatıcının kapağı olur ve panel onun çevresinde açılır, kapanınca mini oynatıcıya iner.
 * Yalnız çizerken okunur, hiçbir şey yeniden ölçülmez.
 */
@Stable
internal class Unfold(moving: Boolean, val fromPhone: Boolean, val toPhone: Boolean, val from: CoverSpot?, val window: DpSize) {
    val amount = Animatable(if (moving) 0f else 1f)

    /** Oynatıcı panelindeki kapak; panel yerleşince yazar. */
    var placed by mutableStateOf<CoverSpot?>(null)

    /** Aynısı, panelin kendi köşesine göre. */
    var inPanel by mutableStateOf<CoverSpot?>(null)

    /** Kapağın şimdiki yeri, telefonda da büyük ekranda da. */
    var place: () -> CoverSpot? = { placed }

    val running: Boolean by derivedStateOf { amount.value < 1f }

    /** Kapak mini oynatıcıya uçuyor; oradaki, yerine inene kadar görünmez. */
    val landing: Boolean by derivedStateOf { toPhone && from != null && amount.value < 1f }

    /** Eski yerden yeniye yolun ne kadarı alındı. */
    fun way(): Float = segment(amount.value, 0f, if (toPhone) 0.85f else 0.66f).let { it * it * (3 - 2 * it) }
}

/** Panel kapağın çevresinden daire olarak açılır. */
internal fun Modifier.revealing(unfold: Unfold): Modifier = drawWithContent {
    val t = segment(unfold.amount.value, if (unfold.from == null) 0f else 0.56f, 1f)
    if (t >= 1f) return@drawWithContent drawContent()
    if (t <= 0f) return@drawWithContent
    val spot = unfold.inPanel
    val center = spot?.let { Offset(it.center.x.toPx(), it.center.y.toPx()) } ?: this.center
    val start = if (unfold.from == null || spot == null) 0f else spot.side.toPx() * 0.42f
    val end = maxOf(center.x, size.width - center.x).let { x -> hypot(x, maxOf(center.y, size.height - center.y)) }
    val radius = lerp(start, end, t * t * (3 - 2 * t))
    clipPath(Path().apply { addOval(Rect(center, radius)) }) { this@drawWithContent.drawContent() }
    // Plaktan yayılan halkalar.
    for (ring in Rings) drawCircle(Color.White.copy(alpha = 0.45f * (1f - t)), radius * ring, center, style = Stroke(1.5.dp.toPx()))
}

/** Kalan sayfa: telefonda bütün ekrandı, ortadan kendi yerine kayar. [side]: gelen sayfa hangi yanda (-1 sol, 1 sağ, 0 altta). */
internal fun Modifier.settling(unfold: Unfold, side: Int): Modifier = graphicsLayer {
    val t = unfold.amount.value
    if (t < 1f && unfold.fromPhone) translationX = side * size.width * 0.5f * (1f - segment(t, 0.02f, 0.62f).let { it * it * (3 - 2 * it) })
}

/** Sekmeler en son, kendi kenarlarından oturur. */
internal fun Modifier.landingTabs(unfold: Unfold): Modifier = graphicsLayer {
    val t = segment(unfold.amount.value, 0.45f, 0.9f)
    if (t >= 1f) return@graphicsLayer
    alpha = t
    translationY = (1f - t) * 28.dp.toPx()
}

/** Kapanınca tek sayfa, açıkken durduğu yandan ortaya döner. */
internal fun Modifier.closing(unfold: Unfold, left: Boolean): Modifier = graphicsLayer {
    val t = unfold.amount.value
    if (t < 1f) translationX = (if (left) 1 else -1) * size.width * 0.3f * (1f - segment(t, 0f, 0.6f).let { 1 - (1 - it) * (1 - it) * (1 - it) })
}

/** Uçan kapak, sol üst köşeye konmuş [base] boyundaki kutudan. */
internal fun Modifier.flying(unfold: Unfold, base: Dp): Modifier = graphicsLayer {
    val t = unfold.amount.value
    val start = unfold.from
    val end = unfold.place()
    // Yeni yeri belli olmadan bekler; panel ilk karede yerleşir.
    if (start == null || t >= 1f) {
        alpha = 0f
        return@graphicsLayer
    }
    val way = unfold.way()
    val target = end ?: start
    // Büyürken erken büyür, küçülürken geç küçülür: ikisinde de yolda iri görünür.
    val grow = if (target.side > start.side) 1 - (1 - way) * (1 - way) else way * way
    val side = lerp(start.side.toPx(), target.side.toPx(), grow)
    (side / base.toPx()).let { scaleX = it; scaleY = it }
    translationX = lerp(start.center.x.toPx(), target.center.x.toPx(), way) - size.width / 2
    translationY = lerp(start.center.y.toPx(), target.center.y.toPx(), way) - size.height / 2 - 90.dp.toPx() * sin(PI * way).toFloat()
    // Tam tur: indiğinde alttaki kapakla üst üste oturur.
    rotationZ = (if (unfold.toPhone) -1 else 1) * 720f * way
    alpha = if (unfold.toPhone) 1f else 1f - segment(t, 0.7f, 0.88f)
    shadowElevation = 16.dp.toPx() * sin(PI * way).toFloat()
    shape = CircleShape
    clip = true
}

private val Rings = floatArrayOf(1f, 0.82f, 0.66f)

/**
 * Düzen değiştiğinde baştan başlayan geçiş; ilk açılışta ve sistem animasyonları kapalıyken yoktur.
 * [phoneSpot] telefon düzeninde kapağın yeri. [carry] false ise kapak uçmaz.
 */
@Composable
internal fun rememberUnfold(shape: TabletShape?, window: DpSize, carry: Boolean, phoneSpot: () -> CoverSpot?): Unfold {
    val last = remember { arrayOfNulls<Pair<TabletShape?, Unfold>>(1) }
    // İlk karede sıfırda olmalı: sonradan alınsaydı yeni düzen bir an hazır görünür, sonra animasyon başlardı.
    val unfold = remember(shape) {
        val before = last[0]
        val moving = before != null && before.first != shape && Motion.enabled
        val from = if (moving && carry) Snapshot.withoutReadObservation { before.second.place()?.movedTo(before.second.window, window) } else null
        Unfold(moving, fromPhone = before?.first == null, toPhone = shape == null, from, window)
    }
    SideEffect {
        last[0] = shape to unfold
        // Yoğunluğu da içinde taşır; ekran değiştiği anda eskisi okunur.
        unfold.place = if (shape == null) phoneSpot else ({ unfold.placed })
    }
    LaunchedEffect(unfold) { if (unfold.amount.value < 1f) unfold.amount.animateTo(1f, tween(1000, easing = LinearEasing)) }
    return unfold
}

/** Düzen değişirken her şeyin üstünde uçan kapak. Dokunmaları geçirir. */
@Composable
internal fun FlyingRecord(unfold: Unfold, song: PlayableSong?) {
    if (song == null || unfold.from == null || !unfold.running) return
    val covers = LocalCovers.current
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.size(RecordSize).flying(unfold, RecordSize)) {
            // Küçüğü zaten bellektedir, hemen görünür; büyüğü yüklenince üstüne gelir.
            Cover(song.coverKey, song.coverColor, Modifier.fillMaxSize(), shape = CircleShape)
            song.coverKey?.let { AsyncImage(covers.large(it), null, Modifier.fillMaxSize().clip(CircleShape)) }
            Canvas(Modifier.fillMaxSize()) { drawCircle(Color.White.copy(alpha = 0.14f), size.minDimension / 2 - 1.dp.toPx(), style = Stroke(1.5.dp.toPx())) }
        }
    }
}

private val RecordSize = 320.dp
