package com.eren.muzik.pc.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eren.muzik.R
import com.eren.muzik.core.TextKey
import com.eren.muzik.data.CollectionType
import com.eren.muzik.data.SmartList
import com.eren.muzik.data.SongListItem
import com.eren.muzik.data.SongSort
import com.eren.muzik.data.title
import com.eren.muzik.pc.PcContainer
import com.eren.muzik.player.PlayContext
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.theme.ReadableColor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

enum class Source(val title: Int) { ARTISTS(R.string.pc_artists), LISTS(R.string.pc_lists_short), FOLDERS(R.string.pc_folders_short) }

/** İlk sütunun satırı. [id] boşsa bütün şarkılar. */
data class Pick(val type: CollectionType?, val id: String, val title: String, val count: Int, val covers: List<Pair<String, Int?>>, val icon: Int? = null)

/** Sütunların seçimi; başka sayfaya gidip dönünce yerindedir. */
class ColumnsState {
    var source by mutableStateOf(Source.ARTISTS)
    var first by mutableStateOf<Pick?>(null)

    /** Seçilen albüm; null ise sanatçının bütün şarkıları. */
    var album by mutableStateOf<String?>(null)
    var filter by mutableStateOf("")

    /** Klavye hangi sütunda. */
    var column by mutableIntStateOf(0)
    var song by mutableIntStateOf(-1)
    val lists = List(3) { LazyListState() }

    fun choose(pick: Pick) {
        if (pick == first) return
        first = pick
        album = null
        filter = ""
        song = -1
    }
}

private fun PcContainer.picks(source: Source, text: (Int) -> String): Flow<List<Pick>> = when (source) {
    Source.ARTISTS -> collections.artists.map { rows -> rows.map { Pick(CollectionType.ARTIST, it.id, it.title, it.count, listOfNotNull(it.coverKey?.let { key -> key to it.coverColor })) } }
    Source.FOLDERS -> collections.folders.map { rows -> rows.map { Pick(CollectionType.FOLDER, it.id, it.title, it.count, listOfNotNull(it.coverKey?.let { key -> key to it.coverColor })) } }
    Source.LISTS -> combine(collections.playlists, collections.likedCount) { lists, liked ->
        listOf(Pick(CollectionType.LIKED, "", text(R.string.liked_songs), liked, emptyList(), R.drawable.ic_heart_filled)) +
            lists.map { list -> Pick(CollectionType.PLAYLIST, "${list.id}", list.name, list.count, list.covers.map { it.coverKey to it.coverColor }) } +
            SmartList.entries.map { Pick(CollectionType.SMART, it.name, text(it.title), -1, emptyList(), R.drawable.ic_smart) }
    }
}

/**
 * Dosya gezer gibi: solda sanatçı, liste ya da klasör; yanında albümleri; en sağda şarkıları. Hiç geri dönmeden her
 * yere bakılır. Oklarla sütundan sütuna ve satırdan satıra gezilir, Enter çalar.
 */
