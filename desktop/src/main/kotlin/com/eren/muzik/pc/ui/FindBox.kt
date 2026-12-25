package com.eren.muzik.pc.ui

import com.eren.muzik.ui.components.mixIndex
import com.eren.muzik.ui.components.MixCard
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eren.muzik.R
import com.eren.muzik.core.TextKey
import com.eren.muzik.data.CollectionType
import com.eren.muzik.player.PlayContext
import com.eren.muzik.radio.RadioSeed
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.components.WaitingRing
import com.eren.muzik.youtube.LinkParser
import kotlinx.coroutines.launch

/** Kutudaki satır. */
private class Found(val key: String, val title: String, val note: String, val picture: @Composable (Modifier) -> Unit, val act: () -> Unit)

/** Yazıdan çıkan komut: "ses 40", "uyku 30". */
sealed interface Command {
    data class Volume(val percent: Int) : Command
    data class Sleep(val minutes: Int) : Command
    data object Pause : Command
    data object Resume : Command
    data object Next : Command
    data object Previous : Command
    data object Shuffle : Command

    companion object {
        private val NUMBER = Regex("(\\d{1,3})")

        fun of(text: String): Command? {
            val words = TextKey.norm(text)
            val number = NUMBER.find(words)?.value?.toInt()
            return when {
                words.startsWith("ses") && number != null -> Volume(number.coerceIn(0, 100))
                words.startsWith("uyku") && number != null && number > 0 -> Sleep(number.coerceAtMost(600))
                words in setOf("dur", "durdur", "duraklat", "sus") -> Pause
                words in setOf("cal", "devam", "devam et", "baslat") -> Resume
                words in setOf("sonraki", "gec", "atla") -> Next
                words in setOf("onceki", "geri") -> Previous
                words in setOf("karistir", "karisik") -> Shuffle
                else -> null
            }
        }
    }
}

/**
 * Her yerden açılan arama kutusu (Ctrl + F). Kitaplık her harfte, internet yazı durunca aranır; aynı yere komut ya da
 * DJ'den istek de yazılır. Oklarla gezilir, Enter açar.
 */
