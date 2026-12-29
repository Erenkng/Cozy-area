package com.eren.muzik.ui.search

import com.eren.muzik.ui.components.WorkLine
import com.eren.muzik.ui.theme.Solid
import com.eren.muzik.ui.theme.Ink
import com.eren.muzik.ui.components.snowy
import com.eren.muzik.ui.radio.FoundMixes
import com.eren.muzik.stream.OnlineResults
import com.eren.muzik.ui.radio.ListRow
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.data.SongListItem
import com.eren.muzik.ui.chart.RemoteImage
import com.eren.muzik.ui.youtube.VideoSwipe
import com.eren.muzik.ui.components.LocalBottomSpace
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.eren.muzik.R
import com.eren.muzik.data.CatalogList
import com.eren.muzik.player.PlayContext
import com.eren.muzik.ui.SongActions
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.components.SongRow
import com.eren.muzik.ui.components.pressScale
import com.eren.muzik.ui.library.LibraryViewModel
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.youtube.DownloadButton
import com.eren.muzik.ui.youtube.Thumbnail
import com.eren.muzik.ui.youtube.VideoRow
import com.eren.muzik.ui.youtube.YouTubeViewModel
import com.eren.muzik.ui.youtube.shownTitle
import com.eren.muzik.youtube.LinkParser
import com.eren.muzik.youtube.YouTubeVideo
import kotlinx.coroutines.delay
import java.io.File

private const val LOCAL_PREVIEW = 4

