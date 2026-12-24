package com.eren.muzik.ui.youtube

import com.eren.muzik.ui.components.rememberWholeSheet
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eren.muzik.R
import com.eren.muzik.data.OnlineUri
import com.eren.muzik.net.Http
import com.eren.muzik.youtube.YouTubeVideo

/** Tek video: ne olduğu, nereden geldiği, indir. [video] verilmişse sorulmaz; bağlantıdan geldiyse ayrıntısı getirilir. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoSheet(
    videoId: String,
    video: YouTubeVideo?,
    playlistId: String?,
    viewModel: YouTubeViewModel,
    onPlay: (YouTubeVideo) -> Unit,
    onQueue: (YouTubeVideo) -> Unit,
    onDownload: (YouTubeVideo) -> Unit,
    onPlaylist: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val loaded by produceState(video, videoId) {
        viewModel.warmUp()
        if (value == null) value = viewModel.video(videoId)
    }
    val known by viewModel.known.collectAsStateWithLifecycle()
    val browser = LocalUriHandler.current
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberWholeSheet(), containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.navigationBarsPadding().padding(20.dp, 0.dp, 20.dp, 12.dp), Arrangement.spacedBy(12.dp)) {
            val shown = loaded
            if (shown == null) {
                Text(stringResource(R.string.video_loading))
                LinearProgressIndicator(Modifier.fillMaxWidth())
                return@Column
            }
            Thumbnail(shown, viewModel::thumbnail, Modifier.size(180.dp).align(Alignment.CenterHorizontally))
            Text(shown.shownTitle(), style = MaterialTheme.typography.titleMedium)
            Text(
                listOfNotNull(shown.channel, shown.album ?: stringResource(R.string.youtube)).joinToString(" · "),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!shown.available) {
                Text(stringResource(R.string.video_unavailable_long))
            } else {
                Button({ onPlay(shown) }, Modifier.fillMaxWidth().heightIn(min = 52.dp), shape = MaterialTheme.shapes.medium) {
                    Icon(painterResource(R.drawable.ic_play), null, Modifier.size(20.dp))
                    Text(stringResource(R.string.listen), Modifier.padding(start = 8.dp))
                }
                FilledTonalButton({ onQueue(shown) }, Modifier.fillMaxWidth().heightIn(min = 52.dp), shape = MaterialTheme.shapes.medium) {
                    Icon(painterResource(R.drawable.ic_queue_add), null, Modifier.size(20.dp))
                    Text(stringResource(R.string.queue_video), Modifier.padding(start = 8.dp))
                }
                FilledTonalButton({ onDownload(shown) }, Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = videoId !in known, shape = MaterialTheme.shapes.medium) {
                    Icon(painterResource(if (videoId in known) R.drawable.ic_check else R.drawable.ic_download), null, Modifier.size(20.dp))
                    Text(stringResource(if (videoId in known) R.string.queued else R.string.download), Modifier.padding(start = 8.dp))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton({ browser.openUri(
                        if (OnlineUri.isCatalog(videoId)) "https://www.youtube.com/results?search_query=" + Http.encode("${shown.channel.orEmpty()} ${shown.title}")
                        else "https://www.youtube.com/watch?v=$videoId",
                    ) }) { Text(stringResource(R.string.open_youtube)) }
                if (playlistId != null) TextButton({ onPlaylist(playlistId) }) { Text(stringResource(R.string.open_whole_list)) }
            }
        }
    }
}
