package com.eren.muzik.ui.home

import com.eren.muzik.ui.map.MapCard
import com.eren.muzik.ui.tablet.hasCorner
import com.eren.muzik.ui.tablet.LocalTabletShape
import com.eren.muzik.ui.components.WinterItem
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import com.eren.muzik.ui.components.SongSheet
import com.eren.muzik.data.Gift
import com.eren.muzik.ui.components.snowyCard
import com.eren.muzik.ui.components.ChristmasTree
import com.eren.muzik.ui.components.LocalSnow
import com.eren.muzik.youtube.YouTubeVideo
import com.eren.muzik.ui.radio.PastMixes
import androidx.compose.runtime.State
import com.eren.muzik.ui.radio.RadioShelf
import com.eren.muzik.ui.components.rememberBackdrop
import com.eren.muzik.ui.components.feeds
import androidx.compose.ui.graphics.graphicsLayer
import com.eren.muzik.ui.components.hazeBar
import androidx.compose.animation.core.animateFloatAsState
import com.eren.muzik.ui.dj.DjCard
import com.eren.muzik.ui.components.EmptyState
import com.eren.muzik.ui.update.UpdateCard
import com.eren.muzik.data.RecentItem
import com.eren.muzik.data.RecentAlbum
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.combinedClickable
import com.eren.muzik.ui.gesture.rememberHaptics
import com.eren.muzik.ui.components.LocalBottomSpace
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.eren.muzik.R
import com.eren.muzik.ui.chart.ChartTile
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.data.SongListItem
import com.eren.muzik.player.PlayContext
import com.eren.muzik.ui.SongActions
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.components.coverGlow
import com.eren.muzik.ui.components.pressScale
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.theme.ReadableColor

/** Rengi çalan şarkının kapağı verir. Bölümler mimari bölüm 7'dekiler. */
@Composable
fun HomeScreen(
    /** Zemindeki ışığın renkleri. */
    glow: List<State<Color>>,
    songs: SongActions,
    onSettings: () -> Unit,
    onChart: (String) -> Unit,
    onMix: (String) -> Unit,
    onSummary: () -> Unit,
    onDj: () -> Unit,
    onMap: () -> Unit,
    onRadio: () -> Unit,
    onAlbum: (Long) -> Unit,
    /** Önerilen şarkılar kitaplıkta yoktur; çalınca bulunur. */
    onOnline: (List<YouTubeVideo>, YouTubeVideo) -> Unit,
    onOnlineMore: (YouTubeVideo) -> Unit,
    viewModel: HomeViewModel,
    /** Yılbaşı zamanı: arkada ağaç durur. */
    festive: Boolean = false,
) {
    val summary by viewModel.summary.collectAsStateWithLifecycle()
    val mixes by viewModel.mixes.collectAsStateWithLifecycle()
    val fresh by viewModel.fresh.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.findFresh() }
    LaunchedEffect(Unit) { viewModel.findSuggestions() }
    val suggestions by viewModel.suggestions.collectAsStateWithLifecycle()
    val shelves by viewModel.shelves.collectAsStateWithLifecycle()
    val charts by viewModel.charts.collectAsStateWithLifecycle()
    val hour = remember { viewModel.hour() }
    val list = rememberLazyListState()
    val past by remember { derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 130 } }
    val under = rememberBackdrop()
    val veil by animateFloatAsState(if (past) 1f else 0f, Motion.defaultEffects(), label = "üst başlık")
    val snow = LocalSnow.current
    val day = remember(hour) { java.time.LocalDate.now() }
    val gift by viewModel.gift.collectAsStateWithLifecycle()
    var opened by remember { mutableStateOf<Gift?>(null) }
    opened?.let { one ->
        SongSheet({ opened = null }) { GiftCard(one) { opened = null; songs.play(listOf(one.song) + shelves.forgotten.filter { it.id != one.song.id }, one.song, PlayContext("forgotten")) } }
    }
    Box(Modifier.fillMaxSize()) {
    Box(Modifier.fillMaxSize().feeds(under)) {
    // Işık listeyle birlikte yukarı kayar.
    Spacer(Modifier.fillMaxSize().coverGlow(glow, MaterialTheme.colorScheme.background) { if (list.firstVisibleItemIndex > 0) null else -list.firstVisibleItemScrollOffset.toFloat() })
    // Yılbaşı ağacı kartların arkasında durur; listeden biraz yavaş kayar ki uzakta olduğu anlaşılsın.
    if (snow != null && snow.shows(WinterItem.TREE)) {
        val away by remember { derivedStateOf { list.firstVisibleItemIndex > 1 } }
        if (!away) ChristmasTree(snow, Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(end = 2.dp).size(224.dp, 280.dp)) { if (list.firstVisibleItemIndex > 0) -2_000f else -list.firstVisibleItemScrollOffset * 0.86f }
    }
    LazyColumn(
        state = list,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 28.dp + LocalBottomSpace.current),
    ) {
        item {
            Row(Modifier.statusBarsPadding().padding(16.dp, 14.dp, 6.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(if (festive) newYear(day, hour) ?: greeting(hour) else greeting(hour)), Modifier.weight(1f), style = MaterialTheme.typography.headlineLarge)
                if (!LocalTabletShape.current.hasCorner) IconAction(R.drawable.ic_settings, stringResource(R.string.settings), onSettings)
            }
            // Ağacın solunda geri sayım ve hediye.
            if (snow != null && FESTIVE.any(snow::shows)) FestiveHeader(gift.takeIf { snow.shows(WinterItem.GIFT) }, snow.shows(WinterItem.COUNTDOWN)) { opened = it; viewModel.openGift(it) }
        }
        item("update") { UpdateCard() }
        // Kullanıcının istediği sıra: önce ona seçilenler, mix yapmak aşağıda.
        val (library, yours) = mixes.partition { it.kind.fromLibrary }
        if (yours.isNotEmpty()) {
            item("mixes") {
                ShelfTitle(R.string.for_you)
                MixShelf(yours, onMix)
            }
        }
        if (suggestions.picks.isNotEmpty()) {
            item("picks") { PicksShelf(suggestions.picks, viewModel::thumbnail, onOnline, onOnlineMore) }
        }
        item("dj") {
            if (yours.isNotEmpty() || suggestions.picks.isNotEmpty()) Spacer(Modifier.height(14.dp))
            DjCard(onDj)
        }
        if (shelves.recent.isNotEmpty()) item("map") { MapCard(onMap) }
        if (fresh.discoveries.isNotEmpty()) {
            item("discoveries") {
                ShelfTitle(R.string.discover_new)
                DiscoveryShelf(fresh.discoveries, viewModel::thumbnail, onChart)
            }
        }
        if (shelves.played.isNotEmpty()) {
            item { ShelfTitle(R.string.context_played) }
            tiles(shelves.played.take(6), shelves.played, songs, PlayContext("played"))
        }
        suggestions.near.forEachIndexed { i, (artist, tracks) ->
            item("near$i") { NearShelf(artist, tracks, viewModel::thumbnail, onOnline, onOnlineMore) }
        }
        if (fresh.following.isNotEmpty()) {
            item("following") {
                ShelfTitle(R.string.following_shelf)
                NewArtists(fresh.following, viewModel::thumbnail, onChart)
            }
        }
        if (fresh.releases.isNotEmpty()) {
            item("fresh") {
                ShelfTitle(R.string.fresh_releases)
                FreshReleases(fresh.releases, viewModel::thumbnail, onChart)
            }
        }
        item("radio") {
            ShelfTitle(R.string.radio_title)
            RadioShelf(onRadio)
            PastMixes({ ShelfTitle(it) })
        }
        if (library.isNotEmpty()) {
            item("library mixes") {
                ShelfTitle(R.string.from_library)
                MixShelf(library, onMix)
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
        recentShelf(shelves.recent, wide = shelves.played.isEmpty(), songs, onAlbum)
        if (shelves.loaded && shelves.recent.isEmpty()) {
            item { EmptyState(R.drawable.ic_note, stringResource(R.string.home_empty)) }
        }
    }
    }
        // Kaydırınca başlık küçülüp burada durur, altından geçen kapaklar yukarı doğru erir.
        if (veil > 0f) Row(Modifier.fillMaxWidth().hazeBar(MaterialTheme.colorScheme.background, under) { veil }.statusBarsPadding().padding(16.dp, 2.dp, 6.dp, 2.dp).graphicsLayer { alpha = veil }, verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(greeting(hour)), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            if (!LocalTabletShape.current.hasCorner) IconAction(R.drawable.ic_settings, stringResource(R.string.settings), onSettings)
        }
    }
}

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
            .snowyCard(song.title, 10.dp, 5.dp)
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