/**
 * Kutu boşken göz atma sayfası ([discoverPage]). Yazınca: en iyi sonuç kartı, sanatçılar, telefondaki şarkılar,
 * çevrimiçi şarkılar (katalog ile YouTube tek listede) ve albümler. Kutuya YouTube bağlantısı yapıştırılırsa o açılır.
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
    onList: (String) -> Unit,
    onYouTubeList: (String) -> Unit,
    swipe: VideoSwipe,
    discoverModel: DiscoverViewModel = viewModel(),
) {
    val query by local.query.collectAsStateWithLifecycle()
    val lyricHits by local.lyricHits.collectAsStateWithLifecycle()
    val results by local.results.collectAsStateWithLifecycle()
    val found by youTube.results.collectAsStateWithLifecycle()
    val have by youTube.have.collectAsStateWithLifecycle()
    val pending by youTube.pending.collectAsStateWithLifecycle()
    val discover by discoverModel.discover.collectAsStateWithLifecycle()
    val recent by discoverModel.recent.collectAsStateWithLifecycle()
    val focus = LocalFocusManager.current
    var showAll by remember(query) { mutableStateOf(false) }
    LaunchedEffect(query) { youTube.type(query) }
    val play = { list: List<YouTubeVideo>, song: YouTubeVideo ->
        discoverModel.remember(query)
        onPlay(list, song)
    }
    val openList = { id: String ->
        discoverModel.remember(query)
        focus.clearFocus()
        onList(id)
    }

    Column(Modifier.imePadding()) {
        Text(stringResource(R.string.tab_search), Modifier.padding(16.dp, 16.dp, 16.dp, 8.dp), style = MaterialTheme.typography.headlineLarge)
        SearchBox(
            query,
            suggestions = remember(discover) { discover.trending.mapNotNull { it.channel?.substringBefore(" & ") }.distinct().take(8) },
            onChange = { text ->
                if (LinkParser.videoId(text) != null || LinkParser.playlistId(text) != null) {
                    focus.clearFocus()
                    local.setQuery("")
                    onLink(text)
                } else {
                    local.setQuery(text)
                }
            },
            onSearch = {
                focus.clearFocus()
                discoverModel.remember(query)
                youTube.type(query, now = true)
            },
        )
        val list = rememberLazyListState()
        // Yeni aramada en iyi sonuç görünsün.
        LaunchedEffect(query) { list.scrollToItem(0) }
        LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(bottom = 28.dp + LocalBottomSpace.current)) {
            // Liste ilk görünen satıra tutunur; hep duran bu satır, sonradan gelen bölümler onu aşağı itmesin diye.
            item("top") { Spacer(Modifier.height(1.dp)) }
            if (query.isBlank()) {
                discoverPage(discover, recent, youTube::thumbnail, { local.setQuery(it); youTube.type(it, now = true) }, discoverModel::forget, onPlay, openList)
                return@LazyColumn
            }
            val best = found.shown.firstOrNull()
            if (best != null) {
                item("best") { BestResult(best, youTube::thumbnail, Modifier.animateItem(), { play(found.shown, best) }, { onMore(best) }) }
            }
            if (found.artists.isNotEmpty()) {
                item("artists") { Artists(found.artists, youTube::thumbnail, openList) }
            }
            if (best != null || found.artists.isNotEmpty()) item("mixes") {
                SearchHeading(R.string.mix_shelf)
                FoundMixes(query.trim(), best, found.artists, { discoverModel.remember(query); focus.clearFocus() })
            }
            val onPhone = results.orEmpty()
            if (onPhone.isNotEmpty()) {
                item("local") { SearchHeading(R.string.search_local) }
                items(if (showAll) onPhone else onPhone.take(LOCAL_PREVIEW), key = { it.id }) { song ->
                    SongRow(
                        song,
                        songs,
                        { discoverModel.remember(query); songs.play(onPhone, song, PlayContext("search", query.trim())) },
                        // Yazdıkça kalan sonuçlar yerine kayar.
                        Modifier.animateItem(Motion.fade(), Motion.defaultSpatial(), Motion.fade()),
                    )
                }
                if (!showAll && onPhone.size > LOCAL_PREVIEW) {
                    item("all") { TextButton({ showAll = true }, Modifier.padding(horizontal = 8.dp)) { Text(stringResource(R.string.show_all, onPhone.size)) } }
                }
            }
            // Adıyla bulunan ikinci kez gösterilmez.
            val inWords = lyricHits.filter { (song, _) -> onPhone.none { it.id == song.id } }
            if (inWords.isNotEmpty()) {
                item("lyrics") { SearchHeading(R.string.search_lyrics) }
                items(inWords, key = { "w${it.first.id}" }) { (song, line) ->
                    LyricRow(song, line, Modifier.animateItem(Motion.fade(), null, Motion.fade()), { songs.openMenu(song, null) }) {
                        discoverModel.remember(query)
                        songs.play(inWords.map { it.first }, song, PlayContext("search", query.trim()))
                    }
                }
            }
            onlineSongs(found, have, pending, swipe, youTube, play, onMore, onDownload)
            if (found.albums.isNotEmpty()) {
                item("albums") { Albums(found.albums, youTube::thumbnail, openList) }
            }
            if (found.lists.isNotEmpty()) {
                item("youtube lists") { SearchHeading(R.string.youtube_lists) }
                items(found.lists.take(8), key = { "l${it.id}" }) { list -> ListRow(list, youTube::thumbnail) { discoverModel.remember(query); focus.clearFocus(); onYouTubeList(list.id) } }
            }
        }
    }
}

/** Aranan sözün geçtiği şarkı; altında o satır. */
@Composable
private fun LyricRow(song: SongListItem, line: String, modifier: Modifier, onMore: () -> Unit, onPlay: () -> Unit) = Row(
    modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onPlay).padding(16.dp, 7.dp, 4.dp, 7.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
) {
    Cover(song.coverKey, song.coverColor, Modifier.size(52.dp))
    Column(Modifier.weight(1f)) {
        Text(listOfNotNull(song.title, song.artist).joinToString(" · "), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("“$line”", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
    IconAction(R.drawable.ic_more, stringResource(R.string.more), onMore)
}

/** Hap biçimli kutu; boşken içinde herkesin dinlediği sanatçılar sırayla görünür. */
@Composable
private fun SearchBox(query: String, suggestions: List<String>, onChange: (String) -> Unit, onSearch: () -> Unit) {
    var turn by remember { mutableIntStateOf(0) }
    LaunchedEffect(query.isEmpty(), suggestions) {
        while (query.isEmpty() && suggestions.isNotEmpty() && Motion.enabled) {
            delay(3_200)
            turn++
        }
    }
    val hint = if (turn == 0 || suggestions.isEmpty()) stringResource(R.string.search_hint) else stringResource(R.string.search_try, suggestions[(turn - 1) % suggestions.size])
    TextField(
        value = query,
        onValueChange = onChange,
        placeholder = {
            AnimatedContent(
                hint,
                transitionSpec = {
                    (slideInVertically(Motion.defaultSpatial()) { it } + fadeIn(Motion.fade())) togetherWith (slideOutVertically(Motion.defaultSpatial()) { -it } + fadeOut(Motion.fade()))
                },
                label = "öneri",
            ) { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        },
        leadingIcon = { Icon(painterResource(R.drawable.ic_search), null, Modifier.padding(start = 6.dp)) },
        trailingIcon = { if (query.isNotEmpty()) IconAction(R.drawable.ic_close, stringResource(R.string.clear_search), { onChange("") }) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions { onSearch() },
        shape = CircleShape,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).snowy(15, 28.dp, 8.dp),
    )
}

/** İlk sonuç: kendi kapağının bulanık ışığında, tek dokunuşla çalan büyük kart. */
@Composable
private fun BestResult(song: YouTubeVideo, load: suspend (String) -> File?, modifier: Modifier, onPlay: () -> Unit, onMore: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val file by produceState<File?>(null, song.thumbnail) { value = song.thumbnail?.let { load(it) } }
    Box(
        modifier
            .padding(16.dp, 12.dp, 16.dp, 4.dp)
            .fillMaxWidth()
            .pressScale(source, 0.98f)
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(source, null, role = Role.Button, onClickLabel = stringResource(R.string.play), onClick = onPlay),
    ) {
        file?.let { AsyncImage(it, null, Modifier.matchParentSize().blur(48.dp, BlurredEdgeTreatment.Rectangle), contentScale = ContentScale.Crop) }
        // Kapak ne renk olursa olsun beyaz yazı okunsun.
        Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.58f)))
        // Boşluk = dış köşe (20) - kapağın köşesi (10): iki kenar eş merkezli.
        Row(Modifier.padding(10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Thumbnail(song, load, Modifier.size(112.dp))
            Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
                Text(stringResource(R.string.best_result), style = MaterialTheme.typography.labelMedium, color = Ink.copy(alpha = 0.85f))
                Text(song.shownTitle(), style = MaterialTheme.typography.headlineSmall, color = Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(song.channel.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = Ink.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(48.dp).background(Solid, CircleShape), Alignment.Center) {
                    Icon(painterResource(R.drawable.ic_play), null, Modifier.size(24.dp), tint = Color.Black)
                }
                IconAction(R.drawable.ic_more, stringResource(R.string.video_more, song.shownTitle()), onMore, tint = Ink)
            }
        }
    }
}

@Composable
private fun Artists(artists: List<CatalogList>, load: suspend (String) -> File?, onOpen: (String) -> Unit) {
    SearchHeading(R.string.section_artists)
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        items(artists, key = { it.id }) { artist ->
            val source = remember { MutableInteractionSource() }
            Column(
                Modifier.animateItem().width(92.dp).pressScale(source, 0.94f).clickable(source, null, role = Role.Button) { onOpen(artist.id) },
                Arrangement.spacedBy(8.dp),
                Alignment.CenterHorizontally,
            ) {
                RemoteImage(artist.coverUrl, load, Modifier.size(92.dp).clip(CircleShape))
                Text(artist.title, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun Albums(albums: List<CatalogList>, load: suspend (String) -> File?, onOpen: (String) -> Unit) {
    SearchHeading(R.string.section_albums)
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        items(albums, key = { it.id }) { album ->
            val source = remember { MutableInteractionSource() }
            Column(Modifier.animateItem().width(138.dp).pressScale(source, 0.96f).clickable(source, null, role = Role.Button) { onOpen(album.id) }) {
                RemoteImage(album.coverUrl, load, Modifier.size(138.dp).clip(MaterialTheme.shapes.medium))
                Text(album.title, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    album.subtitle.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private fun LazyListScope.onlineSongs(
    found: OnlineResults,
    have: (YouTubeVideo) -> Boolean,
    pending: Set<String>,
    swipe: VideoSwipe,
    viewModel: YouTubeViewModel,
    onPlay: (List<YouTubeVideo>, YouTubeVideo) -> Unit,
    onMore: (YouTubeVideo) -> Unit,
    onDownload: (YouTubeVideo) -> Unit,
) {
    // İlki yukarıdaki kartta.
    val rest = found.shown.drop(1)
    if (rest.isNotEmpty()) item("online") { SearchHeading(R.string.section_songs) }
    items(rest, key = { "y${it.id}" }) { video ->
        VideoRow(video, viewModel::thumbnail, { onPlay(found.shown, video) }, Modifier.animateItem(Motion.fade(), Motion.defaultSpatial(), Motion.fade()), swipe) {
            DownloadButton(video, have(video), video.id in pending) { onDownload(video) }
            if (video.available) {
                IconAction(R.drawable.ic_more, stringResource(R.string.video_more, video.shownTitle()), { onMore(video) }, size = 40.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    if (found.searching || found.searchingVideos) {
        item("loading") {
            Column(Modifier.padding(16.dp, 10.dp), Arrangement.spacedBy(8.dp)) {
                if (!found.searching) Text(stringResource(R.string.search_also_youtube), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                WorkLine(Modifier.fillMaxWidth())
            }
        }
    } else if (found.offline) {
        item("offline") {
            Column(Modifier.padding(16.dp, 10.dp)) {
                Text(stringResource(R.string.yt_offline), color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton({ viewModel.type(found.query, now = true) }) { Text(stringResource(R.string.retry)) }
            }
        }
    } else if (found.shown.isEmpty() && found.query.isNotEmpty()) {
        item("empty") { Text(stringResource(R.string.no_match), Modifier.padding(16.dp, 10.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
    if (found.next != null && !found.searching) {
        item("more") { TextButton(viewModel::moreResults, Modifier.padding(horizontal = 8.dp)) { Text(stringResource(R.string.load_more)) } }
    }
}
