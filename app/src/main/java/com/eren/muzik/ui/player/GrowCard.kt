package com.eren.muzik.ui.player

import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.motion.lerp
import com.eren.muzik.ui.motion.segment

/** Kartın köşesi: içindeki 48 dp düğmenin yarıçapı (24) + çevresindeki boşluk (16). Kenarlar eş merkezli durur. */
internal val CardCorner = 40.dp
internal val CardGap = 16.dp

/** Oynatıcıda kendi içinden büyüyüp bilgisini gösteren düğmeler. */
enum class Growing { OUTPUT, QUALITY, MENU }

/** Düğmelerin yerleri ve hangisinin açık olduğu. */
@Stable
class GrowState {
    var open by mutableStateOf<Growing?>(null)
        private set

    /** Kapanırken de içeriği çizilen. */
    var shown by mutableStateOf<Growing?>(null)
        internal set
    internal val places = mutableStateMapOf<Growing, Rect>()

    internal val grow = Animatable(0f)

    fun open(which: Growing) {
        open = which
    }

    fun close() {
        open = null
    }
}

/** Kapanırken içindeki düğmelere ikinci kez basılmasın. */
private fun Modifier.deaf() = pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() } } }

/** Düğmenin yerini bildirir; kartı büyürken yazısı erir, çünkü kart odur. */
@Composable
fun Modifier.growsInto(state: GrowState, which: Growing): Modifier =
    onGloballyPositioned { state.places[which] = it.boundsInRoot() }.graphicsLayer { alpha = if (state.shown == which) 1f - segment(state.grow.value, 0f, 0.35f) else 1f }

/**
 * Dokunulan düğmenin yerinden, onun biçiminde başlar; içeriği kadar yer kaplayana dek yaylanarak büyür. Alttaki düğme
 * yukarı, üstteki aşağı açılır. Dışarı dokununca ya da geri gelince düğmeye geri çekilir.
 */
@Composable
fun GrowCard(state: GrowState, color: () -> Color, content: @Composable (Growing) -> Unit) {
    val grow = state.grow
    LaunchedEffect(state.open) {
        val next = state.open
        if (next != null) {
            // Menüden başka karta geçerken önce menü kendi düğmesine çekilir.
            if (state.shown != null && state.shown != next) grow.animateTo(0f, tween(if (Motion.enabled) 160 else 0))
            state.shown = next
            grow.animateTo(1f, if (Motion.enabled) spring(dampingRatio = 0.74f, stiffness = 300f) else tween(150))
        } else {
            grow.animateTo(0f, if (Motion.enabled) spring(dampingRatio = 0.92f, stiffness = 420f) else tween(150))
            state.shown = null
        }
    }
    BackHandler(state.open != null, state::close)
    val which = state.shown ?: return
    // Biçimi bilinmeyen şarkıda kalite düğmesi yoktur; kart o zaman menünün yerinden büyür.
    val from = state.places[which] ?: state.places[Growing.MENU] ?: return
    var target by remember(which) { mutableStateOf(from) }

    Box(
        Modifier
            .fillMaxSize()
            .drawBehind { drawRect(Color.Black, alpha = 0.42f * grow.value.coerceIn(0f, 1f)) }
            .clickable(null, null, enabled = state.open != null, onClick = state::close)
            .drawWithContent {
                val t = grow.value
                val rect = Rect(lerp(from.left, target.left, t), lerp(from.top, target.top, t), lerp(from.right, target.right, t), lerp(from.bottom, target.bottom, t))
                val corner = CornerRadius(lerp(from.height / 2, CardCorner.toPx(), t.coerceIn(0f, 1f)))
                val shape = Path().apply { addRoundRect(RoundRect(rect, corner)) }
                drawPath(shape, color(), alpha = segment(t, 0f, 0.25f))
                clipPath(shape) { this@drawWithContent.drawContent() }
            },
    ) {
        Box(
            Modifier
                .layout { measurable, limits ->
                    val margin = 16.dp.roundToPx()
                    val card = measurable.measure(limits.copy(minWidth = 0, minHeight = 0, maxWidth = limits.maxWidth - margin * 2, maxHeight = limits.maxHeight * 3 / 4))
                    val x = (from.center.x - card.width / 2).toInt().coerceIn(margin, (limits.maxWidth - margin - card.width).coerceAtLeast(margin))
                    val above = from.center.y > limits.maxHeight / 2
                    val y = (if (above) from.bottom.toInt() - card.height else from.top.toInt()).coerceIn(margin, limits.maxHeight - margin - card.height)
                    target = Rect(x.toFloat(), y.toFloat(), (x + card.width).toFloat(), (y + card.height).toFloat())
                    layout(limits.maxWidth, limits.maxHeight) { card.place(x, y) }
                }
                .widthIn(max = 420.dp)
                .then(if (state.open == null) Modifier.deaf() else Modifier)
                // Kartın boşluğuna dokunmak kapatmasın.
                .clickable(null, null) {}
                .graphicsLayer {
                    // İçerik kartla aynı oranda büyür; hiçbir karede kenardan kesilmez.
                    val t = grow.value
                    val above = from.center.y > target.center.y
                    val scale = lerp(from.width / target.width.coerceAtLeast(1f), 1f, t)
                    alpha = segment(t, 0.3f, 0.75f)
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(0f, if (above) 1f else 0f)
                    translationX = lerp(from.left - target.left, 0f, t)
                    translationY = lerp(if (above) from.bottom - target.bottom else from.top - target.top, 0f, t)
                },
        ) { content(which) }
    }
}
