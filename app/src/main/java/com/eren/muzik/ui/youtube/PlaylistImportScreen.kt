package com.eren.muzik.ui.youtube

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eren.muzik.R
import com.eren.muzik.ui.collection.durationText
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.youtube.YouTubeProblem
import com.eren.muzik.youtube.YouTubeVideo

/** YouTube listesinden seçerek ekleme. Zaten olanlar ve kapalı videolar seçili gelmez. */
@Composable
fun PlaylistImportScreen(
    playlistId: String,
    viewModel: YouTubeViewModel,
    onBack: () -> Unit,
    onAddKey: () -> Unit,
    onPlay: (List<YouTubeVideo>) -> Unit,
    onDownload: (List<YouTubeVideo>) -> Unit,
) {
    val hasKey by viewModel.hasKey.collectAsStateWithLifecycle()
    LaunchedEffect(playlistId, hasKey) { if (hasKey == true) viewModel.openPlaylist(playlistId) }
    val list by viewModel.playlist.collectAsStateWithLifecycle()
    val known by viewModel.known.collectAsStateWithLifecycle()
    // Kullanıcının kaldırdıkları tutulur; sonraki sayfadan gelenler seçili başlar.
    var removed by remember(playlistId) { mutableStateOf(emptySet<String>()) }
    val pickable = list.videos.filter { it.available && it.id !in known }
    val picked = pickable.filter { it.id !in removed }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(6.dp, 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconAction(R.drawable.ic_back, stringResource(R.string.back), onBack)
            Text(stringResource(R.string.youtube_list), Modifier.weight(1f).padding(start = 4.dp), style = MaterialTheme.typography.titleMedium)
            if (pickable.isNotEmpty()) {
                val all = picked.size == pickable.size
                TextButton({ removed = if (all) pickable.mapTo(HashSet()) { it.id } else emptySet() }) {
                    Text(stringResource(if (all) R.string.select_none else R.string.select_all))
                }
            }
        }
        if (list.videos.any { it.available }) {
            FilledTonalButton({ onPlay(list.videos) }, Modifier.padding(16.dp, 0.dp, 16.dp, 8.dp).fillMaxWidth().heightIn(min = 48.dp), shape = MaterialTheme.shapes.medium) {
                Icon(painterResource(R.drawable.ic_play), null, Modifier.size(20.dp))
                Text(stringResource(R.string.listen_online), Modifier.padding(start = 8.dp))
            }
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 16.dp)) {
            items(list.videos, key = { it.id }) { video ->
                val toggle = { removed = if (video.id in removed) removed - video.id else removed + video.id }
                VideoRow(video, viewModel::thumbnail, { if (video.id !in known) toggle() }) {
                    when {
                        video.id in known -> DownloadButton(video, isKnown = true) {}
                        video.available -> Checkbox(video.id !in removed, { toggle() })
                    }
                }
            }
            if (list.loading) item("loading") { LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp)) }
            val problem = if (hasKey == false) YouTubeProblem.NO_KEY else list.problem
            if (problem != null) {
                item("problem") {
                    Column(Modifier.padding(16.dp), Arrangement.spacedBy(10.dp)) {
                        Text(if (problem == YouTubeProblem.NO_KEY) stringResource(R.string.list_needs_key) else problem.text(viewModel.resetTime()))
                        if (problem == YouTubeProblem.NO_KEY) {
                            Button(onAddKey) { Text(stringResource(R.string.add_key)) }
                        } else {
                            TextButton({ viewModel.openPlaylist(playlistId) }) { Text(stringResource(R.string.retry)) }
                        }
                    }
                }
            }
            if (list.nextPage != null && !list.loading) {
                item("more") { TextButton(viewModel::morePlaylist, Modifier.padding(horizontal = 8.dp)) { Text(stringResource(R.string.load_more)) } }
            }
        }
        if (picked.isNotEmpty()) {
            Button(
                { onDownload(picked) },
                Modifier.fillMaxWidth().padding(16.dp, 10.dp).heightIn(min = 52.dp),
                shape = MaterialTheme.shapes.medium,
            ) {
                Text(stringResource(R.string.download_selected, picked.size, durationText(picked.sumOf { it.durationMs ?: 0 })))
            }
        }
    }
}
