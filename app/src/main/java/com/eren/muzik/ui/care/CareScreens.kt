package com.eren.muzik.ui.care

import com.eren.muzik.ui.theme.OnSolid
import com.eren.muzik.ui.theme.Solid
import com.eren.muzik.ui.theme.Ink
import com.eren.muzik.ui.components.EmptyState
import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eren.muzik.R
import com.eren.muzik.data.PlayableSong
import com.eren.muzik.data.db.CareSong
import com.eren.muzik.player.QualityLabel
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.components.SongSheet
import com.eren.muzik.ui.settings.Item
import com.eren.muzik.ui.settings.PageColumn
import com.eren.muzik.ui.settings.Section
import java.time.LocalDate

/** Ayarlardaki yedek bölümü. */
@Composable
fun BackupSection(viewModel: CareViewModel, onTwins: () -> Unit, onAlbums: () -> Unit) = Section(stringResource(R.string.care_title), R.drawable.ic_library) {
    val state by viewModel.backup.collectAsStateWithLifecycle()
    val save = rememberLauncherForActivityResult(CreateDocument("application/json")) { it?.let(viewModel::save) }
    val open = rememberLauncherForActivityResult(OpenDocument()) { it?.let(viewModel::restore) }
    var asking by remember { mutableStateOf(false) }
    val busy = state == BackupState.Working
    Item(
        stringResource(R.string.backup_save),
        when (val now = state) {
            BackupState.Idle -> stringResource(R.string.backup_note)
            BackupState.Working -> stringResource(R.string.backup_working)
            BackupState.Saved -> stringResource(R.string.backup_saved)
            BackupState.NotBackup -> stringResource(R.string.backup_not)
            BackupState.Failed -> stringResource(R.string.backup_failed)
            is BackupState.Restored -> stringResource(R.string.backup_restored, now.result.songs, now.result.lists) + if (now.result.missing > 0) " " + stringResource(R.string.backup_missing, now.result.missing) else ""
        },
    ) { if (!busy) save.launch("muzik-yedek-${LocalDate.now()}.json") }
    Item(stringResource(R.string.backup_restore), stringResource(R.string.backup_restore_note)) { if (!busy) asking = true }
    Item(stringResource(R.string.twins_title), stringResource(R.string.twins_note), onTwins)
    Item(stringResource(R.string.albums_tidy), stringResource(R.string.albums_tidy_note), onAlbums)
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(stringResource(R.string.backup_restore)) },
            text = { Text(stringResource(R.string.backup_ask)) },
            confirmButton = { TextButton({ asking = false; open.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) }) { Text(stringResource(R.string.backup_pick)) } },
            dismissButton = { TextButton({ asking = false }) { Text(stringResource(R.string.dismiss)) } },
        )
    }
}

/** Aynı şarkının kopyaları. Silmeyi Android sorar; listeler ve geçmiş kalan şarkıya geçer. */
@Composable
fun TwinsScreen(viewModel: CareViewModel, onBack: () -> Unit) = PageColumn(stringResource(R.string.twins_title), onBack) {
    val groups by viewModel.twins.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.findTwins() }
    // İşareti kaldırılan küme silinmez.
    var skipped by remember { mutableStateOf(setOf<Long>()) }
    val confirm = rememberLauncherForActivityResult(StartIntentSenderForResult()) { if (it.resultCode == Activity.RESULT_OK) viewModel.twinsDeleted() }
    Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(14.dp)) {
        val found = groups
        when {
            found == null -> Text(stringResource(R.string.twins_searching))
            found.isEmpty() -> EmptyState(R.drawable.ic_check, stringResource(R.string.twins_none))
            else -> {
                val chosen = found.filter { it.keep.id !in skipped }
                val extras = chosen.flatMap { it.extras }
                Text(stringResource(R.string.twins_about), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(
                    { confirm.launch(IntentSenderRequest.Builder(viewModel.askTwins(chosen)).build()) },
                    Modifier.fillMaxWidth().heightIn(min = 54.dp), extras.isNotEmpty(), CircleShape, ButtonDefaults.buttonColors(Solid, OnSolid),
                ) { Text(stringResource(R.string.twins_delete, extras.size, megabytes(extras.sumOf { it.sizeBytes })), style = MaterialTheme.typography.titleMedium) }
                found.forEach { group ->
                    val on = group.keep.id !in skipped
                    Column(Modifier.clip(RoundedCornerShape(24.dp)).background(Ink.copy(alpha = 0.06f)).padding(14.dp), Arrangement.spacedBy(10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Cover(group.keep.coverKey, group.keep.coverColor, Modifier.size(48.dp), shape = RoundedCornerShape(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(group.keep.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(group.keep.artist.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            }
                            TextButton({ skipped = if (on) skipped + group.keep.id else skipped - group.keep.id }) { Text(stringResource(if (on) R.string.twins_leave else R.string.twins_include)) }
                        }
                        Copy(group.keep, R.string.twins_keep, true)
                        group.extras.forEach { Copy(it, if (on) R.string.twins_goes else R.string.twins_keep, !on) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Copy(song: CareSong, label: Int, stays: Boolean) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) {
        Text(listOfNotNull(QualityLabel.of(song.codec, song.bitrate, null)?.format, megabytes(song.sizeBytes)).joinToString(" · "), style = MaterialTheme.typography.labelLarge)
        Text(song.folder, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.StartEllipsis)
    }
    Text(stringResource(label), style = MaterialTheme.typography.labelMedium, color = if (stays) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error)
}

@Composable
private fun megabytes(bytes: Long) = android.text.format.Formatter.formatShortFileSize(LocalContext.current, bytes)

/** Ad, sanatçı ve albüm. Yalnız uygulamadaki ad değişir, dosyaya yazılmaz. */
@Composable
fun EditSongSheet(song: PlayableSong, onSave: (String, String, String) -> Unit, onDismiss: () -> Unit) = SongSheet(onDismiss) {
    var title by remember { mutableStateOf(song.title) }
    var artist by remember { mutableStateOf(song.artist.orEmpty()) }
    var album by remember { mutableStateOf(song.album.orEmpty()) }
    Column(Modifier.imePadding().navigationBarsPadding().padding(20.dp, 0.dp, 20.dp, 16.dp), Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.edit_song), style = MaterialTheme.typography.titleMedium)
        listOf(Triple(R.string.edit_title, title) { it: String -> title = it }, Triple(R.string.edit_artist, artist) { it: String -> artist = it }, Triple(R.string.edit_album, album) { it: String -> album = it }).forEach { (label, value, change) ->
            OutlinedTextField(value, { change(it.take(200)) }, Modifier.fillMaxWidth(), label = { Text(stringResource(label)) }, singleLine = true, shape = RoundedCornerShape(18.dp))
        }
        Text(stringResource(R.string.edit_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button({ onSave(title, artist, album); onDismiss() }, Modifier.fillMaxWidth().heightIn(min = 54.dp), title.isNotBlank(), CircleShape, ButtonDefaults.buttonColors(Solid, OnSolid)) {
            Text(stringResource(R.string.edit_save), style = MaterialTheme.typography.titleMedium)
        }
    }
}
