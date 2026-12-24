package com.eren.muzik.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.eren.muzik.ui.motion.Motion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Mini oynatıcı (0) ile tam ekran (1) arasındaki tek ilerleme değeri. Parmak, dokunma ve geri jesti
 * bunu değiştirir; ekran yalnız bunu çizer (mimari bölüm 8).
 */
@Stable
class PlayerSheetState(private val scope: CoroutineScope, private val flingPx: Float) {
    private val value = Animatable(0f)
    internal val heightPx = mutableFloatStateOf(1f)
    private var dragStart = 0f

    val progress: Float get() = value.value.coerceIn(0f, 1f)
    val expanded: Boolean get() = value.targetValue >= 0.5f

    fun expand() = settle(1f)
    fun collapse() = settle(0f)

    /** Geri jesti sürerken: [amount] 0'dan 1'e. */
    suspend fun followBack(amount: Float) = value.snapTo(1f - amount)

    internal fun startDrag() {
        dragStart = value.value
    }

    internal fun drag(deltaPx: Float) {
        scope.launch { value.snapTo((value.value - deltaPx / heightPx.floatValue).coerceIn(0f, 1f)) }
    }

    /** Açarken %30, kapatırken %25 ya da hızlı fırlatma. */
    internal fun endDrag(velocityPx: Float) {
        val opening = dragStart < 0.5f
        val target = when {
            velocityPx < -flingPx -> 1f
            velocityPx > flingPx -> 0f
            opening -> if (value.value > OPEN_AT) 1f else 0f
            else -> if (value.value < 1 - CLOSE_AT) 0f else 1f
        }
        settle(target)
    }

    private fun settle(target: Float) {
        scope.launch { value.animateTo(target, Motion.defaultSpatial()) }
    }

    private companion object {
        const val OPEN_AT = 0.3f
        const val CLOSE_AT = 0.25f
    }
}

@Composable
fun rememberPlayerSheetState(): PlayerSheetState {
    val scope = rememberCoroutineScope()
    val fling = with(LocalDensity.current) { 600.dp.toPx() }
    return remember { PlayerSheetState(scope, fling) }
}

/** Dikey sürüklemeyi oynatıcının ilerlemesine bağlar. */
@Composable
fun Modifier.dragsPlayer(state: PlayerSheetState): Modifier = draggable(
    state = rememberDraggableState(state::drag),
    orientation = Orientation.Vertical,
    onDragStarted = { state.startDrag() },
    onDragStopped = { velocity -> state.endDrag(velocity) },
)
