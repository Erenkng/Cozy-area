package com.eren.muzik.ui.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eren.muzik.R
import com.eren.muzik.data.PlayableSong
import com.eren.muzik.player.Origin
import com.eren.muzik.player.QueueItem
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.components.IconAction

data class QueueEntry(val item: QueueItem, val song: PlayableSong)

/** Şimdi, elle eklenenler, listeden gelenler. Görünen sıra çalacak sıradır. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueSheet(
    current: QueueEntry?,
    upcoming: List<QueueEntry>,
    listName: String,
    onJump: (Long) -> Unit,
    onRemove: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        val user = upcoming.takeWhile { it.item.origin == Origin.USER }
        val rest = upcoming.drop(user.size)
        LazyColumn(Modifier.fillMaxWidth()) {
            if (current != null) {
                heading { stringResource(R.string.queue_now) }
                item(key = current.item.id) { Entry(current, isCurrent = true, onJump, onRemove = null) }
            }
            if (user.isNotEmpty()) {
                heading { stringResource(R.string.queue_user) }
                items(user, key = { it.item.id }) { Entry(it, false, onJump, onRemove) }
            }
            if (rest.isNotEmpty()) {
                heading { stringResource(R.string.queue_context, listName) }
                items(rest, key = { it.item.id }) { Entry(it, false, onJump, onRemove) }
            }
            if (upcoming.isEmpty()) {
                item { Text(stringResource(R.string.queue_end), Modifier.padding(20.dp)) }
            }
        }
    }
}

private fun LazyListScope.heading(text: @Composable () -> String) = item {
    Text(text(), Modifier.padding(start = 20.dp, top = 14.dp, bottom = 4.dp), style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun Entry(entry: QueueEntry, isCurrent: Boolean, onJump: (Long) -> Unit, onRemove: ((Long) -> Unit)?) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onJump(entry.item.id) }
            .heightIn(min = 60.dp)
            .padding(start = 20.dp, end = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(entry.song.coverKey, entry.song.coverColor, Modifier.size(44.dp))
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
    }
}
