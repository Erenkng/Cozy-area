package com.eren.muzik.pc.ui

import com.eren.muzik.catalog.DeezerCatalog
import com.eren.muzik.data.MixKind
import com.eren.muzik.ui.components.cover
import com.eren.muzik.ui.components.LiveCover
import com.eren.muzik.ui.components.CoverStyle
import androidx.compose.ui.unit.em
import com.eren.muzik.ui.player.rememberLife
import com.eren.muzik.ui.player.rememberCoverClock
import com.eren.muzik.ui.player.livingCover
import com.eren.muzik.ui.motion.Motion
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.widthIn
import androidx.compose.animation.Crossfade
import android.content.res.Resources
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eren.muzik.R
import com.eren.muzik.catalog.FreshShelves
import com.eren.muzik.core.TextKey
import com.eren.muzik.data.ArtistShelf
import com.eren.muzik.data.CatalogList
import com.eren.muzik.data.CollectionRow
import com.eren.muzik.data.CollectionType
import com.eren.muzik.data.DailyMixes
import com.eren.muzik.data.Mix
import com.eren.muzik.data.RecentItem
import com.eren.muzik.data.SmartList
import com.eren.muzik.data.SongListItem
import com.eren.muzik.data.SongSort
import com.eren.muzik.data.about
import com.eren.muzik.data.db.FollowedArtistEntity
import com.eren.muzik.data.title
import com.eren.muzik.pc.PcContainer
import com.eren.muzik.player.PlayContext
import com.eren.muzik.stream.SearchException
import com.eren.muzik.stream.toVideo
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.components.ListColors
import com.eren.muzik.ui.components.ListTheme
import com.eren.muzik.ui.components.LocalCovers
import com.eren.muzik.ui.components.WaitingRing
import com.eren.muzik.ui.components.cardShade
import com.eren.muzik.ui.components.listMesh
import com.eren.muzik.ui.components.rememberListColors
import com.eren.muzik.youtube.YouTubeVideo
import java.io.File
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private val Bottom = HazeHeight + 6.dp
private val resources = Resources()

/** Günün karışımları; gün içinde değişmez. */
fun PcContainer.mixes(): Flow<List<Mix>> = library.songs("").distinctUntilChangedBy { it.size }
    .map { DailyMixes.of(it, queueRepo.plays().first(), clock.wallMs(), ZoneId.systemDefault(), library.years(), library.moods()) }.flowOn(Dispatchers.Default)

private fun greeting(): Int = when (Instant.now().atZone(ZoneId.systemDefault()).hour) {
    in 5..10 -> R.string.good_morning
    in 11..17 -> R.string.good_day
    in 18..22 -> R.string.good_evening
    else -> R.string.good_night
}

