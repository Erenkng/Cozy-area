package com.eren.muzik.ui.collection

import com.eren.muzik.ui.theme.Ink
import androidx.compose.foundation.shape.CircleShape
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.radio.ArtistMix
import com.eren.muzik.ui.components.rememberBackdrop
import com.eren.muzik.ui.components.feeds
import com.eren.muzik.ui.components.hazeBar
import androidx.compose.runtime.derivedStateOf
import com.eren.muzik.ui.components.ArtistHero
import com.eren.muzik.ui.chart.latestRelease
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.text.style.TextAlign
import com.eren.muzik.ui.components.MenuSheet
import com.eren.muzik.ui.components.SheetLine
import com.eren.muzik.ui.components.onMesh
import androidx.compose.runtime.produceState
import com.eren.muzik.data.ArtistShelf
import com.eren.muzik.ui.chart.ShelfHeading
import com.eren.muzik.ui.chart.artistShelves
import com.eren.muzik.ui.components.ListTheme
import com.eren.muzik.ui.components.rememberListColors
import com.eren.muzik.ui.youtube.VideoRow
import com.eren.muzik.ui.youtube.VideoSwipe
import com.eren.muzik.ui.youtube.YouTubeViewModel
import com.eren.muzik.youtube.YouTubeVideo
import com.eren.muzik.stream.toVideo
import com.eren.muzik.ui.components.LocalBottomSpace
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.eren.muzik.R
import com.eren.muzik.core.TextKey
import com.eren.muzik.data.ArtistInfo
import com.eren.muzik.data.CollectionRow
import com.eren.muzik.data.CollectionType
import com.eren.muzik.data.ReleaseInfo
import com.eren.muzik.player.PlayContext
import com.eren.muzik.ui.SongActions
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.components.LocalCovers
import com.eren.muzik.ui.components.SongRow
import com.eren.muzik.ui.motion.Motion
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Sanatçı sayfası. Kendi şarkıların hep ve hemen görünür; fotoğraf, hakkında ve diskografi telefonda saklı
 * bilgiden gelir, internet varsa arkada tazelenir.
 */
