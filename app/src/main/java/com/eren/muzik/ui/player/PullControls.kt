package com.eren.muzik.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.res.stringResource
import com.eren.muzik.R
import com.eren.muzik.ui.motion.Motion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Sözler açıkken aşağı çekilen denetimler. Dokununca ya da yukarı çekince gelir; çekerken parmağı izler. */
@Stable
class ControlsState(private val scope: CoroutineScope) {
    /** Denetimlerin yüksekliği, piksel. */
    var height by mutableFloatStateOf(0f)
    var hidden by mutableStateOf(false)
    private val place = Animatable(0f)

    /** 0 açık, 1 tamamen çekilmiş. */
    val amount: Float get() = place.value

    internal suspend fun settle() {
        place.animateTo(if (hidden) 1f else 0f, if (Motion.enabled) spring(dampingRatio = 0.92f, stiffness = 130f) else tween(150))
    }

    internal fun pull(deltaPx: Float) {
        // Yer sırası gelince okunur; aynı karede gelen iki hareketin ilki yitmesin.
        scope.launch { place.snapTo((place.value + deltaPx / height.coerceAtLeast(1f)).coerceIn(0f, 1f)) }
    }

    /** Hızla yukarı itildiyse ya da üçte biri açıldıysa kalır. */
    internal fun release(velocityDp: Float) {
        if (velocityDp < -FLING_DP || velocityDp < FLING_DP && place.targetValue < 0.67f) hidden = false else scope.launch { settle() }
    }

    private companion object {
        const val FLING_DP = 350f
    }
}

@Composable
fun rememberControlsState(): ControlsState {
    val scope = rememberCoroutineScope()
    val state = remember { ControlsState(scope) }
    LaunchedEffect(state.hidden) { state.settle() }
    return state
}

/** Çekilmiş denetimlerin alanı; içindeki düğmeler kendi işini yapar. Aşağı çekmek oynatıcıyı kapatmaya devam eder. */
@Composable
fun Modifier.bringsControls(state: ControlsState, swipe: Boolean): Modifier {
    if (!state.hidden) return this
    val touch = clickable(null, null, onClickLabel = stringResource(R.string.show_controls)) { state.hidden = false }
    if (!swipe) return touch
    return touch.pointerInput(state) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val velocity = VelocityTracker()
            var moved = 0f
            var aside = 0f
            var pulling = false
            while (true) {
                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                if (!pulling && change.isConsumed) return@awaitEachGesture
                velocity.addPosition(change.uptimeMillis, change.position)
                if (change.changedToUpIgnoreConsumed()) break
                val delta = change.positionChange()
                moved += delta.y
                aside += delta.x
                if (!pulling) {
                    if (moved > viewConfiguration.touchSlop || abs(aside) > viewConfiguration.touchSlop && abs(aside) > abs(moved)) return@awaitEachGesture
                    if (moved > -viewConfiguration.touchSlop) continue
                    pulling = true
                }
                change.consume()
                state.pull(delta.y)
            }
            if (pulling) state.release(velocity.calculateVelocity().y / density)
        }
    }
}