/** Açılıştaki film sayfası gibi: kapak bütün pencereyi kaplar, raflar üstünden akar. */
@Composable
fun HomePage() {
    val shell = LocalShell.current
    val app = shell.app
    val covers = LocalCovers.current
    val played by remember { app.library.recentlyPlayed() }.collectAsState(emptyList())
    val recent by remember { app.library.recentlyAdded() }.collectAsState(emptyList())
    val songs by remember { app.library.songs("") }.collectAsState(null)
    val mixes by remember { app.mixes() }.collectAsState(emptyList())
    val fresh by app.fresh.fresh.collectAsState()
    val online by app.online.collectAsState()
    val charts by produceState(emptyList<CatalogList>(), online) { value = app.catalog.lists(online = false); if (online) value = app.catalog.lists(online = true).ifEmpty { value } }
    LaunchedEffect(online) { if (online) app.fresh.find() }
    LaunchedEffect(online) { if (online) app.suggester.find() }
    val suggestions by app.suggester.found.collectAsState()
    // Afiş: günün karışımı, yoksa son dinlenen. Üstüne gelinen karışım afişe geçer.
    var pointed by remember { mutableStateOf<Mix?>(null) }
    val mix = pointed ?: mixes.firstOrNull()
    val face = mix?.songs?.firstOrNull { it.coverKey != null } ?: played.firstOrNull { it.coverKey != null } ?: songs?.firstOrNull { it.coverKey != null }
    val colors = rememberListColors(remember(face?.coverKey) { listOfNotNull(face?.coverKey?.let(covers.small)) })
    val state = rememberLazyListState()
    val clock = rememberCoverClock(state.firstVisibleItemIndex == 0)
    val life = rememberLife(true)
    ListTheme(colors) {
        Box(Modifier.fillMaxSize().background(colors.ground)) {
            Crossfade(face?.coverKey, Modifier.fillMaxWidth().height(620.dp).graphicsLayer { translationY = -minOf(if (state.firstVisibleItemIndex == 0) state.firstVisibleItemScrollOffset.toFloat() else size.height, size.height) * 0.35f }, Motion.songIn(), label = "afiş") { key ->
                if (key != null) Cover(key, null, Modifier.fillMaxSize().livingCover(clock, life), large = true, shape = RectangleShape, crop = true)
            }
            Box(
                Modifier.fillMaxSize().drawBehind {
                    val fall = minOf(620.dp.toPx(), size.height)
                    val gone = if (state.firstVisibleItemIndex == 0) (state.firstVisibleItemScrollOffset / 420.dp.toPx()).coerceIn(0f, 1f) else 1f
                    drawRect(Brush.horizontalGradient(0f to colors.ground.copy(alpha = 0.94f), 0.55f to colors.ground.copy(alpha = 0.45f), 1f to Color.Transparent))
                    drawRect(Brush.verticalGradient(0.25f to Color.Transparent, 1f to colors.ground, endY = fall))
                    drawRect(colors.ground, Offset(0f, fall))
                    drawRect(colors.ground, alpha = gone)
                },
            )
            LazyColumn(Modifier.fillMaxSize(), state, PaddingValues(bottom = Bottom)) {
                item("poster") {
                    Column(Modifier.fillMaxWidth().height(400.dp).padding(horizontal = 34.dp), Arrangement.Bottom) {
                        Text(stringResource(greeting()), color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.titleMedium)
                        Text(
                            mix?.title(resources) ?: face?.title ?: stringResource(R.string.pc_empty_title), Modifier.widthIn(max = 760.dp),
                            style = MaterialTheme.typography.headlineLarge.copy(fontSize = 68.sp, lineHeight = 72.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-1.6).sp), maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                        Text(if (mix != null) mix.about(resources) else if (face != null) face.artist.orEmpty() else stringResource(R.string.pc_empty_text), Modifier.widthIn(max = 620.dp).padding(top = 6.dp), color = Color.White.copy(alpha = 0.88f), style = MaterialTheme.typography.bodyLarge.copy(fontSize = 19.sp, lineHeight = 26.sp))
                        Row(Modifier.padding(top = 20.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                            if (mix != null) {
                                MainButton(stringResource(R.string.play), R.drawable.ic_play) { app.player.playInOrder(mix.songs.map { it.id }, PlayContext("mix", mix.id)) }
                                SideButton(stringResource(R.string.mix_open), R.drawable.ic_list) { shell.open(Place.Mix(mix.id)) }
                            } else if (songs?.isEmpty() == true) ChooseFolder()
                            SideButton(stringResource(R.string.radio_title), R.drawable.ic_smart) { shell.open(Place.Radio) }
                        }
                    }
                }
                item("mixes") {
                    Shelf(stringResource(R.string.for_you), mixes, { it.id }) { one ->
                        Card(one.title(resources), one.about(resources), 188.dp, onPlay = { app.player.playInOrder(one.songs.map { it.id }, PlayContext("mix", one.id)) }, onOpen = { shell.open(Place.Mix(one.id)) }, onHover = { pointed = one }) { place ->
                            MixCover(one, place)
                        }
                    }
                }
                if (suggestions.picks.isNotEmpty()) item("picks") {
                    val videos = remember(suggestions) { suggestions.picks.map { it.track.toVideo() } }
                    Shelf(stringResource(R.string.picks), suggestions.picks.indices.toList(), { suggestions.picks[it].track.key }) { i ->
                        val pick = suggestions.picks[i]
                        Card(pick.track.title, pick.track.artist + " · " + stringResource(R.string.picks_because, pick.because), onOpen = { shell.playOnline(videos, videos[i], null) }) { Remote(pick.track.coverUrl, it) }
                    }
                }
                item("tiles") { Row(Modifier.fillMaxWidth().padding(28.dp, 26.dp, 28.dp, 0.dp).height(150.dp), Arrangement.spacedBy(16.dp)) { DjTile(Modifier.weight(1.5f)); RadioTile(Modifier.weight(1f)) } }
                item("played") {
                    Shelf(stringResource(R.string.context_played), played, { it.id }) { song -> Card(song.title, song.artist, onOpen = { shell.play(played, song, PlayContext("played")) }) { Cover(song.coverKey, song.coverColor, it) } }
                }
                item("recent") {
                    Shelf(stringResource(R.string.context_recent), recent, { item -> when (item) { is RecentItem.Album -> "a${item.album.id}"; is RecentItem.Song -> "s${item.song.id}" } }) { item ->
                        when (item) {
                            is RecentItem.Album -> Card(item.album.title, item.album.artist, onPlay = { shell.playAll(CollectionType.ALBUM, "${item.album.id}") }, onOpen = { shell.open(Place.Collection(CollectionType.ALBUM, "${item.album.id}")) }) { Cover(item.album.coverKey, item.album.coverColor, it) }
                            is RecentItem.Song -> Card(item.song.title, item.song.artist, onOpen = { shell.play(listOf(item.song), item.song, PlayContext("recent")) }) { Cover(item.song.coverKey, item.song.coverColor, it) }
                        }
                    }
                }
                suggestions.near.forEachIndexed { n, (artist, tracks) ->
                    item("near$n") {
                        val videos = remember(tracks) { tracks.map { it.toVideo() } }
                        Shelf(stringResource(R.string.picks_because, artist), tracks.indices.toList(), { tracks[it].key }) { i -> Card(tracks[i].title, tracks[i].artist, onOpen = { shell.playOnline(videos, videos[i], null) }) { Remote(tracks[i].coverUrl, it) } }
                    }
                }
                freshShelves(shell, fresh)
                item("charts") { Shelf(stringResource(R.string.charts), charts, { it.id }) { list -> Card(list.title, list.subtitle, onOpen = { shell.open(Place.Chart(list.id)) }) { Remote(list.coverUrl, it) } } }
            }
        }
    }
}

/** Katalogdan kurulan kendi karışımlarımızın kapağı ve adı; başka listeyse null. */
private fun ownMix(id: String): Pair<CoverStyle, Int>? = when {
    "/${DeezerCatalog.DISCOVERY}" in id -> CoverStyle.CONTOUR to R.string.discovery
    "/${DeezerCatalog.NEWS}" in id -> CoverStyle.GLASS to R.string.news_mix_title
    else -> null
}

private fun LazyListScope.freshShelves(shell: Shell, fresh: FreshShelves) {
    item("following") { Shelf(stringResource(R.string.following), fresh.following, { it.id }) { artist -> Card(artist.title, null, 140.dp, round = true, onOpen = { shell.open(Place.Chart(artist.id)) }) { Remote(artist.coverUrl, it) } } }
    item("discoveries") {
        Shelf(stringResource(R.string.discover_new), fresh.discoveries, { it.id }) { found ->
            val own = ownMix(found.id)
            Card(
                found.artist?.let { stringResource(R.string.artist_radio, it) } ?: stringResource(if (found.news) R.string.news_mix_title else R.string.discovery),
                stringResource(if (found.artist != null) R.string.artist_radio_about else if (found.news) R.string.news_mix_about else R.string.discovery_about), onOpen = { shell.open(Place.Chart(found.id)) },
            ) { place -> if (own != null) LiveCover(stringResource(own.second), own.first, place) else Remote(found.covers.firstOrNull(), place) }
        }
    }
    item("releases") { Shelf(stringResource(R.string.fresh_releases), fresh.releases, { it.release.id }) { new -> Card(new.release.title, new.artist, onOpen = { shell.open(Place.Chart(new.release.id)) }) { Remote(new.release.coverUrl, it) } } }
    item("artists") { Shelf(stringResource(R.string.new_artists), fresh.artists, { it.id }) { artist -> Card(artist.title, null, 140.dp, round = true, onOpen = { shell.open(Place.Chart(artist.id)) }) { Remote(artist.coverUrl, it) } } }
}

internal val SongSort.label: Int
    get() = when (this) {
        SongSort.TITLE -> R.string.sort_title
        SongSort.ARTIST -> R.string.sort_artist
        SongSort.ADDED -> R.string.sort_added
        SongSort.PLAYED -> R.string.sort_played
    }

fun Shell.playAll(type: CollectionType, id: String) {
    app.scope.launch { app.player.playInOrder(app.collections.songs(type, id).first().map { it.id }, PlayContext(type.dbName, id)) }
}

/** Sayfanın başı: listenin renklerinden akan geniş alan, solda kapak, sağda ad ve düğmeler. */
@Composable
fun Hero(title: String, line: String, colors: ListColors, enabled: Boolean, picture: (@Composable (Modifier) -> Unit)?, onPlay: () -> Unit, onShuffle: () -> Unit, tools: @Composable () -> Unit = {}) = Row(
    Modifier.fillMaxWidth().listMesh(colors).padding(28.dp, 70.dp, 28.dp, 34.dp), Arrangement.spacedBy(28.dp), Alignment.Bottom,
) {
    if (picture != null) picture(Modifier.size(212.dp))
    Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.headlineLarge.copy(fontSize = if (title.length > 26) 38.sp else 52.sp, lineHeight = 1.08.em, fontWeight = FontWeight.ExtraBold), maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (line.isNotEmpty()) Text(line, color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodyLarge)
        Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            MainButton(stringResource(R.string.play), R.drawable.ic_play, enabled, onPlay)
            SideButton(stringResource(R.string.play_shuffled), R.drawable.ic_shuffle, enabled = enabled, onClick = onShuffle)
            tools()
        }
    }
}

