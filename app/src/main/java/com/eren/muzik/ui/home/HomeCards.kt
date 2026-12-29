package com.eren.muzik.ui.home

import com.eren.muzik.ui.theme.OnSolid
import com.eren.muzik.ui.theme.Solid
import com.eren.muzik.ui.theme.Ink
import com.eren.muzik.ui.dj.DjTile
import com.eren.muzik.ui.components.snowyCard
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.combinedClickable
import com.eren.muzik.ui.components.cover
import com.eren.muzik.ui.components.ListColors
import com.eren.muzik.ui.components.LiveCover
import com.eren.muzik.ui.components.CoverStyle
import com.eren.muzik.youtube.YouTubeVideo
import com.eren.muzik.stream.toVideo
import com.eren.muzik.data.CatalogTrack
import com.eren.muzik.catalog.Suggestion
import com.eren.muzik.catalog.Discovery
import com.eren.muzik.catalog.FreshRelease
import com.eren.muzik.data.title
import com.eren.muzik.data.about
import androidx.compose.ui.platform.LocalResources
import com.eren.muzik.data.StatsRange
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.produceState
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eren.muzik.R
import com.eren.muzik.data.CatalogList
import com.eren.muzik.data.ListeningSummary
import com.eren.muzik.data.Mix
import com.eren.muzik.data.MixKind
import com.eren.muzik.data.TopItem
import com.eren.muzik.player.PlayContext
import com.eren.muzik.ui.SongActions
import com.eren.muzik.ui.chart.RemoteImage
import com.eren.muzik.ui.collection.durationText
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.components.ListHero
import com.eren.muzik.ui.components.ListTheme
import com.eren.muzik.ui.components.LocalBottomSpace
import com.eren.muzik.ui.components.LocalCovers
import com.eren.muzik.ui.components.RoundAction
import com.eren.muzik.ui.components.SongRow
import com.eren.muzik.ui.components.onMesh
import com.eren.muzik.ui.components.pressScale
import com.eren.muzik.ui.components.rememberListColors
import com.eren.muzik.ui.motion.Motion
import java.io.File
import java.time.format.TextStyle
import java.util.Locale

private val TURKISH = Locale.forLanguageTag("tr")

@Composable
fun Mix.title(): String = title(LocalResources.current)

@Composable
private fun Mix.about(): String = about(LocalResources.current)

/** Sana özel karışımlar: her birinin kendi hareketli kapağı var. [onDj] verilirse rafın başında DJ durur. */
@Composable
fun MixShelf(mixes: List<Mix>, onOpen: (String) -> Unit, onDj: (() -> Unit)? = null) = LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
    if (onDj != null) item("dj") { DjTile(onDj) }
    items(mixes, key = { it.id }) { mix ->
        val face = remember(mix) { mix.songs.takeIf { mix.kind == MixKind.ARTIST }?.firstOrNull { it.artist == mix.name && it.coverKey != null } }
        LiveCard(
            mix.title(), if (mix.kind == MixKind.ARTIST) pluralStringResource(R.plurals.song_count, mix.songs.size, mix.songs.size) else mix.about(), mix.kind.cover, mixColors(mix),
            face?.let { song -> { place -> Cover(song.coverKey, song.coverColor, place, shape = CircleShape) } }, own = true,
        ) { onOpen(mix.id) }
    }
}

/** Sanatçı karışımı onun kapaklarının renklerinde akar, ötekilerin renkleri kendinindir. */
@Composable
private fun mixColors(mix: Mix?): List<Color> {
    if (mix == null || mix.kind != MixKind.ARTIST) return (mix?.kind?.cover ?: CoverStyle.ARTIST).colors
    val covers = LocalCovers.current
    val list = rememberListColors(remember(mix) { mix.songs.filter { it.artist == mix.name }.mapNotNull { it.coverKey }.distinct().take(1).map(covers.small) })
    return remember(list) { listOf(list.ground, list.mesh[0], list.mesh[1], list.mesh[2]) }
}

