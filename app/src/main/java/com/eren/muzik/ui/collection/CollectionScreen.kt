package com.eren.muzik.ui.collection

import com.eren.muzik.ui.theme.Ink
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TextField
import kotlinx.coroutines.launch
import android.content.Intent
import com.eren.muzik.core.listAsText
import com.eren.muzik.core.TextKey
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.LaunchedEffect
import com.eren.muzik.ui.mix.match
import com.eren.muzik.ui.mix.mixFacts
import com.eren.muzik.ui.mix.MixLink
import com.eren.muzik.ui.mix.MixBar
import kotlinx.coroutines.flow.flowOf
import com.eren.muzik.data.ListMix
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import com.eren.muzik.data.ListSort
import com.eren.muzik.data.ListOrder
import androidx.lifecycle.viewmodel.compose.viewModel
import com.eren.muzik.ui.radio.RadioViewModel
import com.eren.muzik.radio.RadioSeed
import com.eren.muzik.data.title
import com.eren.muzik.ui.components.EmptyState
import com.eren.muzik.data.SmartList
import com.eren.muzik.ui.components.CoverHero
import com.eren.muzik.ui.components.MenuSheet
import com.eren.muzik.ui.components.SheetLine
import com.eren.muzik.ui.components.DownloadLook
import com.eren.muzik.ui.components.DownloadRound
import androidx.compose.foundation.background
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.graphics.Color
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.components.ListHero
import com.eren.muzik.ui.components.ListTheme
import com.eren.muzik.ui.components.onMesh
import com.eren.muzik.ui.components.rememberListColors
import com.eren.muzik.ui.components.LocalBottomSpace
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import com.eren.muzik.ui.components.HeroBar
import androidx.compose.runtime.derivedStateOf
import androidx.compose.foundation.layout.statusBarsPadding
import com.eren.muzik.R
import com.eren.muzik.data.CollectionType
import com.eren.muzik.data.SongListItem
import com.eren.muzik.player.PlayContext
import com.eren.muzik.ui.SongActions
import com.eren.muzik.ui.components.DragHandle
import com.eren.muzik.ui.gesture.rememberHaptics
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.components.LocalCovers
import com.eren.muzik.ui.components.ReorderRow
import com.eren.muzik.ui.components.SongRow
import com.eren.muzik.ui.components.fadeEdges
import com.eren.muzik.ui.components.rememberReorderState

