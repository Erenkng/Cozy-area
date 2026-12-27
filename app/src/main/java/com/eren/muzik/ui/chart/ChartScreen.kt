package com.eren.muzik.ui.chart

import com.eren.muzik.ui.components.readyListColors
import com.eren.muzik.ui.components.paint
import com.eren.muzik.ui.components.CoverRecipe
import com.eren.muzik.ui.components.snowyCard
import com.eren.muzik.ui.radio.ArtistMix
import androidx.compose.foundation.shape.CircleShape
import com.eren.muzik.ui.components.CoverHero
import com.eren.muzik.core.TextKey
import com.eren.muzik.catalog.DeezerCatalog
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.graphics.Color
import com.eren.muzik.ui.components.ArtistHero
import com.eren.muzik.ui.components.onMesh
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.eren.muzik.data.ArtistShelf
import com.eren.muzik.ui.components.DownloadLook
import com.eren.muzik.ui.components.DownloadRound
import com.eren.muzik.ui.youtube.VideoSwipe
import androidx.compose.ui.graphics.Shape
import com.eren.muzik.ui.components.ListHero
import com.eren.muzik.ui.components.ListTheme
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
    swipe: VideoSwipe,
    /** Sanatçının albümü ya da benzer sanatçı. */
    onOpen: (String) -> Unit,
) {
    // İlk değer yükleniyor, ikinci değer yok demektir.
    val loaded by produceState<Loaded>(Loaded(true, null), id) { value = Loaded(false, viewModel.chart(id)) }
    val have by viewModel.have.collectAsStateWithLifecycle()
    val pending by viewModel.pending.collectAsStateWithLifecycle()
    val list = loaded.chart?.first
    val songs = loaded.chart?.second.orEmpty()
    // Birkaç kapağın rengi; listenin kendi resmi çoğu zaman yazılı bir afiştir.
    val files by produceState(emptyList<File>(), songs) { value = songs.mapNotNull { it.thumbnail }.distinct().take(4).mapNotNull { viewModel.thumbnail(it) } }
    val isArtist = "/artist-" in id
    val isAlbum = "/album-" in id
    // Fotoğraf ekranı enine kaplar; katalogdaki en büyüğü istenir.
    val photo by produceState<File?>(null, list?.coverUrl) { value = if (isArtist || isAlbum) (list?.coverUrl ?: loaded.chart?.second?.firstOrNull()?.thumbnail)?.let { viewModel.thumbnail(it.replace("500x500", "1000x1000")) } else null }
    // Bize özel karışımların kapağı sayfanın içinde de hareket eder.
    // Bu ikisi katalogdan adsız gelir; kapak, ekranda ve ana sayfadaki kartta yazan addan çıkar.
    val style = list?.takeIf { "/${DeezerCatalog.DISCOVERY}" in id || "/${DeezerCatalog.NEWS}" in id }?.shownTitle()?.let { name -> remember(name) { CoverRecipe.of(name) } }
    val colors = style?.let { remember(it) { readyListColors(it.paint()) } } ?: rememberListColors(photo?.let(::listOf) ?: files)
    val shelf by produceState<ArtistShelf?>(null, id) { value = if (isArtist) viewModel.artistShelf(id) else null }
    val followed by viewModel.followed.collectAsStateWithLifecycle()
    val isFollowed = list != null && isArtist && TextKey.norm(list.title) in followed
    var showAll by remember(id) { mutableStateOf(!isArtist) }
    ListTheme(colors) {
        val state = rememberLazyListState()
        LazyColumn(Modifier.fillMaxSize().background(colors.ground), state, contentPadding = PaddingValues(bottom = 28.dp + LocalBottomSpace.current)) {
            if (list != null) {
                item("header") {
                    val missing = songs.filterNot(have)
                    val download = @Composable { place: Modifier, shape: Shape ->
                        val waiting = songs.count { it.id in pending }
                        val look = DownloadLook(songs.size, songs.size - missing.size - songs.count { it.id in pending && have(it) }, waiting > 0)
                        DownloadRound(look, stringResource(if (look.done) R.string.list_downloaded else R.string.chart_download), colors.ground, place, shape) { if (missing.isNotEmpty()) onDownload(missing) }
                    }
                    val round = @Composable { download(Modifier, CircleShape) }
                    if (isArtist) {
                        Box {
                            ArtistHero(
                                list.title, pluralStringResource(R.plurals.song_count, songs.size, songs.size), photo ?: files.firstOrNull(), colors, songs.isNotEmpty(),
                                scrolled = { if (state.firstVisibleItemIndex == 0) state.firstVisibleItemScrollOffset.toFloat() else 0f },
                                onPlay = { onPlay(songs, songs.first()) }, onShuffle = { onShuffle(songs) },
                                following = isFollowed, onFollow = { viewModel.setFollowed(list.title, id.substringAfterLast('-'), !isFollowed) }, extra = download,
                            )
                            IconAction(R.drawable.ic_back, stringResource(R.string.back), onBack, Modifier.statusBarsPadding().padding(12.dp, 6.dp).onMesh(), tint = Color.White)
                        }
                        return@item
                    }
                    if (isAlbum) {
                        CoverHero(
                            list.title, pluralStringResource(R.plurals.song_count, songs.size, songs.size), list.subtitle, photo ?: files.firstOrNull(), colors, songs.isNotEmpty(),
                            scrolled = { if (state.firstVisibleItemIndex == 0) state.firstVisibleItemScrollOffset.toFloat() else 0f },
                            onBack, { onPlay(songs, songs.first()) }, { onShuffle(songs) }, round,
                        ) {}
                        return@item
                    }
                    ListHero(
                        list.shownTitle(),
                        line = pluralStringResource(R.plurals.song_count, songs.size, songs.size),
                        detail = list.subtitle ?: list.source(),
                        colors, enabled = songs.isNotEmpty(), onBack,
                        onPlay = { onPlay(songs, songs.first()) },
                        onShuffle = { onShuffle(songs) },
                        cover = style, extra = round,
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
            if (isArtist && list != null) item("mix") { ArtistMix(list.title, list.coverUrl?.let { url -> { place -> RemoteImage(url, viewModel::thumbnail, place) } }) }
            if (isArtist) latestRelease(shelf, viewModel::thumbnail, onOpen)
            if (isArtist && songs.isNotEmpty()) item("popular") { ShelfHeading(R.string.artist_popular) }
            itemsIndexed(if (showAll) songs else songs.take(5), key = { _, song -> song.id }) { i, song ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${i + 1}",
                        Modifier.padding(start = 12.dp).width(30.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                        textAlign = TextAlign.Center,
                    )
                    VideoRow(song, viewModel::thumbnail, { onPlay(songs, song) }, Modifier.weight(1f), swipe) {
                        DownloadButton(song, have(song), song.id in pending) { onDownload(listOf(song)) }
                        IconAction(
                            R.drawable.ic_more, stringResource(R.string.video_more, song.shownTitle()), { onMore(song) },
                            size = 40.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (!showAll && songs.size > 5) {
                item("all") { TextButton({ showAll = true }, Modifier.padding(horizontal = 8.dp)) { Text(stringResource(R.string.show_all, songs.size)) } }
            }
            shelf?.let { artistShelves(it, emptySet(), viewModel::thumbnail, onOpen) }
        }
    }
}

private class Loaded(val loading: Boolean, val chart: Pair<CatalogList, List<YouTubeVideo>>?)

/** Ana ekrandaki kart. */
@Composable
fun ChartTile(chart: CatalogList, load: suspend (String) -> File?, onClick: () -> Unit) = Column(
    Modifier.width(150.dp).clip(MaterialTheme.shapes.medium).clickable(role = Role.Button, onClick = onClick),
) {
    ChartCover(chart.coverUrl, load, Modifier.fillMaxWidth().snowyCard(chart.id, 14.dp, 6.dp))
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
    else -> when {
        "/${DeezerCatalog.RADIO}" in id -> stringResource(R.string.artist_radio, title)
        "/${DeezerCatalog.DISCOVERY}" in id -> stringResource(R.string.discovery)
        "/${DeezerCatalog.NEWS}" in id -> stringResource(R.string.news_mix_title)
        else -> genreTitle(id)?.let { stringResource(it) } ?: title
    }
}

@Composable
private fun CatalogList.source(): String = stringResource(if (id.startsWith("apple/")) R.string.source_apple else R.string.source_deezer)
