package com.eren.muzik.ui.components

import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.eren.muzik.R

/** Uzun basınca başlayan çoklu seçim. Seçme sırası korunur; sıraya o sırayla eklenir. */
@Stable
class Selection {
    var ids by mutableStateOf(emptyList<Long>())
        private set
    val active: Boolean get() = ids.isNotEmpty()

    fun toggle(id: Long) {
        ids = if (id in ids) ids - id else ids + id
    }

    fun clear() {
        ids = emptyList()
    }
}

/** Seçim sürerken mini oynatıcının üstünde duran işlemler. [onRemove] yalnız çalma listesinde verilir. */
@Composable
fun SelectionBar(selection: Selection, onQueue: () -> Unit, onPlaylist: () -> Unit, onRemove: (() -> Unit)?, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier.padding(12.dp, 0.dp, 12.dp, 8.dp).fillMaxWidth().clip(CircleShape).background(colors.surfaceContainerHighest).heightIn(min = 56.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconAction(R.drawable.ic_close, stringResource(R.string.selection_clear), selection::clear)
        Text(
            stringResource(R.string.selection_count, selection.ids.size),
            Modifier.weight(1f).padding(start = 4.dp),
            style = MaterialTheme.typography.labelLarge,
        )
        IconAction(R.drawable.ic_queue_add, stringResource(R.string.selection_queue), onQueue)
        IconAction(R.drawable.ic_playlist_add, stringResource(R.string.add_to_playlist), onPlaylist)
        if (onRemove != null) IconAction(R.drawable.ic_remove, stringResource(R.string.remove_from_playlist), onRemove)
    }
}
