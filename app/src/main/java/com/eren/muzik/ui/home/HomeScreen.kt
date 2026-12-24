package com.eren.muzik.ui.home

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.combinedClickable
import com.eren.muzik.ui.gesture.rememberHaptics
import com.eren.muzik.ui.components.LocalBottomSpace
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.eren.muzik.R
import com.eren.muzik.ui.chart.ChartTile
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.data.PlayableSong
import com.eren.muzik.data.SongListItem
import com.eren.muzik.player.NowPlaying
import com.eren.muzik.player.PlayContext
import com.eren.muzik.ui.SongActions
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.components.LocalCovers
import com.eren.muzik.ui.components.PlayButton
import com.eren.muzik.ui.components.coverGlow
import com.eren.muzik.ui.components.pressScale
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.player.formatTime
import com.eren.muzik.ui.theme.ReadableColor

/** Rengi çalan şarkının kapağı verir. Bölümler mimari bölüm 7'dekiler. */
@Composable
fun HomeScreen(
    now: NowPlaying,
    positionMs: () -> Long,
    songs: SongActions,
    onOpen: () -> Unit,
    onToggle: () -> Unit,
    onSettings: () -> Unit,
    onChart: (String) -> Unit,
    onMix: (String) -> Unit,
    onSummary: () -> Unit,
    viewModel: HomeViewModel,
) {
    val summary by viewModel.summary.collectAsStateWithLifecycle()
    val mixes by viewModel.mixes.collectAsStateWithLifecycle()
    val fresh by viewModel.fresh.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.findFresh() }
    val shelves by viewModel.shelves.collectAsStateWithLifecycle()
    val charts by viewModel.charts.collectAsStateWithLifecycle()
    val hour = remember { viewModel.hour() }
    val list = rememberLazyListState()
    LazyColumn(
        state = list,
        // Işık listeyle birlikte yukarı kayar.
        modifier = Modifier.fillMaxSize().coverGlow(now.song?.coverColor) {
            if (list.firstVisibleItemIndex > 0) null else -list.firstVisibleItemScrollOffset.toFloat()
        },
        contentPadding = PaddingValues(bottom = 28.dp + LocalBottomSpace.current),
    ) {
        item {
            Row(Modifier.statusBarsPadding().padding(16.dp, 14.dp, 6.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(greeting(hour)), Modifier.weight(1f), style = MaterialTheme.typography.headlineLarge)
                IconAction(R.drawable.ic_settings, stringResource(R.string.settings), onSettings)
            }
        }
        now.song?.let { song -> item { ContinueCard(song, now.isPlaying, positionMs, onOpen, onToggle) } }
        if (mixes.isNotEmpty()) {
            item("mixes") {
                ShelfTitle(R.string.for_you)
                MixShelf(mixes, onMix)
            }
        }
        if (shelves.played.isNotEmpty()) {
            item { ShelfTitle(R.string.context_played) }
            tiles(shelves.played.take(6), shelves.played, songs, PlayContext("played"))
        }
        if (fresh.releases.isNotEmpty()) {
            item("fresh") {
                ShelfTitle(R.string.fresh_releases)
                FreshReleases(fresh.releases, viewModel::thumbnail, onChart)
            }
        }
        summary?.let { week ->
            item("summary") {
                Spacer(Modifier.height(26.dp))
                SummaryCard(week, onSummary)
            }
        }
        if (charts.isNotEmpty()) {
            item("charts") {
                ShelfTitle(R.string.charts)
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(charts, key = { it.id }) { chart -> ChartTile(chart, viewModel::thumbnail) { onChart(chart.id) } }
                }
            }
        }
        if (fresh.artists.isNotEmpty()) {
            item("artists") {
                ShelfTitle(R.string.new_artists)
                NewArtists(fresh.artists, viewModel::thumbnail, onChart)
            }
        }
        coverShelf(R.string.context_forgotten, shelves.forgotten, songs, PlayContext("forgotten"))
        if (shelves.played.isEmpty()) {
            // Yeni kurulumda geçmiş yok; ekran boş kalmasın diye son eklenenler büyük açılır.
            coverGrid(R.string.context_recent, shelves.recent, songs, PlayContext("recent"))
        } else {
            coverShelf(R.string.context_recent, shelves.recent, songs, PlayContext("recent"))
        }
        if (shelves.loaded && shelves.recent.isEmpty()) {
            item { Text(stringResource(R.string.home_empty), Modifier.padding(16.dp)) }
        }
    }
}