@Composable
fun CollectionPage(type: CollectionType, id: String) {
    val shell = LocalShell.current
    val app = shell.app
    val covers = LocalCovers.current
    val songs by remember(type, id) { app.collections.songs(type, id) }.collectAsState(emptyList())
    val saved by remember(type, id) { app.collections.name(type, id) }.collectAsState(null)
    val name = when (type) {
        CollectionType.LIKED -> stringResource(R.string.liked_songs)
        CollectionType.SMART -> SmartList.entries.find { it.name == id }?.let { stringResource(it.title) }.orEmpty()
        else -> saved.orEmpty()
    }
    val own by remember(type, id) { if (type == CollectionType.PLAYLIST) app.collections.ownCover(id.toLong()) else kotlinx.coroutines.flow.flowOf(null) }.collectAsState(null)
    val info by produceState<com.eren.muzik.data.ArtistInfo?>(null, type, id) { if (type == CollectionType.ARTIST) app.artistInfo.info(id.toLong()).collect { value = it } }
    val albums by remember(type, id) { if (type == CollectionType.ARTIST) app.collections.albumsOf(id.toLong()) else kotlinx.coroutines.flow.flowOf(emptyList()) }.collectAsState(emptyList())
    val keys = remember(songs, own, info) { listOfNotNull(info?.imageKey ?: own).ifEmpty { songs.mapNotNull { it.coverKey }.distinct().take(4) } }
    val colors = rememberListColors(remember(keys) { keys.map(covers.small) })
    val from = PlayContext(type.dbName, id)
    var asking by remember { mutableStateOf<String?>(null) }
    val shelf by produceState<ArtistShelf?>(null, type, saved) { value = if (type == CollectionType.ARTIST) saved?.let { app.catalog.artistShelf(it) } else null }
    ListTheme(colors) {
        LazyColumn(Modifier.fillMaxSize().background(colors.ground), contentPadding = PaddingValues(bottom = Bottom)) {
            item("hero") {
                Hero(
                    name, listOfNotNull(pluralStringResource(R.plurals.song_count, songs.size, songs.size), songs.sumOf { it.durationMs }.takeIf { it > 0 }?.let { length(it) }).joinToString(" · "), colors, songs.isNotEmpty(),
                    { place ->
                        if (type == CollectionType.ARTIST) Cover(info?.imageKey ?: songs.firstOrNull()?.coverKey, null, place, large = true, shape = androidx.compose.foundation.shape.CircleShape, crop = true)
                        else if (own != null) Cover(own, null, place, large = true, shape = RoundedCornerShape(22.dp))
                        else Collage(songs.filter { it.coverKey != null }.distinctBy { it.coverKey }.map { it.coverKey!! to it.coverColor }.let { if (type == CollectionType.ALBUM) it.take(1) else it }, place)
                    },
                    { app.player.playInOrder(songs.map { it.id }, from) }, { app.player.shuffleAll(songs.map { it.id }, from) },
                ) {
                    IconAction(R.drawable.ic_queue_add, stringResource(R.string.queue_all), { shell.queue(songs.map { it.id }) })
                    if (songs.any { it.online }) IconAction(R.drawable.ic_download, stringResource(R.string.download), { shell.downloadSongs(songs.filter { it.online }) })
                    if (type == CollectionType.PLAYLIST) WithMenu({
                        listOf(Choice(R.drawable.ic_settings, shell.text(R.string.rename)) { asking = "rename" }, Choice(R.drawable.ic_close, shell.text(R.string.delete_playlist)) { asking = "delete" })
                    }) { open -> IconAction(R.drawable.ic_more, stringResource(R.string.song_menu), open) }
                }
            }
            if (songs.isEmpty()) item("empty") { Blank(stringResource(when (type) { CollectionType.LIKED -> R.string.liked_empty; CollectionType.SMART -> R.string.smart_empty; else -> R.string.playlist_empty })) }
            itemsIndexed(songs, key = { i, song -> "$i-${song.id}" }) { i, song ->
                SongLine(song, i + 1, if (type == CollectionType.PLAYLIST) listOf(Choice(R.drawable.ic_close, shell.text(R.string.remove_from_playlist)) { app.scope.launch { app.collections.remove(id.toLong(), listOf(song.id)) } }) else emptyList()) { shell.play(songs, song, from) }
            }
            item("albums") { Shelf(stringResource(R.string.artist_albums), albums, { it.id }) { row -> Card(row.title, row.subtitle, onOpen = { shell.open(Place.Collection(CollectionType.ALBUM, row.id)) }) { Cover(row.coverKey, row.coverColor, it) } } }
            shelf?.let { artistShelves(shell, it) }
            info?.bio?.takeIf { it.isNotBlank() }?.let { bio -> item("bio") { Column(Modifier.padding(horizontal = 28.dp).width(760.dp)) { Heading(stringResource(R.string.artist_about), Modifier.padding(start = 0.dp)); Text(bio, color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodyLarge) } } }
        }
    }
    when (asking) {
        "rename" -> AskName(stringResource(R.string.rename), name, { asking = null }) { app.scope.launch { app.collections.rename(id.toLong(), it) } }
        "delete" -> Ask(stringResource(R.string.delete_playlist_title, name), stringResource(R.string.delete_playlist_explain), stringResource(R.string.delete), { asking = null }) { app.scope.launch { app.collections.delete(id.toLong()) }; shell.back() }
    }
}

