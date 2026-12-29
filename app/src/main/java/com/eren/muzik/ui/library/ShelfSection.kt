package com.eren.muzik.ui.library

import com.eren.muzik.ui.theme.OnSolid
import com.eren.muzik.ui.theme.Ink
import com.eren.muzik.ui.collection.label
import com.eren.muzik.ui.collection.ShelfSortSheet
import com.eren.muzik.ui.components.snowyCard
import androidx.compose.ui.layout.layout
import com.eren.muzik.ui.radio.PastMixes
import com.eren.muzik.ui.components.EmptyState
import com.eren.muzik.data.title
import com.eren.muzik.data.SmartList
import com.eren.muzik.data.SmartShelf
import androidx.compose.material3.TextButton
import com.eren.muzik.ui.theme.Brand
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.layout.offset
import androidx.compose.animation.Crossfade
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eren.muzik.R
import com.eren.muzik.core.TextKey
import com.eren.muzik.data.CollectionType
import com.eren.muzik.data.ShelfEntry
import com.eren.muzik.ui.collection.Collage
import com.eren.muzik.ui.collection.CollectionRef
import com.eren.muzik.ui.collection.CollectionViewModel
import com.eren.muzik.ui.collection.NameDialog
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.components.LocalBottomSpace
import com.eren.muzik.ui.components.pressScale
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.theme.CoverShape

/** Rafta duran bir şey: sabitlenenler ([entry] yok) ya da liste, albüm, sanatçı. */
private class ShelfItem(val key: String, val title: String, val detail: String, val pinned: Boolean, val entry: ShelfEntry?, val icon: Int?, val smart: SmartList? = null, val covers: List<Pair<String, Int?>> = emptyList(), val open: () -> Unit)

/**
 * Listeler, albümler ve sanatçılar tek rafta. [type] verilirse yalnız o tür. Üstte sıralama ve görünüm düğmesi; başta
 * hep yerinde duran "Beğendiklerim" ile "Bütün şarkılar".
 */