@Composable
fun ArtistScreen(
    artistId: Long,
    collections: CollectionViewModel,
    songs: SongActions,
    onOpen: (CollectionRef) -> Unit,
    onBack: () -> Unit,
    youTube: YouTubeViewModel,
    /** Katalogdaki albüm ya da sanatçı. */
    onCatalog: (String) -> Unit,
    onPlayOnline: (List<YouTubeVideo>, YouTubeVideo) -> Unit,
    swipe: VideoSwipe,
    viewModel: ArtistViewModel = viewModel(),
) {
    val ref = CollectionRef(CollectionType.ARTIST, artistId.toString())
    val from = PlayContext(CollectionType.ARTIST.dbName, ref.id)
    val list by remember(artistId) { collections.songs(ref) }.collectAsStateWithLifecycle(null)
    val name by remember(artistId) { collections.name(ref) }.collectAsStateWithLifecycle(null)
    val info by remember(artistId) { viewModel.info(artistId) }.collectAsStateWithLifecycle(null)
    val top by remember(artistId) { viewModel.mostPlayed(artistId) }.collectAsStateWithLifecycle(emptyList())
    val albums by remember(artistId) { viewModel.albums(artistId) }.collectAsStateWithLifecycle(emptyList())
    val online by viewModel.online.collectAsStateWithLifecycle()
    val loading by viewModel.loading.collectAsStateWithLifecycle()
    val problem by viewModel.problem.collectAsStateWithLifecycle()
    LaunchedEffect(artistId, online) { viewModel.refresh(artistId) }

    val all = list.orEmpty()
    val state = rememberLazyListState()
    val under = rememberBackdrop()
    val covers = LocalCovers.current
    val key = info?.imageKey ?: all.firstNotNullOfOrNull { it.coverKey }
    val colors = rememberListColors(remember(key) { listOfNotNull(key?.let(covers.small)) })
    val shelf by produceState<ArtistShelf?>(null, name) { value = name?.let { youTube.artistShelf(it) } }
    val followed by youTube.followed.collectAsStateWithLifecycle()
    val isFollowed = name?.let { TextKey.norm(it) in followed } == true
    var allSongs by remember(artistId) { mutableStateOf(false) }
    var allReleases by remember(artistId) { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        ListTheme(colors) {
            LazyColumn(Modifier.fillMaxSize().feeds(under).background(colors.ground), state, PaddingValues(bottom = 28.dp + LocalBottomSpace.current)) {
                item("hero") {
                    val facts = info?.let { listOf(factLine(it), it.genres.take(2).joinToString(" · ") { genre -> genre.replaceFirstChar { c -> c.uppercase(Locale.ROOT) } }) }.orEmpty()
                    ArtistHero(
                        name.orEmpty(), facts.filter { it.isNotEmpty() }.joinToString(" · "), info?.imageKey?.let(covers.large), colors, all.isNotEmpty(),
                        scrolled = { if (state.firstVisibleItemIndex == 0) state.firstVisibleItemScrollOffset.toFloat() else 0f },
                        onPlay = { songs.playInOrder(all, from) }, onShuffle = { songs.shuffle(all, from) },
                        following = isFollowed, onFollow = { name?.let { youTube.setFollowed(it, shelf?.id?.substringAfterLast('-'), !isFollowed) } },
                        onQueue = { songs.queueAll(all) },
                    )
                    AnimatedVisibility(loading && info == null) {
                        LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(3.dp))
                    }
                }
                name?.let { artist -> item("mix") { ArtistMix(artist, (info?.imageKey ?: all.firstOrNull()?.coverKey)?.let { key -> { place -> Cover(key, null, place, shape = CircleShape, crop = true) } }) } }
                latestRelease(shelf, youTube::thumbnail, onCatalog)
                if (top.size >= 3) {
                    item("top") { ShelfHeading(R.string.artist_most_played) }
                    items(top.take(5), key = { "t${it.id}" }) { song -> SongRow(song, songs, { songs.play(top, song, from) }) }
                }
                item("songs") { ShelfHeading(R.string.artist_your_songs) }
                items(if (allSongs) all else all.take(SHORT), key = { it.id }) { song -> SongRow(song, songs, { songs.play(all, song, from) }, Modifier.animateItem()) }
                if (all.size > SHORT && !allSongs) item("allSongs") { ShowAll(all.size) { allSongs = true } }
                if (albums.isNotEmpty()) {
                    item("albums") {
                        ShelfHeading(R.string.artist_albums)
                        AlbumShelf(albums) { onOpen(CollectionRef(CollectionType.ALBUM, it)) }
                    }
                }
                val owned = albums.mapTo(HashSet()) { TextKey.norm(it.title) }
                shelf?.let { found ->
                    val popular = found.popular.take(SHORT).map { it.toVideo() }
                    if (popular.isNotEmpty()) {
                        item("popular") { ShelfHeading(R.string.artist_popular) }
                        items(popular, key = { "p${it.id}" }) { video ->
                            VideoRow(video, youTube::thumbnail, { onPlayOnline(popular, video) }, swipe = swipe) {
                                IconAction(R.drawable.ic_more, stringResource(R.string.song_menu_of, video.title), { swipe.onMenu(video) }, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    artistShelves(found, owned, youTube::thumbnail, onCatalog)
                }
                info?.bio?.let { bio -> item("bio") { About(bio, info?.bioUrl) } }
                val releases = info?.discography.orEmpty()
                // Katalog varsa kapaklı raflar yeter.
                if (releases.isNotEmpty() && shelf == null) {
                    item("disco") { ShelfHeading(R.string.artist_discography) }
                    items(if (allReleases) releases else releases.take(6)) { Release(it, TextKey.norm(it.title) in owned) }
                    if (releases.size > 6 && !allReleases) item("more") { ShowAll(releases.size) { allReleases = true } }
                }
                item("source") { SourceNote(info, problem, loading) { viewModel.refreshNow(artistId) } }
            }
        }
        // Kaydırınca üst çubuk sayfanın zeminine bürünür ve ad oraya iner; düğmeler içeriğin üstüne binmez.
        val past by remember { derivedStateOf { state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > 1_150 } }
        val covered by animateFloatAsState(if (past) 1f else 0f, Motion.defaultEffects(), label = "üst çubuk")
        Row(
            Modifier.fillMaxWidth().hazeBar(colors.ground, under) { covered }.statusBarsPadding().padding(12.dp, 6.dp),
            Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
        ) {
            IconAction(R.drawable.ic_back, stringResource(R.string.back), onBack, Modifier.onMesh(), tint = Ink)
            Text(name.orEmpty(), Modifier.weight(1f).graphicsLayer { alpha = covered }, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            ArtistMenu(info != null, { viewModel.refreshNow(artistId) }, { viewModel.hide(artistId) }, Modifier.onMesh())
        }
    }
}

private const val SHORT = 5

@Composable
private fun ShowAll(count: Int, onClick: () -> Unit) = TextButton(onClick, Modifier.padding(horizontal = 8.dp)) { Text(stringResource(R.string.show_all, count)) }

/** "İstanbul · 1943–1999", "Grup · Ankara · Kuruluş 1995". */
@Composable
private fun factLine(info: ArtistInfo): String {
    val begin = info.beginYear
    val years = when {
        begin == null -> null
        info.endYear != null -> "$begin–${info.endYear}"
        info.isGroup == true -> stringResource(R.string.founded, begin)
        info.isGroup == false -> stringResource(R.string.born, begin)
        else -> null
    }
    return listOfNotNull(stringResource(R.string.group).takeIf { info.isGroup == true }, info.place, years).joinToString(" · ")
}

@Composable
private fun About(bio: String, url: String?) {
    var open by remember(bio) { mutableStateOf(false) }
    var cut by remember(bio) { mutableStateOf(false) }
    val browser = LocalUriHandler.current
    ShelfHeading(R.string.artist_about)
    Surface(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).animateContentSize(Motion.defaultSpatial()),
        shape = MaterialTheme.shapes.large,
        color = Ink.copy(alpha = 0.08f),
    ) {
        Column(Modifier.clickable(enabled = cut || open) { open = !open }.padding(16.dp), Arrangement.spacedBy(8.dp)) {
            Text(
                bio,
                style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 24.sp),
                maxLines = if (open) Int.MAX_VALUE else 5,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { if (!open) cut = it.hasVisualOverflow },
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (cut || open) {
                    Text(
                        stringResource(if (open) R.string.read_less else R.string.read_more),
                        Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                if (url != null) TextButton({ browser.openUri(url) }) { Text(stringResource(R.string.wikipedia)) }
            }
        }
    }
}

@Composable
private fun AlbumShelf(albums: List<CollectionRow>, onOpen: (String) -> Unit) = LazyRow(
    contentPadding = PaddingValues(horizontal = 16.dp),
    horizontalArrangement = Arrangement.spacedBy(14.dp),
) {
    items(albums, key = { it.id }) { album -> AlbumTile(album, Modifier.width(148.dp)) { onOpen(album.id) } }
}

@Composable
private fun Release(release: ReleaseInfo, owned: Boolean) = Row(
    Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(horizontal = 16.dp),
    horizontalArrangement = Arrangement.spacedBy(14.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    Text(release.year?.toString() ?: "–", Modifier.width(44.dp), color = quiet, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"))
    Text(release.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    if (owned) Icon(painterResource(R.drawable.ic_check), stringResource(R.string.in_library), Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
}

/** Bilginin nereden ve ne zaman geldiği; yoksa ne zaman geleceği. */
@Composable
private fun SourceNote(info: ArtistInfo?, problem: Int?, loading: Boolean, onRetry: () -> Unit) {
    val text = when {
        info != null -> {
            val date = Instant.ofEpochMilli(info.fetchedAt).atZone(ZoneId.systemDefault()).format(DATE)
            stringResource(R.string.artist_source, date)
        }
        loading -> stringResource(R.string.artist_loading)
        problem != null -> stringResource(problem)
        else -> stringResource(R.string.artist_unknown)
    }
    Column(Modifier.padding(vertical = 24.dp)) {
        Text(text, Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (info == null && problem != null && !loading) TextButton(onRetry, Modifier.padding(horizontal = 4.dp)) { Text(stringResource(R.string.retry)) }
    }
}

private val DATE = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.forLanguageTag("tr"))

@Composable
private fun ArtistMenu(hasInfo: Boolean, onRefresh: () -> Unit, onHide: () -> Unit, modifier: Modifier) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconAction(R.drawable.ic_more, stringResource(R.string.more), { open = true }, modifier, tint = Ink)
        if (open) {
            MenuSheet(
                stringResource(R.string.artist_about),
                listOfNotNull(
                    SheetLine(R.drawable.ic_refresh, stringResource(R.string.artist_refresh), onClick = onRefresh),
                    if (hasInfo) SheetLine(R.drawable.ic_close, stringResource(R.string.artist_wrong), onClick = onHide) else null,
                ),
            ) { open = false }
        }
    }
}
