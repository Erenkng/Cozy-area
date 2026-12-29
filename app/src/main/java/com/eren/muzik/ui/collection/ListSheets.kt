package com.eren.muzik.ui.collection

import com.eren.muzik.ui.theme.OnSolid
import com.eren.muzik.ui.theme.Solid
import com.eren.muzik.ui.theme.Ink
import androidx.compose.foundation.layout.Spacer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eren.muzik.R
import com.eren.muzik.data.ListOrder
import com.eren.muzik.data.ListSort
import com.eren.muzik.data.ShelfEntry
import com.eren.muzik.data.ShelfSort
import com.eren.muzik.data.SongListItem
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.components.DragHandle
import com.eren.muzik.ui.components.ReorderRow
import com.eren.muzik.ui.components.SheetRow
import com.eren.muzik.ui.components.SongSheet
import com.eren.muzik.ui.components.groupShape
import com.eren.muzik.ui.components.rememberReorderState

internal val ListSort.label
    get() = when (this) {
        ListSort.OWN -> R.string.list_own
        ListSort.ADDED -> R.string.list_added
        ListSort.TITLE -> R.string.list_title
        ListSort.ARTIST -> R.string.list_artist
        ListSort.ALBUM -> R.string.list_album
        ListSort.PLAYS -> R.string.list_plays
        ListSort.LENGTH -> R.string.list_length
    }

internal val ShelfSort.label
    get() = when (this) {
        ShelfSort.RECENT -> R.string.library_recent
        ShelfSort.ADDED -> R.string.shelf_added
        ShelfSort.TITLE -> R.string.list_title
        ShelfSort.OWN -> R.string.list_own
    }

@Composable
private fun Choice(text: Int, on: Boolean, index: Int, count: Int, onPick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clip(groupShape(index, count)).background(Ink.copy(alpha = if (on) 0.2f else 0.09f)).selectable(on, role = Role.RadioButton, onClick = onPick).heightIn(min = 54.dp).padding(horizontal = 18.dp),
    Arrangement.SpaceBetween, Alignment.CenterVertically,
) {
    Text(stringResource(text), style = MaterialTheme.typography.bodyLarge)
    if (on) Icon(painterResource(R.drawable.ic_check), null, Modifier.size(20.dp))
}

/** Listenin içindeki şarkıların dizilişi. */
@Composable
internal fun ListSortSheet(choices: List<ListSort>, order: ListOrder, onChange: (ListOrder) -> Unit, onDismiss: () -> Unit) = SongSheet(onDismiss) {
    Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(12.dp, 0.dp, 12.dp, 16.dp), Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.list_sort), Modifier.padding(10.dp, 0.dp), style = MaterialTheme.typography.titleMedium)
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            choices.forEachIndexed { i, sort -> Choice(sort.label, sort == order.sort, i, choices.size) { onChange(ListOrder(sort)); onDismiss() } }
        }
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Ink.copy(alpha = 0.09f)).toggleable(order.reversed, role = Role.Switch) { onChange(order.copy(reversed = it)) }.heightIn(min = 56.dp).padding(horizontal = 18.dp),
            Arrangement.SpaceBetween, Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.list_reversed), style = MaterialTheme.typography.bodyLarge)
            Switch(order.reversed, null)
        }
    }
}

/** Kitaplıktaki çalma listelerinin dizilişi; "Özel sıra"da sürüklenerek dizilir. */
@Composable
internal fun ShelfSortSheet(lists: List<ShelfEntry>, sort: ShelfSort, onSort: (ShelfSort) -> Unit, onOwn: (List<String>) -> Unit, onDismiss: () -> Unit) = SongSheet(onDismiss) {
    val order = rememberReorderState(lists, { it.id.toLong() })
    LazyColumn(Modifier.fillMaxWidth().then(if (sort == ShelfSort.OWN) Modifier.fillMaxHeight(0.7f) else Modifier), order.list, PaddingValues(12.dp, 0.dp, 12.dp, 24.dp), userScrollEnabled = order.draggedKey == null) {
        item("title") { Text(stringResource(R.string.shelf_sort), Modifier.padding(10.dp, 0.dp, 10.dp, 10.dp), style = MaterialTheme.typography.titleMedium) }
        item("choices") {
            Column(Modifier.padding(bottom = 12.dp), Arrangement.spacedBy(2.dp)) {
                ShelfSort.entries.forEachIndexed { i, one -> Choice(one.label, one == sort, i, ShelfSort.entries.size) { onSort(one); if (one != ShelfSort.OWN) onDismiss() } }
            }
        }
        if (sort == ShelfSort.OWN) {
            item("how") { Text(stringResource(R.string.shelf_own_how), Modifier.padding(10.dp, 0.dp, 10.dp, 8.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) }
            items(order.entries, key = { it.id.toLong() }) { one ->
                ReorderRow(order, one.id.toLong(), Color.Transparent) {
                    Row(Modifier.fillMaxWidth().padding(10.dp, 5.dp, 0.dp, 5.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                        Collage(one.covers, Modifier.size(44.dp), false, RoundedCornerShape(9.dp))
                        Text(one.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        DragHandle(order, one.id.toLong(), one.title) { _, _ -> onOwn(order.entries.map { it.id }) }
                    }
                }
            }
        }
        item("end") { Spacer(Modifier.navigationBarsPadding()) }
    }
}

/** Çalma listesinin kapağı: galeriden, listedeki bir şarkıdan, kendiliğinden ya da tasarlanarak. */
@Composable
internal fun ListCoverSheet(playlistId: Long, songs: List<SongListItem>, viewModel: CollectionViewModel, onDesign: () -> Unit, onDismiss: () -> Unit) = SongSheet(onDismiss) {
    val covers = remember(songs) { songs.filter { !it.coverKey.isNullOrEmpty() }.distinctBy { it.coverKey } }
    val pick = rememberLauncherForActivityResult(PickVisualMedia()) { uri -> if (uri != null) viewModel.usePhoto(playlistId, uri, onDismiss) }
    Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 16.dp), Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.cover_pick), Modifier.padding(22.dp, 0.dp), style = MaterialTheme.typography.titleMedium)
        Button(
            { pick.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) }, Modifier.fillMaxWidth().padding(horizontal = 16.dp).heightIn(min = 54.dp), shape = CircleShape,
            colors = ButtonDefaults.buttonColors(Solid, OnSolid),
        ) { Text(stringResource(R.string.cover_gallery), style = MaterialTheme.typography.titleMedium) }
        if (covers.isNotEmpty()) {
            Text(stringResource(R.string.cover_from_song), Modifier.padding(22.dp, 6.dp, 22.dp, 0.dp), style = MaterialTheme.typography.titleSmall)
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(covers, key = { it.coverKey!! }) { song ->
                    val name = stringResource(R.string.cover_use, song.title)
                    Cover(
                        song.coverKey, song.coverColor,
                        Modifier.size(96.dp).clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button) { viewModel.useSongCover(playlistId, song); onDismiss() }.semantics { contentDescription = name },
                        shape = RoundedCornerShape(16.dp),
                    )
                }
            }
        }
        Column(Modifier.padding(horizontal = 12.dp)) {
            SheetRow(R.drawable.ic_palette, stringResource(R.string.design_cover)) { onDismiss(); onDesign() }
            SheetRow(R.drawable.ic_grid, stringResource(R.string.cover_auto)) { viewModel.saveCover(playlistId, null, null, onDismiss) }
        }
    }
}