@Composable
internal fun ShelfSection(
    type: CollectionType?,
    songCount: Int,
    library: LibraryViewModel,
    collections: CollectionViewModel,
    onSongs: () -> Unit,
    onOpen: (CollectionRef) -> Unit,
    /** Başka uygulamadan liste getirme. */
    onTransfer: () -> Unit,
    /** Yanındaki telefonla paylaşma. */
    onShare: () -> Unit,
    /** Albümleri toplu düzenleme. */
    onTidy: () -> Unit,
) {
    val shelf by collections.shelf.collectAsStateWithLifecycle()
    val liked by collections.likedCount.collectAsStateWithLifecycle()
    val byName by library.byName.collectAsStateWithLifecycle()
    val grid by library.grid.collectAsStateWithLifecycle()
    var naming by remember { mutableStateOf(false) }

    val pinned = stringResource(R.string.kind_pinned)
    val fixed = if (type != null) emptyList() else listOf(
        ShelfItem("liked", stringResource(R.string.liked_songs), "$pinned · " + songs(liked ?: 0), true, null, R.drawable.ic_heart_filled) { onOpen(CollectionRef(CollectionType.LIKED)) },
        ShelfItem("all", stringResource(R.string.library_all), "$pinned · " + songs(songCount), true, null, R.drawable.ic_note, open = onSongs),
    )
    val kinds = mapOf(
        CollectionType.PLAYLIST to stringResource(R.string.kind_playlist), CollectionType.ALBUM to stringResource(R.string.kind_album),
        CollectionType.ARTIST to stringResource(R.string.kind_artist),
    )
    val lists by collections.lists.collectAsStateWithLifecycle()
    val smartShelves by collections.smart.collectAsStateWithLifecycle()
    val listSort by collections.shelfSort.collectAsStateWithLifecycle()
    var sorting by remember { mutableStateOf(false) }
    val shown = remember(shelf, type, byName, lists) {
        if (type == CollectionType.PLAYLIST) lists.orEmpty() else shelf.orEmpty()
            // Karışık rafta sanatçılar hiç durmaz, tek şarkılık albümler de kalabalık eder; kendi süzgeçlerinde görünürler.
            .filter { if (type == null) it.type == CollectionType.PLAYLIST || it.type == CollectionType.ALBUM && it.count > 1 else it.type == type }
            .let { list -> if (byName) list.sortedBy { TextKey.norm(it.title) } else list }
    }
    val own = fixed + shown.map { entry ->
        val kind = kinds.getValue(entry.type)
        val detail = when (entry.type) {
            CollectionType.ALBUM -> entry.owner?.let { "$kind · $it" } ?: kind
            else -> "$kind · " + songs(entry.count)
        }
        ShelfItem("${entry.type}${entry.id}", entry.title, detail, false, entry, null) { onOpen(CollectionRef(entry.type, entry.id)) }
    }
    // Kendi listelerinin altında; onları aşağı itmesin.
    val smart = if (type != CollectionType.PLAYLIST) emptyList() else SmartList.entries.map { list ->
        val inside = smartShelves?.get(list) ?: SmartShelf()
        ShelfItem("smart${list.name}", stringResource(list.title), stringResource(R.string.smart_line, songs(inside.count)), false, null, R.drawable.ic_smart, list, inside.covers) { onOpen(CollectionRef(CollectionType.SMART, list.name)) }
    }
    val bar = @Composable {
        Row(Modifier.fillMaxWidth().padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.clip(CircleShape).clickable(role = Role.Button) { if (type == CollectionType.PLAYLIST) sorting = true else library.setByName(!byName) }.heightIn(min = 48.dp).padding(horizontal = 10.dp),
                Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
            ) {
                Icon(painterResource(R.drawable.ic_sort), null, Modifier.size(18.dp))
                Text(stringResource(if (type == CollectionType.PLAYLIST) listSort.label else if (byName) R.string.sort_title else R.string.library_recent), style = MaterialTheme.typography.labelLarge)
            }
            Spacer(Modifier.weight(1f))
            if (type == CollectionType.ALBUM) TextButton(onTidy) { Text(stringResource(R.string.albums_tidy_short)) }
            if (type == CollectionType.PLAYLIST) {
                TextButton(onTransfer, contentPadding = PaddingValues(horizontal = 6.dp)) { Text(stringResource(R.string.transfer_short)) }
                IconAction(R.drawable.ic_share_near, stringResource(R.string.share_title), onShare, Modifier.width(40.dp))
                IconAction(R.drawable.ic_add, stringResource(R.string.new_playlist), { naming = true }, Modifier.width(40.dp))
            }
            IconAction(if (grid) R.drawable.ic_list else R.drawable.ic_grid, stringResource(if (grid) R.string.library_list else R.string.library_grid), { library.setGrid(!grid) }, iconSize = 21.dp)
        }
    }
    val items = own + smart
    val bottom = 28.dp + LocalBottomSpace.current
    Crossfade(grid, animationSpec = Motion.fade(), label = "görünüm") { asGrid ->
        if (asGrid) {
            LazyVerticalGrid(
                GridCells.Adaptive(104.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, bottom),
                horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item("bar", span = { GridItemSpan(maxLineSpan) }) { Box(Modifier.offset(x = (-16).dp)) { bar() } }
                items(items.take(fixed.size), key = { it.key }) { Tile(it, Modifier.animateItem()) }
                if (type == null) item("mixes", span = { GridItemSpan(maxLineSpan) }) { Box(Modifier.layout { inside, room -> inside.measure(room.copy(maxWidth = room.maxWidth + 32.dp.roundToPx(), minWidth = 0)).run { layout(room.maxWidth, height) { place(-16.dp.roundToPx(), 0) } } }) { PastMixes({ LibraryHeading(it) }) } }
                items(items.drop(fixed.size), key = { it.key }) { Tile(it, Modifier.animateItem()) }
            }
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottom)) {
                item("bar") { bar() }
                items(items.take(fixed.size), key = { it.key }) { Line(it, Modifier.animateItem()) }
                if (type == null) item("mixes") { PastMixes({ LibraryHeading(it) }) }
                items(items.drop(fixed.size), key = { it.key }) { Line(it, Modifier.animateItem()) }
                if (type != null && shelf != null && own.isEmpty()) {
                    item("empty") { EmptyState(R.drawable.ic_library, stringResource(R.string.section_empty)) }
                }
            }
        }
    }
    if (sorting) ShelfSortSheet(lists.orEmpty(), listSort, collections::setShelfSort, collections::setShelfOwn) { sorting = false }
    if (naming) {
        NameDialog(
            stringResource(R.string.new_playlist), "",
            onDone = { name ->
                naming = false
                collections.create(name) { onOpen(CollectionRef(CollectionType.PLAYLIST, it.toString())) }
            },
            onDismiss = { naming = false },
        )
    }
}

