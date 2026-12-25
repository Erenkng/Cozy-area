package com.eren.muzik.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.eren.muzik.player.QueueItem
import com.eren.muzik.ui.gesture.Haptics
import com.eren.muzik.ui.gesture.SWIPE_THRESHOLD
import com.eren.muzik.ui.gesture.swipePages
import com.eren.muzik.ui.motion.Motion
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

/** Mini oynatıcıdaki yatay kaydırma. Komşu şarkı parmakla birlikte girer; yerine oturunca gerçekten çalar. */
@Stable
class MiniSwipe(private val haptics: Haptics) {
    private var offset by mutableFloatStateOf(0f)

    /** Kaydırılan şarkı. */
    private var owner by mutableLongStateOf(-1)

    /** Kaydırma bitene dek komşular; sıra şarkıdan önce ilerlese de araya başka şarkı girmesin. */
    internal var held by mutableStateOf<Pair<QueueItem?, QueueItem?>?>(null)
        private set

    /** [songId] içeriğinin yatay yeri, piksel. Yeni şarkı geldiği karede sıfırdır; bir kare bile kaymış görünmez. */
    fun shift(songId: Long): Float = if (songId == owner) offset else 0f

    /** Gelen şarkı kaydırılarak geldi: adı yeniden belirmesin. */
    var swiped = false
        private set

    internal var width = 1
    private var passed = false
    private var job: Job? = null
    private var arrival: CompletableDeferred<Unit>? = null

    /** Oynatıcı yeni şarkıya geçti. */
    internal fun arrived() {
        arrival?.complete(Unit)
    }

    /** Yerine oturan şarkının değişmesi beklenirken yeni kaydırma başlamaz. */
    internal fun drag(songId: Long, delta: Float, before: Boolean, after: Boolean) {
        if (arrival != null) return
        job?.cancel()
        if (owner != songId) {
            owner = songId
            offset = 0f
        }
        val free = if (offset + delta > 0) before else after
        // Uçta esner, gitmez.
        offset = (offset + if (free) delta else delta * 0.25f).coerceIn(-width.toFloat(), width.toFloat())
        val now = free && abs(offset) >= width * SWIPE_THRESHOLD
        if (now != passed) haptics.threshold(now)
        passed = now
    }

    internal fun release(scope: CoroutineScope, velocityDp: Float, before: QueueItem?, after: QueueItem?, onSwipe: (Long) -> Unit) {
        if (arrival != null) return
        passed = false
        val way = swipePages(offset / width, velocityDp)
        val item = if (way > 0) after else if (way < 0) before else null
        job = scope.launch {
            if (item == null) return@launch glide(0f)
            val waiting = CompletableDeferred<Unit>()
            arrival = waiting
            swiped = true
            held = before to after
            try {
                glide(-way * width.toFloat())
                onSwipe(item.id)
                // Aynı şarkı arka arkaya sıradaysa ya da oynatıcı gecikirse takılı kalmasın.
                withTimeoutOrNull(700) { waiting.await() }
            } finally {
                offset = 0f
                arrival = null
                held = null
                swiped = false
            }
        }
    }

    private suspend fun glide(to: Float) = Animatable(offset).animateTo(to, Motion.pager()) { offset = value }.let { }
}

@Composable
internal fun Modifier.swipesSong(state: MiniSwipe, songId: Long, before: QueueItem?, after: QueueItem?, onSwipe: (Long) -> Unit): Modifier {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current.density
    val previous by rememberUpdatedState(before)
    val current by rememberUpdatedState(songId)
    val next by rememberUpdatedState(after)
    return onSizeChanged { state.width = it.width.coerceAtLeast(1) }.draggable(
        rememberDraggableState { state.drag(current, it, previous != null, next != null) },
        Orientation.Horizontal,
        enabled = before != null || after != null,
        onDragStopped = { velocity -> state.release(scope, velocity / density, previous, next, onSwipe) },
    )
}

/** Kayarken yanlardan keskin kesilmez, solar. */
internal fun Modifier.sideFade(moving: () -> Boolean): Modifier = clipToBounds()
    .graphicsLayer { compositingStrategy = if (moving()) CompositingStrategy.Offscreen else CompositingStrategy.Auto }
    .drawWithContent {
        drawContent()
        if (!moving()) return@drawWithContent
        val edge = (14.dp.toPx() / size.width).coerceAtMost(0.2f)
        drawRect(Brush.horizontalGradient(0f to Color.Transparent, edge to Color.Black, 1f - edge to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
    }
