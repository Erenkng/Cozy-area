package com.eren.muzik.ui.library

import com.eren.muzik.ui.components.LocalBottomSpace
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eren.muzik.R
import com.eren.muzik.data.SongSort
import com.eren.muzik.library.ScanProgress
import com.eren.muzik.player.PlayContext
import com.eren.muzik.ui.SongActions
import com.eren.muzik.ui.collection.AlbumsSection
import com.eren.muzik.ui.collection.ArtistsSection
import com.eren.muzik.ui.collection.CollectionRef
import com.eren.muzik.ui.collection.CollectionViewModel
import com.eren.muzik.ui.collection.FoldersSection
import com.eren.muzik.ui.collection.PlaylistsSection
import com.eren.muzik.ui.collection.durationText
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.components.SongRow
import com.eren.muzik.ui.components.coverGlow
import com.eren.muzik.ui.motion.Motion

private enum class Section(@param:StringRes val label: Int) {
    SONGS(R.string.section_songs),
    PLAYLISTS(R.string.section_playlists),
    ALBUMS(R.string.section_albums),
    ARTISTS(R.string.section_artists),
    FOLDERS(R.string.section_folders),
}

/**
 * Üstte başlık ve bölümler, altta seçilen bölüm. Aşağı kaydırınca başlık kapanır, bölümler yerinde kalır.
 * [onMessage] taramanın sonucunu bir kez söyler; ekranda durup kalmaz.
 */
@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    collections: CollectionViewModel,
    songs: SongActions,
    coverColor: Int?,
    onOpen: (CollectionRef) -> Unit,
    onMessage: (String) -> Unit,
    onSettings: () -> Unit,
) {
    val scan by viewModel.scan.collectAsStateWithLifecycle()
    val sorted by viewModel.songs.collectAsStateWithLifecycle()
    val context = LocalContext.current
    fun hasPermission() =
        context.checkSelfPermission(Manifest.permission.READ_MEDIA_AUDIO) == PackageManager.PERMISSION_GRANTED

    var granted by remember { mutableStateOf(hasPermission()) }
    // Ayarlardan izin verip dönünce de fark etsin.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { granted = hasPermission() }
    // Sekmeye her dönüşte değil, açılışta bir kez.
    LaunchedEffect(granted) { if (granted && scan == ScanState()) viewModel.startScan() }
    ScanResult(scan, onMessage)

    var section by rememberSaveable { mutableStateOf(Section.SONGS) }
    val places = rememberSaveableStateHolder()
    val header = remember { CollapsingHeader() }

    Column(Modifier.fillMaxSize().coverGlow(coverColor).statusBarsPadding().nestedScroll(header)) {
        Row(
            Modifier.collapse(header).fillMaxWidth().padding(start = 16.dp, end = 6.dp, top = 14.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.tab_library), style = MaterialTheme.typography.headlineLarge)
                Text(
                    subtitle(section, scan, sorted, collections),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            IconAction(R.drawable.ic_refresh, stringResource(R.string.rescan), { if (granted) viewModel.startScan() })
            IconAction(R.drawable.ic_settings, stringResource(R.string.settings), onSettings)
        }
        SectionChips(section) { section = it }
        ScanLine(scan)
        if (!granted) Box(Modifier.padding(16.dp, 8.dp)) { PermissionNotice(onResult = { granted = it }) }
        Crossfade(section, Modifier.weight(1f).softTop(), Motion.fade(), label = "bölüm") { shown ->
            // Bölüme dönünce liste kaldığı yerde.
            places.SaveableStateProvider(shown) {
                when (shown) {
                    Section.SONGS -> SongsSection(sorted, viewModel::setSort, songs)
                    Section.PLAYLISTS -> PlaylistsSection(collections, onOpen)
                    Section.ALBUMS -> AlbumsSection(collections, onOpen)
                    Section.ARTISTS -> ArtistsSection(collections, onOpen)
                    Section.FOLDERS -> FoldersSection(collections, onOpen)
                }
            }
        }
    }
}

