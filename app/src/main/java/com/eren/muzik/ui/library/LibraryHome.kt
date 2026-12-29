package com.eren.muzik.ui.library

import com.eren.muzik.ui.theme.Skin
import com.eren.muzik.ui.theme.Ink
import com.eren.muzik.ui.tablet.LocalTabletShape
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eren.muzik.R
import com.eren.muzik.data.CollectionType
import com.eren.muzik.data.ShelfEntry
import com.eren.muzik.data.SmartList
import com.eren.muzik.data.SmartShelf
import com.eren.muzik.player.PlayContext
import com.eren.muzik.ui.SongActions
import com.eren.muzik.ui.collection.CollectionRef
import com.eren.muzik.ui.collection.CollectionViewModel
import com.eren.muzik.ui.collection.Collage
import com.eren.muzik.ui.collection.NameDialog
import com.eren.muzik.data.title
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.components.EmptyState
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.components.LocalBottomSpace
import com.eren.muzik.ui.components.pressScale
import com.eren.muzik.ui.components.snowyCard
import com.eren.muzik.ui.radio.PastMixes
import com.eren.muzik.ui.components.SongRow
import com.eren.muzik.ui.theme.Brand
import com.eren.muzik.ui.theme.BrandInk
import com.eren.muzik.ui.theme.CoverShape

/** Ana sayfada görünen liste sayısı; gerisi "Tümü"nün arkasında. */
private const val FEW = 5

/**
 * Süzgeç seçili değilken kitaplık: hep aynı yerde duran dört kutu, sonra listelerin, albümlerin ve kendini güncelleyen
 * listeler. Her bölümden birkaçı görünür, tamamı kendi sayfasındadır; en son dinlenen önce gelir.
 */
