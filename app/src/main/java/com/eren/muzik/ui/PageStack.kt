package com.eren.muzik.ui

import com.eren.muzik.ui.theme.Skin
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.geometry.Offset
import androidx.compose.runtime.withFrameMillis
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.motion.lerp
import com.eren.muzik.ui.motion.segment
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private val CORNER = 30.dp

/** Bir sayfanın ekrandaki yeri. */
private class Layer(val name: String, out: Float) {
    /** 0 yerinde, 1 ekranın dışında. */
    val out = Animatable(out)

    /** Geri jesti ne kadar çekildi, 0-1. */
    val pull = Animatable(0f)

    /** Hangi yana gideceği: soldan çekilince sağa (1), sağdan çekilince sola (-1). */
    var side by mutableFloatStateOf(1f)
    var leaving by mutableStateOf(false)

    /** Jestin başında hızlı, sonunda ağır: sayfa parmağa takılmış gibi durur. */
    val eased get() = 1f - (1f - pull.value) * (1f - pull.value)

    /** Altındakinin ne kadarı açıldı. */
    val reveal get() = maxOf(out.value, eased * 0.35f).coerceIn(0f, 1f)
}

/**
 * İki sayfa yan yana: geldiğin sayfa solda, açtığın sağda durur, yeni sayfa açılınca şerit bir sayfa kayar.
 * [width] bir sayfanın eni. [side] açık sayfa yokken soldaki; [kept] sağdaki onun içinden açıldı, soldaki yerinde kalır.
 */
class PagePair(val width: Dp, val kept: Boolean, val side: @Composable BoxScope.() -> Unit)

/**
 * Bir sayfanın şeritteki yeri, sayfa eni cinsinden: 0 solda, 1 sağda, 2 dışarıda. [out] kendisinin, [above] üstündekilerin
 * dışarıda kalan payı.
 */
internal fun pairPlace(out: Float, above: List<Float>): Float = 1f + out - above.sumOf { (1f - it).toDouble() }.toFloat()

/**
 * Sayfa yığını. Yeni sayfa sağdan kayar. Geri çekerken sayfa parmağı izler, küçülür ve köşeleri yuvarlanır; altında
 * önceki sayfa belirir. Bırakınca kayıp gider, vazgeçince yaylanıp yerine oturur. Geri düğmesi aynı yolu
 * jestsiz yapar. [under] en alttaki sekme içeriği.
 */
@Composable
fun PageStack(
    pages: List<String>,
    backEnabled: Boolean,
    onBack: () -> Unit,
    pair: PagePair? = null,
    under: @Composable BoxScope.() -> Unit,
    page: @Composable (String) -> Unit,
) {
    val layers = remember { mutableStateListOf<Layer>().apply { pages.forEach { add(Layer(it, out = 0f)) } } }
    val scope = rememberCoroutineScope()
    val saved = rememberSaveableStateHolder()
    val ground = MaterialTheme.colorScheme.background
    val pairs by rememberUpdatedState(pair != null)
    fun <T> slide(): FiniteAnimationSpec<T> = if (pairs && Motion.enabled) tween(360, easing = PairEase) else Motion.defaultSpatial()
    LaunchedEffect(pages) {
        val top = layers.lastOrNull { !it.leaving }
        layers.filter { !it.leaving && it.name !in pages }.forEach { layer ->
            layer.leaving = true
            scope.launch {
                // Yalnız en üstteki kayar; altındakiler zaten görünmüyordu.
                if (layer == top) layer.out.animateTo(1f, slide())
                layers.remove(layer)
                saved.removeState(layer.name)
            }
        }
        pages.filter { name -> layers.none { !it.leaving && it.name == name } }.forEach { name ->
            // Giderken yeniden istenen sayfa yoldan döner.
            val layer = layers.find { it.name == name }?.also { layers.remove(it) } ?: Layer(name, out = 1f)
            layer.leaving = false
            layers.add(layer)
            scope.launch { layer.pull.animateTo(0f, Motion.defaultSpatial()) }
            scope.launch {
                // Sayfanın kurulması ilk kareyi uzatır; kayma o kareden sonra başlar ki takılmasın.
                if (layer.out.value == 1f) repeat(SETTLE) { withFrameMillis {} }
                layer.out.animateTo(0f, slide())
            }
        }
    }
    PredictiveBackHandler(backEnabled) { events ->
        val top = layers.lastOrNull { !it.leaving }
        try {
            events.collect {
                top?.side = if (it.swipeEdge == BackEventCompat.EDGE_RIGHT) -1f else 1f
                top?.pull?.snapTo(it.progress)
            }
            onBack()
        } catch (e: CancellationException) {
            scope.launch { top?.pull?.animateTo(0f, Motion.fastSpatial()) }
            throw e
        }
    }

    // Şeritte üstündekilerin payı; çizerken okunur.
    val above = { index: Int -> layers.drop(index + 1).map { maxOf(it.out.value, it.eased * 0.5f) } }
    pair?.let { two ->
        // Soldaki, yalnız açık sayfa yokken ya da sağdaki onun içinden açıldıysa görünür.
        val seen = layers.isEmpty() || two.kept && layers.size < 3 || layers.size == 1
        if (seen) Box(
            Modifier.width(two.width).fillMaxHeight().graphicsLayer {
                val over = above(-1).drop(if (two.kept) 1 else 0)
                translationX = (pairPlace(0f, over) - 1f) * size.width
            }.clipToBounds().quietIf(layers.size > if (two.kept) 1 else 0),
            content = two.side,
        )
    }
    val base = if (pair == null) Modifier.fillMaxSize().beneath(ground) { layers.firstOrNull() }.quietIf(layers.isNotEmpty())
    else Modifier.width(pair.width).fillMaxHeight().graphicsLayer {
        val over = above(-1)
        // Sağdaki sayfa soldakinin içinden açıldıysa kök yerinde, onun altında kalır.
        val place = pairPlace(0f, if (pair.kept) over.drop(1) else over)
        translationX = place * size.width
        if (place <= -1f || pair.kept && over.firstOrNull() == 0f) alpha = 0f
    }.clipToBounds().quietIf(layers.size > if (pair.kept) 0 else 1)
    Box(base, content = under)
    layers.forEachIndexed { i, layer ->
        // En üstteki ikisi hazır durur; daha alttakiler sırası gelince kaldığı yerden kurulur.
        if (i < layers.size - if (pair == null) 2 else 3) return@forEachIndexed
        key(layer.name) {
            Box(
                if (pair == null) Modifier
                    .fillMaxSize()
                    .beneath(ground) { layers.getOrNull(layers.indexOf(layer) + 1) }
                    .graphicsLayer { place(layer) }
                    .quietIf(i < layers.size - 1)
                else Modifier.width(pair.width).fillMaxHeight().graphicsLayer {
                    val place = pairPlace(maxOf(layer.out.value, layer.eased * 0.5f), above(layers.indexOf(layer)))
                    translationX = place * size.width
                    if (place <= -1f) alpha = 0f
                }.clipToBounds().quietIf(i < layers.size - 2),
            ) {
                saved.SaveableStateProvider(layer.name) { Surface(Modifier.fillMaxSize()) {
                        // Surface çocuklarını kendi boyuna zorlar; araya giren Box olmadan geri düğmesi bütün ekrana yayılır.
                        Box(Modifier.fillMaxSize()) { page(layer.name) }
                    } }
            }
        }
    }
}

