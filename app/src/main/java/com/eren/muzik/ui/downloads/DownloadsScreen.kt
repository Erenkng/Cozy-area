package com.eren.muzik.ui.downloads

import com.eren.muzik.ui.components.snowyCard
import com.eren.muzik.ui.components.EmptyState
import com.eren.muzik.ui.components.LocalBottomSpace
import android.content.Intent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eren.muzik.R
import com.eren.muzik.data.DownloadItem
import com.eren.muzik.data.DownloadState
import com.eren.muzik.download.ActiveDownload
import com.eren.muzik.download.DownloadError
import com.eren.muzik.download.DownloadStep
import com.eren.muzik.download.label
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.youtube.VideoRow
import com.eren.muzik.ui.youtube.YouTubeViewModel
import com.eren.muzik.youtube.YouTubeVideo
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId

/** Kitaplık'ın "İndirilenler" bölümü: inen, sırada, inemeyen ve biten. Hatalı satırda tek düğmeyle çözüm [E09]. */
@Composable
fun DownloadsScreen(viewModel: YouTubeViewModel) {
    val rows by viewModel.queue.collectAsStateWithLifecycle()
    val active by viewModel.active.collectAsStateWithLifecycle()
    val paused by viewModel.paused.collectAsStateWithLifecycle()
    val online by viewModel.online.collectAsStateWithLifecycle()
    val list = rows ?: return
    val current = active.mapNotNull { now -> list.find { it.id == now.id }?.let { it to now } }
    val running = active.mapTo(HashSet()) { it.id }
    val waiting = list.filter { it.id !in running && it.state != DownloadState.DONE && it.state != DownloadState.FAILED }
    val failed = list.filter { it.state == DownloadState.FAILED }
    val done = list.filter { it.state == DownloadState.DONE }.asReversed()
    val busy = current.isNotEmpty() || waiting.isNotEmpty()

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 28.dp + LocalBottomSpace.current)) {
        item("title") {
            Row(Modifier.fillMaxWidth().padding(16.dp, 0.dp), Arrangement.End) {
                if (busy) FilledTonalButton({ viewModel.setPaused(!paused) }) { Text(stringResource(if (paused) R.string.downloads_resume else R.string.downloads_pause)) }
            }
            val note = when {
                !busy -> null
                paused -> stringResource(R.string.downloads_paused)
                !online -> stringResource(R.string.downloads_offline)
                else -> waiting.mapNotNull { it.retryAt }.maxOrNull()?.takeIf { current.isEmpty() }?.let { stringResource(R.string.downloads_rest, clock(it)) }
            }
            if (note != null) Text(note, Modifier.padding(16.dp, 4.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (list.isEmpty()) item("empty") { EmptyState(R.drawable.ic_download, stringResource(R.string.downloads_empty)) }
        // Sıradayken de aynı anahtar: satır yerinden karta dönüşür.
        items(current, key = { (item, _) -> item.id }) { (item, now) -> ActiveCard(item, now, viewModel, Modifier.animateItem()) }
        section(R.string.downloads_queue, waiting, viewModel) { item -> Cancel(item, viewModel) }
        section(R.string.downloads_failed, failed, viewModel, detail = { FailedDetail(it, viewModel) }) { item -> Cancel(item, viewModel) }
        val songs = done.mapNotNull { it.songId }
        section(
            R.string.downloads_done, done, viewModel,
            onClick = { item -> item.songId?.let { viewModel.playDownloaded(songs, it) } },
            action = { TextButton(viewModel::clearFinished) { Text(stringResource(R.string.downloads_clear)) } },
        ) { }
    }
}

private fun LazyListScope.section(
    title: Int,
    items: List<DownloadItem>,
    viewModel: YouTubeViewModel,
    detail: @Composable (DownloadItem) -> Unit = {},
    onClick: (DownloadItem) -> Unit = {},
    action: @Composable () -> Unit = {},
    trailing: @Composable (DownloadItem) -> Unit,
) {
    if (items.isEmpty()) return
    item("h$title") {
        Row(Modifier.fillMaxWidth().padding(16.dp, 18.dp, 8.dp, 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(title), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium.copy(fontSize = 20.sp))
            action()
        }
    }
    items(items, key = { it.id }) { item ->
        Column(Modifier.animateItem()) {
            VideoRow(item.toVideo(), viewModel::thumbnail, { onClick(item) }, cover = item.cover) { trailing(item) }
            detail(item)
        }
    }
}

@Composable
private fun ActiveCard(item: DownloadItem, now: ActiveDownload, viewModel: YouTubeViewModel, modifier: Modifier) = Surface(
    modifier.fillMaxWidth().padding(16.dp, 5.dp).snowyCard("inen", 20.dp, 8.dp),
    shape = MaterialTheme.shapes.large,
    color = MaterialTheme.colorScheme.surfaceVariant,
    contentColor = MaterialTheme.colorScheme.onSurface,
) {
    Column(Modifier.animateContentSize(Motion.defaultSpatial()).padding(vertical = 8.dp)) {
        VideoRow(item.toVideo(), viewModel::thumbnail, {}, cover = item.cover) { Cancel(item, viewModel) }
        val slow by produceState(false, now.id, now.step, now.mode) {
            value = false
            delay(6_000)
            value = now.step == DownloadStep.RESOLVING
        }
        val step = stringResource(if (slow) R.string.step_slow else now.step.label())
        val percent = now.progress?.let { (it * 100).toInt() }
        Column(Modifier.padding(16.dp, 4.dp, 16.dp, 8.dp), Arrangement.spacedBy(8.dp)) {
            Text(
                if (percent == null) step else stringResource(R.string.step_percent, step, percent),
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            )
            val shown by animateFloatAsState(now.progress ?: 0f, Motion.colorFlow(), label = "ilerleme")
            val bar = Modifier.fillMaxWidth().height(4.dp)
            if (now.progress == null) LinearProgressIndicator(bar) else LinearProgressIndicator({ shown }, bar)
        }
    }
}

@Composable
private fun Cancel(item: DownloadItem, viewModel: YouTubeViewModel) = IconAction(
    R.drawable.ic_close, stringResource(R.string.cancel_download, item.title), { viewModel.removeFromQueue(item.id) },
    tint = MaterialTheme.colorScheme.onSurfaceVariant,
)

@Composable
private fun FailedDetail(item: DownloadItem, viewModel: YouTubeViewModel) {
    val error = DownloadError.entries.find { it.name == item.error } ?: DownloadError.BILINMEYEN
    val context = LocalContext.current
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(error.message), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        if (error == DownloadError.BILINMEYEN && !item.log.isNullOrBlank()) {
            TextButton({
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, item.log)
                context.startActivity(Intent.createChooser(send, null))
            }) { Text(stringResource(R.string.share_log)) }
        }
        // Yeniden denemenin işe yaramayacağı hatada tek çözüm satırı kaldırmak.
        if (error in HOPELESS) TextButton({ viewModel.removeFromQueue(item.id) }) { Text(stringResource(R.string.remove)) }
        else TextButton({ viewModel.retry(item.id) }) { Text(stringResource(R.string.retry)) }
    }
}

private val HOPELESS = setOf(DownloadError.YAS, DownloadError.BOLGE, DownloadError.YOK)

private fun DownloadItem.toVideo() = YouTubeVideo(videoId, title, channel, thumbnail, null)

private val DownloadItem.cover get() = coverKey?.let { it to coverColor }

private fun clock(at: Long): String = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).let { "%02d.%02d".format(it.hour, it.minute) }
