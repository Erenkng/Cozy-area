package com.eren.muzik.ui.youtube

import androidx.compose.foundation.shape.CircleShape
import com.eren.muzik.ui.components.LocalBottomSpace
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.activity.compose.BackHandler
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
import com.eren.muzik.youtube.YouTubeVideo

/**
 * YouTube listesi: dokunulan şarkı indirmeden çalar, sonra liste sürer. İndirme her satırda ayrı düğmedir; "Seç" ile topluca
 * indirilir, zaten olanlar ve kapalı videolar seçili gelmez.
 */
@Composable
fun PlaylistImportScreen(
    playlistId: String,
    viewModel: YouTubeViewModel,
    onBack: () -> Unit,
    onPlay: (List<YouTubeVideo>, YouTubeVideo) -> Unit,
    onShuffle: (List<YouTubeVideo>) -> Unit,
    onMore: (YouTubeVideo) -> Unit,
    onDownload: (List<YouTubeVideo>) -> Unit,
    swipe: VideoSwipe,
) {
    LaunchedEffect(playlistId) { viewModel.openPlaylist(playlistId) }
    val list by viewModel.playlist.collectAsStateWithLifecycle()
    val known by viewModel.known.collectAsStateWithLifecycle()
    val pending by viewModel.pending.collectAsStateWithLifecycle()
    var choosing by rememberSaveable(playlistId) { mutableStateOf(false) }
    BackHandler(choosing) { choosing = false }
    // Kullanıcının kaldırdıkları tutulur; sonraki sayfadan gelenler seçili başlar.
    var removed by remember(playlistId) { mutableStateOf(emptySet<String>()) }
    val pickable = list.videos.filter { it.available && it.id !in known }
    val picked = pickable.filter { it.id !in removed }

    Column(Modifier.fillMaxSize().statusBarsPadding().padding(bottom = LocalBottomSpace.current)) {
        Row(Modifier.fillMaxWidth().padding(6.dp, 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (choosing) IconAction(R.drawable.ic_close, stringResource(R.string.selection_clear), { choosing = false })
            else IconAction(R.drawable.ic_back, stringResource(R.string.back), onBack)
            Text(stringResource(R.string.youtube_list), Modifier.weight(1f).padding(start = 4.dp), style = MaterialTheme.typography.titleMedium)
            if (pickable.isNotEmpty() && !choosing) TextButton({ choosing = true }) { Text(stringResource(R.string.list_choose)) }
            if (pickable.isNotEmpty() && choosing) {
                val all = picked.size == pickable.size
                TextButton({ removed = if (all) pickable.mapTo(HashSet()) { it.id } else emptySet() }) {
                    Text(stringResource(if (all) R.string.select_none else R.string.select_all))
                }
            }
        }
        val first = list.videos.firstOrNull { it.available }
        if (first != null && !choosing) {
            Row(Modifier.padding(16.dp, 0.dp, 16.dp, 8.dp), Arrangement.spacedBy(8.dp)) {
                listOf(Triple(R.drawable.ic_play, R.string.play_all) { onPlay(list.videos, first) }, Triple(R.drawable.ic_shuffle, R.string.play_shuffled) { onShuffle(list.videos) }).forEach { (icon, label, action) ->
                    FilledTonalButton(action, Modifier.weight(1f).heightIn(min = 48.dp), shape = CircleShape) {
                        Icon(painterResource(icon), null, Modifier.size(20.dp))
                        Text(stringResource(label), Modifier.padding(start = 8.dp), maxLines = 1)
                    }
                }
            }
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 16.dp)) {
            items(list.videos, key = { it.id }) { video ->
                val toggle = { removed = if (video.id in removed) removed - video.id else removed + video.id }
                VideoRow(video, viewModel::thumbnail, { if (!choosing) onPlay(list.videos, video) else if (video.id !in known) toggle() }, swipe = swipe.takeIf { !choosing }) {
                    if (choosing && video.available && video.id !in known) Checkbox(video.id !in removed, { toggle() })
                    else DownloadButton(video, video.id in known, video.id in pending) { onDownload(listOf(video)) }
                    if (!choosing && video.available) IconAction(
                        R.drawable.ic_more, stringResource(R.string.video_more, video.shownTitle()), { onMore(video) }, size = 40.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (list.loading) item("loading") { LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp)) }
            val problem = list.problem
            if (problem != null) {
                item("problem") {
                    Column(Modifier.padding(16.dp), Arrangement.spacedBy(10.dp)) {
                        Text(problem.text(viewModel.resetTime()))
                        TextButton({ viewModel.openPlaylist(playlistId) }) { Text(stringResource(R.string.retry)) }
                    }
                }
            }
            if (list.nextPage != null && !list.loading) {
                item("more") { TextButton(viewModel::morePlaylist, Modifier.padding(horizontal = 8.dp)) { Text(stringResource(R.string.load_more)) } }
            }
        }
        if (choosing && picked.isNotEmpty()) {
            Button(
                { onDownload(picked); choosing = false },
                Modifier.fillMaxWidth().padding(16.dp, 10.dp).heightIn(min = 52.dp),
                shape = MaterialTheme.shapes.medium,
            ) {
                Text(stringResource(R.string.download_selected, picked.size, durationText(picked.sumOf { it.durationMs ?: 0 })))
            }
        }
    }
}