private fun GraphicsLayerScope.place(layer: Layer) {
    // Yay hedefi geçince kenarda boşluk görünmesin.
    val out = layer.out.value.coerceIn(0f, 1f)
    if (!Motion.enabled) {
        alpha = 1f - out
        return
    }
    // Kayarken sayfa hazır bir resim gibi taşınır; içindeki yazılar ve ışıklar her karede yeniden çizilmez.
    if (out > 0f || layer.pull.value > 0f) compositingStrategy = CompositingStrategy.Offscreen
    val pulled = layer.eased.coerceIn(0f, 1f)
    val scale = 1f - 0.1f * pulled
    scaleX = scale
    scaleY = scale
    translationX = layer.side * (pulled * size.width * 0.05f + out * size.width * 1.05f)
    val round = maxOf(segment(pulled, 0f, 0.35f), segment(out, 0f, 0.12f))
    if (round > 0f) {
        shape = RoundedCornerShape(CORNER * round)
        clip = true
    }
}

/**
 * Üstündeki sayfa açıldıkça yerine kayar ve aydınlanır; tamamen örtülüyken çizilmez. Döneceğin sayfa bulanıktan nete
 * gelir: hareketin başında bir kez alınan küçük, bulanık resim gittikçe saydamlaşır. Bulanıklığı her karede yeniden
 * hesaplamak geçişi takıyordu.
 */
@Composable
private fun Modifier.beneath(ground: Color, above: () -> Layer?): Modifier {
    val whole = rememberGraphicsLayer()
    val small = rememberGraphicsLayer()
    val radius = with(LocalDensity.current) { 12.dp.toPx() } / SHRINK
    val blur = remember(radius) { BlurEffect(radius, radius, TileMode.Clamp) }
    val taken = remember { booleanArrayOf(false) }
    return drawWithContent {
        drawContent()
        // Karartma kaymaz; yoksa kenarda aydınlık şerit kalır.
        above()?.takeIf { it.reveal > 0f }?.let { drawRect(Color.Black, alpha = lerp(0.5f, 0f, it.reveal)) }
    }.graphicsLayer {
        val layer = above() ?: return@graphicsLayer
        if (layer.reveal <= 0f) alpha = 0f
        if (Motion.enabled) translationX = -layer.side * size.width * 0.16f * (1f - layer.reveal)
    }.drawWithContent {
        val reveal = above()?.reveal ?: 1f
        if (reveal <= 0f || reveal >= 1f || !Motion.enabled || Skin.flat) {
            // Örtülüyken içeriği değişmiş olabilir; resim her harekette yeniden alınır.
            taken[0] = false
            if (reveal > 0f) drawContent()
            return@drawWithContent
        }
        if (!taken[0]) {
            taken[0] = true
            whole.compositingStrategy = androidx.compose.ui.graphics.layer.CompositingStrategy.Offscreen
            whole.record { this@drawWithContent.drawContent() }
            small.record(IntSize(size.width.toInt() / SHRINK + 1, size.height.toInt() / SHRINK + 1)) {
                drawRect(ground)
                scale(1f / SHRINK, Offset.Zero) { drawLayer(whole) }
            }
            small.renderEffect = blur
        }
        drawLayer(whole)
        small.alpha = 1f - reveal * reveal
        scale(SHRINK.toFloat(), Offset.Zero) { drawLayer(small) }
    }
}

/** Şeridin kayması; hedefi geçmez. */
internal val PairEase = CubicBezierEasing(0.2f, 0f, 0f, 1f)

/** Bulanık resmin küçültme oranı. */
private const val SHRINK = 6

/** Yeni sayfa kaymadan önce geçen kare. */
private const val SETTLE = 2

/** Örtülü içerik ekran okuyucuda okunmasın. */
private fun Modifier.quietIf(covered: Boolean): Modifier = if (covered) clearAndSetSemantics {} else this
