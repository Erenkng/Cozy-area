package com.eren.muzik.ui.collection

import com.eren.muzik.ui.components.LocalBottomSpace
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.eren.muzik.R
import com.eren.muzik.core.TextKey
import com.eren.muzik.data.ArtistInfo
import com.eren.muzik.data.CollectionRow
import com.eren.muzik.data.CollectionType
import com.eren.muzik.data.ReleaseInfo
import com.eren.muzik.data.SongListItem
import com.eren.muzik.player.PlayContext
import com.eren.muzik.ui.SongActions
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.components.LocalCovers
import com.eren.muzik.ui.components.SongRow
import com.eren.muzik.ui.components.fadeEdges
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
    var allReleases by remember(artistId) { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize(), state, PaddingValues(bottom = 28.dp + LocalBottomSpace.current)) {
        item("hero") {
            Hero(name.orEmpty(), info, all, scrolled = { if (state.firstVisibleItemIndex == 0) state.firstVisibleItemScrollOffset.toFloat() else 0f })
        }
        item("buttons") {
            PlayButtons(all.isNotEmpty(), { songs.playInOrder(all, from) }, { songs.shuffle(all, from) })
            AnimatedVisibility(loading && info == null) {
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(3.dp))
            }
        }
        if (top.size >= 3) {
            item("top") { SectionTitle(R.string.artist_most_played) }
            items(top, key = { "t${it.id}" }) { song -> SongRow(song, songs, { songs.play(top, song, from) }) }
        }
        info?.bio?.let { bio -> item("bio") { About(bio, info?.bioUrl) } }
        if (albums.isNotEmpty()) {
            item("albums") {
                SectionTitle(R.string.artist_albums)
                AlbumShelf(albums) { onOpen(CollectionRef(CollectionType.ALBUM, it)) }
            }
        }
        item("songs") { SectionTitle(R.string.section_songs) }
        items(all, key = { it.id }) { song -> SongRow(song, songs, { songs.play(all, song, from) }) }
        val releases = info?.discography.orEmpty()
        if (releases.isNotEmpty()) {
            item("disco") { SectionTitle(R.string.artist_discography) }
            val owned = albums.mapTo(HashSet()) { TextKey.norm(it.title) }
            items(if (allReleases) releases else releases.take(6)) { Release(it, TextKey.norm(it.title) in owned) }
            if (releases.size > 6 && !allReleases) {
                item("more") {
                    TextButton({ allReleases = true }, Modifier.padding(horizontal = 8.dp)) { Text(stringResource(R.string.show_all, releases.size)) }
                }
            }
        }
        item("source") { SourceNote(info, problem, loading) { viewModel.refreshNow(artistId) } }
    }
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 6.dp), Arrangement.SpaceBetween) {
        val scrim = Modifier.background(Color.Black.copy(alpha = 0.4f), CircleShape)
        IconAction(R.drawable.ic_back, stringResource(R.string.back), onBack, scrim, tint = Color.White)
        ArtistMenu(info != null, { viewModel.refreshNow(artistId) }, { viewModel.hide(artistId) }, scrim)
    }
}

/** Fotoğraf ekranın tepesinden başlar, altta zemine karışır; kaydırınca yavaş kayar. Fotoğraf yoksa kapağın ışığı. */
@Composable
private fun Hero(name: String, info: ArtistInfo?, songs: List<SongListItem>, scrolled: () -> Float) {
    val covers = LocalCovers.current
    val photo = info?.imageKey
    val cover = songs.firstNotNullOfOrNull { it.coverKey }
    Box(Modifier.fillMaxWidth().heightIn(min = if (photo != null) 420.dp else 280.dp), contentAlignment = Alignment.BottomStart) {
        if (photo != null) {
            AsyncImage(
                covers.large(photo),
                null,
                Modifier
                    .fillMaxWidth()
                    .height(420.dp)
                    .graphicsLayer {
                        translationY = scrolled() * 0.45f
                        compositingStrategy = CompositingStrategy.Offscreen
                    }
                    .drawWithContent {
                        drawContent()
                        // Üstte durum çubuğu, altta ad okunsun.
                        drawRect(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.35f), 0.25f to Color.Transparent))
                        drawRect(fadeEdges(top = 0f, bottom = 0.55f, strength = 1f), blendMode = BlendMode.DstIn)
                    },
                // Yüzler genelde üst yarıdadır.
                alignment = BiasAlignment(0f, -0.5f),
                contentScale = ContentScale.Crop,
            )
        } else if (cover != null) {
            Box(Modifier.align(Alignment.TopStart)) { HeaderGlow(cover) }
        }
        Column(Modifier.padding(16.dp, 0.dp, 16.dp, 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                name,
                style = MaterialTheme.typography.headlineLarge.copy(fontSize = 40.sp, lineHeight = 44.sp),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            val facts = info?.let { factLine(it) }.orEmpty()
            if (facts.isNotEmpty()) Text(facts, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (info != null && info.genres.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    info.genres.forEach { genre ->
                        Text(
                            genre.replaceFirstChar { it.uppercase(Locale.ROOT) },
                            Modifier.background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f), CircleShape).padding(12.dp, 5.dp),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }
        }
    }
}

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
private fun SectionTitle(text: Int) =
    Text(stringResource(text), Modifier.padding(16.dp, 24.dp, 16.dp, 8.dp), style = MaterialTheme.typography.titleMedium.copy(fontSize = 20.sp))

@Composable
private fun About(bio: String, url: String?) {
    var open by remember(bio) { mutableStateOf(false) }
    var cut by remember(bio) { mutableStateOf(false) }
    val browser = LocalUriHandler.current
    SectionTitle(R.string.artist_about)
    Surface(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).animateContentSize(Motion.defaultSpatial()),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceVariant,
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
        IconAction(R.drawable.ic_more, stringResource(R.string.more), { open = true }, modifier, tint = Color.White)
        DropdownMenu(open, { open = false }) {
            DropdownMenuItem({ Text(stringResource(R.string.artist_refresh)) }, { open = false; onRefresh() })
            if (hasInfo) DropdownMenuItem({ Text(stringResource(R.string.artist_wrong)) }, { open = false; onHide() })
        }
    }
}
