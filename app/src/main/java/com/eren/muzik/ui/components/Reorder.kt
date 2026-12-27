package com.eren.muzik.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.eren.muzik.R
import com.eren.muzik.ui.gesture.Haptics
import com.eren.muzik.ui.gesture.rememberHaptics
import com.eren.muzik.ui.motion.Motion

/**
 * Sürüklenen satır parmağı izler, komşusunun ortasını geçince yer değiştirir; ötekiler kayarak açılır [M10].
 * Kenara yaklaşınca liste kendiliğinden kayar. Satır yalnız kendi [group]'unda gezer.
 */
@Stable
class ReorderState<T>(
    val list: LazyListState,
    private val haptics: Haptics,
    private val key: (T) -> Long,
    private val group: (T) -> Any?,
) {
    var entries by mutableStateOf(emptyList<T>())
    var draggedKey by mutableStateOf<Long?>(null)
        private set
    var offset by mutableFloatStateOf(0f)
        private set
    private var startIndex = 0
    private var source: List<T>? = null

    /** Sürüklerken liste arkadan değişti; bırakınca yenisi gösterilir. */
    private var changed = false

    /** Çizimden önce çağrılır: yeni liste bir kare bile gecikirse aynı satır iki yerde birden durur ve liste çöker. */
    internal fun follow(next: List<T>) {
        if (next === source) return
        source = next
        if (draggedKey == null) entries = next else changed = true
    }

    fun start(id: Long) {
        draggedKey = id
        offset = 0f
        startIndex = entries.indexOfFirst { key(it) == id }
        haptics.longPress()
    }

    fun drag(delta: Float) {
        val id = draggedKey ?: return
        offset += delta
        val rows = list.layoutInfo.visibleItemsInfo
        val self = rows.firstOrNull { it.key == id } ?: return
        val center = self.offset + offset + self.size / 2f
        val from = entries.indexOfFirst { key(it) == id }
        val target = rows.firstOrNull { it.key != id && center.toInt() in it.offset..(it.offset + it.size) } ?: return
        val to = entries.indexOfFirst { key(it) == target.key }
        if (to < 0 || group(entries[to]) != group(entries[from])) return
        val middle = target.offset + target.size / 2f
        if ((to > from && center < middle) || (to < from && center > middle)) return
        entries = entries.toMutableList().apply { add(to, removeAt(from)) }
        // Satırın yeri değişti; parmağın altında kalsın.
        offset += self.offset - target.offset
        haptics.tick()
    }

    /** Bırakıldı: taşınma varsa eski ve yeni yeri. */
    fun end(): Pair<Int, Int>? {
        val id = draggedKey ?: return null
        val to = entries.indexOfFirst { key(it) == id }
        draggedKey = null
        offset = 0f
        if (changed) {
            // Yerler artık eski listeye ait; taşımak yanlış şarkıyı oynatırdı.
            changed = false
            entries = source.orEmpty()
            return null
        }
        return (startIndex to to).takeIf { startIndex != to }
    }

    /** Hareket yarıda kesildi: hiçbir şey taşınmaz. */
    internal fun drop() {
        if (draggedKey == null) return
        draggedKey = null
        offset = 0f
        changed = false
        entries = source.orEmpty()
    }

    /** Satır o yana daha gidebilir mi? Grubun ucunda liste kendiliğinden kaymaz; kaysa satır ekrandan çıkardı. */
    private fun canMove(down: Boolean): Boolean {
        val at = entries.indexOfFirst { key(it) == draggedKey }
        val next = entries.getOrNull(if (down) at + 1 else at - 1) ?: return false
        return at >= 0 && group(next) == group(entries[at])
    }

    /** Satır görünen alanın kenarına dayandıysa saniyede kaç piksel kayılacağı. */
    internal fun edgeSpeed(edge: Float, speed: Float): Float {
        val self = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == draggedKey } ?: return 0f
        val top = self.offset + offset - list.layoutInfo.viewportStartOffset
        val bottom = list.layoutInfo.viewportEndOffset - (self.offset + offset + self.size)
        return when {
            top < edge && canMove(down = false) -> -speed * (1 - top / edge).coerceIn(0f, 1f)
            bottom < edge && canMove(down = true) -> speed * (1 - bottom / edge).coerceIn(0f, 1f)
            else -> 0f
        }
    }
}

@Composable
fun <T> rememberReorderState(source: List<T>, key: (T) -> Long, group: (T) -> Any? = { null }): ReorderState<T> {
    val haptics = rememberHaptics()
    val list = rememberLazyListState()
    val state = remember { ReorderState(list, haptics, key, group) }
    state.follow(source)
    LaunchedEffect(state.draggedKey) {
        if (state.draggedKey == null) return@LaunchedEffect
        var last = withFrameMillis { it }
        while (true) {
            val now = withFrameMillis { it }
            val move = state.edgeSpeed(edge = 120f, speed = 2.2f) * (now - last)
            last = now
            // Liste kayınca satır parmağın altında kalsın.
            if (move != 0f) state.drag(list.scrollBy(move))
        }
    }
    return state
}

/** Sürüklenebilen satırın kabı: kalkar, gölgesi olur, ötekiler yerine kayar. */
@Composable
fun <T> LazyItemScope.ReorderRow(state: ReorderState<T>, id: Long, color: Color, content: @Composable () -> Unit) {
    val dragging = state.draggedKey == id
    val lift by animateDpAsState(if (dragging) 6.dp else 0.dp, Motion.defaultSpatial(), label = "kalkma")
    Surface(
        // Sürüklenen satır parmakla gider, yerleşme hareketine katılmaz.
        modifier = (if (dragging) Modifier else Modifier.animateItem(placementSpec = Motion.defaultSpatial()))
            .zIndex(if (dragging) 1f else 0f)
            .graphicsLayer { translationY = if (dragging) state.offset else 0f },
        color = if (dragging) MaterialTheme.colorScheme.surfaceContainerHighest else color,
        shadowElevation = lift,
        content = content,
    )
}

@Composable
fun <T> DragHandle(state: ReorderState<T>, id: Long, title: String, onMove: (from: Int, to: Int) -> Unit) {
    val move by rememberUpdatedState(onMove)
    Icon(
        painterResource(R.drawable.ic_drag),
        stringResource(R.string.drag_song, title),
        Modifier.size(48.dp).padding(12.dp).pointerInput(id) {
            awaitEachGesture {
                // Dokunuşu baştan üstlen; yoksa panel ya da liste de parmakla birlikte kayar.
                val down = awaitFirstDown()
                down.consume()
                state.start(id)
                try {
                    val lifted = drag(down.id) { change ->
                        state.drag(change.positionChange().y)
                        change.consume()
                    }
                    if (lifted) state.end()?.let { (from, to) -> move(from, to) }
                } finally {
                    // Bırakıldıysa boş geçer; hareket kesildiyse satır tutulmuş kalmaz.
                    state.drop()
                }
            }
        },
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