@Composable
private fun LibraryHeading(text: Int) = Text(stringResource(text), Modifier.padding(16.dp, 14.dp, 16.dp, 10.dp), style = MaterialTheme.typography.titleMedium)

@Composable
private fun songs(count: Int) = pluralStringResource(R.plurals.song_count, count, count)

@Composable
private fun Art(item: ShelfItem, modifier: Modifier, large: Boolean) {
    val entry = item.entry
    when {
        item.smart != null -> SmartArt(item.smart, item.covers, modifier, large)
        entry == null -> Box(
            modifier.clip(CoverShape).background(if (item.key == "liked") Brand else MaterialTheme.colorScheme.surfaceContainerHighest), Alignment.Center,
        ) { Icon(painterResource(checkNotNull(item.icon)), null, Modifier.fillMaxSize(0.42f), tint = if (item.key == "liked") OnSolid else Ink) }
        entry.type == CollectionType.PLAYLIST -> Collage(entry.covers, modifier, large, CoverShape)
        else -> Cover(entry.covers.firstOrNull()?.first, entry.covers.firstOrNull()?.second, modifier, large, if (entry.type == CollectionType.ARTIST) CircleShape else CoverShape, crop = entry.type == CollectionType.ARTIST)
    }
}

@Composable
private fun Line(item: ShelfItem, modifier: Modifier) = Row(
    modifier.fillMaxWidth().clickable(onClick = item.open).padding(16.dp, 7.dp),
    Arrangement.spacedBy(14.dp),
    Alignment.CenterVertically,
) {
    Art(item, if (item.entry?.type == CollectionType.ARTIST) Modifier.size(64.dp) else Modifier.size(64.dp).snowyCard(item.title, 10.dp, 4.dp), large = false)
    Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
        Text(item.title, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            if (item.pinned) Icon(painterResource(R.drawable.ic_pin), null, Modifier.size(14.dp).graphicsLayer { rotationZ = 35f }, tint = MaterialTheme.colorScheme.primary)
            Text(item.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun Tile(item: ShelfItem, modifier: Modifier) {
    val source = remember { MutableInteractionSource() }
    val round = item.entry?.type == CollectionType.ARTIST
    Column(modifier.pressScale(source).clickable(source, null, onClick = item.open), horizontalAlignment = if (round) Alignment.CenterHorizontally else Alignment.Start) {
        Art(item, Modifier.fillMaxWidth().aspectRatio(1f).snowyCard(item.title, if (round) 200.dp else 10.dp, 5.dp), large = true)
        Text(
            item.title, Modifier.padding(top = 7.dp), style = MaterialTheme.typography.labelLarge.copy(fontSize = MaterialTheme.typography.labelMedium.fontSize),
            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = if (round) TextAlign.Center else TextAlign.Start,
        )
        Text(item.detail, style = MaterialTheme.typography.bodySmall.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