/** Bir çalma listesinin, albümün, klasörün ya da beğenilenlerin sayfası. */
@Composable
fun CollectionScreen(
    ref: CollectionRef,
    viewModel: CollectionViewModel,
    songs: SongActions,
    onBack: () -> Unit,
    onRemoved: (playlistId: Long, before: List<Long>, title: String) -> Unit,
    /** Çalma listesinin kapağını tasarlama. */
    onDesign: () -> Unit,
    /** İki şarkının geçişini kurma. */
    onMixEdit: (from: Long, to: Long) -> Unit,
    /** Elle çevrilen plak. */
    onDeck: () -> Unit,
    /** Uyumlu sıraya dizildi; geri alınabilsin. */
    onSorted: (playlistId: Long, before: List<Long>) -> Unit,
    /** Listenin kopyası çıktı. */
    onCopied: (playlistId: Long, title: String) -> Unit,
) {
    val radio: RadioViewModel = viewModel()
    var editing by remember(ref) { mutableStateOf(false) }
    // Düzenlerken elle dizilen sıra görünür; yer değiştirince o geçerli olur.
    val list by remember(ref, editing) { if (editing) viewModel.own(ref) else viewModel.songs(ref) }.collectAsStateWithLifecycle(null)
    val order by remember(ref) { viewModel.order(ref) }.collectAsStateWithLifecycle(null)
    var sorting by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    val name by remember(ref) { viewModel.name(ref) }.collectAsStateWithLifecycle(null)
    val all = list.orEmpty()
    val isPlaylist = ref.type == CollectionType.PLAYLIST
    val from = PlayContext(ref.type.dbName, ref.id)
    val status by viewModel.mixStatus.collectAsStateWithLifecycle()
    val listId = ref.id.toLongOrNull()?.takeIf { isPlaylist }
    val mix by remember(ref) { listId?.let(viewModel::mix) ?: flowOf(ListMix()) }.collectAsStateWithLifecycle(ListMix())
    val tempos by remember(ref, mix.on) { listId?.takeIf { mix.on }?.let(viewModel::mixSongs) ?: flowOf(emptyMap()) }.collectAsStateWithLifecycle(emptyMap())
    if (mix.on) LaunchedEffect(ref, all.size) { viewModel.measure(all.map { it.id }) }
    val reorder = rememberReorderState(all, SongListItem::id)
    val smart = SmartList.entries.find { ref.type == CollectionType.SMART && it.name == ref.id }
    val title = if (ref.type == CollectionType.LIKED) stringResource(R.string.liked_songs) else if (smart != null) stringResource(smart.title) else name.orEmpty()
    val covers = LocalCovers.current
    val ownCover by remember(ref) { viewModel.ownCover(ref) }.collectAsStateWithLifecycle(null)
    val keys = remember(list, ownCover) { ownCover?.let(::listOf) ?: all.mapNotNull { it.coverKey }.distinct().take(if (ref.type == CollectionType.ALBUM) 1 else 4) }
    val colors = rememberListColors(remember(keys) { keys.map(covers.small) })

    // Listede arama ve çalan şarkıya gitme.
    var seeking by rememberSaveable(ref.save()) { mutableStateOf<String?>(null) }
    val shown = remember(all, seeking) { TextKey.norm(seeking.orEmpty()).let { key -> if (key.isEmpty()) all else all.filter { key in TextKey.norm(it.title + " " + it.artist.orEmpty()) } } }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val haptics = rememberHaptics()
    val pull = remember(ref) { SeekPull(with(density) { SEEK_SPACE.toPx() }, haptics, seeking != null) }
    val pulls by viewModel.pullSearch.collectAsStateWithLifecycle()
    val seeks = !editing && all.size >= SEEK_FROM
    pull.enabled = pulls && seeks
    pull.held = seeking != null
    // Başlık parmakla uzarken satırlar arkadan gelmesin.
    val still by remember(pull) { derivedStateOf { pull.shown > 0f } }
    fun openSeek() {
        seeking = ""
        scope.launch { pull.open() }
    }
    fun closeSeek() {
        seeking = null
        scope.launch { reorder.list.scrollToItem(0); pull.close() }
    }
    LaunchedEffect(editing) { if (editing) { seeking = null; pull.close() } }
    LaunchedEffect(seeking) { if (seeking != null) reorder.list.scrollToItem(0) }
    BackHandler(seeking != null) { closeSeek() }
    val context = LocalContext.current
    val copyName = stringResource(R.string.list_copy_name, title)
    ListTheme(colors) {
        val background = colors.ground
        // Yazarken sayfanın başlığı çekilir, yalnız bulunanlar kalır; arama hep yukarıda durur.
        val top = if (seeking == null) 0.dp else WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + SEEK_SPACE
        Box(Modifier.fillMaxSize().background(background).nestedScroll(pull)) {
        LazyColumn(
            Modifier.fillMaxSize(),
            reorder.list, PaddingValues(top = top, bottom = 24.dp + LocalBottomSpace.current), userScrollEnabled = reorder.draggedKey == null,
        ) {
            if (seeking == null) item("header") {
                val days by remember(ref) { viewModel.updatedDaysAgo(ref) }.collectAsStateWithLifecycle(null)
                val artist = all.firstOrNull()?.artist.takeIf { ref.type == CollectionType.ALBUM }
                val line = listOfNotNull(
                        artist, pluralStringResource(R.plurals.song_count, all.size, all.size), durationText(all.sumOf { it.durationMs }).takeIf { all.isNotEmpty() },
                    ).joinToString(" · ")
                val download = @Composable {
                    val online = all.filter { it.online }
                    val look = DownloadLook(all.size, all.size - online.size, online.any { it.onlineKey in songs.pending })
                    DownloadRound(look, stringResource(if (look.done) R.string.list_downloaded else R.string.chart_download), colors.ground) { songs.download(online) }
                }
                val picture = if (ref.type == CollectionType.ALBUM) all.firstNotNullOfOrNull { it.coverKey } else ownCover
                if (picture != null) {
                    CoverHero(
                        title, line, days?.let { if (it == 0) stringResource(R.string.updated_today) else pluralStringResource(R.plurals.updated_days, it, it) }, covers.large(picture), colors, all.isNotEmpty(),
                        scrolled = { if (reorder.list.firstVisibleItemIndex == 0) reorder.list.firstVisibleItemScrollOffset.toFloat() else 0f },
                        onBack, { songs.playInOrder(all, from) }, { songs.shuffle(all, from) }, download, {}, above = { pull.shown }, bar = false,
                    )
                    return@item
                }
                ListHero(
                    title, line,
                    detail = days?.let { if (it == 0) stringResource(R.string.updated_today) else pluralStringResource(R.plurals.updated_days, it, it) },
                    colors, enabled = all.isNotEmpty(), onBack,
                    onPlay = { songs.playInOrder(all, from) },
                    onShuffle = { songs.shuffle(all, from) },
                    above = { pull.shown }, bar = false, extra = download, menu = {},
                )
            }
            if (listId != null && !editing && all.size > 1 && seeking == null) item("mix") {
                MixBar(
                    mix.on, tempos.values.count { it.bpm == null }.takeIf { tempos.isNotEmpty() } ?: 0, status.takeIf { it.list == listId },
                    onToggle = { viewModel.setMix(listId, !mix.on) },
                    onSort = { viewModel.sortForMix(listId, all.map { it.id }, tempos) { before -> onSorted(listId, before) } },
                    onDeck = { if (songs.currentId == null) songs.playInOrder(all, from); onDeck() },
                )
            }
            val now = order
            val sorts = now != null && !editing && all.size > 1
            val mixes = listId != null && !editing && all.size > 1
            if (sorts && seeking == null) item("sort") { Row(Modifier.fillMaxWidth().padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.padding(start = 6.dp).clip(CircleShape).clickable(role = Role.Button) { sorting = true }.heightIn(min = 48.dp).padding(horizontal = 12.dp),
                    Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
                ) {
                    Icon(painterResource(R.drawable.ic_sort), stringResource(R.string.list_sort), Modifier.size(18.dp))
                    Text(stringResource(now.sort.label) + if (now.reversed) " · " + stringResource(R.string.list_reversed_short) else "", style = MaterialTheme.typography.labelLarge)
                }
                Spacer(Modifier.weight(1f))
                val at = shown.indexOfFirst { it.id == songs.currentId }
                if (at >= 0) IconAction(R.drawable.ic_target, stringResource(R.string.list_playing), { scope.launch { reorder.list.animateScrollToItem(1 + at + (if (mixes) 1 else 0) + 1, -240) } }, iconSize = 20.dp)
                if (seeks) IconAction(R.drawable.ic_search, stringResource(R.string.list_seek), ::openSeek, iconSize = 20.dp)
            } }
            if (seeking != null && shown.isEmpty()) item("seek") { Text(stringResource(R.string.list_seek_none), Modifier.padding(24.dp, 18.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            if (list != null && all.isEmpty()) {
                item("empty") {
                    if (isPlaylist) EmptyState(R.drawable.ic_playlist_add, stringResource(R.string.playlist_empty))
                    else if (smart != null) EmptyState(R.drawable.ic_smart, stringResource(R.string.smart_empty))
                    else EmptyState(R.drawable.ic_heart, stringResource(R.string.liked_empty))
                }
            }
            if (editing) {
                items(reorder.entries, key = { it.id }) { song ->
                    ReorderRow(reorder, song.id, background) {
                        SongRow(song, songs, onPlay = {}, trailing = {
                            IconAction(
                                R.drawable.ic_close,
                                stringResource(R.string.remove_song, song.title),
                                {
                                    viewModel.remove(ref.id.toLong(), listOf(song.id))
                                    onRemoved(ref.id.toLong(), all.map { it.id }, song.title)
                                },
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            DragHandle(reorder, song.id, song.title) { _, _ ->
                                viewModel.reorder(ref.id.toLong(), reorder.entries.map { it.id })
                                viewModel.setOrder(ref, ListOrder(ListSort.OWN))
                            }
                        })
                    }
                }
            } else {
                itemsIndexed(shown, key = { _, song -> song.id }) { at, song ->
                    Column(if (still) Modifier.animateItem(placementSpec = null) else Modifier.animateItem()) { Box {
                        SongRow(song, songs, { songs.play(all, song, from) }, playlist = ref.id.toLongOrNull().takeIf { isPlaylist }, badge = tempos[song.id]?.let { mixFacts(it) })
                        // Beğenilen şarkının solunda küçük kalp; ayraç yalnız yazının altında.
                        if (song.liked && ref.type != CollectionType.LIKED) {
                            Icon(painterResource(R.drawable.ic_heart_filled), stringResource(R.string.liked_songs), Modifier.align(Alignment.CenterStart).padding(start = 3.dp).size(10.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        val linked = mix.on && seeking == null
                        if (!linked) HorizontalDivider(Modifier.align(Alignment.BottomEnd).padding(start = 78.dp, end = 16.dp), 0.6.dp, Ink.copy(alpha = 0.12f))
                    }
                        val next = shown.getOrNull(at + 1)
                        // Arama sürerken yan yana duranlar listede yan yana değildir.
                        if (mix.on && seeking == null && next != null) MixLink(mix.choices[song.id to next.id], mix.choices.containsKey(song.id to next.id), match(tempos[song.id], tempos[next.id])) { onMixEdit(song.id, next.id) }
                    }
                }
            }
        }
        SeekField(pull, seeking, { seeking = it }, ::openSeek, ::closeSeek)
        // Düğmeler aramanın üstünde durur, arama altlarından çıkar; sayfa kayınca başlıkla birlikte giderler.
        val atTop by remember(reorder) { derivedStateOf { reorder.list.firstVisibleItemIndex == 0 } }
        if (seeking == null && atTop) {
            val menu = @Composable {
                PlaylistMenu(ref.id.toLongOrNull().takeIf { isPlaylist }, title, editing, { editing = !editing }, { songs.queueAll(all) }, { all.randomOrNull()?.let { radio.start(RadioSeed.Song(it.id, title)) } }, viewModel, onBack, { picking = true }, listOf(
                    SheetLine(R.drawable.ic_copy, stringResource(R.string.list_copy), all.isNotEmpty()) { viewModel.create(copyName, all.map { it.id }) { id -> onCopied(id, copyName) } },
                    SheetLine(R.drawable.ic_share_near, stringResource(R.string.list_share), all.isNotEmpty()) {
                        context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, listAsText(title, all.map { it.title to it.artist })), null))
                    },
                ))
            }
            HeroBar(onBack, Modifier.graphicsLayer { translationY = -reorder.list.firstVisibleItemScrollOffset.toFloat() }.statusBarsPadding(), menu)
        }
        }
        val now = order
        if (sorting && now != null) ListSortSheet(ListSort.choices(ref.type, ref.id), now, { viewModel.setOrder(ref, it) }) { sorting = false }
        if (picking) ListCoverSheet(ref.id.toLong(), all, viewModel, onDesign) { picking = false }
    }
}

/** Arama açıkken başlığın tepesinde açılan yer; saatin altındaki boşluk başlığın kendisinde var. */
private val SEEK_SPACE = 58.dp

/** Bundan kısa listede aranacak bir şey yok. */
private const val SEEK_FROM = 5

/** Sayfanın tepesinde kapağın bulanık ışığı. */
@Composable
fun HeaderGlow(coverKey: String) = AsyncImage(
    LocalCovers.current.small(coverKey),
    null,
    Modifier
        .fillMaxWidth()
        .heightIn(max = 340.dp)
        .graphicsLayer { alpha = 0.55f; compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            drawRect(fadeEdges(top = 0f, bottom = 1f, strength = 1f), blendMode = BlendMode.DstIn)
        }
        .blur(56.dp, BlurredEdgeTreatment.Rectangle),
    contentScale = ContentScale.Crop,
)

@Composable
fun PlayButtons(enabled: Boolean, onPlay: () -> Unit, onShuffle: () -> Unit, modifier: Modifier = Modifier) = Row(
    modifier.padding(16.dp, 16.dp, 16.dp, 12.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
) {
    val size = Modifier.weight(1f).heightIn(min = 50.dp)
    Button(onPlay, size, enabled, MaterialTheme.shapes.medium) {
        Icon(painterResource(R.drawable.ic_play), null, Modifier.size(20.dp))
        Text(stringResource(R.string.play), Modifier.padding(start = 8.dp))
    }
    FilledTonalButton(onShuffle, size, enabled, MaterialTheme.shapes.medium) {
        Icon(painterResource(R.drawable.ic_shuffle), null, Modifier.size(20.dp))
        Text(stringResource(R.string.shuffle_play), Modifier.padding(start = 8.dp))
    }
}

/** [id] yalnız çalma listesinde; ötekilerin adı ve içeriği değişmez. */
@Composable
private fun PlaylistMenu(
    id: Long?,
    name: String,
    editing: Boolean,
    onEdit: () -> Unit,
    onQueue: () -> Unit,
    onMix: () -> Unit,
    viewModel: CollectionViewModel,
    onDeleted: () -> Unit,
    onDesign: () -> Unit,
    /** Her kümede olanlar: kopyasını çıkar, paylaş. */
    extra: List<SheetLine>,
) {
    var open by remember { mutableStateOf(false) }
    var naming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        // Düzenlerken çıkış her zaman görünür olsun.
        if (editing) TextButton(onEdit) { Text(stringResource(R.string.done)) }
        Box {
            IconAction(R.drawable.ic_more, stringResource(R.string.more), { open = true }, Modifier.onMesh(), tint = Ink)
            if (open) {
                MenuSheet(
                    name,
                    listOf(SheetLine(R.drawable.ic_queue_add, stringResource(R.string.queue_all), onClick = onQueue), SheetLine(R.drawable.ic_smart, stringResource(R.string.mix_from_list), onClick = onMix)) + extra + if (id == null) emptyList() else listOf(
                        SheetLine(R.drawable.ic_drag, stringResource(R.string.edit_playlist)) { if (!editing) onEdit() },
                        SheetLine(R.drawable.ic_palette, stringResource(R.string.cover_pick), onClick = onDesign),
                        SheetLine(R.drawable.ic_playlist_add, stringResource(R.string.rename)) { naming = true },
                        SheetLine(R.drawable.ic_remove, stringResource(R.string.delete_playlist)) { deleting = true },
                    ),
                ) { open = false }
            }
        }
    }
    if (id == null) return
    if (naming) {
        NameDialog(stringResource(R.string.rename), name, onDone = { naming = false; viewModel.rename(id, it) }, onDismiss = { naming = false })
    }
    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text(stringResource(R.string.delete_playlist_title, name)) },
            text = { Text(stringResource(R.string.delete_playlist_explain)) },
            confirmButton = {
                TextButton({ deleting = false; onDeleted(); viewModel.delete(id) }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton({ deleting = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** "48 dk", "1 sa 12 dk"; bir dakikadan kısaysa "1 dk". */
@Composable
fun durationText(ms: Long): String {
    val (hours, minutes) = hoursAndMinutes(ms)
    return if (hours > 0) stringResource(R.string.hours_minutes, hours, minutes) else stringResource(R.string.minutes_short, minutes)
}

internal fun hoursAndMinutes(ms: Long): Pair<Int, Int> {
    val minutes = ((ms + 30_000) / 60_000).toInt().coerceAtLeast(1)
    return minutes / 60 to minutes % 60
}
