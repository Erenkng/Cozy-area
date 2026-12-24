package com.eren.muzik.ui.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eren.muzik.R
import com.eren.muzik.player.PlayContext
import com.eren.muzik.ui.SongActions
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.components.SongRow
import com.eren.muzik.ui.library.LibraryViewModel
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.youtube.DownloadButton
import com.eren.muzik.ui.youtube.VideoRow
import com.eren.muzik.ui.youtube.YouTubeViewModel
import com.eren.muzik.ui.youtube.shownTitle
import com.eren.muzik.ui.youtube.text
import com.eren.muzik.youtube.LinkParser
import com.eren.muzik.youtube.YouTubeProblem
import com.eren.muzik.youtube.YouTubeVideo

private const val LOCAL_PREVIEW = 6

/**
 * Üstte telefondaki şarkılar, yazdıkça anında. Altında ayrı YouTube bölümü: yalnız istenince arar, sonuçlar
 * birbirine karışmaz. Kutuya YouTube bağlantısı yapıştırılırsa doğrudan o açılır.
 */
@Composable
fun SearchScreen(
    local: LibraryViewModel,
    youTube: YouTubeViewModel,
    songs: SongActions,
    onLink: (String) -> Unit,
    onPlay: (List<YouTubeVideo>, YouTubeVideo) -> Unit,
    onMore: (YouTubeVideo) -> Unit,
    onDownload: (YouTubeVideo) -> Unit,
    onAddKey: () -> Unit,
) {
    val query by local.query.collectAsStateWithLifecycle()
    val results by local.results.collectAsStateWithLifecycle()
    val found by youTube.search.collectAsStateWithLifecycle()
    val hasKey by youTube.hasKey.collectAsStateWithLifecycle()
    val known by youTube.known.collectAsStateWithLifecycle()
    val left by remember { youTube.searchesLeft() }.collectAsStateWithLifecycle(null)
    val focus = LocalFocusManager.current
    var showAll by remember(query) { mutableStateOf(false) }
    fun searchYouTube() {
        focus.clearFocus()
        youTube.searchFor(query)
    }

    Column(Modifier.imePadding()) {
        Text(stringResource(R.string.tab_search), Modifier.padding(16.dp, 16.dp, 16.dp, 8.dp), style = MaterialTheme.typography.headlineLarge)
        OutlinedTextField(
            value = query,
            onValueChange = { text ->
                if (LinkParser.videoId(text) != null || LinkParser.playlistId(text) != null) {
                    focus.clearFocus()
                    local.setQuery("")
                    onLink(text)
                } else {
                    local.setQuery(text)
                }
            },
            placeholder = { Text(stringResource(R.string.search_hint)) },
            leadingIcon = { Icon(painterResource(R.drawable.ic_search), null) },
            trailingIcon = {
                if (query.isNotEmpty()) IconAction(R.drawable.ic_close, stringResource(R.string.clear_search), { local.setQuery("") })
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions { if (hasKey == true) searchYouTube() else focus.clearFocus() },
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        )
        LazyColumn(contentPadding = PaddingValues(bottom = 28.dp)) {
            val list = results.orEmpty()
            if (query.isNotBlank() && results != null) {
                item("local") { Heading(stringResource(R.string.search_local)) }
                if (list.isEmpty()) item("none") { Quiet(stringResource(R.string.no_match_local)) }
                items(if (showAll) list else list.take(LOCAL_PREVIEW), key = { it.id }) { song ->
                    SongRow(
                        song,
                        songs,
                        { songs.play(list, song, PlayContext("search", query.trim())) },
                        // Yazdıkça kalan sonuçlar yerine kayar.
                        Modifier.animateItem(Motion.fade(), Motion.defaultSpatial(), Motion.fade()),
                    )
                }
                if (!showAll && list.size > LOCAL_PREVIEW) {
                    item("all") { TextButton({ showAll = true }, Modifier.padding(horizontal = 8.dp)) { Text(stringResource(R.string.show_all, list.size)) } }
                }
            }
            item("youtube") { Heading(stringResource(R.string.search_youtube)) }
            val sameQuery = found.source.isNotEmpty() && (query.isBlank() || found.source == query.trim())
            when {
                hasKey == null -> Unit
                hasKey == false -> item("key") { KeyCard(onAddKey) }
                query.isBlank() && found.source.isEmpty() -> item("hint") { Quiet(stringResource(R.string.search_youtube_hint)) }
                !sameQuery -> item("go") {
                    FilledTonalButton(
                        ::searchYouTube,
                        Modifier.fillMaxWidth().padding(16.dp, 4.dp).heightIn(min = 50.dp),
                        enabled = query.trim().length >= 2,
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Icon(painterResource(R.drawable.ic_search), null, Modifier.size(20.dp))
                        Text(stringResource(R.string.search_youtube_for, query.trim()), Modifier.padding(start = 8.dp), maxLines = 1)
                    }
                }
            }
            if (sameQuery && hasKey == true) {
                videos(found.videos, known, youTube, onPlay, onMore, onDownload)
                if (!found.loading && found.problem == null && found.videos.isEmpty()) item("empty") { Quiet(stringResource(R.string.no_match)) }
                found.problem?.let { problem ->
                    item("problem") {
                        Column(Modifier.padding(16.dp, 8.dp), Arrangement.spacedBy(8.dp)) {
                            Text(problem.text(youTube.resetTime()), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            when (problem) {
                                YouTubeProblem.NO_KEY, YouTubeProblem.BAD_KEY, YouTubeProblem.API_DISABLED, YouTubeProblem.KEY_BLOCKED ->
                                    Button(onAddKey) { Text(stringResource(R.string.open_key)) }
                                YouTubeProblem.OFFLINE, YouTubeProblem.BUSY, YouTubeProblem.OTHER ->
                                    TextButton({ youTube.searchFor(found.source) }) { Text(stringResource(R.string.retry)) }
                                else -> Unit
                            }
                        }
                    }
                }
                if (found.loading) item("loading") { LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp)) }
                if (found.nextPage != null && !found.loading) {
                    item("more") {
                        TextButton(youTube::moreResults, Modifier.padding(horizontal = 8.dp), enabled = (left ?: 1) > 0) {
                            Text(stringResource(R.string.more_results, left ?: 0))
                        }
                    }
                }
            }
        }
    }
}

