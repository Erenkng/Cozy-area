package com.eren.muzik.ui.player

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eren.muzik.R
import com.eren.muzik.data.PlayableSong
import com.eren.muzik.player.Origin
import com.eren.muzik.player.QueueItem
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.components.DragHandle
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.components.PlayingBars
import com.eren.muzik.ui.components.ReorderRow
import com.eren.muzik.ui.components.rememberReorderState
import com.eren.muzik.ui.theme.CoverShape

data class QueueEntry(val item: QueueItem, val song: PlayableSong)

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
    val reorder = rememberReorderState(queue.upcoming, key = { it.item.id }, group = { it.item.origin })
    // Satır taşınırken panel ve liste yerinde durur.
    val still = reorder.draggedKey != null
    val color = MaterialTheme.colorScheme.surfaceContainer
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = color, sheetGesturesEnabled = !still) {
        val upcoming = reorder.entries
        val user = upcoming.takeWhile { it.item.origin == Origin.USER }
        val rest = upcoming.drop(user.size)

        @Composable
        fun LazyItemScope.Row(entry: QueueEntry) = ReorderRow(reorder, entry.item.id, color) {
            Entry(entry, false, false, onJump, onRemove) { DragHandle(reorder, entry.item.id, entry.song.title, onMove) }
        }

        LazyColumn(Modifier.fillMaxWidth(), reorder.list, userScrollEnabled = !still) {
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
