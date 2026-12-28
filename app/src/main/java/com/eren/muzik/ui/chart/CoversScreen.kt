package com.eren.muzik.ui.chart

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eren.muzik.R
import com.eren.muzik.catalog.CoverKind
import com.eren.muzik.youtube.YouTubeVideo
import com.eren.muzik.net.Http
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.components.ListHero
import com.eren.muzik.ui.components.ListTheme
import com.eren.muzik.ui.components.LocalBottomSpace
import com.eren.muzik.ui.components.rememberListColors
import com.eren.muzik.ui.sound.Choice
import com.eren.muzik.ui.youtube.CoverPage
import com.eren.muzik.ui.youtube.DownloadButton
import com.eren.muzik.ui.youtube.FoundCover
import com.eren.muzik.ui.youtube.VideoRow
import com.eren.muzik.ui.youtube.VideoSwipe
import com.eren.muzik.ui.youtube.YouTubeViewModel
import com.eren.muzik.ui.youtube.shownTitle
import java.io.File

/** Bir şarkının başka sanatçılardaki yorumları. Sözü tutanlar üstte; yalnız adı tutanlar altta, ayrı başlıkta. */
@Composable
fun CoversScreen(
    title: String, artist: String?, viewModel: YouTubeViewModel, onBack: () -> Unit,
    onPlay: (List<YouTubeVideo>, YouTubeVideo) -> Unit, onShuffle: (List<YouTubeVideo>) -> Unit, onMore: (YouTubeVideo) -> Unit, onDownload: (List<YouTubeVideo>) -> Unit, swipe: VideoSwipe,
) {
    var attempt by remember { mutableIntStateOf(0) }
    val page by produceState<CoverPage>(CoverPage.Loading, title, artist, attempt) { viewModel.covers(title, artist).collect { value = it } }
    val have by viewModel.have.collectAsStateWithLifecycle()
    val pending by viewModel.pending.collectAsStateWithLifecycle()
    val found = page as? CoverPage.Found
    var kind by remember { mutableStateOf<CoverKind?>(null) }
    val all = found?.covers.orEmpty()
    val shown = if (kind == null) all else all.filter { it.kind == kind }
    val sure = shown.filter { it.sure }
    val maybe = shown.filterNot { it.sure }
    // Çalınca yalnız emin olunanlar sıraya girer; hiç yoksa hepsi.
    val list = sure.ifEmpty { maybe }.map { it.video }
    val pictures = all.firstOrNull()?.let { all.mapNotNull { it.video.thumbnail }.distinct().take(4) }.orEmpty()
    val files by produceState(emptyList<File>(), pictures) { value = pictures.mapNotNull { viewModel.thumbnail(it) } }
    val colors = rememberListColors(files)
    val browser = LocalUriHandler.current
    ListTheme(colors) {
        LazyColumn(Modifier.fillMaxSize().background(colors.ground), contentPadding = PaddingValues(bottom = 28.dp + LocalBottomSpace.current)) {
            item("header") {
                ListHero(
                    title, if (found == null) stringResource(R.string.covers_title) else pluralStringResource(R.plurals.covers_count, shown.size, shown.size), stringResource(R.string.covers_others, artist ?: stringResource(R.string.unknown_artist)), colors, list.isNotEmpty(), onBack,
                    onPlay = { onPlay(list, list.first()) }, onShuffle = { onShuffle(list) }, extra = {},
                ) {}
            }
            if (page == CoverPage.Loading || found?.checking == true) item("checking") {
                Column(Modifier.fillMaxWidth().padding(24.dp, 16.dp, 24.dp, 4.dp), Arrangement.spacedBy(10.dp)) {
                    LinearProgressIndicator(Modifier.fillMaxWidth(), Color.White, Color.White.copy(alpha = 0.18f))
                    Text(stringResource(if (found == null) R.string.covers_looking else R.string.covers_checking), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (page == CoverPage.Offline) item("offline") {
                Column(Modifier.padding(24.dp, 20.dp)) {
                    Text(stringResource(R.string.covers_offline), style = MaterialTheme.typography.bodyLarge)
                    TextButton({ attempt++ }) { Text(stringResource(R.string.covers_retry), color = Color.White) }
                }
            }
            if (found != null && all.isEmpty()) item("none") { Text(stringResource(R.string.covers_none), Modifier.padding(24.dp, 20.dp), style = MaterialTheme.typography.bodyLarge) }
            val kinds = all.map { it.kind }.distinct().sorted()
            if (kinds.size > 1) item("kinds") {
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(16.dp, 14.dp, 16.dp, 6.dp), Arrangement.spacedBy(8.dp)) {
                    Choice(stringResource(R.string.covers_all), kind == null) { kind = null }
                    kinds.forEach { one -> Choice(stringResource(one.label), kind == one) { kind = one } }
                }
            }
            fun LazyListScope.rows(part: List<FoundCover>, whole: List<YouTubeVideo>) = items(part, key = { it.video.id }) { cover ->
                VideoRow(cover.video, viewModel::thumbnail, { onPlay(whole, cover.video) }, swipe = swipe) {
                    DownloadButton(cover.video, have(cover.video), cover.video.id in pending) { onDownload(listOf(cover.video)) }
                    IconAction(R.drawable.ic_more, stringResource(R.string.video_more, cover.video.shownTitle()), { onMore(cover.video) }, size = 40.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            rows(sure, sure.map { it.video })
            if (maybe.isNotEmpty() && found?.checking == false) item("maybe") {
                Column(Modifier.padding(20.dp, 22.dp, 20.dp, 8.dp), Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.covers_maybe), style = MaterialTheme.typography.titleLarge)
                    Text(stringResource(if (found.likely) R.string.covers_likely_note else R.string.covers_maybe_note), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                }
            }
            rows(maybe, maybe.map { it.video })
            if (found != null || page == CoverPage.Offline) item("youtube") {
                Row(Modifier.fillMaxWidth().padding(16.dp, 14.dp), Arrangement.Center, Alignment.CenterVertically) {
                    TextButton({ browser.openUri("https://www.youtube.com/results?search_query=" + Http.encode("$title cover")) }) { Text(stringResource(R.string.covers_youtube), color = Color.White) }
                }
            }
        }
    }
}

private val CoverKind.label: Int
    get() = when (this) {
        CoverKind.STUDIO -> R.string.cover_studio
        CoverKind.ACOUSTIC -> R.string.cover_acoustic
        CoverKind.LIVE -> R.string.cover_live
        CoverKind.INSTRUMENTAL -> R.string.cover_instrumental
        CoverKind.REMIX -> R.string.cover_remix
    }