/** Son eklenenler: birden çok şarkısı inen albüm albüm olarak durur, tek şarkı şarkı olarak. [wide]: iki sütun, büyük. */
private fun LazyListScope.recentShelf(list: List<RecentItem>, wide: Boolean, songs: SongActions, onAlbum: (Long) -> Unit) {
    if (list.isEmpty()) return
    val singles = list.mapNotNull { (it as? RecentItem.Song)?.song }
    val card = @Composable { item: RecentItem, modifier: Modifier ->
        when (item) {
            is RecentItem.Album -> AlbumCard(item.album, modifier) { onAlbum(item.album.id) }
            is RecentItem.Song -> CoverCard(item.song, modifier, { songs.openMenu(item.song, null) }) { songs.play(singles, item.song, PlayContext("recent")) }
        }
    }
    fun key(item: RecentItem) = when (item) {
        is RecentItem.Album -> "a${item.album.id}"
        is RecentItem.Song -> "s${item.song.id}"
    }
    item("recent title") { ShelfTitle(R.string.context_recent) }
    if (!wide) {
        item("recent") {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                items(list, key = ::key) { card(it, Modifier.width(148.dp)) }
            }
        }
    } else items(list.chunked(2), key = { row -> "g" + key(row.first()) }) { row ->
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            row.forEach { card(it, Modifier.weight(1f)) }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

/** Arkasından ikinci bir plak görünen kapak: tek şarkı değil, albüm. */
@Composable
private fun AlbumCard(album: RecentAlbum, modifier: Modifier, onOpen: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val behind = Color(ReadableColor.background(album.coverColor ?: MaterialTheme.colorScheme.surfaceVariant.toArgb()))
    Column(modifier.pressScale(source).clickable(source, null, role = Role.Button, onClick = onOpen)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
            Box(Modifier.fillMaxSize().padding(start = 12.dp, end = 12.dp, bottom = 12.dp).background(behind, MaterialTheme.shapes.medium))
            Cover(album.coverKey, album.coverColor, Modifier.fillMaxSize().padding(top = 7.dp).snowyCard(album.title, 14.dp, 6.dp), large = true, shape = MaterialTheme.shapes.medium)
        }
        Text(album.title, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            listOfNotNull(album.artist, pluralStringResource(R.plurals.song_count, album.count, album.count)).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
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

/** Selamın altında yer isteyenler; ağaç da oradadır. */
private val FESTIVE = listOf(WinterItem.TREE, WinterItem.COUNTDOWN, WinterItem.GIFT)
