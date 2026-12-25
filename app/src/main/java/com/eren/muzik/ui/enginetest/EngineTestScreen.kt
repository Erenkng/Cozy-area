package com.eren.muzik.ui.enginetest

import com.eren.muzik.ui.components.LocalBottomSpace
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.eren.muzik.R
import com.eren.muzik.download.Measurement
import com.eren.muzik.download.ModeSummary
import com.eren.muzik.download.ResolveMode
import java.io.File
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EngineTestScreen(viewModel: EngineTestViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val running = state.busy == Busy.RESOLVING || state.busy == Busy.DOWNLOADING
    val idle = state.busy == null
    val ready = idle && state.engine != null

    // Ölçüm sürerken ekran kapanırsa Android uygulamayı yavaşlatır ve süreler yanlış çıkar.
    val view = LocalView.current
    DisposableEffect(idle) {
        view.keepScreenOn = !idle
        onDispose { view.keepScreenOn = false }
    }

    Scaffold { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
                .padding(bottom = LocalBottomSpace.current),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.engine_test_title), style = MaterialTheme.typography.headlineSmall)
            val unknown = stringResource(R.string.unknown)
            Text(
                stringResource(
                    R.string.engine_versions,
                    state.engine?.ytDlp ?: unknown,
                    state.engine?.python ?: unknown,
                    state.engine?.quickJs?.ifEmpty { null } ?: unknown,
                ),
                style = MaterialTheme.typography.bodyMedium,
            )

            OutlinedTextField(
                value = state.url,
                onValueChange = viewModel::setUrl,
                label = { Text(stringResource(R.string.link_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = state.mode == ResolveMode.FAST,
                    onClick = { viewModel.setMode(ResolveMode.FAST) },
                    enabled = idle,
                    label = { Text(stringResource(R.string.mode_fast)) },
                )
                FilterChip(
                    selected = state.mode == ResolveMode.COMPAT,
                    onClick = { viewModel.setMode(ResolveMode.COMPAT) },
                    enabled = idle,
                    label = { Text(stringResource(R.string.mode_compat)) },
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = viewModel::download, enabled = ready) { Text(stringResource(R.string.download)) }
                OutlinedButton(onClick = viewModel::resolve, enabled = ready) { Text(stringResource(R.string.resolve)) }
                OutlinedButton(onClick = viewModel::cancel, enabled = running) { Text(stringResource(R.string.cancel)) }
                OutlinedButton(onClick = viewModel::updateEngine, enabled = ready) {
                    Text(stringResource(R.string.update_engine))
                }
            }

            state.busy?.let { busy ->
                Text(stringResource(busy.label()))
                val progress = state.progress
                if (busy == Busy.DOWNLOADING && progress != null) {
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
            state.message?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.primary) }

            val file = state.lastFile
            if (file != null) {
                val chooser = stringResource(R.string.open_elsewhere)
                Button(onClick = { context.openAudio(file, chooser) }) { Text(chooser) }
            }

            HorizontalDivider()
            LogView(state.log)
            if (state.log.isNotEmpty()) {
                val shareLog = stringResource(R.string.share_log)
                OutlinedButton(onClick = { context.shareText(state.log.joinToString("\n"), shareLog) }) {
                    Text(shareLog)
                }
            }

            HorizontalDivider()
            Summary(state.measurements)
            if (state.measurements.isNotEmpty()) {
                MeasurementTable(state.measurements)
                val shareReport = stringResource(R.string.share_report)
                Button(
                    onClick = { viewModel.shareReport { context.shareFile(it, "text/plain", shareReport) } },
                    enabled = idle,
                ) { Text(shareReport) }
                val shareCsv = stringResource(R.string.share_csv)
                OutlinedButton(
                    onClick = { context.shareFile(File(context.filesDir, "olcum/olcumler.csv"), "text/csv", shareCsv) },
                ) { Text(shareCsv) }
            }
        }
    }
}

private fun Busy.label() = when (this) {
    Busy.PREPARING -> R.string.busy_preparing
    Busy.UPDATING -> R.string.busy_updating
    Busy.RESOLVING -> R.string.busy_resolving
    Busy.DOWNLOADING -> R.string.busy_downloading
    Busy.CANCELLING -> R.string.busy_cancelling
}