@Composable
private fun LiveCard(name: String, about: String, style: CoverStyle, colors: List<Color>, picture: (@Composable (Modifier) -> Unit)?, /** "Sana özel" rafında: düz görünüşte yalnız onlar hareket eder. */ own: Boolean = false, onOpen: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Column(Modifier.width(212.dp).pressScale(source).clickable(source, null, role = Role.Button, onClick = onOpen), Arrangement.spacedBy(9.dp)) {
        LiveCover(name, style, Modifier.fillMaxWidth().snowyCard(name, 26.dp, 9.dp).aspectRatio(1f), colors, alive = own, picture = picture)
        Text(about, Modifier.padding(horizontal = 2.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** İnternetten gelen karışımlar; [MixShelf] ile aynı kart. Şarkılar kitaplıkta yoktur, çalınca bulunur. */
@Composable
fun DiscoveryShelf(discoveries: List<Discovery>, load: suspend (String) -> File?, onOpen: (String) -> Unit) = LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
    items(discoveries, key = { it.id }) { item ->
        val artist = item.artist
        if (artist == null) {
            LiveCard(
                stringResource(if (item.news) R.string.news_mix_title else R.string.discovery), stringResource(if (item.news) R.string.news_mix_about else R.string.discovery_about),
                if (item.news) CoverStyle.GLASS else CoverStyle.CONTOUR, (if (item.news) CoverStyle.GLASS else CoverStyle.CONTOUR).colors, null,
            ) { onOpen(item.id) }
        } else {
            val files by produceState(emptyList<File>(), item) { value = item.covers.take(1).mapNotNull { load(it) } }
            val list = rememberListColors(files)
            val url = item.covers.firstOrNull()
            LiveCard(
                stringResource(R.string.artist_radio, artist), stringResource(R.string.artist_radio_about), CoverStyle.ARTIST, remember(list) { listOf(list.ground, list.mesh[0], list.mesh[1], list.mesh[2]) },
                { place -> RemoteImage(url, load, place) },
            ) { onOpen(item.id) }
        }
    }
}

/** Günün önerileri: dörderli sütunlar yana kayar. Dokunulan şarkı çalar, arkası öteki önerilerle sürer. */
@Composable
fun PicksShelf(picks: List<Suggestion>, load: suspend (String) -> File?, onPlay: (List<YouTubeVideo>, YouTubeVideo) -> Unit, onMore: (YouTubeVideo) -> Unit) = Column {
    val videos = remember(picks) { picks.map { it.track.toVideo() } }
    Row(Modifier.padding(16.dp, 26.dp, 16.dp, 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Text(stringResource(R.string.picks), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium.copy(fontSize = 20.sp))
            Text(stringResource(R.string.picks_about), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        IconAction(R.drawable.ic_play, stringResource(R.string.picks_play), { onPlay(videos, videos.first()) }, Modifier.background(Solid, CircleShape), size = 48.dp, iconSize = 20.dp, tint = OnSolid)
    }
    BoxWithConstraints {
        // Bir sonraki sütunun ucu görünür: yana kaydığı belli olsun.
        val wide = minOf(maxWidth - 52.dp, 420.dp)
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(picks.indices.chunked(4), key = { it.first() }) { column ->
                Column(Modifier.width(wide), Arrangement.spacedBy(4.dp)) {
                    column.forEach { i -> PickRow(picks[i], load, { onMore(videos[i]) }) { onPlay(videos, videos[i]) } }
                }
            }
        }
    }
}

@Composable
private fun PickRow(pick: Suggestion, load: suspend (String) -> File?, onMore: () -> Unit, onPlay: () -> Unit) = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClick = onPlay).padding(start = 6.dp, top = 6.dp, bottom = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    RemoteImage(pick.track.coverUrl, load, Modifier.size(56.dp).snowyCard(pick.track.title, 10.dp, 4.dp).clip(RoundedCornerShape(10.dp)))
    Column(Modifier.weight(1f)) {
        Text(pick.track.title, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(pick.track.artist, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(stringResource(R.string.picks_because, pick.because), color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f), style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    IconAction(R.drawable.ic_more, stringResource(R.string.song_menu), onMore, tint = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** "… dinlediğin için": onu dinleyenlerin de dinlediği başka sanatçılardan birer şarkı. */
@Composable
fun NearShelf(artist: String, tracks: List<CatalogTrack>, load: suspend (String) -> File?, onPlay: (List<YouTubeVideo>, YouTubeVideo) -> Unit, onMore: (YouTubeVideo) -> Unit) = Column {
    val videos = remember(tracks) { tracks.map { it.toVideo() } }
    Text(stringResource(R.string.picks_because, artist), Modifier.padding(16.dp, 26.dp, 16.dp, 10.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium.copy(fontSize = 20.sp))
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        items(tracks.size, key = { tracks[it].key }) { i ->
            val source = remember { MutableInteractionSource() }
            Column(Modifier.width(148.dp).pressScale(source).combinedClickable(source, null, role = Role.Button, onLongClickLabel = stringResource(R.string.song_menu), onLongClick = { onMore(videos[i]) }) { onPlay(videos, videos[i]) }) {
                RemoteImage(tracks[i].coverUrl, load, Modifier.size(148.dp).clip(MaterialTheme.shapes.medium))
                Text(tracks[i].title, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(tracks[i].artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Haftanın özeti: dakika, gün çubukları, üst üste gün sayısı. Dokununca ayrıntısı açılır. */
@Composable
fun SummaryCard(summary: ListeningSummary, onOpen: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(28.dp)
    Column(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth().pressScale(source, 0.98f).snowyCard("özet", 28.dp, 9.dp).clip(shape).background(Ink.copy(alpha = 0.06f)).border(1.dp, Ink.copy(alpha = 0.09f), shape)
            .clickable(source, null, role = Role.Button, onClick = onOpen).padding(20.dp),
        Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.week_title), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                Text(durationText(summary.minutes * 60_000L), style = MaterialTheme.typography.headlineLarge)
            }
            if (summary.streak >= 2) {
                Text(
                    stringResource(R.string.streak, summary.streak),
                    Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f), CircleShape).padding(14.dp, 8.dp),
                    color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge,
                )
            }
        }
        DayBars(summary, 72)
        summary.artists.firstOrNull()?.let {
            Text(stringResource(R.string.week_top, it.name), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Yedi günün çubukları; açılınca alttan büyür. Bugün vurgulu. */
private val StatsRange.label get() = when (this) { StatsRange.WEEK -> R.string.stats_week; StatsRange.MONTH -> R.string.stats_month; StatsRange.YEAR -> R.string.stats_year }
private val StatsRange.title get() = when (this) { StatsRange.WEEK -> R.string.week_title; StatsRange.MONTH -> R.string.stats_month_title; StatsRange.YEAR -> R.string.stats_year_title }
private val StatsRange.more get() = when (this) { StatsRange.WEEK -> R.string.week_more; StatsRange.MONTH -> R.string.stats_month_more; StatsRange.YEAR -> R.string.stats_year_more }
private val StatsRange.less get() = when (this) { StatsRange.WEEK -> R.string.week_less; StatsRange.MONTH -> R.string.stats_month_less; StatsRange.YEAR -> R.string.stats_year_less }

@Composable
private fun DayBars(summary: ListeningSummary, height: Int) {
    val grow = remember { Animatable(0f) }
    LaunchedEffect(Unit) { grow.animateTo(1f, Motion.slowSpatial()) }
    val most = summary.days.maxOf { it.second }.coerceAtLeast(1)
    val accent = MaterialTheme.colorScheme.primary
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(if (summary.range == StatsRange.MONTH) 3.dp else if (summary.range == StatsRange.YEAR) 7.dp else 10.dp)) {
        summary.days.forEachIndexed { i, (day, minutes) ->
            val today = i == summary.days.lastIndex
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    Modifier.fillMaxWidth().height(height.dp).drawBehind {
                        val bar = (size.height * minutes / most * grow.value).coerceAtLeast(6.dp.toPx())
                        drawRoundRect(if (today) accent else Ink.copy(alpha = if (minutes == 0) 0.12f else 0.34f), Offset(0f, size.height - bar), Size(size.width, bar), CornerRadius(8.dp.toPx().coerceAtMost(minOf(bar, size.width) / 2)))
                    },
                )
                Text(
                    when (summary.range) {
                        StatsRange.WEEK -> day.dayOfWeek.getDisplayName(TextStyle.SHORT, TURKISH)
                        // Otuz sayı sığmaz; bugünden geriye haftada bir.
                        StatsRange.MONTH -> if ((summary.days.lastIndex - i) % 7 == 0) day.dayOfMonth.toString() else ""
                        StatsRange.YEAR -> day.month.getDisplayName(TextStyle.SHORT, TURKISH)
                    },
                    Modifier.wrapContentWidth(unbounded = true), maxLines = 1, style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, fontWeight = if (today) FontWeight.Bold else FontWeight.Medium),
                    color = if (today) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun FreshReleases(releases: List<FreshRelease>, load: suspend (String) -> File?, onOpen: (String) -> Unit) =
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        items(releases, key = { it.release.id }) { (artist, release) ->
            val source = remember { MutableInteractionSource() }
            Column(Modifier.width(148.dp).pressScale(source).clickable(source, null, role = Role.Button) { onOpen(release.id) }) {
                RemoteImage(release.coverUrl, load, Modifier.size(148.dp).clip(MaterialTheme.shapes.medium))
                Text(release.title, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }

@Composable
fun NewArtists(artists: List<CatalogList>, load: suspend (String) -> File?, onOpen: (String) -> Unit) =
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        items(artists, key = { it.id }) { artist ->
            val source = remember { MutableInteractionSource() }
            Column(
                Modifier.width(104.dp).pressScale(source, 0.94f).clickable(source, null, role = Role.Button) { onOpen(artist.id) }, Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally,
            ) {
                RemoteImage(artist.coverUrl, load, Modifier.size(104.dp).clip(CircleShape))
                Text(artist.title, style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp), maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            }
        }
    }

/** Karışımın sayfası. [onKeep] çalma listesi olarak saklar. */
@Composable
fun MixScreen(id: String, viewModel: HomeViewModel, songs: SongActions, onBack: () -> Unit, onKeep: (String, List<Long>) -> Unit) {
    val mixes by viewModel.mixes.collectAsStateWithLifecycle()
    val mix = mixes.find { it.id == id }
    val style = mix?.kind?.cover ?: CoverStyle.ARTIST
    val own = mixColors(mix)
    val colors = remember(own) { if (style == CoverStyle.ARTIST) ListColors(listOf(own[1], own[2], own[3], own[0]), own[0]) else style.listColors() }
    val list = mix?.songs.orEmpty()
    val title = mix?.title().orEmpty()
    ListTheme(colors) {
        LazyColumn(Modifier.fillMaxSize().background(colors.ground), contentPadding = PaddingValues(bottom = 28.dp + LocalBottomSpace.current)) {
            item("header") {
                val from = PlayContext("mix", id)
                ListHero(
                    title,
                    line = pluralStringResource(R.plurals.song_count, list.size, list.size) + " · " + durationText(list.sumOf { it.durationMs }),
                    detail = mix?.about(), colors, list.isNotEmpty(), onBack,
                    onPlay = { songs.playInOrder(list, from) }, onShuffle = { songs.shuffle(list, from) }, cover = style, coverColors = own,
                    extra = { RoundAction(R.drawable.ic_playlist_add, stringResource(R.string.mix_keep), list.isNotEmpty()) { onKeep(title, list.map { it.id }) } },
                ) {}
            }
            items(list, key = { it.id }) { song -> SongRow(song, songs, { songs.play(list, song, PlayContext("mix", id)) }) }
        }
    }
}

/** Haftanın ayrıntısı: çubuklar, geçen haftayla fark, en çok dinlenen sanatçı ve şarkılar. */
@Composable
fun SummaryScreen(viewModel: HomeViewModel, onBack: () -> Unit) {
    var range by rememberSaveable { mutableStateOf(StatsRange.WEEK) }
    // Yenisi hesaplanana dek eskisi durur; sayfa boşalmaz.
    var summary by remember { mutableStateOf(viewModel.summary.value) }
    LaunchedEffect(range) { viewModel.stats(range).collect { summary = it } }
    val covers = LocalCovers.current
    val key = summary?.songs?.firstNotNullOfOrNull { it.coverKey }
    val colors = rememberListColors(remember(key) { listOfNotNull(key?.let(covers.small)) })
    ListTheme(colors) {
        LazyColumn(
            Modifier.fillMaxSize().background(Brush.verticalGradient(0f to colors.mesh[0].copy(alpha = 0.5f), 0.45f to colors.ground, 1f to colors.ground)).background(colors.ground.copy(alpha = 0.35f)),
            contentPadding = PaddingValues(top = 104.dp, bottom = 28.dp + LocalBottomSpace.current),
        ) {
            val week = summary ?: return@LazyColumn
            item("range") {
                Row(Modifier.padding(20.dp, 4.dp).selectableGroup(), Arrangement.spacedBy(8.dp)) {
                    StatsRange.entries.forEach { option ->
                        Box(
                            Modifier.clip(CircleShape).background(if (option == range) Solid else Ink.copy(alpha = 0.12f)).selectable(option == range, role = Role.RadioButton) { range = option }
                                .heightIn(min = 48.dp).padding(horizontal = 20.dp),
                            Alignment.Center,
                        ) { Text(stringResource(option.label), style = MaterialTheme.typography.labelLarge, color = if (option == range) OnSolid else Ink) }
                    }
                }
            }
            item("total") {
                Column(Modifier.padding(20.dp, 18.dp), Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(week.range.title), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(durationText(week.minutes * 60_000L), style = MaterialTheme.typography.headlineLarge.copy(fontSize = 48.sp, lineHeight = 52.sp, fontWeight = FontWeight.ExtraBold))
                    val change = week.minutes - week.before
                    if (week.before > 0 && change != 0) {
                        Text(stringResource(if (change > 0) week.range.more else week.range.less, durationText(kotlin.math.abs(change) * 60_000L)), style = MaterialTheme.typography.bodyLarge)
                    }
                    if (week.streak >= 2) Text(stringResource(R.string.streak_long, week.streak), style = MaterialTheme.typography.bodyLarge)
                    if (week.plays > 0) Text(stringResource(R.string.stats_plays, week.plays, week.different), style = MaterialTheme.typography.bodyLarge)
                    week.hour?.let { Text(stringResource(R.string.stats_hour, it, (it + 1) % 24), style = MaterialTheme.typography.bodyLarge) }
                }
                Box(Modifier.padding(20.dp, 0.dp, 20.dp, 10.dp)) { DayBars(week, 120) }
            }
            top(R.string.week_artists, week.artists, round = true)
            top(R.string.week_songs, week.songs, round = false)
        }
        IconAction(R.drawable.ic_back, stringResource(R.string.back), onBack, Modifier.padding(12.dp, 42.dp).onMesh(), tint = Ink)
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.top(title: Int, list: List<TopItem>, round: Boolean) {
    if (list.isEmpty()) return
    item("t$title") { Text(stringResource(title), Modifier.padding(20.dp, 26.dp, 20.dp, 8.dp), style = MaterialTheme.typography.titleMedium.copy(fontSize = 21.sp)) }
    items(list, key = { "$title${it.name}${it.detail}" }) { entry ->
        // Satırın zemini, birinciye göre payı kadar dolar.
        val part = entry.minutes.toFloat() / list.first().minutes.coerceAtLeast(1)
        Row(
            Modifier.padding(16.dp, 4.dp).fillMaxWidth().height(64.dp).clip(RoundedCornerShape(20.dp)).background(Ink.copy(alpha = 0.05f))
                .drawBehind { drawRect(Ink.copy(alpha = 0.09f), size = Size(size.width * part, size.height)) }.padding(10.dp),
            Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
        ) {
            Cover(entry.coverKey, entry.coverColor, Modifier.fillMaxHeight().width(44.dp), shape = if (round) CircleShape else RoundedCornerShape(10.dp), crop = true)
            Column(Modifier.weight(1f)) {
                Text(entry.name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (entry.detail != null) Text(entry.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(durationText(entry.minutes * 60_000L), Modifier.padding(end = 6.dp), style = MaterialTheme.typography.labelLarge)
        }
    }
}
