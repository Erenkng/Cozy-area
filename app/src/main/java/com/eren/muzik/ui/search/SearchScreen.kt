package com.eren.muzik.ui.search

import com.eren.muzik.ui.components.WorkLine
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.eren.muzik.R
import com.eren.muzik.ui.library.ShelfRow
import com.eren.muzik.ui.library.LibraryFind
import com.eren.muzik.ui.components.EmptyState
import com.eren.muzik.ui.collection.CollectionViewModel
import com.eren.muzik.ui.collection.CollectionRef
import com.eren.muzik.stream.SearchTaste
import com.eren.muzik.data.ShelfEntry
import com.eren.muzik.data.RecentFind
import com.eren.muzik.data.CollectionType
import com.eren.muzik.core.TextKey
import com.eren.muzik.core.TitleRules
import com.eren.muzik.data.OnlineUri
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.expandVertically
import androidx.compose.animation.Crossfade
import androidx.compose.animation.AnimatedVisibility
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
private const val SONG_PREVIEW = 6
private const val LYRIC_PREVIEW = 2

/**
 * Kutu boşken göz atma sayfası ([discoverPage]) ve son açılanlar. Yazınca en üstte en iyi sonuç, altında bölümler: kitaplığın,
 * sanatçılar, şarkılar, sözlerinde geçenler, albümler. Haplar ([SearchPart]) tek bölümü açar. Kutuya YouTube bağlantısı
 * yapıştırılırsa o açılır.
 */
