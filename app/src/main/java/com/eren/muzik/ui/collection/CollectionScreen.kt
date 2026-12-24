package com.eren.muzik.ui.collection

import com.eren.muzik.ui.components.LocalBottomSpace
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.eren.muzik.R
import com.eren.muzik.data.CollectionType
import com.eren.muzik.data.SongListItem
import com.eren.muzik.player.PlayContext
import com.eren.muzik.ui.SongActions
import com.eren.muzik.ui.components.DragHandle
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.components.LocalCovers
import com.eren.muzik.ui.components.ReorderRow
import com.eren.muzik.ui.components.SongRow
import com.eren.muzik.ui.components.fadeEdges
import com.eren.muzik.ui.components.rememberReorderState

/** Bir çalma listesinin, albümün, klasörün ya da beğenilenlerin sayfası. */
@Composable
fun CollectionScreen(
    ref: CollectionRef,
    viewModel: CollectionViewModel,
    songs: SongActions,
    onBack: () -> Unit,
    onRemoved: (playlistId: Long, before: List<Long>, title: String) -> Unit,
) {
    val list by remember(ref) { viewModel.songs(ref) }.collectAsStateWithLifecycle(null)
    val name by remember(ref) { viewModel.name(ref) }.collectAsStateWithLifecycle(null)
    val all = list.orEmpty()
    val isPlaylist = ref.type == CollectionType.PLAYLIST
    val from = PlayContext(ref.type.dbName, ref.id)
    var editing by remember(ref) { mutableStateOf(false) }
    val reorder = rememberReorderState(all, SongListItem::id)
    val title = if (ref.type == CollectionType.LIKED) stringResource(R.string.liked_songs) else name.orEmpty()
    val background = MaterialTheme.colorScheme.background

    LazyColumn(Modifier.fillMaxSize(), reorder.list, PaddingValues(bottom = 24.dp + LocalBottomSpace.current), userScrollEnabled = reorder.draggedKey == null) {
        item("header") {
            Header(
                ref, title, all, onBack,
                onPlay = { songs.playInOrder(all, from) },
                onShuffle = { songs.shuffle(all, from) },
            ) {
                if (isPlaylist) PlaylistMenu(ref.id.toLong(), title, editing, { editing = !editing }, viewModel, onBack)
            }
        }
        if (list != null && all.isEmpty()) {
            item("empty") {
                Text(
                    stringResource(if (isPlaylist) R.string.playlist_empty else R.string.liked_empty),
                    Modifier.fillMaxWidth().padding(32.dp),
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (editing) {
            items(reorder.entries, key = { it.id }) { song ->
                ReorderRow(reorder, song.id, background) {
                    SongRow(song, songs, onPlay = {}, trailing = {
                        IconAction(
                            R.drawable.ic_close,
                            stringResource(R.string.remove_song, song.title),
                            {
                                viewModel.remove(ref.id.toLong(), listOf(song.id))
                                onRemoved(ref.id.toLong(), all.map { it.id }, song.title)
                            },
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        DragHandle(reorder, song.id, song.title) { _, _ ->
                            viewModel.reorder(ref.id.toLong(), reorder.entries.map { it.id })
                        }
                    })
                }
            }
        } else {
            items(all, key = { it.id }) { song -> SongRow(song, songs, { songs.play(all, song, from) }, Modifier.animateItem()) }
        }
    }
}

@Composable
private fun Header(
    ref: CollectionRef,
    title: String,
    songs: List<SongListItem>,
    onBack: () -> Unit,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    menu: @Composable () -> Unit,
) {
    val covers = songs.mapNotNull { song -> song.coverKey?.let { it to song.coverColor } }.distinct().take(4)
    Box {
        covers.firstOrNull()?.let { HeaderGlow(it.first) }
        Column(Modifier.fillMaxWidth().statusBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                IconAction(R.drawable.ic_back, stringResource(R.string.back), onBack)
                menu()
            }
            val size = Modifier.size(196.dp)
            if (ref.type == CollectionType.LIKED) {
                LikedCover(size, MaterialTheme.shapes.large)
            } else {
                Collage(if (ref.type == CollectionType.ALBUM) covers.take(1) else covers, size, large = true, MaterialTheme.shapes.large)
            }
            Text(
                title,
                Modifier.padding(24.dp, 18.dp, 24.dp, 2.dp),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val artist = songs.firstOrNull()?.artist.takeIf { ref.type == CollectionType.ALBUM }
            Text(
                listOfNotNull(
                    artist,
                    pluralStringResource(R.plurals.song_count, songs.size, songs.size),
                    durationText(songs.sumOf { it.durationMs }).takeIf { songs.isNotEmpty() },
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            PlayButtons(songs.isNotEmpty(), onPlay, onShuffle)
        }
    }
}

/** Sayfanın tepesinde kapağın bulanık ışığı. */
@Composable
fun HeaderGlow(coverKey: String) = AsyncImage(
    LocalCovers.current.small(coverKey),
    null,
    Modifier
        .fillMaxWidth()
        .heightIn(max = 340.dp)
        .graphicsLayer { alpha = 0.55f; compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            drawRect(fadeEdges(top = 0f, bottom = 1f, strength = 1f), blendMode = BlendMode.DstIn)
        }
        .blur(56.dp, BlurredEdgeTreatment.Rectangle),
    contentScale = ContentScale.Crop,
)

@Composable
fun PlayButtons(enabled: Boolean, onPlay: () -> Unit, onShuffle: () -> Unit, modifier: Modifier = Modifier) = Row(
    modifier.padding(16.dp, 16.dp, 16.dp, 12.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
) {
    val size = Modifier.weight(1f).heightIn(min = 50.dp)
    Button(onPlay, size, enabled, MaterialTheme.shapes.medium) {
        Icon(painterResource(R.drawable.ic_play), null, Modifier.size(20.dp))
        Text(stringResource(R.string.play), Modifier.padding(start = 8.dp))
    }
    FilledTonalButton(onShuffle, size, enabled, MaterialTheme.shapes.medium) {
        Icon(painterResource(R.drawable.ic_shuffle), null, Modifier.size(20.dp))
        Text(stringResource(R.string.shuffle_play), Modifier.padding(start = 8.dp))
    }
}

@Composable
private fun PlaylistMenu(
    id: Long,
    name: String,
    editing: Boolean,
    onEdit: () -> Unit,
    viewModel: CollectionViewModel,
    onDeleted: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    var naming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        // Düzenlerken çıkış her zaman görünür olsun.
        if (editing) TextButton(onEdit) { Text(stringResource(R.string.done)) }
        Box {
            IconAction(R.drawable.ic_more, stringResource(R.string.more), { open = true })
            DropdownMenu(open, { open = false }) {
                DropdownMenuItem({ Text(stringResource(R.string.edit_playlist)) }, { open = false; if (!editing) onEdit() })
                DropdownMenuItem({ Text(stringResource(R.string.rename)) }, { open = false; naming = true })
                DropdownMenuItem({ Text(stringResource(R.string.delete_playlist)) }, { open = false; deleting = true })
            }
        }
    }
    if (naming) {
        NameDialog(stringResource(R.string.rename), name, onDone = { naming = false; viewModel.rename(id, it) }, onDismiss = { naming = false })
    }
    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text(stringResource(R.string.delete_playlist_title, name)) },
            text = { Text(stringResource(R.string.delete_playlist_explain)) },
            confirmButton = {
                TextButton({ deleting = false; onDeleted(); viewModel.delete(id) }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton({ deleting = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** "48 dk", "1 sa 12 dk"; bir dakikadan kısaysa "1 dk". */
@Composable
fun durationText(ms: Long): String {
    val (hours, minutes) = hoursAndMinutes(ms)
    return if (hours > 0) stringResource(R.string.hours_minutes, hours, minutes) else stringResource(R.string.minutes_short, minutes)
}

internal fun hoursAndMinutes(ms: Long): Pair<Int, Int> {
    val minutes = ((ms + 30_000) / 60_000).toInt().coerceAtLeast(1)
    return minutes / 60 to minutes % 60
}