@Composable
private fun LogView(log: List<String>) {
    Text(stringResource(R.string.log_title), style = MaterialTheme.typography.titleMedium)
    val listState = rememberLazyListState()
    LaunchedEffect(log) { if (log.isNotEmpty()) listState.scrollToItem(log.lastIndex) }
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxWidth()
            .height(220.dp)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(8.dp),
    ) {
        items(log) { line ->
            Text(line, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
        }
    }
}

@Composable
private fun Summary(measurements: List<Measurement>) {
    Text(stringResource(R.string.measurements_title), style = MaterialTheme.typography.titleMedium)
    val fast = ModeSummary.of(measurements, ResolveMode.FAST)
    val compat = ModeSummary.of(measurements, ResolveMode.COMPAT)
    Text(stringResource(R.string.summary_fast, fast.succeeded, fast.attempted, fast.medianResolveMs.seconds()))
    Text(stringResource(R.string.summary_compat, compat.succeeded, compat.attempted, compat.medianResolveMs.seconds()))
}

private class TableColumn(val title: Int, val width: Dp, val value: (Measurement) -> String)

private val columns = listOf(
    TableColumn(R.string.col_action, 56.dp) { it.action.csvName },
    TableColumn(R.string.col_mode, 72.dp) { it.mode.csvName },
    TableColumn(R.string.col_network, 56.dp) { it.network },
    TableColumn(R.string.col_video, 112.dp) { it.videoId.orEmpty() },
    TableColumn(R.string.col_resolve, 72.dp) { it.resolveMs.seconds() },
    TableColumn(R.string.col_total, 72.dp) { it.totalMs.seconds() },
    TableColumn(R.string.col_format, 64.dp) { listOfNotNull(it.format, it.container).joinToString(" ") },
    TableColumn(R.string.col_size, 72.dp) { m ->
        m.sizeBytes?.let { String.format(TURKISH, "%.1f MB", it / 1_000_000.0) }.orEmpty()
    },
    TableColumn(R.string.col_exit, 56.dp) { it.exitCode?.toString().orEmpty() },
    TableColumn(R.string.col_error, 120.dp) { m -> m.error ?: m.note.orEmpty() },
    TableColumn(R.string.col_cover, 88.dp) { it.cover.orEmpty() },
    TableColumn(R.string.col_tags, 220.dp) { listOfNotNull(it.artist, it.title).joinToString(" / ") },
    TableColumn(R.string.col_leftover, 88.dp) { it.processesAfterCancel?.toString().orEmpty() },
)

@Composable
private fun MeasurementTable(measurements: List<Measurement>) {
    Column(Modifier.horizontalScroll(rememberScrollState())) {
        Row {
            columns.forEach { column ->
                Text(
                    stringResource(column.title),
                    Modifier.width(column.width),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
        measurements.asReversed().forEach { measurement ->
            Row(Modifier.padding(vertical = 4.dp)) {
                columns.forEach { column ->
                    Text(
                        column.value(measurement),
                        Modifier.width(column.width).padding(end = 4.dp),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

private val TURKISH: Locale = Locale.forLanguageTag("tr")

private fun Long?.seconds(): String = this?.let { String.format(TURKISH, "%.1f sn", it / 1000.0) } ?: "–"

private fun Context.uriOf(file: File) = FileProvider.getUriForFile(this, "$packageName.files", file)

private fun Context.openAudio(file: File, title: String) {
    val intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(uriOf(file), "audio/mp4")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    startActivity(Intent.createChooser(intent, title))
}

private fun Context.shareFile(file: File, type: String, title: String) {
    val uri = uriOf(file)
    val intent = Intent(Intent.ACTION_SEND)
        .setType(type)
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    intent.clipData = android.content.ClipData.newRawUri(null, uri)
    startActivity(Intent.createChooser(intent, title))
}

private fun Context.shareText(text: String, title: String) {
    val intent = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    startActivity(Intent.createChooser(intent, title))
}