@Composable
fun SearchScreen(
    local: LibraryViewModel,
    collections: CollectionViewModel,
    youTube: YouTubeViewModel,
    songs: SongActions,
    onLink: (String) -> Unit,
    onPlay: (List<YouTubeVideo>, YouTubeVideo) -> Unit,
    onMore: (YouTubeVideo) -> Unit,
    onDownload: (YouTubeVideo) -> Unit,
    onList: (String) -> Unit,
    onYouTubeList: (String) -> Unit,
    onCollection: (CollectionRef) -> Unit,
    swipe: VideoSwipe,
    discoverModel: DiscoverViewModel = viewModel(),
) {
    val query by local.query.collectAsStateWithLifecycle()
    val words by local.lyricHits.collectAsStateWithLifecycle()
    val results by local.results.collectAsStateWithLifecycle()
    val library by local.songs.collectAsStateWithLifecycle()
    val shelf by collections.shelf.collectAsStateWithLifecycle()
    val found by youTube.results.collectAsStateWithLifecycle()
    val have by youTube.have.collectAsStateWithLifecycle()
    val pending by youTube.pending.collectAsStateWithLifecycle()
    val discover by discoverModel.discover.collectAsStateWithLifecycle()
    val recent by discoverModel.recent.collectAsStateWithLifecycle()
    val focus = LocalFocusManager.current
    var part by rememberSaveable { mutableStateOf(SearchPart.ALL) }
    LaunchedEffect(Unit) { discoverModel.weigh() }
    LaunchedEffect(query) { youTube.type(query); if (query.isBlank()) part = SearchPart.ALL }
    val text = query.trim()
    val mine = results.orEmpty()
    val places = remember(text, shelf) { LibraryFind.shelf(text, shelf.orEmpty()) }
    val best = remember(text, mine, words, found) { SearchPlan.best(text, mine, words, found) }

    val playMine = { list: List<SongListItem>, song: SongListItem ->
        discoverModel.remember(RecentFind(RecentFind.Kind.SONG, song.id.toString(), song.title, song.artist), text)
        songs.play(list, song, PlayContext("search", text))
    }
    val playOnline = { list: List<YouTubeVideo>, video: YouTubeVideo ->
        discoverModel.remember(RecentFind(RecentFind.Kind.ONLINE, video.id, video.title, video.channel, video.thumbnail, video.durationMs), text)
        onPlay(list, video)
    }
    val openCatalog = { one: CatalogList ->
        val kind = if ("artist-" in one.id) RecentFind.Kind.ARTIST else RecentFind.Kind.ALBUM
        discoverModel.remember(RecentFind(kind, one.id, one.title, one.subtitle, one.coverUrl), text)
        focus.clearFocus()
        onList(one.id)
    }
    val openList = { one: CatalogList ->
        discoverModel.remember(RecentFind(RecentFind.Kind.LIST, one.id, one.title, one.subtitle, one.coverUrl), text)
        focus.clearFocus()
        onYouTubeList(one.id)
    }
    val openShelf = { one: ShelfEntry ->
        discoverModel.remember(RecentFind(RecentFind.Kind.SHELF, "${one.type.dbName}:${one.id}", one.title, one.owner), text)
        focus.clearFocus()
        onCollection(CollectionRef(one.type, one.id))
    }

    Column(Modifier.imePadding()) {
        // Yazarken başlık çekilir, yer sonuçlara kalır.
        AnimatedVisibility(query.isEmpty(), enter = expandVertically(Motion.defaultSpatial()) + fadeIn(Motion.fade()), exit = shrinkVertically(Motion.defaultSpatial()) + fadeOut(Motion.fade())) {
            Text(stringResource(R.string.tab_search), Modifier.padding(16.dp, 16.dp, 16.dp, 8.dp), style = MaterialTheme.typography.headlineLarge)
        }
        SearchBox(
            query,
            suggestions = remember(discover) { discover.trending.mapNotNull { it.channel?.substringBefore(" & ") }.distinct().take(8) },
            onChange = { typed ->
                if (LinkParser.videoId(typed) != null || LinkParser.playlistId(typed) != null) {
                    focus.clearFocus()
                    local.setQuery("")
                    onLink(typed)
                } else {
                    local.setQuery(typed)
                }
            },
            onSearch = {
                focus.clearFocus()
                if (text.length >= 2) discoverModel.remember(RecentFind.word(text))
                youTube.type(query, now = true)
            },
            onLeave = { focus.clearFocus(); local.setQuery("") },
        )
        AnimatedVisibility(query.isNotBlank(), enter = expandVertically(Motion.defaultSpatial()) + fadeIn(Motion.fade()), exit = shrinkVertically(Motion.defaultSpatial()) + fadeOut(Motion.fade())) { PartChips(part) { part = it } }
        val list = rememberLazyListState()
        // Yeni aramada ve bölüm değişince en iyi sonuç görünsün.
        LaunchedEffect(query, part) { list.scrollToItem(0) }
        LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(bottom = 28.dp + LocalBottomSpace.current)) {
            // Liste ilk görünen satıra tutunur; hep duran bu satır, sonradan gelen bölümler onu aşağı itmesin diye.
            item("top") { Spacer(Modifier.height(1.dp)) }
            if (query.isBlank()) {
                discoverPage(discover, youTube::thumbnail, onPlay, onList) {
                    if (recent.isNotEmpty() && library != null && shelf != null) {
                        val known = remember(library) { library?.songs.orEmpty().associateBy { it.id } }
                        val rows = remember(shelf) { shelf.orEmpty().associateBy { "${it.type.dbName}:${it.id}" } }
                        RecentFinds(recent, known, rows, youTube::thumbnail, discoverModel::forget) { one ->
                            when (one.kind) {
                                RecentFind.Kind.WORD -> { local.setQuery(one.id); youTube.type(one.id, now = true) }
                                RecentFind.Kind.SONG -> recent.filter { it.kind == RecentFind.Kind.SONG }.mapNotNull { known[it.id.toLongOrNull()] }.let { all -> all.find { it.id.toString() == one.id }?.let { songs.play(all, it, PlayContext("search", it.title)) } }
                                RecentFind.Kind.ONLINE -> recent.filter { it.kind == RecentFind.Kind.ONLINE }.map { YouTubeVideo(it.id, it.title, it.note, it.cover, it.lengthMs) }.let { all -> onPlay(all, all.first { it.id == one.id }) }
                                RecentFind.Kind.ARTIST, RecentFind.Kind.ALBUM -> onList(one.id)
                                RecentFind.Kind.LIST -> onYouTubeList(one.id)
                                RecentFind.Kind.SHELF -> rows[one.id]?.let { onCollection(CollectionRef(it.type, it.id)) }
                            }
                        }
                    }
                }
                return@LazyColumn
            }
            val load = youTube::thumbnail
            val whole = part == SearchPart.ALL

            if (whole && best != null) item("best") {
                when (best) {
                    is Best.Mine -> best.song.let { song ->
                        BestCard(
                            stringResource(if (best.line == null) R.string.best_mine else R.string.best_word), song.title, song.artist, best.line, text, false, Modifier.animateItem(),
                            { Cover(song.coverKey, song.coverColor, it, large = true) }, { Cover(song.coverKey, song.coverColor, it) },
                            { playMine(mine.ifEmpty { listOf(song) }.let { if (song in it) it else listOf(song) + it }, song) }, { playMine(mine.let { if (song in it) it else listOf(song) + it }, song) }, { songs.openMenu(song, null) },
                        )
                    }
                    is Best.Online -> best.video.let { video ->
                        val all = if (video in found.shown) found.shown else listOf(video)
                        BestCard(
                            stringResource(if (best.line == null) R.string.best_result else R.string.best_word), namesOf(video).title, namesOf(video).artist, best.line, text, false, Modifier.animateItem(),
                            { Thumbnail(video, load, it) }, { RemoteImage(video.thumbnail, load, it) }, { playOnline(all, video) }, { playOnline(all, video) }, { onMore(video) },
                        )
                    }
                    is Best.Artist -> best.artist.let { artist ->
                        val own = found.shown.filter { TextKey.norm(artist.title) in TextKey.norm(it.channel.orEmpty()) }
                        BestCard(
                            stringResource(R.string.find_artist), artist.title, null, null, text, true, Modifier.animateItem(),
                            { RemoteImage(artist.coverUrl, load, it) }, { RemoteImage(artist.coverUrl, load, it) }, { openCatalog(artist) }, { own.firstOrNull()?.let { playOnline(own, it) } ?: openCatalog(artist) }, null,
                        )
                    }
                }
            }

            // Sözle arayan önce sözleri görsün.
            val spoken = best is Best.Mine && best.line != null || best is Best.Online && best.line != null
            fun lyrics() {
                val inWords = if (whole) words.filter { hit -> mine.none { it.id == hit.song.id } && hit.song.id != (best as? Best.Mine)?.song?.id } else words
                // Karttaki bir daha yazılmaz.
                val heard = if (whole) found.spoken.filter { it.first.id != (best as? Best.Online)?.video?.id } else found.spoken
                val total = inWords.size + heard.size
                if (total == 0) return
                item("lyrics") { PartHeading(R.string.search_lyrics, total.takeIf { whole && inWords.size > LYRIC_PREVIEW }, { part = SearchPart.LYRICS }.takeIf { whole && inWords.size > LYRIC_PREVIEW }) }
                items(if (whole) inWords.take(LYRIC_PREVIEW) else inWords, key = { "w${it.song.id}" }) { hit ->
                    WordRow(hit.song.title, hit.song.artist, hit.line, text, Modifier.animateItem(Motion.fade(), null, Motion.fade()), { Cover(hit.song.coverKey, hit.song.coverColor, it) }, { songs.openMenu(hit.song, null) }) {
                        playMine(inWords.map { it.song }, hit.song)
                    }
                }
                items(heard, key = { "s${it.first.id}" }) { (video, line) ->
                    WordRow(namesOf(video).title, namesOf(video).artist, line, text, Modifier.animateItem(Motion.fade(), null, Motion.fade()), { Thumbnail(video, load, it) }, { onMore(video) }) { playOnline(found.spoken.map { it.first }, video) }
                }
            }
            if (spoken && whole) lyrics()

            if (whole || part == SearchPart.PHONE) {
                val rest = if (whole) mine.filter { (best as? Best.Mine)?.song?.id != it.id } else mine
                val own = if (whole) places.take(2) else places
                if (rest.isNotEmpty() || own.isNotEmpty()) {
                    item("local") { PartHeading(R.string.search_local, rest.size.takeIf { whole && it > LOCAL_PREVIEW }, { part = SearchPart.PHONE }.takeIf { whole && (rest.size > LOCAL_PREVIEW || places.size > own.size) }) }
                    items(own, key = { "p${it.type}${it.id}" }) { one -> ShelfRow(one, Modifier.animateItem(Motion.fade(), Motion.defaultSpatial(), Motion.fade())) { openShelf(one) } }
                    items(if (whole) rest.take(LOCAL_PREVIEW) else rest, key = { it.id }) { song ->
                        // Yazdıkça kalan sonuçlar yerine kayar.
                        SongRow(song, songs, { playMine(mine, song) }, Modifier.animateItem(Motion.fade(), Motion.defaultSpatial(), Motion.fade()))
                    }
                }
            }
            if (whole && found.artists.size > (if (best is Best.Artist) 1 else 0)) item("artists") { Artists(found.artists.filter { it != (best as? Best.Artist)?.artist }, load, openCatalog) }
            if (whole || part == SearchPart.SONGS) onlineSongs(found, whole, (best as? Best.Online)?.video?.takeIf { whole }, mine, have, pending, swipe, youTube, playOnline, onMore, onDownload) { part = SearchPart.SONGS }
            if (!spoken && whole || part == SearchPart.LYRICS) lyrics()
            when (part) {
                SearchPart.ALL -> {
                    if (found.albums.isNotEmpty()) item("albums") { Albums(found.albums, load, openCatalog) }
                    val first = found.shown.firstOrNull()
                    if (!spoken && (first != null || found.artists.isNotEmpty())) item("mixes") {
                        PartHeading(R.string.mix_shelf)
                        FoundMixes(text, first, found.artists, { focus.clearFocus() })
                    }
                    if (found.lists.isNotEmpty()) {
                        item("youtube lists") { PartHeading(R.string.youtube_lists, null, { part = SearchPart.LISTS }.takeIf { found.lists.size > 3 }) }
                        items(found.lists.take(3), key = { "l${it.id}" }) { one -> ListRow(one, load) { openList(one) } }
                    }
                }
                SearchPart.ARTISTS, SearchPart.ALBUMS -> {
                    val round = part == SearchPart.ARTISTS
                    val own = places.filter { it.type == if (round) CollectionType.ARTIST else CollectionType.ALBUM }
                    if (own.isNotEmpty()) item("own") { PartHeading(R.string.search_local) }
                    items(own, key = { "p${it.type}${it.id}" }) { one -> ShelfRow(one, Modifier.animateItem()) { openShelf(one) } }
                    val all = if (round) found.artists else found.albums
                    if (all.isNotEmpty() && own.isNotEmpty()) item("online places") { PartHeading(R.string.find_online) }
                    items(all, key = { "c${it.id}" }) { one -> CatalogRow(one, round, load, Modifier.animateItem()) { openCatalog(one) } }
                    if (own.isEmpty() && all.isEmpty()) nothing(found, text)
                }
                SearchPart.LISTS -> {
                    val own = places.filter { it.type == CollectionType.PLAYLIST }
                    if (own.isNotEmpty()) item("own") { PartHeading(R.string.search_local) }
                    items(own, key = { "p${it.type}${it.id}" }) { one -> ShelfRow(one, Modifier.animateItem()) { openShelf(one) } }
                    if (found.lists.isNotEmpty()) item("youtube lists") { PartHeading(R.string.youtube_lists) }
                    items(found.lists, key = { "l${it.id}" }) { one -> ListRow(one, load) { openList(one) } }
                    if (own.isEmpty() && found.lists.isEmpty()) nothing(found, text)
                }
                SearchPart.PHONE -> if (mine.isEmpty() && places.isEmpty()) item("nothing") { EmptyState(R.drawable.ic_search, stringResource(R.string.library_nothing, text)) }
                SearchPart.LYRICS -> if (words.isEmpty() && found.spoken.isEmpty()) {
                    if (found.searching || found.searchingVideos) item("ghosts") { GhostRows(4) } else item("nothing") { EmptyState(R.drawable.ic_lyrics, stringResource(R.string.find_words_hint)) }
                }
                SearchPart.SONGS -> Unit
            }
        }
    }
}

