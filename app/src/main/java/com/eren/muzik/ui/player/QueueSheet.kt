package com.eren.muzik.ui.player

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.eren.muzik.R
import com.eren.muzik.data.PlayableSong
import com.eren.muzik.player.Origin
import com.eren.muzik.player.QueueItem
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.components.PlayingBars
import com.eren.muzik.ui.gesture.Haptics
import com.eren.muzik.ui.gesture.rememberHaptics
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.theme.CoverShape

data class QueueEntry(val item: QueueItem, val song: PlayableSong)

/**
 * Sürüklenen satır parmağı izler, komşusunun ortasını geçince yer değiştirir; ötekiler kayarak açılır [M10].
 * Satır yalnız kendi bölümünde gezer: elle eklenen, listeden gelenlerin arasına karışmaz.
 */
@Stable
private class ReorderState(val list: LazyListState, private val haptics: Haptics) {
    var entries by mutableStateOf(emptyList<QueueEntry>())
    var draggedId by mutableStateOf<Long?>(null)
        private set
    var offset by mutableFloatStateOf(0f)
        private set
    private var startIndex = 0

    fun start(id: Long) {
        draggedId = id
        offset = 0f
        startIndex = entries.indexOfFirst { it.item.id == id }
        haptics.longPress()
    }

    fun drag(delta: Float) {
        val id = draggedId ?: return
        offset += delta
        val rows = list.layoutInfo.visibleItemsInfo
        val self = rows.firstOrNull { it.key == id } ?: return
        val center = self.offset + offset + self.size / 2f
        val from = entries.indexOfFirst { it.item.id == id }
        val target = rows.firstOrNull { it.key != id && center.toInt() in it.offset..(it.offset + it.size) } ?: return
        val to = entries.indexOfFirst { it.item.id == target.key }
        if (to < 0 || entries[to].item.origin != entries[from].item.origin) return
        val middle = target.offset + target.size / 2f
        if ((to > from && center < middle) || (to < from && center > middle)) return
        entries = entries.toMutableList().apply { add(to, removeAt(from)) }
        // Satırın yeri değişti; parmağın altında kalsın.
        offset += self.offset - target.offset
        haptics.tick()
    }

    /** Bırakıldı: taşınma varsa eski ve yeni yeri. */
    fun end(): Pair<Int, Int>? {
        val id = draggedId ?: return null
        val to = entries.indexOfFirst { it.item.id == id }
        draggedId = null
        offset = 0f
        return (startIndex to to).takeIf { startIndex != to }
    }
}

/** Şimdi, elle eklenenler, listeden gelenler. Görünen sıra çalacak sıradır. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueSheet(
    queue: QueueView,
    isPlaying: Boolean,
    listName: String,
    onJump: (Long) -> Unit,
    onRemove: (Long) -> Unit,
    /** Sıradakiler içindeki yerler; 0 çalan şarkıdan sonraki ilk şarkı. */
    onMove: (from: Int, to: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val haptics = rememberHaptics()
    val list = rememberLazyListState()
    val reorder = remember { ReorderState(list, haptics) }
    LaunchedEffect(queue.upcoming) { if (reorder.draggedId == null) reorder.entries = queue.upcoming }
    val move by rememberUpdatedState(onMove)

    // Satır taşınırken panel ve liste yerinde durur.
    val still = reorder.draggedId != null
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        sheetGesturesEnabled = !still,
    ) {
        val upcoming = reorder.entries
        val user = upcoming.takeWhile { it.item.origin == Origin.USER }
        val rest = upcoming.drop(user.size)

        @Composable
        fun LazyItemScope.Row(entry: QueueEntry) {
            val dragging = reorder.draggedId == entry.item.id
            val lift by animateDpAsState(if (dragging) 6.dp else 0.dp, Motion.defaultSpatial(), label = "kalkma")
            Surface(
                // Sürüklenen satır parmakla gider, yerleşme hareketine katılmaz.
                modifier = (if (dragging) Modifier else Modifier.animateItem(placementSpec = Motion.defaultSpatial()))
                    .zIndex(if (dragging) 1f else 0f)
                    .graphicsLayer { translationY = if (dragging) reorder.offset else 0f },
                color = if (dragging) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.surfaceContainer,
                shadowElevation = lift,
            ) {
                Entry(entry, false, false, onJump, onRemove) {
                    Icon(
                        painterResource(R.drawable.ic_drag),
                        stringResource(R.string.drag_song, entry.song.title),
                        Modifier.size(48.dp).padding(12.dp).pointerInput(entry.item.id) {
                            awaitEachGesture {
                                // Dokunuşu baştan üstlen; yoksa panel de parmakla birlikte aşağı kayıp kapanır.
                                val down = awaitFirstDown()
                                down.consume()
                                reorder.start(entry.item.id)
                                drag(down.id) { change ->
                                    reorder.drag(change.positionChange().y)
                                    change.consume()
                                }
                                reorder.end()?.let { (from, to) -> move(from, to) }
                            }
                        },
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        LazyColumn(Modifier.fillMaxWidth(), list, userScrollEnabled = !still) {
            val current = queue.current
            if (current != null) {
                heading("now") { stringResource(R.string.queue_now) }
                item(key = current.item.id) { Entry(current, isCurrent = true, isPlaying, onJump, onRemove = null) {} }
            }
            if (user.isNotEmpty()) {
                heading("user") { stringResource(R.string.queue_user) }
                items(user, key = { it.item.id }) { Row(it) }
            }
            if (rest.isNotEmpty()) {
                heading("rest") { stringResource(R.string.queue_context, listName) }
                items(rest, key = { it.item.id }) { Row(it) }
            }
            if (upcoming.isEmpty()) {
                item("empty") { Text(stringResource(R.string.queue_end), Modifier.padding(20.dp)) }
            }
        }
    }
}

private fun LazyListScope.heading(key: String, text: @Composable () -> String) = item(key) {
    Text(text(), Modifier.padding(start = 20.dp, top = 14.dp, bottom = 4.dp), style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun Entry(
    entry: QueueEntry,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onJump: (Long) -> Unit,
    onRemove: ((Long) -> Unit)?,
    handle: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onJump(entry.item.id) }
            .heightIn(min = 60.dp)
            .padding(start = 20.dp, end = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            Cover(entry.song.coverKey, entry.song.coverColor, Modifier.size(44.dp))
            if (isCurrent) PlayingBars(isPlaying, colors.primary, Modifier.matchParentSize().clip(CoverShape))
        }
        Column(Modifier.weight(1f)) {
            Text(
                entry.song.title,
                color = if (isCurrent) colors.primary else colors.onSurface,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                entry.song.artist ?: stringResource(R.string.unknown_artist),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (onRemove != null) {
            IconAction(
                R.drawable.ic_close,
                stringResource(R.string.remove_from_queue, entry.song.title),
                { onRemove(entry.item.id) },
                tint = colors.onSurfaceVariant,
            )
        }
        handle()
    }
}