@Composable
fun FindBox() {
    val shell = LocalShell.current
    val app = shell.app
    val text = shell.query
    val key = remember(text) { TextKey.norm(text) }
    val local by remember(text) { app.library.songs(text) }.collectAsState(emptyList())
    val artists by app.collections.artists.collectAsState(emptyList())
    val online by app.search.results.collectAsState()
    val connected by app.online.collectAsState()
    LaunchedEffect(text) { app.search.type(text) }
    val rows = remember(text, local, artists, online, connected) {
        buildList<Pair<Int?, Found>> {
            if (key.isEmpty()) return@buildList
            fun symbol(icon: Int): @Composable (Modifier) -> Unit = { Box(it.clip(CircleShape).background(Color.White.copy(alpha = 0.12f)), Alignment.Center) { Icon(painterResource(icon), null, Modifier.size(19.dp)) } }
            LinkParser.playlistId(text)?.let { list -> add(null to Found("link", shell.text(R.string.pc_open_link), list, symbol(R.drawable.ic_list)) { shell.open(Place.YouTubeList(list, shell.text(R.string.youtube))) }) }
            Command.of(text)?.let { command ->
                val (name, icon) = when (command) {
                    is Command.Volume -> shell.text(R.string.pc_find_volume, command.percent) to R.drawable.ic_volume
                    is Command.Sleep -> shell.text(R.string.pc_find_sleep, command.minutes) to R.drawable.ic_moon
                    Command.Pause -> shell.text(R.string.pause) to R.drawable.ic_pause
                    Command.Resume -> shell.text(R.string.play) to R.drawable.ic_play
                    Command.Next -> shell.text(R.string.next) to R.drawable.ic_next
                    Command.Previous -> shell.text(R.string.previous) to R.drawable.ic_previous
                    Command.Shuffle -> shell.text(R.string.shuffle_everything) to R.drawable.ic_shuffle
                }
                add(null to Found("command", name, "", symbol(icon)) { shell.run(command) })
            }
            var head: Int? = R.string.pc_find_artists
            artists.filter { artist -> key.split(' ').all { " $it" in " ${TextKey.norm(artist.title)}" } }.sortedByDescending { it.count }.take(3).forEach { row ->
                add(head to Found("a${row.id}", row.title, shell.app.resources.getQuantityString(R.plurals.song_count, row.count, row.count), { Cover(row.coverKey, row.coverColor, it, shape = CircleShape, crop = true) }) { shell.open(Place.Collection(CollectionType.ARTIST, row.id)) })
                head = null
            }
            head = R.string.pc_find_local
            // Adı yazılanla başlayan önce; albümü ya da sanatçısı tutanlar arkada.
            val songs = local.filter { !it.missing }.sortedBy { song -> TextKey.norm(song.title).let { if (it.startsWith(key)) 0 else if (" $key" in it) 1 else 2 } }
            songs.take(6).forEach { song ->
                add(head to Found("s${song.id}", song.title, song.artist.orEmpty(), { Cover(song.coverKey, song.coverColor, it) }) { shell.play(songs, song, PlayContext("search")) })
                head = null
            }
            if (online.query == text.trim()) {
                head = R.string.pc_find_online
                online.shown.take(6).forEach { video ->
                    add(head to Found("v${video.id}", video.title, video.channel.orEmpty(), { Remote(video.thumbnail, it.clip(RoundedCornerShape(10.dp))) }) { shell.playOnline(online.shown, video, text.trim()) })
                    head = null
                }
                online.artists.take(2).forEach { artist -> add(null to Found("o${artist.id}", artist.title, shell.text(R.string.kind_artist), { Remote(artist.coverUrl, it.clip(CircleShape)) }) { shell.open(Place.Chart(artist.id)) }) }
                online.albums.take(2).forEach { album -> add(null to Found("o${album.id}", album.title, listOfNotNull(shell.text(R.string.kind_album), album.subtitle).joinToString(" · "), { Remote(album.coverUrl, it.clip(RoundedCornerShape(10.dp))) }) { shell.open(Place.Chart(album.id)) }) }
            }
            if (connected && key.length > 1) {
                add(R.string.pc_find_commands to Found("all", shell.text(R.string.pc_find_all, text.trim()), "", symbol(R.drawable.ic_search)) { shell.open(Place.Search) })
                add(null to Found("mix", shell.text(R.string.radio_of, text.trim()), "", symbol(R.drawable.ic_smart)) { app.radio.start(RadioSeed.Text(text.trim())); shell.tell(shell.text(R.string.radio_working, text.trim())) })
            }
            add((if (connected && key.length > 1) null else R.string.pc_find_commands) to Found("dj", shell.text(R.string.pc_find_ask_dj, text.trim()), "", symbol(R.drawable.ic_play)) { shell.open(Place.Dj); app.scope.launch { app.dj.ask(text.trim()) } })
        }
    }
    var at by remember(text) { mutableIntStateOf(0) }
    val list = rememberLazyListState()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    LaunchedEffect(at) { if (rows.isNotEmpty() && list.layoutInfo.visibleItemsInfo.none { it.index == at && it.offset + it.size <= list.layoutInfo.viewportEndOffset }) list.animateScrollToItem(at.coerceAtLeast(0)) }
    fun close() { shell.finding = false }
    fun choose(row: Found) {
        close()
        shell.query = ""
        row.act()
    }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)).clickable(null, null, onClick = ::close), Alignment.TopCenter) {
        Column(
            Modifier.padding(24.dp, 90.dp, 24.dp, 24.dp).widthIn(max = 720.dp).fillMaxWidth().shadow(50.dp, RoundedCornerShape(30.dp), ambientColor = Color.Black, spotColor = Color.Black).clip(RoundedCornerShape(30.dp)).background(MaterialTheme.colorScheme.surfaceContainerLow).clickable(null, null) {}
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (event.key) {
                        Key.DirectionDown -> at = (at + 1).coerceAtMost(rows.lastIndex.coerceAtLeast(0))
                        Key.DirectionUp -> at = (at - 1).coerceAtLeast(0)
                        Key.Enter -> rows.getOrNull(at)?.let { choose(it.second) }
                        Key.Escape -> close()
                        else -> return@onPreviewKeyEvent false
                    }
                    true
                },
        ) {
            Row(Modifier.fillMaxWidth().padding(26.dp, 20.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_search), null, Modifier.size(26.dp), Quiet)
                Box(Modifier.weight(1f), Alignment.CenterStart) {
                    val style = MaterialTheme.typography.titleLarge.copy(fontSize = 25.sp)
                    val hint = stringResource(R.string.pc_find_hint)
                    if (text.isEmpty()) Text(hint, color = Quiet, style = style, maxLines = 1)
                    BasicTextField(text, { shell.query = it.replace('\n', ' ') }, Modifier.fillMaxWidth().focusRequester(focus).named(hint), singleLine = true, textStyle = style.copy(color = Color.White), cursorBrush = SolidColor(Color.White))
                }
                if (online.searching || online.searchingVideos) WaitingRing(Modifier.size(24.dp), Color.White, 2.5.dp)
            }
            LazyColumn(Modifier.heightIn(max = 560.dp), list, PaddingValues(12.dp, 0.dp, 12.dp, 8.dp)) {
                itemsIndexed(rows, key = { _, row -> row.second.key }) { i, (head, row) ->
                    Column {
                        if (head != null) Text(stringResource(head), Modifier.padding(14.dp, 12.dp, 0.dp, 6.dp), Quiet, style = MaterialTheme.typography.labelMedium)
                        val source = remember { MutableInteractionSource() }
                        val hovered by source.collectIsHoveredAsState()
                        LaunchedEffect(hovered) { if (hovered) at = i }
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = if (i == at) 0.12f else 0f)).hoverable(source).clickable(role = Role.Button) { choose(row) }.padding(10.dp, 7.dp),
                            Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
                        ) {
                            row.picture(Modifier.size(44.dp))
                            Column(Modifier.weight(1f)) {
                                Text(row.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (row.note.isNotEmpty()) Text(row.note, color = Quiet, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
            Text(stringResource(R.string.pc_find_keys), Modifier.padding(26.dp, 8.dp, 26.dp, 16.dp), Quiet, style = MaterialTheme.typography.bodySmall)
        }
    }
}

fun Shell.run(command: Command) {
    val player = app.player
    when (command) {
        is Command.Volume -> player.volume.value = command.percent / 100f
        is Command.Sleep -> app.sleep.start(command.minutes)
        Command.Pause -> player.setPlaying(false)
        Command.Resume -> player.setPlaying(true)
        Command.Next -> player.next()
        Command.Previous -> player.previous()
        Command.Shuffle -> app.scope.launch { player.shuffleAll(app.songDao.known().filter { !it.missing }.map { it.id }, PlayContext("all")) }
    }
}

/** Çevrimiçi sonuçların tamamı. */
@Composable
fun SearchPage() {
    val shell = LocalShell.current
    val online by shell.app.search.results.collectAsState()
    val list = rememberLazyListState()
    val nearEnd = list.layoutInfo.visibleItemsInfo.lastOrNull()?.let { it.index >= list.layoutInfo.totalItemsCount - 5 } == true
    LaunchedEffect(nearEnd, online.shown.size) { if (nearEnd) shell.app.search.more() }
    LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(bottom = HazeHeight + 6.dp)) {
        item("title") { PageTitle(online.query, Modifier.padding(top = 14.dp)) { SideButton(stringResource(R.string.pc_search), R.drawable.ic_search) { shell.query = online.query; shell.find() } } }
        if (online.offline) item("offline") { Text(stringResource(R.string.pc_offline), Modifier.padding(horizontal = 28.dp), Quiet) }
        item("artists") { Shelf(stringResource(R.string.pc_artists), online.artists, { it.id }) { row -> Card(row.title, null, 130.dp, round = true, onOpen = { shell.open(Place.Chart(row.id)) }) { Remote(row.coverUrl, it) } } }
        item("mixes") {
            val radio by shell.app.radio.state.collectAsState()
            val best = online.shown.firstOrNull()
            Shelf(stringResource(R.string.mix_shelf), (listOfNotNull(best?.title) + online.artists.take(4).map { it.title } + online.query).filter { it.isNotBlank() }.distinct(), { it }) { name ->
                val artist = online.artists.find { it.title == name }
                val url = if (name == best?.title) best.thumbnail else artist?.coverUrl
                MixCard(if (artist != null) stringResource(R.string.mix_for, name) else name, stringResource(if (name == best?.title) R.string.mix_like else R.string.mix_endless), mixIndex(name), Modifier.size(186.dp, 200.dp), radio.working == name, url?.let { { place -> Remote(it, place) } }) {
                    shell.app.radio.start(if (name == best?.title) RadioSeed.Video(best) else RadioSeed.Text(name))
                }
            }
        }
        item("songs") { if (online.shown.isNotEmpty()) Heading(stringResource(R.string.pc_songs)) }
        itemsIndexed(online.shown, key = { _, video -> video.id }) { i, video -> VideoLine(video, i + 1) { shell.playOnline(online.shown, video, online.query) } }
        item("albums") { Shelf(stringResource(R.string.pc_albums), online.albums, { it.id }) { row -> Card(row.title, row.subtitle, onOpen = { shell.open(Place.Chart(row.id)) }) { Remote(row.coverUrl, it) } } }
        item("lists") { Shelf(stringResource(R.string.pc_youtube_lists), online.lists, { it.id }) { row -> Card(row.title, row.subtitle, onOpen = { shell.open(Place.YouTubeList(row.id, row.title)) }) { Remote(row.coverUrl, it) } } }
    }
}