/** Videonun adından ayıklanan sanatçı ve şarkı; katalog şarkısında zaten ayrıdır. */
private fun namesOf(video: YouTubeVideo) = if (OnlineUri.isCatalog(video.id)) TitleRules.Split(video.channel.orEmpty(), video.title) else TitleRules.split(video.title, video.channel.orEmpty())

/** Seçilen bölümde bir şey yok: ararken gölge satırlar, bitince açıklama. */
private fun LazyListScope.nothing(found: OnlineResults, text: String) {
    if (found.searching || found.searchingVideos) item("ghosts") { GhostRows(5) }
    else item("nothing") { EmptyState(R.drawable.ic_search, stringResource(if (found.offline) R.string.find_offline else R.string.find_nothing, text)) }
}

/** Hap biçimli kutu; boşken içinde herkesin dinlediği sanatçılar sırayla görünür. */
@Composable
private fun SearchBox(query: String, suggestions: List<String>, onChange: (String) -> Unit, onSearch: () -> Unit, /** Aramayı bırakıp göz atma sayfasına döner. */ onLeave: () -> Unit) {
    var typing by remember { mutableStateOf(false) }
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
        leadingIcon = {
            Crossfade(typing || query.isNotEmpty(), Modifier.padding(start = 4.dp), Motion.fade(), label = "geri") { back ->
                if (back) IconAction(R.drawable.ic_back, stringResource(R.string.find_leave), onLeave)
                else Box(Modifier.size(48.dp), Alignment.Center) { Icon(painterResource(R.drawable.ic_search), null) }
            }
        },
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
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).onFocusChanged { typing = it.isFocused }.snowy(15, 28.dp, 8.dp),
    )
}

