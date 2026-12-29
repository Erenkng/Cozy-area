package com.eren.muzik.ui.components

import com.eren.muzik.ui.theme.Ink
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.delay
import com.eren.muzik.R
import com.eren.muzik.ui.gesture.Axis
import com.eren.muzik.ui.gesture.AxisLock
import com.eren.muzik.ui.gesture.rememberHaptics
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.motion.lerp
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign
import androidx.compose.ui.graphics.lerp as mix

private val QueueGreen = Color(0xFF2B8A50)
private val LikeRed = Color(0xFFC03B34)
private val Sleeping = Color(0xFF3A3A40)

/** Satır eninin bu kadarı çekilince iş olur. */
internal const val SWIPE_AT = 0.25f

/** Eşikten sonra satır ağırlaşır; "tamam, oldu" hissi verir. */
internal fun swipeOffset(dragged: Float, width: Float): Float {
    val limit = width * SWIPE_AT
    return if (abs(dragged) <= limit) dragged else dragged.sign * (limit + (abs(dragged) - limit) * 0.35f)
}

/** [swipeOffset]'in tersi: yaylanırken yeniden tutulan satır parmağın altında sıçramaz. Eşiğin altında kalır ki iş kendiliğinden olmasın. */
internal fun swipeDragged(offset: Float, width: Float): Float = (width * SWIPE_AT * 0.95f).let { offset.coerceIn(-it, it) }

/**
 * Sağa çekince sıraya ekler, sola çekince beğenir. Altından açılan alan eşiğe kadar gri, eşikte renklenir; simge açılan
 * alanın ortasında büyür, eşikte zıplar ve titreşim gelir. Bırakınca iş yapılır, simge tike döner, satır yaylanıp yerine
 * oturur. [peek]: dokunulana dek satır kendiliğinden bir sağa bir sola aralanır, ne yapılacağını gösterir. Yön [AxisLock] ile seçilir; ekran kenarından başlayan hareket geri jestine kalır.
 */
@Composable
fun SwipeRow(enabled: Boolean, liked: Boolean, onQueue: () -> Unit, onLike: () -> Unit, modifier: Modifier = Modifier, peek: Boolean = false, content: @Composable BoxScope.() -> Unit) {
    if (!enabled) return Box(modifier, content = content)
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val offset = remember { Animatable(0f) }
    var passed by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    val queue by rememberUpdatedState(onQueue)
    val like by rememberUpdatedState(onLike)
    val vivid by animateFloatAsState(if (passed || done) 1f else 0f, tween(140), label = "renk")
    val pop = remember { Animatable(1f) }
    LaunchedEffect(passed) {
        if (!passed || !Motion.enabled) return@LaunchedEffect
        pop.snapTo(1.45f)
        pop.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 520f))
    }
    if (peek && Motion.enabled) {
        val far = with(LocalDensity.current) { 72.dp.toPx() }
        LaunchedEffect(Unit) {
            var side = 1f
            // Parmak değince animasyon iptal olur, bu döngü de biter.
            while (true) {
                delay(1_100)
                offset.animateTo(far * side, spring(dampingRatio = 0.9f, stiffness = 140f))
                delay(350)
                offset.animateTo(0f, spring(dampingRatio = 0.75f, stiffness = 200f))
                side = -side
            }
        }
    }
    val toRight by remember { derivedStateOf { offset.value > 0f } }
    val open by remember { derivedStateOf { offset.value != 0f } }
    val queueLabel = stringResource(R.string.swipe_queue)
    val likeLabel = stringResource(if (liked) R.string.unlike else R.string.like)
    Box(
        modifier
            .semantics {
                customActions = listOf(CustomAccessibilityAction(queueLabel) { queue(); true }, CustomAccessibilityAction(likeLabel) { like(); true })
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val edge = 32.dp.toPx()
                    if (down.position.x < edge || down.position.x > size.width - edge) return@awaitEachGesture
                    val lock = AxisLock(20.dp.toPx())
                    var dragged = 0f
                    var started = false
                    var dropped = false
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        val step = change.positionChange()
                        if (!started) {
                            // Liste kaymaya başladıysa ya da basılı tutma çalıştıysa karışma.
                            if (change.isConsumed || change.changedToUpIgnoreConsumed()) return@awaitEachGesture
                            when (lock.add(step.x, step.y)) {
                                null -> continue
                                Axis.VERTICAL -> return@awaitEachGesture
                                Axis.HORIZONTAL -> started = true
                            }
                            done = false
                            dragged = swipeDragged(offset.value, size.width.toFloat())
                        } else {
                            dragged += step.x
                        }
                        if (change.changedToUpIgnoreConsumed()) {
                            // Hareketi sistem aldıysa (geri jesti, bildirim paneli) parmak kalkmış sayılmaz.
                            dropped = change.isConsumed
                            change.consume()
                            break
                        }
                        change.consume()
                        val now = abs(dragged) >= size.width * SWIPE_AT
                        if (now != passed) haptics.threshold(now)
                        passed = now
                        val target = swipeOffset(dragged, size.width.toFloat())
                        scope.launch(start = CoroutineStart.UNDISPATCHED) { offset.snapTo(target) }
                    }
                    if (passed && !dropped) {
                        done = true
                        haptics.confirm()
                        if (dragged > 0) queue() else like()
                    }
                    passed = false
                    scope.launch {
                        offset.animateTo(0f, if (Motion.enabled) spring(dampingRatio = 0.7f, stiffness = 240f) else tween(150))
                        done = false
                    }
                }
            }
            .drawBehind {
                val x = offset.value
                if (x == 0f) return@drawBehind
                val color = mix(Sleeping, if (x > 0) QueueGreen else LikeRed, vivid)
                // Satırın yuvarlak köşesinin altı da dolsun diye biraz içeri uzar.
                val more = 16.dp.toPx().coerceAtMost(abs(x))
                if (x > 0) drawRect(color, size = Size(x + more, size.height)) else drawRect(color, Offset(size.width + x - more, 0f), Size(more - x, size.height))
            },
    ) {
        if (open) {
            SwipeIcon(
                when {
                    done -> R.drawable.ic_check
                    toRight -> R.drawable.ic_queue_add
                    liked -> R.drawable.ic_heart
                    else -> R.drawable.ic_heart_filled
                },
                Modifier.align(if (toRight) Alignment.CenterStart else Alignment.CenterEnd).graphicsLayer {
                    val x = offset.value
                    val near = (abs(x) / (56.dp.toPx())).coerceIn(0f, 1f)
                    translationX = (x - x.sign * size.width) / 2
                    val scale = lerp(0.35f, 1f, near) * pop.value
                    scaleX = scale
                    scaleY = scale
                    rotationZ = (1f - near) * -35f * x.sign
                    alpha = near
                },
            )
        }
        Box(
            Modifier.graphicsLayer {
                val x = offset.value
                translationX = x
                if (x != 0f) {
                    shape = RoundedCornerShape(14.dp * (abs(x) / 40.dp.toPx()).coerceIn(0f, 1f))
                    clip = true
                }
            }.then(if (open) Modifier.rowGround() else Modifier),
            content = content,
        )
    }
}

@Composable
private fun SwipeIcon(@DrawableRes icon: Int, modifier: Modifier) = Icon(painterResource(icon), null, modifier.size(26.dp), tint = Ink)
