package com.eren.muzik.ui.chart

import androidx.compose.ui.graphics.Shape
import androidx.compose.foundation.shape.CircleShape
import com.eren.muzik.ui.components.ListHero
import com.eren.muzik.ui.components.ListTheme
import com.eren.muzik.ui.components.RoundAction
import com.eren.muzik.ui.components.rememberListColors
import com.eren.muzik.ui.components.LocalBottomSpace
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.clickable
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.eren.muzik.R
import com.eren.muzik.catalog.CatalogRepo
import com.eren.muzik.data.CatalogList
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.search.genreTitle
import com.eren.muzik.ui.youtube.DownloadButton
import com.eren.muzik.ui.youtube.VideoRow
import com.eren.muzik.ui.youtube.YouTubeViewModel
import com.eren.muzik.ui.youtube.shownTitle
import com.eren.muzik.youtube.YouTubeVideo
import java.io.File

/** Hazır listenin şarkıları: çal, karıştır, tek tek ya da hepsini indir. */
@Composable
fun ChartScreen(
    id: String,
    viewModel: YouTubeViewModel,
    onBack: () -> Unit,
    onPlay: (List<YouTubeVideo>, YouTubeVideo) -> Unit,
    onShuffle: (List<YouTubeVideo>) -> Unit,
    onMore: (YouTubeVideo) -> Unit,
    onDownload: (List<YouTubeVideo>) -> Unit,
) {
    // İlk değer yükleniyor, ikinci değer yok demektir.
    val loaded by produceState<Loaded>(Loaded(true, null), id) { value = Loaded(false, viewModel.chart(id)) }
    val have by viewModel.have.collectAsStateWithLifecycle()
    val list = loaded.chart?.first
    val songs = loaded.chart?.second.orEmpty()
    // Birkaç kapağın rengi; listenin kendi resmi çoğu zaman yazılı bir afiştir.
    val files by produceState(emptyList<File>(), songs) { value = songs.mapNotNull { it.thumbnail }.distinct().take(4).mapNotNull { viewModel.thumbnail(it) } }
    val colors = rememberListColors(files)
    val isArtist = "/artist-" in id
    ListTheme(colors) {
        LazyColumn(Modifier.fillMaxSize().background(colors.ground), contentPadding = PaddingValues(bottom = 28.dp + LocalBottomSpace.current)) {
            if (list != null) {
                item("header") {
                    val missing = songs.filterNot(have)
                    ListHero(
                        list.shownTitle(),
                        line = pluralStringResource(R.plurals.song_count, songs.size, songs.size),
                        detail = list.subtitle ?: list.source(),
                        colors, enabled = songs.isNotEmpty(), onBack,
                        onPlay = { onPlay(songs, songs.first()) },
                        onShuffle = { onShuffle(songs) },
                        art = if (!isArtist && "/album-" !in id) null else {
                            { ChartCover(list.coverUrl ?: songs.firstOrNull()?.thumbnail, viewModel::thumbnail, Modifier.size(210.dp), if (isArtist) CircleShape else MaterialTheme.shapes.large) }
                        },
                        extra = { RoundAction(R.drawable.ic_download, stringResource(R.string.chart_download), missing.isNotEmpty()) { onDownload(missing) } },
                    ) {}
                }
            } else {
                item("empty") {
                    Column(Modifier.statusBarsPadding().padding(12.dp, 6.dp)) {
                        IconAction(R.drawable.ic_back, stringResource(R.string.back), onBack)
                        if (loaded.loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp))
                        else Text(stringResource(R.string.chart_missing), Modifier.padding(16.dp))
                    }
                }
            }
            itemsIndexed(songs, key = { _, song -> song.id }) { i, song ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${i + 1}",
                        Modifier.padding(start = 12.dp).width(30.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                        textAlign = TextAlign.Center,
                    )
                    VideoRow(song, viewModel::thumbnail, { onPlay(songs, song) }, Modifier.weight(1f)) {
                        DownloadButton(song, have(song)) { onDownload(listOf(song)) }
                        IconAction(
                            R.drawable.ic_more, stringResource(R.string.video_more, song.shownTitle()), { onMore(song) },
                            size = 40.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

private class Loaded(val loading: Boolean, val chart: Pair<CatalogList, List<YouTubeVideo>>?)

/** Ana ekrandaki kart. */
@Composable
fun ChartTile(chart: CatalogList, load: suspend (String) -> File?, onClick: () -> Unit) = Column(
    Modifier.width(150.dp).clip(MaterialTheme.shapes.medium).clickable(role = Role.Button, onClick = onClick),
) {
    ChartCover(chart.coverUrl, load, Modifier.fillMaxWidth())
    Text(chart.shownTitle(), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    Text(chart.source(), Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun ChartCover(url: String?, load: suspend (String) -> File?, modifier: Modifier, shape: Shape = MaterialTheme.shapes.medium) {
    val file by produceState<File?>(null, url) { value = url?.let { load(it) } }
    Box(modifier.aspectRatio(1f).clip(shape).background(MaterialTheme.colorScheme.surfaceVariant)) {
        file?.let { AsyncImage(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}

/** Kendi seçtiklerimizin adı Türkçe; Deezer'ın öne çıkardıkları kendi adıyla. */
@Composable
private fun CatalogList.shownTitle(): String = when (id) {
    CatalogRepo.APPLE_TR -> stringResource(R.string.chart_apple_tr)
    CatalogRepo.DEEZER_TR -> stringResource(R.string.chart_deezer_tr)
    CatalogRepo.DEEZER_WORLD -> stringResource(R.string.chart_deezer_world)
    else -> genreTitle(id)?.let { stringResource(it) } ?: title
}

@Composable
private fun CatalogList.source(): String = stringResource(if (id.startsWith("apple/")) R.string.source_apple else R.string.source_deezer)