/** Kaldığın şarkı: kartın zemini kapağın bulanık hali. Karta dokununca oynatıcı açılır, düğme çalar. */
@Composable
private fun ContinueCard(song: PlayableSong, isPlaying: Boolean, positionMs: () -> Long, onOpen: () -> Unit, onToggle: () -> Unit) {
    val base = Color(ReadableColor.background(song.coverColor ?: MaterialTheme.colorScheme.surfaceVariant.toArgb()))
    val background by animateColorAsState(base, Motion.colorFlow(), label = "kart")
    val source = remember { MutableInteractionSource() }
    Box(
        Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .pressScale(source, 0.98f)
            .clip(MaterialTheme.shapes.large)
            .background(background)
            .clickable(source, LocalIndication.current, onClickLabel = stringResource(R.string.open_player), onClick = onOpen),
    ) {
        if (song.coverKey != null) {
            // Zeminin koyuluğunu bozmayacak kadar: yazının okunurluğu renkten gelir.
            AsyncImage(
                LocalCovers.current.small(song.coverKey),
                null,
                Modifier.matchParentSize().blur(40.dp, BlurredEdgeTreatment.Rectangle).alpha(0.22f),
                contentScale = ContentScale.Crop,
            )
            Box(Modifier.matchParentSize().background(background.copy(alpha = 0.35f)))
        }
        // Boşluk = dış köşe (20) - kapağın köşesi (10): iki kenar eş merkezli.
        Column(Modifier.padding(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Cover(song.coverKey, song.coverColor, Modifier.size(112.dp), large = true)
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(if (isPlaying) R.string.now_playing else R.string.continue_listening),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                    )
                    Text(
                        song.title,
                        Modifier.padding(top = 4.dp),
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        song.artist ?: stringResource(R.string.unknown_artist),
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(start = 6.dp, top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val digits = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum", color = Color.White)
                Elapsed(positionMs, digits)
                Box(
                    Modifier.weight(1f).height(4.dp).drawBehind {
                        val fraction = (positionMs().toFloat() / song.durationMs.coerceAtLeast(1)).coerceIn(0f, 1f)
                        val y = size.height / 2
                        drawLine(Color.White.copy(alpha = 0.3f), Offset(0f, y), Offset(size.width, y), size.height, StrokeCap.Round)
                        drawLine(Color.White, Offset(0f, y), Offset(size.width * fraction, y), size.height, StrokeCap.Round)
                    },
                )
                Text(formatTime(song.durationMs), style = digits)
                PlayButton(isPlaying, Color.White, background, 52.dp, onToggle)
            }
        }
    }
}

/** Yalnız saniye değişince yazılır; kartın geri kalanı yeniden kurulmaz. */
@Composable
private fun Elapsed(positionMs: () -> Long, style: TextStyle) {
    val position by rememberUpdatedState(positionMs)
    val seconds by remember { derivedStateOf { position() / 1000 } }
    Text(formatTime(seconds * 1000), style = style)
}

/** İki sütun kısa yol; her biri kendi kapağının renginde. */
private fun LazyListScope.tiles(shown: List<SongListItem>, all: List<SongListItem>, songs: SongActions, from: PlayContext) {
    items(shown.chunked(2), key = { row -> "t${row.first().id}" }) { row ->
        Row(Modifier.padding(horizontal = 16.dp, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            row.forEach { song -> Tile(song, song.id == songs.currentId, Modifier.weight(1f), { songs.openMenu(song, null) }) { songs.play(all, song, from) } }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun Tile(song: SongListItem, isCurrent: Boolean, modifier: Modifier, onMenu: () -> Unit, onPlay: () -> Unit) {
    val surface = MaterialTheme.colorScheme.surfaceVariant
    val color = song.coverColor?.let { Color(ReadableColor.background(ReadableColor.mix(surface.toArgb(), it, 0.45))) } ?: surface
    val source = remember { MutableInteractionSource() }
    Row(
        modifier
            .pressScale(source)
            .clip(MaterialTheme.shapes.small)
            .background(color)
            .songClicks(source, onMenu, onPlay)
            .heightIn(min = 60.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(song.coverKey, song.coverColor, Modifier.size(60.dp), shape = RectangleShape)
        Text(
            song.title,
            Modifier.weight(1f).padding(horizontal = 10.dp),
            style = if (isCurrent) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodyMedium,
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun LazyListScope.coverShelf(title: Int, list: List<SongListItem>, songs: SongActions, from: PlayContext) {
    if (list.isEmpty()) return
    item { ShelfTitle(title) }
    item {
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            items(list, key = { it.id }) { song -> CoverCard(song, Modifier.width(148.dp), { songs.openMenu(song, null) }) { songs.play(list, song, from) } }
        }
    }
}

private fun LazyListScope.coverGrid(title: Int, list: List<SongListItem>, songs: SongActions, from: PlayContext) {
    if (list.isEmpty()) return
    item { ShelfTitle(title) }
    items(list.chunked(2), key = { row -> "g${row.first().id}" }) { row ->
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            row.forEach { song -> CoverCard(song, Modifier.weight(1f), { songs.openMenu(song, null) }) { songs.play(list, song, from) } }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun CoverCard(song: SongListItem, modifier: Modifier, onMenu: () -> Unit, onPlay: () -> Unit) {
    // Altı köşeli: yuvarlak köşe sanatçı adının ilk harfini kesiyordu.
    val touch = MaterialTheme.shapes.medium.copy(bottomStart = CornerSize(0.dp), bottomEnd = CornerSize(0.dp))
    val source = remember { MutableInteractionSource() }
    Column(modifier.pressScale(source).clip(touch).songClicks(source, onMenu, onPlay)) {
        Cover(song.coverKey, song.coverColor, Modifier.fillMaxWidth().aspectRatio(1f), large = true, shape = MaterialTheme.shapes.medium)
        Text(
            song.title,
            Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            song.artist ?: stringResource(R.string.unknown_artist),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ShelfTitle(title: Int) =
    Text(stringResource(title), Modifier.padding(16.dp, 26.dp, 16.dp, 10.dp), style = MaterialTheme.typography.titleMedium.copy(fontSize = 20.sp))

/** Dokununca çalar, basılı tutunca şarkı panelini açar. */
@Composable
private fun Modifier.songClicks(source: MutableInteractionSource, onMenu: () -> Unit, onPlay: () -> Unit): Modifier {
    val haptics = rememberHaptics()
    return combinedClickable(source, LocalIndication.current, onLongClickLabel = stringResource(R.string.song_menu), onLongClick = { haptics.longPress(); onMenu() }, onClick = onPlay)
}