private fun LazyListScope.artistShelves(shell: Shell, shelf: ArtistShelf) {
    item("popular") { if (shelf.popular.isNotEmpty()) Heading(stringResource(R.string.artist_popular)) }
    val popular = shelf.popular.take(6).map { it.toVideo() }
    itemsIndexed(popular, key = { _, track -> "p${track.id}" }) { i, track -> VideoLine(track, i + 1) { shell.playOnline(shelf.popular.map { it.toVideo() }, track, shelf.id) } }
    item("releases") { Shelf(stringResource(R.string.artist_discography), shelf.releases, { it.id }) { new -> Card(new.title, new.year?.toString(), onOpen = { shell.open(Place.Chart(new.id)) }) { Remote(new.coverUrl, it) } } }
    item("related") { Shelf(stringResource(R.string.artist_related), shelf.related, { it.id }) { artist -> Card(artist.title, null, 140.dp, round = true, onOpen = { shell.open(Place.Chart(artist.id)) }) { Remote(artist.coverUrl, it) } } }
}

fun length(ms: Long): String = (ms / 60_000).let { minutes -> if (minutes >= 60) "${minutes / 60} sa ${minutes % 60} dk" else "$minutes dk" }

/** Sanatçı karışımı onun kapağının renklerinde akar, ötekilerin renkleri kendinindir. */
@Composable
private fun mixColors(mix: Mix): List<Color> {
    if (mix.kind != MixKind.ARTIST) return mix.kind.cover.colors
    val covers = LocalCovers.current
    val list = rememberListColors(remember(mix) { mix.songs.filter { it.artist == mix.name }.mapNotNull { it.coverKey }.distinct().take(1).map(covers.small) })
    return remember(list) { listOf(list.ground, list.mesh[0], list.mesh[1], list.mesh[2]) }
}