@Composable
private fun subtitle(section: Section, scan: ScanState, sorted: SortedSongs?, collections: CollectionViewModel): String {
    when (val progress = scan.progress) {
        ScanProgress.Listing -> return stringResource(R.string.scan_listing)
        is ScanProgress.Songs -> if (progress.total > 0) return stringResource(R.string.scan_songs, progress.done, progress.total)
        is ScanProgress.Covers -> return stringResource(R.string.scan_covers, progress.done, progress.total)
        else -> Unit
    }
    val playlists by collections.playlists.collectAsStateWithLifecycle()
    val albums by collections.albums.collectAsStateWithLifecycle()
    val artists by collections.artists.collectAsStateWithLifecycle()
    val folders by collections.folders.collectAsStateWithLifecycle()
    return when (section) {
        Section.SONGS -> sorted?.songs?.let { list ->
            val count = pluralStringResource(R.plurals.song_count, list.size, list.size)
            if (list.isEmpty()) count else count + " · " + durationText(list.sumOf { it.durationMs })
        }
        Section.PLAYLISTS -> playlists?.let { stringResource(R.string.count_playlists, it.size) }
        Section.ALBUMS -> albums?.let { stringResource(R.string.count_albums, it.size) }
        Section.ARTISTS -> artists?.let { stringResource(R.string.count_artists, it.size) }
        Section.FOLDERS -> folders?.let { stringResource(R.string.count_folders, it.size) }
    }.orEmpty()
}

