package com.eren.muzik.ui.downloads

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eren.muzik.R
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.youtube.VideoRow
import com.eren.muzik.ui.youtube.YouTubeViewModel
import com.eren.muzik.youtube.YouTubeVideo

/** İndirme kuyruğu. İndirmenin kendisi Aşama 5'te bağlanacak; o zamana dek eklenenler sırada bekler. */
@Composable
fun DownloadsScreen(viewModel: YouTubeViewModel) {
    val queue by viewModel.queue.collectAsStateWithLifecycle()
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 28.dp)) {
        item("title") {
            Column(Modifier.padding(16.dp), Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.tab_downloads), style = MaterialTheme.typography.headlineLarge)
                val list = queue ?: return@Column
                Text(stringResource(if (list.isEmpty()) R.string.downloads_empty else R.string.downloads_waiting), color = quiet)
            }
        }
        items(queue.orEmpty(), key = { it.id }) { item ->
            VideoRow(
                YouTubeVideo(item.videoId, item.title, item.channel, item.thumbnail, null),
                viewModel::thumbnail,
                onClick = {},
                Modifier.animateItem(),
            ) {
                IconAction(R.drawable.ic_close, stringResource(R.string.remove_from_queue, item.title), { viewModel.removeFromQueue(item.id) }, tint = quiet)
            }
        }
    }
}
