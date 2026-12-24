package com.eren.muzik.ui.library

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.eren.muzik.R
import com.eren.muzik.data.SongListItem
import com.eren.muzik.library.ScanProgress
import java.io.File

/** Aşama 1'in geçici ekranı; gerçek tasarım Aşama 3'te. */
@Composable
fun LibraryScreen(onOpenEngineTest: () -> Unit, viewModel: LibraryViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val query by viewModel.queryText.collectAsStateWithLifecycle()
    val context = LocalContext.current
    fun hasPermission() =
        context.checkSelfPermission(Manifest.permission.READ_MEDIA_AUDIO) == PackageManager.PERMISSION_GRANTED

    var granted by remember { mutableStateOf(hasPermission()) }
    // Ayarlardan izin verip dönünce de fark etsin.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { granted = hasPermission() }
    LaunchedEffect(granted) { if (granted) viewModel.scan() }

    Scaffold { padding ->
        Column(Modifier.padding(padding).imePadding().fillMaxSize()) {
            if (!granted) PermissionNotice(onResult = { granted = it })
            OutlinedTextField(
                value = query,
                onValueChange = viewModel::setQuery,
                label = { Text(stringResource(R.string.search_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
            Header(state, granted, onScan = viewModel::scan, onBenchmark = viewModel::runBenchmark, onOpenEngineTest)
            LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                items(state.songs.orEmpty(), key = { it.id }) { song -> SongRow(song, viewModel.coverFile(song)) }
            }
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
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
private fun Header(
    state: LibraryState,
    granted: Boolean,
    onScan: () -> Unit,
    onBenchmark: () -> Unit,
    onOpenEngineTest: () -> Unit,
) {
    Column(Modifier.padding(horizontal = 16.dp)) {
        val songs = state.songs
        if (songs != null) {
            Text(
                if (songs.isEmpty() && state.query.isNotBlank()) {
                    stringResource(R.string.no_match)
                } else {
                    pluralStringResource(R.plurals.song_count, songs.size, songs.size)
                },
                style = MaterialTheme.typography.titleMedium,
            )
        }
        when (val scan = state.scan) {
            null -> if (state.scanFailed) Text(stringResource(R.string.scan_failed))
            ScanProgress.Listing -> ScanLine(stringResource(R.string.scan_listing), null)
            is ScanProgress.Songs ->
                ScanLine(stringResource(R.string.scan_songs, scan.done, scan.total), scan.done to scan.total)
            is ScanProgress.Covers ->
                ScanLine(stringResource(R.string.scan_covers, scan.done, scan.total), scan.done to scan.total)
            is ScanProgress.Done ->
                Text(stringResource(R.string.scan_done, scan.added, scan.updated, scan.missing))
        }
        state.benchmark?.let { Text(stringResource(R.string.benchmark_result, it.medianMs, it.slowestMs)) }
        FlowRow {
            TextButton(onClick = onScan, enabled = granted) { Text(stringResource(R.string.rescan)) }
            TextButton(onClick = onBenchmark, enabled = !state.benchmarkRunning) {
                Text(stringResource(if (state.benchmarkRunning) R.string.benchmark_running else R.string.benchmark_run))
            }
            TextButton(onClick = onOpenEngineTest) { Text(stringResource(R.string.engine_test_title)) }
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

@Composable
private fun SongRow(song: SongListItem, cover: File?) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val background = song.coverColor?.let(::Color) ?: MaterialTheme.colorScheme.surfaceVariant
        Box(Modifier.size(48.dp).background(background)) {
            if (cover != null) AsyncImage(model = cover, contentDescription = null, modifier = Modifier.fillMaxSize())
        }
        Column {
            Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val details = listOfNotNull(
                stringResource(R.string.file_missing).takeIf { song.missing },
                song.artist ?: stringResource(R.string.unknown_artist),
                song.album,
            )
            Text(
                details.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = if (song.missing) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