private fun LazyListScope.videos(
    list: List<YouTubeVideo>,
    known: Set<String>,
    viewModel: YouTubeViewModel,
    onPlay: (List<YouTubeVideo>, YouTubeVideo) -> Unit,
    onMore: (YouTubeVideo) -> Unit,
    onDownload: (YouTubeVideo) -> Unit,
) = items(list, key = { "y${it.id}" }) { video ->
    VideoRow(video, viewModel::thumbnail, { onPlay(list, video) }) {
        DownloadButton(video, video.id in known) { onDownload(video) }
        if (video.available) {
            IconAction(R.drawable.ic_more, stringResource(R.string.video_more, video.shownTitle()), { onMore(video) }, size = 40.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Heading(text: String) =
    Text(text, Modifier.padding(16.dp, 16.dp, 16.dp, 6.dp), style = MaterialTheme.typography.titleMedium.copy(fontSize = 20.sp))

@Composable
private fun Quiet(text: String) = Text(text, Modifier.padding(16.dp, 6.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun KeyCard(onAddKey: () -> Unit) = Surface(
    Modifier.fillMaxWidth().padding(16.dp, 4.dp),
    shape = MaterialTheme.shapes.large,
    color = MaterialTheme.colorScheme.surfaceVariant,
) {
    Column(Modifier.padding(18.dp), Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.key_card_title), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.key_card_text), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(verticalAlignment = Alignment.CenterVertically) { Button(onAddKey) { Text(stringResource(R.string.add_key)) } }
    }
}