@Composable
fun ColumnsPage() {
    val shell = LocalShell.current
    val app = shell.app
    val at = shell.columns
    val everything = Pick(null, "", stringResource(R.string.library_all), -1, emptyList(), R.drawable.ic_note)
    val found by remember(at.source) { app.picks(at.source) { shell.text(it) } }.collectAsState(emptyList())
    val picks = remember(found, everything) { if (at.source == Source.ARTISTS) listOf(everything) + found else found }
    val first = at.first?.takeIf { pick -> picks.any { it.type == pick.type && it.id == pick.id } } ?: picks.firstOrNull()
    val albums by remember(first?.type, first?.id) { if (first?.type == CollectionType.ARTIST) app.collections.albumsOf(first.id.toLong()) else if (first != null && first.type == null) app.collections.albums else flowOf(emptyList()) }.collectAsState(emptyList())
    val album = at.album?.takeIf { id -> albums.any { it.id == id } }
    val sort by app.settings.songSort.collectAsState(SongSort.TITLE)
    val loaded by remember(first?.type, first?.id, album, sort) {
        when {
            first == null -> flowOf(emptyList())
            album != null -> app.collections.songs(CollectionType.ALBUM, album)
            first.type == null -> app.library.songs("").map(sort::apply)
            else -> app.collections.songs(first.type, first.id)
        }
    }.collectAsState(emptyList())
    val songs = remember(loaded, at.filter) { TextKey.norm(at.filter).let { key -> if (key.isEmpty()) loaded else loaded.filter { key in TextKey.norm("${it.title} ${it.artist.orEmpty()} ${it.album.orEmpty()}") } } }
    val from = if (album != null) PlayContext("album", album) else if (first?.type == null) PlayContext("all") else PlayContext(first.type.dbName, first.id)
    // Dar pencerede ya da sıra açıkken albüm sütunu çekilir; şarkı adları okunur kalır.
    val room = with(androidx.compose.ui.platform.LocalDensity.current) { androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.width.toDp() } - 76.dp - if (shell.queueOpen) 344.dp else 0.dp
    val middle = albums.isNotEmpty() && room >= 960.dp
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    fun play(song: SongListItem) = shell.play(songs, song, from)
    fun step(by: Int) {
        when (at.column) {
            0 -> picks.getOrNull((picks.indexOf(first) + by).coerceIn(0, picks.lastIndex.coerceAtLeast(0)))?.let(at::choose)
            1 -> albums.getOrNull((albums.indexOfFirst { it.id == album } + by).coerceIn(-1, albums.lastIndex)).let { at.album = it?.id; at.song = -1 }
            else -> at.song = (at.song + by).coerceIn(0, songs.lastIndex.coerceAtLeast(0))
        }
        val index = when (at.column) { 0 -> picks.indexOf(at.first); 1 -> albums.indexOfFirst { it.id == at.album } + 1; else -> at.song }
        val list = at.lists[at.column]
        app.scope.launch { if (list.layoutInfo.visibleItemsInfo.none { it.index == index && it.offset >= 0 && it.offset + it.size <= list.layoutInfo.viewportEndOffset - 120 }) list.animateScrollToItem((index - 3).coerceAtLeast(0)) }
    }
    Row(
        Modifier.fillMaxSize().padding(start = 4.dp, top = 14.dp, end = 14.dp, bottom = 0.dp).focusRequester(focus).onKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown || event.isCtrlPressed) return@onKeyEvent false
            when (event.key) {
                Key.DirectionDown -> step(1)
                Key.DirectionUp -> step(-1)
                Key.DirectionRight -> if (at.column < 2) { at.column = if (at.column == 0 && middle) 1 else 2; if (at.column == 2 && at.song < 0) at.song = 0 } else return@onKeyEvent false
                Key.DirectionLeft -> if (at.column > 0) at.column = if (at.column == 2 && middle) 1 else 0 else return@onKeyEvent false
                Key.Enter -> songs.getOrNull(at.song.coerceAtLeast(0))?.let(::play) ?: return@onKeyEvent false
                else -> return@onKeyEvent false
            }
            true
        }.focusable(),
        Arrangement.spacedBy(12.dp),
    ) {
        Pane(Modifier.width(272.dp), at.column == 0) {
            Row(Modifier.fillMaxWidth().padding(10.dp, 10.dp, 10.dp, 6.dp).clip(CircleShape).background(Faint).padding(3.dp)) {
                Source.entries.forEach { source ->
                    val on = source == at.source
                    Box(Modifier.weight(1f).clip(CircleShape).background(if (on) Color.White.copy(alpha = 0.16f) else Color.Transparent).clickable(role = Role.Tab) { at.source = source; at.first = null; at.album = null; at.column = 0 }.height(32.dp), Alignment.Center) {
                        Text(stringResource(source.title), color = if (on) Color.White else Quiet, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            LazyColumn(Modifier.fillMaxSize(), at.lists[0], PaddingValues(8.dp, 4.dp, 8.dp, UnderBar)) {
                itemsIndexed(picks, key = { _, pick -> "${pick.type}${pick.id}" }) { _, pick -> PickLine(pick, pick == first) { at.choose(pick); at.column = 0; focus.requestFocus() } }
                if (at.source == Source.LISTS) item("new") { NewList() }
            }
        }
        if (middle) Pane(Modifier.width(286.dp), at.column == 1) {
            LazyColumn(Modifier.fillMaxSize(), at.lists[1], PaddingValues(10.dp, 10.dp, 10.dp, UnderBar), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                item("all") {
                    Selectable(album == null, null, { at.album = null; at.column = 1; focus.requestFocus() }) {
                        Column(Modifier.padding(12.dp, 10.dp)) {
                            Text(first?.title.orEmpty(), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(pluralStringResource(R.plurals.album_count, albums.size, albums.size), color = Quiet, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                itemsIndexed(albums, key = { _, row -> row.id }) { _, row ->
                    WithMenu({ listOf(Choice(R.drawable.ic_play, shell.text(R.string.play)) { shell.playAll(CollectionType.ALBUM, row.id) }, Choice(R.drawable.ic_forward, shell.text(R.string.pc_open_page)) { shell.open(Place.Collection(CollectionType.ALBUM, row.id)) }) }) {
                        Selectable(row.id == album, row.coverColor, { at.album = row.id; at.song = -1; at.column = 1; focus.requestFocus() }) {
                            Row(Modifier.padding(8.dp), Arrangement.spacedBy(13.dp), Alignment.CenterVertically) {
                                Cover(row.coverKey, row.coverColor, Modifier.size(92.dp), shape = RoundedCornerShape(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(row.title, style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text(row.subtitle ?: pluralStringResource(R.plurals.song_count, row.count, row.count), color = Quiet, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }
        Pane(Modifier.weight(1f), at.column == 2) {
            val title = albums.find { it.id == album }?.title ?: first?.title.orEmpty()
            BoxWithConstraints {
              val roomy = maxWidth > 620.dp
              Column {
                Row(Modifier.fillMaxWidth().padding(20.dp, 10.dp, 12.dp, 8.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(listOfNotNull(pluralStringResource(R.plurals.song_count, songs.size, songs.size), songs.sumOf { it.durationMs }.takeIf { it > 0 }?.let(::length)).joinToString(" · "), color = Quiet, style = MaterialTheme.typography.bodySmall)
                }
                    if (roomy) Field(at.filter, { at.filter = it }, stringResource(R.string.pc_filter), Modifier.width(190.dp))
                    ColumnTools(first, album, songs, sort, from)
                }
                // Dar sütunda arama ikinci satıra iner; ad okunur kalır.
                if (!roomy) Field(at.filter, { at.filter = it }, stringResource(R.string.pc_filter), Modifier.fillMaxWidth().padding(16.dp, 0.dp, 16.dp, 8.dp))
              }
            }
            if (songs.isEmpty() && first?.type == null && at.filter.isEmpty()) Blank(stringResource(R.string.pc_empty_title), stringResource(R.string.pc_empty_text)) { ChooseFolder() }
            LazyColumn(Modifier.fillMaxSize(), at.lists[2], PaddingValues(bottom = UnderBar)) {
                itemsIndexed(songs, key = { i, song -> "$i-${song.id}" }) { i, song ->
                    Box(if (at.column == 2 && i == at.song) Modifier.padding(horizontal = 8.dp).border(2.dp, Color.White.copy(alpha = 0.5f), RoundedCornerShape(14.dp)) else Modifier.padding(horizontal = 8.dp)) {
                        SongLine(song, i + 1, compact = true, extra = if (first?.type == CollectionType.PLAYLIST) listOf(Choice(R.drawable.ic_close, shell.text(R.string.remove_from_playlist)) { app.scope.launch { app.collections.remove(first.id.toLong(), listOf(song.id)) } }) else emptyList()) {
                            at.song = i
                            at.column = 2
                            play(song)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.ColumnTools(first: Pick?, album: String?, songs: List<SongListItem>, sort: SongSort, from: PlayContext) {
    val shell = LocalShell.current
    val app = shell.app
    if (first?.type == null && album == null) WithMenu({ SongSort.entries.map { by -> Choice(R.drawable.ic_sort, shell.text(by.label)) { app.scope.launch { app.settings.setSongSort(by) } } } }) { open -> IconAction(R.drawable.ic_sort, stringResource(sort.label), open) }
    IconAction(R.drawable.ic_shuffle, stringResource(R.string.play_mixed), { app.player.shuffleAll(songs.map { it.id }, from) })
    IconAction(R.drawable.ic_queue_add, stringResource(R.string.queue_all), { shell.queue(songs.map { it.id }) })
    if (first?.type != null) IconAction(R.drawable.ic_forward, stringResource(R.string.pc_open_page), { shell.open(if (album != null) Place.Collection(CollectionType.ALBUM, album) else Place.Collection(first.type, first.id)) })
    MainButton(stringResource(R.string.play), R.drawable.ic_play, songs.isNotEmpty()) { app.player.playInOrder(songs.map { it.id }, from) }
}

/** Sütunlar ekranın altına dek iner ve oynatıcının altında erir; son satır yine de onun üstüne çıkabilir. */
private val UnderBar = HazeHeight + 6.dp
private val PaneShape = RoundedCornerShape(26.dp, 26.dp, 0.dp, 0.dp)

/** Bir sütun; klavyenin durduğu sütunun kenarı hafifçe parlar. */
@Composable
private fun Pane(modifier: Modifier, active: Boolean, content: @Composable () -> Unit) {
    val rim by animateColorAsState(Color.White.copy(alpha = if (active) 0.16f else 0.04f), Motion.defaultEffects(), label = "sütun")
    Column(modifier.fillMaxHeight().clip(PaneShape).background(Color(0xFF1B1B1E).copy(alpha = 0.86f)).border(1.dp, rim, PaneShape)) { content() }
}

/** Seçilince kapağının renginde dolar. */
@Composable
private fun Selectable(on: Boolean, color: Int?, onClick: () -> Unit, content: @Composable () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val ground by animateColorAsState(if (on) Color(ReadableColor.background(color ?: 0xFF4A4946.toInt())) else Color.White.copy(alpha = if (hovered) 0.07f else 0f), Motion.defaultEffects(), label = "seçim")
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(ground).hoverable(source).clickable(source, null, role = Role.Button, onClick = onClick)) { content() }
}

@Composable
private fun PickLine(pick: Pick, on: Boolean, onClick: () -> Unit) {
    val shell = LocalShell.current
    val menu = {
        listOfNotNull(
            Choice(R.drawable.ic_play, shell.text(R.string.play)) { pick.type?.let { shell.playAll(it, pick.id) } ?: shell.app.scope.launch { } },
            pick.type?.let { type -> Choice(R.drawable.ic_forward, shell.text(R.string.pc_open_page)) { shell.open(Place.Collection(type, pick.id)) } },
        )
    }
    WithMenu(menu) {
        Selectable(on, pick.covers.firstOrNull()?.second, onClick) {
            Row(Modifier.padding(8.dp, 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                val round = if (pick.type == CollectionType.ARTIST) CircleShape else RoundedCornerShape(11.dp)
                if (pick.icon != null) Box(Modifier.size(42.dp).clip(round).background(Color.White.copy(alpha = 0.10f)), Alignment.Center) { Icon(painterResource(pick.icon), null, Modifier.size(19.dp)) }
                else if (pick.covers.size >= 4) Collage(pick.covers, Modifier.size(42.dp).clip(round))
                else Cover(pick.covers.firstOrNull()?.first, pick.covers.firstOrNull()?.second, Modifier.size(42.dp), shape = round, crop = true)
                Column(Modifier.weight(1f)) {
                    Text(pick.title, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (pick.count >= 0) Text(pluralStringResource(R.plurals.song_count, pick.count, pick.count), color = Color.White.copy(alpha = 0.62f), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun NewList() {
    val app = LocalShell.current.app
    var naming by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable(role = Role.Button) { naming = true }.padding(8.dp, 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(11.dp)).background(Faint), Alignment.Center) { Icon(painterResource(R.drawable.ic_add), null, Modifier.size(18.dp)) }
        Text(stringResource(R.string.new_playlist), color = Quiet, style = MaterialTheme.typography.labelLarge)
    }
    if (naming) AskName(stringResource(R.string.new_playlist), "", { naming = false }) { name -> app.scope.launch { app.collections.create(name) } }
}