@Composable
private fun SectionChips(selected: Section, onSelect: (Section) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val state = rememberLazyListState()
    // Seçilen bölüm yarım görünüyorsa tam görünür olsun.
    LaunchedEffect(selected) { state.animateScrollToItem((selected.ordinal - 1).coerceAtLeast(0)) }
    LazyRow(state = state, contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(Section.entries) { section ->
            val isSelected = section == selected
            val background by animateColorAsState(
                if (isSelected) colors.onBackground else colors.onBackground.copy(alpha = 0.1f), Motion.defaultEffects(), label = "zemin",
            )
            val content by animateColorAsState(if (isSelected) colors.background else colors.onBackground, Motion.defaultEffects(), label = "yazı")
            Box(
                Modifier.heightIn(min = 48.dp).selectable(isSelected, null, null, role = Role.Tab) { onSelect(section) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(section.label),
                    Modifier.background(background, CircleShape).padding(horizontal = 16.dp, vertical = 8.dp),
                    color = content,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun SongsSection(sorted: SortedSongs?, onSort: (SongSort) -> Unit, songs: SongActions) {
    val all = sorted?.songs.orEmpty()
    val list = rememberLazyListState()
    // Kısa listede harf çubuğu kalabalık eder.
    val letters = sorted?.letters.orEmpty().takeIf { all.size >= 40 && it.size >= 5 }.orEmpty()
    // Sıralama değişince en başa.
    val sort = sorted?.sort
    var lastSort by rememberSaveable { mutableStateOf(sort) }
    LaunchedEffect(sort) {
        if (lastSort != null && lastSort != sort) list.scrollToItem(0)
        lastSort = sort
    }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            list,
            contentPadding = PaddingValues(top = 10.dp, end = if (letters.isEmpty()) 0.dp else LetterBarWidth, bottom = 24.dp + LocalBottomSpace.current),
        ) {
            if (all.isNotEmpty() && sort != null) {
                item("bar") {
                    Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        SortMenu(sort, onSort)
                        Spacer(Modifier.weight(1f))
                        IconAction(R.drawable.ic_shuffle, stringResource(R.string.shuffle_play), { songs.shuffle(all, PlayContext("all")) })
                        Spacer(Modifier.size(4.dp))
                        Surface({ songs.playInOrder(all, PlayContext("all")) }, Modifier.size(48.dp), shape = CircleShape, color = MaterialTheme.colorScheme.primary) {
                            Icon(painterResource(R.drawable.ic_play), stringResource(R.string.play), Modifier.padding(13.dp))
                        }
                    }
                }
            }
            if (sorted != null && all.isEmpty()) {
                item("empty") { Text(stringResource(R.string.library_empty), Modifier.padding(16.dp, 24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            items(all, key = { it.id }) { song -> SongRow(song, songs, { songs.play(all, song, PlayContext("all")) }) }
        }
        if (letters.isNotEmpty()) LetterBar(letters, list, headerItems = 1, Modifier.align(Alignment.TopEnd).padding(top = 8.dp, bottom = 8.dp + LocalBottomSpace.current))
    }
}

@Composable
private fun SortMenu(sort: SongSort, onSort: (SongSort) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.clip(CircleShape).clickable(role = Role.DropdownList) { open = true }.heightIn(min = 48.dp).padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.ic_sort), null, Modifier.size(20.dp))
            Text(stringResource(sort.label()), style = MaterialTheme.typography.labelLarge)
        }
        DropdownMenu(open, { open = false }) {
            SongSort.entries.forEach { option ->
                DropdownMenuItem(
                    { Text(stringResource(option.label())) },
                    { open = false; onSort(option) },
                    trailingIcon = { if (option == sort) Icon(painterResource(R.drawable.ic_check), null, Modifier.size(20.dp)) },
                )
            }
        }
    }
}

@StringRes
private fun SongSort.label() = when (this) {
    SongSort.TITLE -> R.string.sort_title
    SongSort.ARTIST -> R.string.sort_artist
    SongSort.ADDED -> R.string.sort_added
    SongSort.PLAYED -> R.string.sort_played
}

/** Tarama sürerken bölümlerin altında ince bir çizgi. */
@Composable
private fun ScanLine(scan: ScanState) {
    val fraction = when (val progress = scan.progress) {
        null, is ScanProgress.Done -> null
        ScanProgress.Listing -> 0f
        is ScanProgress.Songs -> if (progress.total == 0) 1f else progress.done.toFloat() / progress.total
        is ScanProgress.Covers -> progress.done.toFloat() / progress.total
    }
    AnimatedVisibility(fraction != null) {
        LinearProgressIndicator({ fraction ?: 1f }, Modifier.fillMaxWidth().padding(16.dp, 6.dp).height(3.dp))
    }
}

@Composable
private fun ScanResult(scan: ScanState, onMessage: (String) -> Unit) {
    val say by rememberUpdatedState(onMessage)
    val done = scan.progress as? ScanProgress.Done
    val text = when {
        scan.failed -> stringResource(R.string.scan_failed)
        done != null && done.added + done.updated + done.missing > 0 ->
            stringResource(R.string.scan_done, done.added, done.updated, done.missing)
        else -> null
    }
    // Sekmeye geri dönünce aynı sonucu bir daha söyleme.
    var told by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(scan) {
        val key = "${System.identityHashCode(scan)}"
        if (text != null && told != key) {
            told = key
            say(text)
        }
    }
}

/** Başlık yukarı kaydırınca kapanır, listenin başına dönünce açılır. */
private class CollapsingHeader : NestedScrollConnection {
    var height = 0f
    var hidden by mutableFloatStateOf(0f)

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset = move(minOf(available.y, 0f))

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset = move(maxOf(available.y, 0f))

    private fun move(delta: Float): Offset {
        val before = hidden
        hidden = (hidden - delta).coerceIn(0f, height)
        return Offset(0f, before - hidden)
    }
}

private fun Modifier.collapse(header: CollapsingHeader) = clipToBounds().layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    header.height = placeable.height.toFloat()
    val hidden = header.hidden.toInt().coerceIn(0, placeable.height)
    layout(placeable.width, placeable.height - hidden) {
        placeable.placeWithLayer(0, -hidden) { alpha = 1f - (hidden / header.height * 1.4f).coerceIn(0f, 1f) }
    }
}

/** Liste bölümlerin altında keskin kesilmez, yumuşakça kaybolur. */
private fun Modifier.softTop() = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    val edge = 12.dp.toPx()
    drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black), endY = edge), blendMode = BlendMode.DstIn)
}

@Composable
private fun PermissionNotice(onResult: (Boolean) -> Unit) {
    val context = LocalContext.current
    var refused by remember { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(RequestPermission()) { allowed ->
        refused = !allowed
        onResult(allowed)
    }
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceVariant) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(if (refused) R.string.permission_refused else R.string.permission_why))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { request.launch(Manifest.permission.READ_MEDIA_AUDIO) }) {
                    Text(stringResource(R.string.permission_grant))
                }
                // İki kez reddedilince Android pencereyi bir daha göstermez; tek yol ayarlar.
                if (refused) {
                    TextButton(
                        onClick = {
                            val app = Uri.fromParts("package", context.packageName, null)
                            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app))
                        },
                    ) { Text(stringResource(R.string.open_settings)) }
                }
            }
        }
    }
}
