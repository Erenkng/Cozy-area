package com.eren.muzik.ui.care

import com.eren.muzik.ui.theme.OnSolid
import com.eren.muzik.ui.theme.Solid
import com.eren.muzik.ui.theme.Ink
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eren.muzik.R
import com.eren.muzik.core.TextKey
import com.eren.muzik.data.CollectionRow
import com.eren.muzik.ui.collection.NameDialog
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.components.LocalBottomSpace
import com.eren.muzik.ui.mix.Chip

private enum class AlbumFilter(val title: Int) { ALL(R.string.albums_all), SAME(R.string.albums_same), SINGLE(R.string.albums_single) }

/** Albümleri toplu düzenleme: birleştir, tek listeye topla ya da albümden çıkar. Dosyalara dokunulmaz, son iş geri alınır. */
@Composable
fun AlbumTidyScreen(viewModel: CareViewModel, onBack: () -> Unit) {
    val all by viewModel.albums.collectAsStateWithLifecycle()
    val tidied by viewModel.tidied.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableStateOf(AlbumFilter.ALL) }
    var chosen by rememberSaveable { mutableStateOf(emptyList<String>()) }
    /** Adı sorulan iş: true tek albüm, false liste. */
    var naming by remember { mutableStateOf<Boolean?>(null) }
    DisposableEffect(Unit) { onDispose(viewModel::forgetTidy) }
    val shown = remember(all, filter) {
        val albums = all.orEmpty()
        when (filter) {
            AlbumFilter.ALL -> albums
            AlbumFilter.SAME -> albums.groupBy { TextKey.norm(it.title) }.values.filter { it.size > 1 }.flatten()
            AlbumFilter.SINGLE -> albums.filter { it.count == 1 }
        }
    }
    // Düzenlenince yok olan albüm seçili kalmasın.
    val picked = remember(all, chosen) { all.orEmpty().filter { it.id in chosen } }
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(bottom = LocalBottomSpace.current)) {
        Box(Modifier.padding(6.dp, 4.dp)) { IconAction(R.drawable.ic_back, stringResource(R.string.back), onBack) }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 20.dp)) {
            item("title") {
                Column(Modifier.padding(16.dp, 4.dp, 16.dp, 8.dp), Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.albums_tidy), style = MaterialTheme.typography.headlineLarge)
                    Text(stringResource(R.string.albums_tidy_about), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { AlbumFilter.entries.forEach { one -> Chip(stringResource(one.title), one == filter) { filter = one } } }
                    tidied?.let { last ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Ink.copy(alpha = 0.08f)).padding(start = 16.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(pluralStringResource(R.plurals.albums_done, last.albums, last.albums), Modifier.weight(1f))
                            TextButton(viewModel::undoTidy) { Text(stringResource(R.string.undo)) }
                        }
                    }
                    if (shown.isNotEmpty()) {
                        val full = shown.all { it.id in chosen }
                        TextButton({ chosen = if (full) chosen - shown.map { it.id }.toSet() else (chosen + shown.map { it.id }).distinct() }) { Text(stringResource(if (full) R.string.select_none else R.string.select_all)) }
                    } else if (all != null) Text(stringResource(R.string.albums_none), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(shown, key = { it.id }) { album -> AlbumLine(album, album.id in chosen) { on -> chosen = if (on) chosen + album.id else chosen - album.id } }
        }
        AnimatedVisibility(picked.isNotEmpty()) {
            Column(Modifier.padding(12.dp, 0.dp, 12.dp, 8.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconAction(R.drawable.ic_close, stringResource(R.string.selection_clear), { chosen = emptyList() })
                    Text(stringResource(R.string.selection_count, picked.size), Modifier.padding(start = 4.dp), style = MaterialTheme.typography.labelLarge)
                }
                Row(Modifier.fillMaxWidth()) {
                    Deed(R.drawable.ic_library, R.string.albums_merge, Modifier.weight(1f)) { naming = true }
                    Deed(R.drawable.ic_playlist_add, R.string.albums_list, Modifier.weight(1f)) { naming = false }
                    Deed(R.drawable.ic_remove, R.string.albums_clear, Modifier.weight(1f)) { viewModel.clearAlbums(picked.map { it.id }); chosen = emptyList() }
                }
            }
        }
    }
    naming?.let { merge ->
        NameDialog(
            stringResource(if (merge) R.string.albums_merge_name else R.string.albums_list_name), picked.maxByOrNull { it.count }?.title.orEmpty(),
            onDone = { name ->
                val ids = picked.map { it.id }
                if (merge) viewModel.mergeAlbums(ids, name) else viewModel.albumsToList(ids, name)
                chosen = emptyList()
                naming = null
            },
            onDismiss = { naming = null },
        )
    }
}

@Composable
private fun Deed(icon: Int, label: Int, modifier: Modifier, onClick: () -> Unit) = Column(
    modifier.clip(RoundedCornerShape(22.dp)).clickable(role = Role.Button, onClick = onClick).heightIn(min = 64.dp).padding(4.dp, 10.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally,
) {
    Icon(painterResource(icon), null, Modifier.size(22.dp))
    Text(stringResource(label), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium)
}

@Composable
private fun AlbumLine(album: CollectionRow, chosen: Boolean, onChange: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().toggleable(chosen, role = Role.Checkbox, onValueChange = onChange).padding(16.dp, 6.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
) {
    Cover(album.coverKey, album.coverColor, Modifier.size(52.dp), shape = RoundedCornerShape(10.dp))
    Column(Modifier.weight(1f)) {
        Text(album.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
        Text(listOfNotNull(pluralStringResource(R.plurals.song_count, album.count, album.count), album.subtitle).joinToString(" · "), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
    }
    Checkbox(chosen, null, colors = CheckboxDefaults.colors(checkedColor = Solid, checkmarkColor = OnSolid))
}