@Composable
private fun MixCover(mix: Mix, modifier: Modifier) {
    val face = remember(mix) { mix.songs.takeIf { mix.kind == MixKind.ARTIST }?.firstOrNull { it.artist == mix.name && it.coverKey != null } }
    LiveCover(mix.title(resources), mix.kind.cover, modifier, mixColors(mix), picture = face?.let { song -> { place -> Cover(song.coverKey, song.coverColor, place) } })
}

/** Günün karışımlarından biri. */
@Composable
fun MixPage(id: String) {
    val shell = LocalShell.current
    val app = shell.app
    val mixes by remember { app.mixes() }.collectAsState(null)
    val mix = mixes?.find { it.id == id } ?: return
    val own = mixColors(mix)
    val style = mix.kind.cover
    val colors = remember(own) { if (style == CoverStyle.ARTIST) ListColors(listOf(own[1], own[2], own[3], own[0]), own[0]) else style.listColors() }
    val from = PlayContext("mix", id)
    val title = mix.title(resources)
    ListTheme(colors) {
        LazyColumn(Modifier.fillMaxSize().background(colors.ground), contentPadding = PaddingValues(bottom = Bottom)) {
            item("hero") {
                Hero(title, mix.about(resources), colors, true, { MixCover(mix, it) }, { app.player.playInOrder(mix.songs.map { it.id }, from) }, { app.player.shuffleAll(mix.songs.map { it.id }, from) }) {
                    IconAction(R.drawable.ic_playlist_add, stringResource(R.string.mix_keep), { app.scope.launch { app.collections.add(app.collections.create(title), mix.songs.map { it.id }); shell.tell(shell.text(R.string.added_to_playlist, title)) } })
                }
            }
            itemsIndexed(mix.songs, key = { _, song -> song.id }) { i, song -> SongLine(song, i + 1) { shell.play(mix.songs, song, from) } }
        }
    }
}

