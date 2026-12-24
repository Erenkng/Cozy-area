package com.eren.muzik.ui.library

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.annotation.StringRes
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eren.muzik.R
import com.eren.muzik.library.ScanProgress
import com.eren.muzik.player.PlayContext
import com.eren.muzik.ui.SongActions
import com.eren.muzik.ui.collection.AlbumsSection
import com.eren.muzik.ui.collection.ArtistsSection
import com.eren.muzik.ui.collection.CollectionRef
import com.eren.muzik.ui.collection.CollectionViewModel
import com.eren.muzik.ui.collection.FoldersSection
import com.eren.muzik.ui.collection.PlaylistsSection
import com.eren.muzik.ui.components.SongRow
import com.eren.muzik.ui.motion.Motion

private enum class Section(@param:StringRes val label: Int) {
    SONGS(R.string.section_songs),
    PLAYLISTS(R.string.section_playlists),
    ALBUMS(R.string.section_albums),
    ARTISTS(R.string.section_artists),
    FOLDERS(R.string.section_folders),
}

@Composable
fun LibraryScreen(viewModel: LibraryViewModel, collections: CollectionViewModel, songs: SongActions, onOpen: (CollectionRef) -> Unit) {
    val scan by viewModel.scan.collectAsStateWithLifecycle()
    val context = LocalContext.current
    fun hasPermission() =
        context.checkSelfPermission(Manifest.permission.READ_MEDIA_AUDIO) == PackageManager.PERMISSION_GRANTED

    var granted by remember { mutableStateOf(hasPermission()) }
    // Ayarlardan izin verip dönünce de fark etsin.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { granted = hasPermission() }
    // Sekmeye her dönüşte değil, açılışta bir kez.
    LaunchedEffect(granted) { if (granted && scan == ScanState()) viewModel.startScan() }
    var section by rememberSaveable { mutableStateOf(Section.SONGS) }
    val places = rememberSaveableStateHolder()

    Column(Modifier.fillMaxSize()) {
        Text(stringResource(R.string.tab_library), Modifier.padding(16.dp, 16.dp, 16.dp, 8.dp), style = MaterialTheme.typography.headlineLarge)
        if (!granted) Box(Modifier.padding(horizontal = 16.dp)) { PermissionNotice(onResult = { granted = it }) }
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(Section.entries) { SectionChip(stringResource(it.label), it == section) { section = it } }
        }
        Crossfade(section, Modifier.weight(1f), Motion.fade(), label = "bölüm") { shown ->
            // Bölüme dönünce liste kaldığı yerde.
            places.SaveableStateProvider(shown) {
                when (shown) {
                    Section.SONGS -> SongsSection(viewModel, scan, granted, songs)
                    Section.PLAYLISTS -> PlaylistsSection(collections, onOpen)
                    Section.ALBUMS -> AlbumsSection(collections, onOpen)
                    Section.ARTISTS -> ArtistsSection(collections, onOpen)
                    Section.FOLDERS -> FoldersSection(collections, onOpen)
                }
            }
        }
    }
}

@Composable
private fun SectionChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val background by animateColorAsState(if (selected) colors.primary else colors.surfaceVariant, Motion.defaultEffects(), label = "zemin")
    val content by animateColorAsState(if (selected) colors.onPrimary else colors.onSurface, Motion.defaultEffects(), label = "yazı")
    Box(Modifier.heightIn(min = 48.dp).selectable(selected, role = Role.Tab, onClick = onClick), contentAlignment = Alignment.Center) {
        Text(
            text,
            Modifier.background(background, CircleShape).padding(horizontal = 16.dp, vertical = 8.dp),
            color = content,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@Composable
private fun SongsSection(viewModel: LibraryViewModel, scan: ScanState, granted: Boolean, songs: SongActions) {
    val list by viewModel.songs.collectAsStateWithLifecycle()
    val all = list.orEmpty()
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Column(Modifier.padding(16.dp, 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (all.isNotEmpty()) {
                    Button(
                        onClick = { songs.shuffle(all, PlayContext("all")) },
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Icon(painterResource(R.drawable.ic_shuffle), null, Modifier.size(22.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.shuffle_play))
                    }
                }
                ScanStatus(scan)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (list == null) "" else pluralStringResource(R.plurals.song_count, all.size, all.size),
                        Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = viewModel::startScan, enabled = granted) { Text(stringResource(R.string.rescan)) }
                }
            }
        }
        items(all, key = { it.id }) { song -> SongRow(song, songs, { songs.play(all, song, PlayContext("all")) }) }
    }
}

@Composable
private fun ScanStatus(scan: ScanState) {
    when (val progress = scan.progress) {
        null -> if (scan.failed) Text(stringResource(R.string.scan_failed))
        ScanProgress.Listing -> ScanLine(stringResource(R.string.scan_listing), null)
        is ScanProgress.Songs ->
            ScanLine(stringResource(R.string.scan_songs, progress.done, progress.total), progress.done to progress.total)
        is ScanProgress.Covers ->
            ScanLine(stringResource(R.string.scan_covers, progress.done, progress.total), progress.done to progress.total)
        is ScanProgress.Done -> if (progress.added + progress.updated + progress.missing > 0) {
            Text(stringResource(R.string.scan_done, progress.added, progress.updated, progress.missing))
        }
    }
}

@Composable
private fun PermissionNotice(onResult: (Boolean) -> Unit) {
    val context = LocalContext.current
    var refused by remember { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(RequestPermission()) { allowed ->
        refused = !allowed
        onResult(allowed)
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(if (refused) R.string.permission_refused else R.string.permission_why))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { request.launch(Manifest.permission.READ_MEDIA_AUDIO) }) {
                Text(stringResource(R.string.permission_grant))
            }
            // İki kez reddedilince Android pencereyi bir daha göstermez; tek yol ayarlar.
            if (refused) {
                TextButton(
                    onClick = {
                        val app = Uri.fromParts("package", context.packageName, null)
                        context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app))
                    },
                ) { Text(stringResource(R.string.open_settings)) }
            }
        }
    }
}

@Composable
private fun ScanLine(text: String, progress: Pair<Int, Int>?) {
    Text(text)
    if (progress == null || progress.second == 0) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
    } else {
        LinearProgressIndicator(
            progress = { progress.first.toFloat() / progress.second },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
