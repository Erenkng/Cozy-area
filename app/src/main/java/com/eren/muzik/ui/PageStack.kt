package com.eren.muzik.ui

import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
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
 * Sayfa yığını. Yeni sayfa sağdan kayar. Geri çekerken sayfa parmağı izler, küçülür ve köşeleri yuvarlanır; altında
 * önceki sayfa belirir. Bırakınca kayıp gider, vazgeçince yaylanıp yerine oturur. Geri düğmesi aynı yolu
 * jestsiz yapar. [under] en alttaki sekme içeriği.
 */
@Composable
fun PageStack(
    pages: List<String>,
    backEnabled: Boolean,
    onBack: () -> Unit,
    under: @Composable BoxScope.() -> Unit,
    page: @Composable (String) -> Unit,
) {
    val layers = remember { mutableStateListOf<Layer>().apply { pages.forEach { add(Layer(it, out = 0f)) } } }
    val scope = rememberCoroutineScope()
    val saved = rememberSaveableStateHolder()
    LaunchedEffect(pages) {
        val top = layers.lastOrNull { !it.leaving }
        layers.filter { !it.leaving && it.name !in pages }.forEach { layer ->
            layer.leaving = true
            scope.launch {
                // Yalnız en üstteki kayar; altındakiler zaten görünmüyordu.
                if (layer == top) layer.out.animateTo(1f, Motion.defaultSpatial())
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
            scope.launch { layer.out.animateTo(0f, Motion.defaultSpatial()) }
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

    Box(Modifier.fillMaxSize().beneath { layers.firstOrNull() }.quietIf(layers.isNotEmpty()), content = under)
    layers.forEachIndexed { i, layer ->
        // En üstteki ikisi hazır durur; daha alttakiler sırası gelince kaldığı yerden kurulur.
        if (i < layers.size - 2) return@forEachIndexed
        key(layer.name) {
            Box(
                Modifier
                    .fillMaxSize()
                    .beneath { layers.getOrNull(layers.indexOf(layer) + 1) }
                    .graphicsLayer { place(layer) }
                    .quietIf(i < layers.size - 1),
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

/** Üstündeki sayfa açıldıkça yerine kayar ve aydınlanır; tamamen örtülüyken çizilmez. */
private fun Modifier.beneath(above: () -> Layer?): Modifier = drawWithContent {
    drawContent()
    // Karartma kaymaz; yoksa kenarda aydınlık şerit kalır.
    above()?.takeIf { it.reveal > 0f }?.let { drawRect(Color.Black, alpha = lerp(0.5f, 0f, it.reveal)) }
}.graphicsLayer {
    val layer = above() ?: return@graphicsLayer
    if (layer.reveal <= 0f) alpha = 0f
    if (Motion.enabled) translationX = -layer.side * size.width * 0.16f * (1f - layer.reveal)
    // Döneceğin sayfa bulanıktan nete gelir.
    val blur = 14.dp.toPx() * (1f - layer.reveal) * (1f - layer.reveal)
    renderEffect = if (Motion.enabled && layer.reveal > 0f && blur > 0.5f) BlurEffect(blur, blur, TileMode.Clamp) else null
}

/** Örtülü içerik ekran okuyucuda okunmasın. */
private fun Modifier.quietIf(covered: Boolean): Modifier = if (covered) clearAndSetSemantics {} else this