@Composable
private fun Artists(artists: List<CatalogList>, load: suspend (String) -> File?, onOpen: (CatalogList) -> Unit) = Column {
    PartHeading(R.string.section_artists)
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        items(artists, key = { it.id }) { artist ->
            val source = remember { MutableInteractionSource() }
            Column(
                Modifier.animateItem().width(92.dp).pressScale(source, 0.94f).clickable(source, null, role = Role.Button) { onOpen(artist) },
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
private fun Albums(albums: List<CatalogList>, load: suspend (String) -> File?, onOpen: (CatalogList) -> Unit) = Column {
    PartHeading(R.string.section_albums)
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        items(albums, key = { it.id }) { album ->
            val source = remember { MutableInteractionSource() }
            Column(Modifier.animateItem().width(138.dp).pressScale(source, 0.96f).clickable(source, null, role = Role.Button) { onOpen(album) }) {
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
    /** Yalnız ilk birkaçı; kalanı kendi bölümünde. */
    short: Boolean,
    /** Yukarıdaki kartta duran. */
    best: YouTubeVideo?,
    mine: List<SongListItem>,
    have: (YouTubeVideo) -> Boolean,
    pending: Set<String>,
    swipe: VideoSwipe,
    viewModel: YouTubeViewModel,
    onPlay: (List<YouTubeVideo>, YouTubeVideo) -> Unit,
    onMore: (YouTubeVideo) -> Unit,
    onDownload: (YouTubeVideo) -> Unit,
    onAll: () -> Unit,
) {
    // Telefonda olan, kitaplık bölümünde zaten görünüyor.
    val shown = mine.take(LOCAL_PREVIEW + 1).mapTo(HashSet()) { SearchTaste.key(it.title, it.artist) }
    val all = found.shown.filter { it.id != best?.id && (!short || SearchTaste.key(it.title, it.channel) !in shown) }
    val rest = if (short) all.take(SONG_PREVIEW) else all
    val waiting = found.searching || found.searchingVideos
    if (rest.isNotEmpty() || waiting) item("online") { PartHeading(R.string.section_songs, null, onAll.takeIf { short && all.size > SONG_PREVIEW }) }
    items(rest, key = { "y${it.id}" }) { video ->
        VideoRow(video, viewModel::thumbnail, { onPlay(found.shown, video) }, Modifier.animateItem(Motion.fade(), Motion.defaultSpatial(), Motion.fade()), swipe) {
            DownloadButton(video, have(video), video.id in pending) { onDownload(video) }
            if (video.available) {
                IconAction(R.drawable.ic_more, stringResource(R.string.video_more, video.shownTitle()), { onMore(video) }, size = 40.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    if (waiting) {
        if (rest.isEmpty()) item("ghosts") { GhostRows(if (short) 4 else 7) }
        else if (!found.searching) item("loading") {
            Column(Modifier.padding(16.dp, 10.dp), Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.search_also_youtube), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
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
    } else if (found.shown.isEmpty() && found.query.isNotEmpty() && (!short || mine.isEmpty() && best == null)) {
        item("empty") { EmptyState(R.drawable.ic_search, stringResource(R.string.find_nothing, found.query)) }
    }
    if (!short && found.next != null && !found.searching) {
        item("more") { TextButton(viewModel::moreResults, Modifier.padding(horizontal = 8.dp)) { Text(stringResource(R.string.load_more)) } }
    }
}