@Composable
internal fun LibraryHome(
    songCount: Int,
    collections: CollectionViewModel,
    onSongs: () -> Unit,
    onLists: () -> Unit,
    onAlbums: () -> Unit,
    onOpen: (CollectionRef) -> Unit,
) {
    val shelf by collections.shelf.collectAsStateWithLifecycle()
    val liked by collections.likedCount.collectAsStateWithLifecycle()
    fun smart(list: SmartList) = CollectionRef(CollectionType.SMART, list.name)
    val smarts by collections.smart.collectAsStateWithLifecycle()
    val lists = collections.lists.collectAsStateWithLifecycle().value.orEmpty()
    // Tek şarkılık albüm kalabalık eder; kendi süzgecinde görünür.
    val albums = remember(shelf) { shelf.orEmpty().filter { it.type == CollectionType.ALBUM && it.count > 1 }.take(12) }
    var naming by remember { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 28.dp + LocalBottomSpace.current)) {
        item("boxes") {
            Column(Modifier.padding(16.dp, 10.dp, 16.dp, 4.dp), Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FixedBox(R.drawable.ic_heart_filled, R.string.liked_songs, liked, Brand, BrandInk, Modifier.weight(1f)) { onOpen(CollectionRef(CollectionType.LIKED)) }
                    FixedBox(R.drawable.ic_download, R.string.tab_downloads, smarts?.get(SmartList.DOWNLOADED)?.count, Color(0xFF2E7D5B), Ink, Modifier.weight(1f)) { onOpen(smart(SmartList.DOWNLOADED)) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FixedBox(R.drawable.ic_note, R.string.library_all, songCount, Color(0xFF3E5BB5), Ink, Modifier.weight(1f), onSongs)
                    FixedBox(R.drawable.ic_add, R.string.smart_month_short, smarts?.get(SmartList.MONTH)?.count, Color(0xFFB5593E), Ink, Modifier.weight(1f)) { onOpen(smart(SmartList.MONTH)) }
                }
            }
        }
        item("lists title") {
            Heading(R.string.section_playlists, onLists.takeIf { lists.size > FEW }) { IconAction(R.drawable.ic_add, stringResource(R.string.new_playlist), { naming = true }) }
        }
        if (shelf != null && lists.isEmpty()) item("no lists") {
            Text(stringResource(R.string.library_no_lists), Modifier.padding(16.dp, 0.dp, 16.dp, 8.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
        items(lists.take(FEW), key = { "l${it.id}" }) { one -> ShelfRow(one, Modifier.animateItem()) { onOpen(CollectionRef(one.type, one.id)) } }
        item("mixes") { PastMixes({ Heading(it) }) }
        if (albums.isNotEmpty()) {
            item("albums title") { Heading(R.string.section_albums, onAlbums) }
            item("albums") {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(albums, key = { it.id }) { one -> AlbumCard(one) { onOpen(CollectionRef(one.type, one.id)) } }
                }
            }
        }
        item("smart title") { Heading(R.string.library_smart) }
        item("smart") {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                items(listOf(SmartList.TOP, SmartList.UNHEARD, SmartList.FORGOTTEN, SmartList.LOSSLESS), key = { it.name }) { list ->
                    val source = remember { MutableInteractionSource() }
                    val inside = smarts?.get(list) ?: SmartShelf()
                    Column(Modifier.width(132.dp).pressScale(source).clickable(source, null, role = Role.Button) { onOpen(smart(list)) }) {
                        SmartArt(list, inside.covers, Modifier.size(132.dp).snowyCard(list.name, 10.dp, 6.dp), large = true)
                        Text(stringResource(list.title), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(pluralStringResource(R.plurals.song_count, inside.count, inside.count), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                    }
                }
            }
        }
    }
    if (naming) {
        NameDialog(
            stringResource(R.string.new_playlist), "",
            onDone = { name -> naming = false; collections.create(name) { onOpen(CollectionRef(CollectionType.PLAYLIST, it.toString())) } },
            onDismiss = { naming = false },
        )
    }
}

/** Yeri hiç değişmeyen kutu: renkli simge, ad ve sayı. */
@Composable
private fun FixedBox(icon: Int, title: Int, count: Int?, ground: Color, ink: Color, modifier: Modifier, onOpen: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    // Büyük ekranda sayfa telefonunkinden dardır; adlar kesilmesin.
    val narrow = LocalTabletShape.current != null
    Row(
        modifier.pressScale(source).snowyCard(title, 16.dp, 6.dp).clip(RoundedCornerShape(16.dp)).background(Ink.copy(alpha = 0.09f)).clickable(source, null, role = Role.Button, onClick = onOpen).heightIn(min = 60.dp).padding(8.dp),
        Arrangement.spacedBy(if (narrow) 8.dp else 10.dp), Alignment.CenterVertically,
    ) {
        Box(Modifier.size(if (narrow) 36.dp else 44.dp).background(Skin.paint?.secondaryContainer ?: ground, RoundedCornerShape(if (Skin.flat) 14.dp else 10.dp)), Alignment.Center) { Icon(painterResource(icon), null, Modifier.size(21.dp), tint = Skin.paint?.onSecondaryContainer ?: ink) }
        Column(Modifier.weight(1f)) {
            Text(stringResource(title), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (count != null) Text(pluralStringResource(R.plurals.song_count, count, count), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, maxLines = 1)
        }
    }
}

@Composable
private fun Heading(text: Int, onAll: (() -> Unit)? = null, action: @Composable () -> Unit = {}) = Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 16.dp, top = 10.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(stringResource(text), Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
    if (onAll != null) TextButton(onAll) { Text(stringResource(R.string.library_see_all)) }
    action()
}

@Composable
internal fun ShelfRow(one: ShelfEntry, modifier: Modifier, onOpen: () -> Unit) = Row(
    modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpen).padding(16.dp, 6.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
) {
    val round = one.type == CollectionType.ARTIST
    if (one.type == CollectionType.PLAYLIST) Collage(one.covers, Modifier.size(56.dp).snowyCard(one.title, 10.dp, 4.dp), false, CoverShape)
    else Cover(one.covers.firstOrNull()?.first, one.covers.firstOrNull()?.second, Modifier.size(56.dp), false, if (round) CircleShape else CoverShape, crop = round)
    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
        Text(one.title, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        val count = pluralStringResource(R.plurals.song_count, one.count, one.count)
        Text(listOfNotNull(one.owner, count).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun AlbumCard(one: ShelfEntry, onOpen: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Column(Modifier.width(124.dp).pressScale(source).clickable(source, null, role = Role.Button, onClick = onOpen)) {
        Cover(one.covers.firstOrNull()?.first, one.covers.firstOrNull()?.second, Modifier.fillMaxWidth().aspectRatio(1f).snowyCard(one.title, 10.dp, 5.dp), false, CoverShape)
        Text(one.title, Modifier.padding(top = 7.dp), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        one.owner?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
}

/** Kitaplığın kendi arama kutusu. */
@Composable
internal fun LibrarySearchBox(text: String, onText: (String) -> Unit) {
    val focus = LocalFocusManager.current
    TextField(
        text, { onText(it.take(80)) }, Modifier.fillMaxWidth().padding(16.dp, 4.dp, 16.dp, 8.dp).snowyCard("kitaplıkta ara", 28.dp, 7.dp),
        placeholder = { Text(stringResource(R.string.library_find), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { Icon(painterResource(R.drawable.ic_search), null, Modifier.padding(start = 6.dp)) },
        trailingIcon = { if (text.isNotEmpty()) IconAction(R.drawable.ic_close, stringResource(R.string.clear_search), { onText("") }) },
        singleLine = true, shape = CircleShape, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions { focus.clearFocus() },
        colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, focusedContainerColor = Ink.copy(alpha = 0.14f), unfocusedContainerColor = Ink.copy(alpha = 0.09f)),
    )
}

/** Yazınca: listeler, albümler ve sanatçılar bir arada, altında şarkılar. */
@Composable
internal fun LibraryResults(text: String, library: LibraryViewModel, collections: CollectionViewModel, songs: SongActions, onOpen: (CollectionRef) -> Unit) {
    val shelf by collections.shelf.collectAsStateWithLifecycle()
    val found by library.found.collectAsStateWithLifecycle()
    val places = remember(text, shelf) { LibraryFind.shelf(text, shelf.orEmpty()) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 4.dp, bottom = 28.dp + LocalBottomSpace.current)) {
        if (found.isEmpty() && places.isEmpty()) item("none") { EmptyState(R.drawable.ic_search, stringResource(R.string.library_nothing, text.trim())) }
        items(places.take(4), key = { "${it.type}${it.id}" }) { one -> ShelfRow(one, Modifier.animateItem()) { onOpen(CollectionRef(one.type, one.id)) } }
        if (found.isNotEmpty()) item("songs title") { Heading(R.string.section_songs) }
        items(found, key = { it.id }) { song -> SongRow(song, songs, { songs.play(found, song, PlayContext("search", text.trim())) }) }
    }
}
