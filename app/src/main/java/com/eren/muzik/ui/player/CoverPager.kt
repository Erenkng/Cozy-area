package com.eren.muzik.ui.player

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.dp
import com.eren.muzik.player.QueueState
import com.eren.muzik.ui.gesture.Axis
import com.eren.muzik.ui.gesture.AxisLock
import com.eren.muzik.ui.gesture.Haptics
import com.eren.muzik.ui.gesture.SWIPE_THRESHOLD
import com.eren.muzik.ui.gesture.swipePages
import com.eren.muzik.ui.motion.Motion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Sıradaki kapakları yan yana dizer. Pager'ın kendi kaydırması kapalı: yön kararı [playerGestures]'ta verilir.
 * Şarkı başka yerden değişirse kapaklar birbirine karışır ([CoverMix]).
 */
@Stable
class CoverPagerState(val pager: PagerState, private val scope: CoroutineScope, private val haptics: Haptics) {
    private var startPage = 0
    private var draggedPx = 0f
    private var passed = false
    val mix = CoverMix()

    internal fun start() {
        // Parmak kapağı devraldı.
        mix.clear()
        startPage = pager.currentPage
        draggedPx = 0f
        passed = false
    }

    internal fun drag(deltaPx: Float) {
        val moved = pager.dispatchRawDelta(-deltaPx)
        // Uçtaki şarkıda kapak gitmiyorsa eşik de dolmaz.
        draggedPx -= moved
        val now = abs(fraction()) >= SWIPE_THRESHOLD
        if (now != passed) haptics.threshold(now)
        passed = now
    }

    internal fun end(velocityDp: Float, onSettle: (Int) -> Unit) {
        val target = (startPage + swipePages(fraction(), velocityDp)).coerceIn(0, (pager.pageCount - 1).coerceAtLeast(0))
        if (target != startPage) onSettle(target)
        scope.launch { pager.animateScrollToPage(target, animationSpec = Motion.pager()) }
    }

    private fun fraction() = draggedPx / pager.layoutInfo.pageSize.coerceAtLeast(1)
}

@Composable
fun rememberCoverPagerState(queue: QueueState, haptics: Haptics): CoverPagerState {
    val items by rememberUpdatedState(queue.items)
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState(queue.currentIndex.coerceAtLeast(0)) { items.size }
    val state = remember(pager) { CoverPagerState(pager, scope, haptics) }
    // Sıra yeniden dizilince pager yerini öğenin kimliğiyle korur; burada yalnız gerçekten başka şarkıya gidilir.
    LaunchedEffect(queue.current?.id, queue.currentIndex) {
        val index = queue.currentIndex
        if (index < 0 || pager.targetPage == index) return@LaunchedEffect
        if (!Motion.enabled) {
            state.mix.clear()
            pager.scrollToPage(index)
            return@LaunchedEffect
        }
        // Art arda atlanırsa yarım kalan karışma önce hızla biter; kapak sıçramaz.
        val halfway = state.mix.page
        if (halfway in items.indices && halfway != index && state.mix.amount > 0f) {
            if (state.mix.hurry()) pager.scrollToPage(halfway)
        }
        val item = items.getOrNull(index) ?: return@LaunchedEffect
        state.mix.finish(index, item.id) { pager.scrollToPage(index) }
    }
    return state
}

/**
 * Tam ekran oynatıcının tek jest girişi: dikey sürükleme oynatıcıyı, kapaktaki yatay sürükleme şarkıyı değiştirir.
 * Yön bir kez seçilir ve parmak kalkana dek değişmez.
 */
@Composable
fun Modifier.playerGestures(sheet: PlayerSheetState, cover: CoverPagerState, coverHeightPx: Float, onPage: (Int) -> Unit): Modifier {
    val page by rememberUpdatedState(onPage)
    return pointerInput(sheet, cover, coverHeightPx) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val lock = AxisLock(20.dp.toPx())
            val velocity = VelocityTracker()
            velocity.addPosition(down.uptimeMillis, down.position)
            val onCover = down.position.y < coverHeightPx
            var axis: Axis? = null
            while (true) {
                val change = awaitPointerEvent(PointerEventPass.Main).changes.firstOrNull { it.id == down.id } ?: break
                val delta = change.positionChange()
                if (axis == null) {
                    // Hareketi çocuk (ilerleme çizgisi) üstlendiyse karışma.
                    if (change.isConsumed && !change.changedToUpIgnoreConsumed()) return@awaitEachGesture
                    if (change.changedToUpIgnoreConsumed()) return@awaitEachGesture
                    velocity.addPosition(change.uptimeMillis, change.position)
                    axis = lock.add(delta.x, delta.y) ?: continue
                    if (axis == Axis.HORIZONTAL && !onCover) return@awaitEachGesture
                    if (axis == Axis.VERTICAL) sheet.startDrag() else cover.start()
                    change.consume()
                    continue
                }
                velocity.addPosition(change.uptimeMillis, change.position)
                if (change.changedToUpIgnoreConsumed()) break
                if (axis == Axis.VERTICAL) sheet.drag(delta.y) else cover.drag(delta.x)
                change.consume()
            }
            val speed = velocity.calculateVelocity()
            when (axis) {
                Axis.VERTICAL -> sheet.endDrag(speed.y)
                Axis.HORIZONTAL -> cover.end(speed.x / density, page)
                null -> Unit
            }
        }
    }
}