/** Katalogdaki liste, albüm, sanatçı ya da YouTube listesi. */
@Composable
fun OnlineListPage(id: String, youTubeTitle: String? = null) {
    val shell = LocalShell.current
    val app = shell.app
    val loaded by produceState<Pair<CatalogList, List<YouTubeVideo>>?>(null, id) {
        value = if (youTubeTitle == null) app.catalog.load(id, online = true)?.let { (list, tracks) -> list to tracks.map { it.toVideo() } }
        else try {
            CatalogList(id, youTubeTitle, null) to app.youTube.playlist(id)
        } catch (_: SearchException) {
            CatalogList(id, youTubeTitle, null) to emptyList()
        }
    }
    val artist = "/artist-" in id
    val shelf by produceState<ArtistShelf?>(null, id) { value = if (artist) app.catalog.artistShelf(id) else null }
    val (list, songs) = loaded ?: return Box(Modifier.fillMaxSize(), Alignment.Center) { WaitingRing(Modifier.size(44.dp), Color.White, 3.dp) }
    val files by produceState(emptyList<File>(), songs) { value = listOfNotNull(list.coverUrl.takeIf { artist || "/album-" in id }).ifEmpty { songs.mapNotNull { it.thumbnail }.distinct().take(4) }.mapNotNull { app.thumbnails.file(it) } }
    val own = ownMix(id)
    val colors = own?.let { (style, _) -> remember(style) { style.listColors() } } ?: rememberListColors(files)
    val followed by remember { app.follows.observe() }.collectAsState(emptyList())
    val key = TextKey.norm(list.title)
    ListTheme(colors) {
        LazyColumn(Modifier.fillMaxSize().background(colors.ground), contentPadding = PaddingValues(bottom = Bottom)) {
            item("hero") {
                Hero(
                    own?.let { stringResource(it.second) } ?: if ("/${DeezerCatalog.RADIO}" in id) stringResource(R.string.artist_radio, list.title) else list.title, listOfNotNull(list.subtitle, pluralStringResource(R.plurals.song_count, songs.size, songs.size)).joinToString(" · "), colors, songs.isNotEmpty(),
                    { if (own != null) LiveCover(stringResource(own.second), own.first, it) else Remote(list.coverUrl ?: songs.firstOrNull()?.thumbnail, it.clip(if (artist) androidx.compose.foundation.shape.CircleShape else RoundedCornerShape(22.dp))) },
                    { shell.playOnline(songs, songs.first(), id) }, { shell.shuffleOnline(songs, id) },
                ) {
                    if (artist) {
                        val on = followed.any { it.nameKey == key }
                        SideButton(stringResource(if (on) R.string.following else R.string.follow), if (on) R.drawable.ic_check else R.drawable.ic_add, on) {
                            app.scope.launch { if (on) app.follows.remove(key) else app.follows.add(FollowedArtistEntity(key, list.title, id.substringAfterLast('-'), app.clock.wallMs())) }
                        }
                    }
                    IconAction(R.drawable.ic_queue_add, stringResource(R.string.queue_all), { shell.queueOnline(songs) })
                    IconAction(R.drawable.ic_download, stringResource(R.string.download), { shell.download(songs) })
                }
            }
            if (songs.isEmpty()) item("empty") { Blank(stringResource(R.string.radio_not_found)) }
            itemsIndexed(songs, key = { i, song -> "$i-${song.id}" }) { i, song -> VideoLine(song, i + 1) { shell.playOnline(songs, song, id) } }
            shelf?.let { found -> artistShelves(shell, found.copy(popular = emptyList())) }
        }
    }
}
