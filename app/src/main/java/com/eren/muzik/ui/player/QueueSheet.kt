package com.eren.muzik.ui.player

import com.eren.muzik.ui.theme.Skin
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.SideEffect
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.ui.res.pluralStringResource
import com.eren.muzik.ui.collection.durationText
import com.eren.muzik.core.clockAfter
import com.eren.muzik.ui.components.LocalFold
import androidx.compose.material3.FilledTonalButton
import androidx.compose.ui.graphics.Color
import com.eren.muzik.ui.components.SongSheet
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eren.muzik.R
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import com.eren.muzik.data.ShuffleMode
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.data.PlayableSong
import com.eren.muzik.player.Origin
import com.eren.muzik.player.QueueItem
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.components.DragHandle
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.components.PlayingBars
import com.eren.muzik.ui.components.ReorderRow
import com.eren.muzik.ui.components.rememberReorderState
import com.eren.muzik.ui.theme.CoverShape

data class QueueEntry(val item: QueueItem, val song: PlayableSong)

/** Şimdi, elle eklenenler, listeden gelenler. Görünen sıra çalacak sıradır. */
@Composable
fun QueueSheet(
    queue: QueueView,
    isPlaying: Boolean,
    listName: String,
    /** DJ'in o an çaldığı konu; DJ çalmıyorsa null. */
    topic: String?,
    /** Karıştırma kapalıysa null. */
    shuffle: ShuffleMode?,
    onShuffle: (ShuffleMode?) -> Unit,
    onJump: (Long) -> Unit,
    onRemove: (Long) -> Unit,
    /** Sıradakiler içindeki yerler; 0 çalan şarkıdan sonraki ilk şarkı. */
    onMove: (from: Int, to: Int) -> Unit,
    /** Bütün sırayı yeni çalma listesi yapar. */
    onSave: () -> Unit,
    onDismiss: () -> Unit,
    past: @Composable (Modifier) -> Unit,
    /** Çalan şarkının kalanı. */
    leftMs: Long = 0,
) {
    // Satır taşınırken panel yerinde durur.
    var still by remember { mutableStateOf(false) }
    SongSheet(onDismiss, gesturesEnabled = !still) {
        // Boyu içinden bağımsız: liste sonradan dolunca ya da geçmişe geçince panel yer değiştirmez.
        Column(if (LocalFold.current.tabletop) Modifier.weight(1f) else Modifier.fillMaxHeight(0.84f)) {
            QueueBody(queue, isPlaying, listName, topic, shuffle, onShuffle, onJump, onRemove, onMove, onSave, past, leftMs, Modifier.weight(1f)) { still = it }
        }
    }
}

/** Sıranın içi; panelde ve büyük ekranda oynatıcının öteki yarısında. [onStill] satır taşınıyor. */
@Composable
internal fun ColumnScope.QueueBody(
    queue: QueueView,
    isPlaying: Boolean,
    listName: String,
    /** DJ'in o an çaldığı konu; DJ çalmıyorsa null. */
    topic: String?,
    /** Karıştırma kapalıysa null. */
    shuffle: ShuffleMode?,
    onShuffle: (ShuffleMode?) -> Unit,
    onJump: (Long) -> Unit,
    onRemove: (Long) -> Unit,
    /** Sıradakiler içindeki yerler; 0 çalan şarkıdan sonraki ilk şarkı. */
    onMove: (from: Int, to: Int) -> Unit,
    /** Bütün sırayı yeni çalma listesi yapar. */
    onSave: () -> Unit,
    /** Çalınanlar; Geçmiş seçilince sıranın yerinde. */
    past: @Composable (Modifier) -> Unit,
    /** Çalan şarkının kalanı. */
    leftMs: Long = 0,
    modifier: Modifier,
    compact: Boolean = false,
    onStill: (Boolean) -> Unit,
) {
    val reorder = rememberReorderState(queue.upcoming, key = { it.item.id }, group = { it.item.origin })
    // Satır taşınırken panel ve liste yerinde durur.
    val still = reorder.draggedKey != null
    SideEffect { onStill(still) }
    // Panel cam; satırların kendi zemini yok, yalnız taşınan satır dolu.
    val color = Color.Transparent
    // Satır taşınırken şarkı bitip sıradakine geçilebilir.
    val upcoming = reorder.entries.filter { it.item.id != queue.current?.item?.id }
    val user = upcoming.takeWhile { it.item.origin == Origin.USER }
    val rest = upcoming.drop(user.size)

    @Composable
    fun LazyItemScope.Row(entry: QueueEntry) = ReorderRow(reorder, entry.item.id, color) {
        Entry(entry, false, false, onJump, onRemove) { DragHandle(reorder, entry.item.id, entry.song.title, onMove) }
    }

    var showsPast by remember { mutableStateOf(false) }
    QueueSwitch(showsPast) { showsPast = it }
    if (showsPast) {
        past(modifier)
        return
    }
    ShuffleChips(shuffle, onShuffle, detail = !compact)
    val whole = leftMs + queue.upcoming.sumOf { it.song.durationMs }
    val summary = if (queue.upcoming.isEmpty()) null else
        listOf(pluralStringResource(R.plurals.queue_left, queue.upcoming.size, queue.upcoming.size), durationText(whole), stringResource(R.string.queue_ends, clockAfter(whole, System.currentTimeMillis()))).joinToString(" · ")
    val small = @Composable { place: Modifier -> Text(summary.orEmpty(), place, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
    // Yer darsa kaydetme düğmesi özetin yanına iner; liste yer kazanır.
    if (compact) Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        small(Modifier.weight(1f))
        IconAction(R.drawable.ic_playlist_add, stringResource(R.string.queue_save), onSave)
    } else {
        if (summary != null) small(Modifier.padding(20.dp, 0.dp, 20.dp, 10.dp))
        FilledTonalButton(onSave, Modifier.fillMaxWidth().padding(16.dp, 0.dp, 16.dp, 6.dp).heightIn(min = 48.dp), shape = CircleShape) {
            Icon(painterResource(R.drawable.ic_playlist_add), null, Modifier.size(20.dp))
            Text(stringResource(R.string.queue_save), Modifier.padding(start = 10.dp))
        }
    }
    LazyColumn(modifier.fillMaxWidth(), reorder.list, userScrollEnabled = !still) {
        val current = queue.current
        if (current != null) {
            heading("now") { stringResource(R.string.queue_now) }
            item(key = current.item.id) { Entry(current, isCurrent = true, isPlaying, onJump, onRemove = null) {} }
        }
        if (user.isNotEmpty()) {
            heading("user") { stringResource(R.string.queue_user) }
            items(user, key = { it.item.id }) { Row(it) }
        }
        if (rest.isNotEmpty()) {
            heading("rest") { stringResource(R.string.queue_context, listName).let { if (topic == null) it else stringResource(R.string.queue_topic, it, topic) } }
            items(rest, key = { it.item.id }) { Row(it) }
        }
        if (upcoming.isEmpty()) {
            item("empty") { Text(stringResource(R.string.queue_end), Modifier.padding(20.dp)) }
        }
    }
}

/** Sıra ile geçmiş arasında geçiş; dolu hap seçilene kayar. */
@Composable
private fun QueueSwitch(past: Boolean, onSelect: (Boolean) -> Unit) = BoxWithConstraints(
    Modifier.fillMaxWidth().padding(16.dp, 0.dp, 16.dp, 12.dp).height(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest),
) {
    val colors = MaterialTheme.colorScheme
    val half = maxWidth / 2
    val place by animateDpAsState(if (past) half else 0.dp, Motion.defaultSpatial(), label = "sıra ya da geçmiş")
    Box(Modifier.offset { IntOffset(place.roundToPx(), 0) }.width(half).fillMaxHeight().background(if (Skin.flat) colors.primary else colors.onSurface, CircleShape))
    Row(Modifier.fillMaxSize().selectableGroup()) {
        for (side in listOf(false, true)) {
            val front by animateColorAsState(if (side != past) colors.onSurface else if (Skin.flat) colors.onPrimary else colors.surface, Motion.defaultEffects(), label = "sıra ya da geçmiş yazısı")
            Row(
                Modifier.weight(1f).fillMaxHeight().clip(CircleShape).selectable(side == past, role = Role.Tab) { onSelect(side) },
                Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
            ) {
                Icon(painterResource(if (side) R.drawable.ic_history else R.drawable.ic_queue), null, Modifier.size(20.dp), front)
                Text(stringResource(if (side) R.string.past else R.string.queue), color = front, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

internal fun LazyListScope.heading(key: String, text: @Composable () -> String) = item(key) {
    Text(text(), Modifier.padding(start = 20.dp, top = 14.dp, bottom = 4.dp), style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun Entry(
    entry: QueueEntry,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onJump: (Long) -> Unit,
    onRemove: ((Long) -> Unit)?,
    handle: @Composable () -> Unit,
) = SongLine(entry.song.coverKey, entry.song.coverColor, entry.song.title, entry.song.artist ?: stringResource(R.string.unknown_artist), isCurrent, isPlaying, { onJump(entry.item.id) }) {
    if (onRemove != null) {
        IconAction(
            R.drawable.ic_close,
            stringResource(R.string.remove_from_queue, entry.song.title),
            { onRemove(entry.item.id) },
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    handle()
}

/** Kapak, ad ve altında [note]; [end] sağdaki düğmeler. Sırada ve geçmişte aynı. */
@Composable
internal fun SongLine(
    coverKey: String?, coverColor: Int?, title: String, note: String, isCurrent: Boolean, isPlaying: Boolean, onClick: () -> Unit, end: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 60.dp)
            .padding(start = 20.dp, end = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            Cover(coverKey, coverColor, Modifier.size(44.dp))
            if (isCurrent) PlayingBars(isPlaying, colors.primary, Modifier.matchParentSize().clip(CoverShape))
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                color = if (isCurrent) colors.primary else colors.onSurface,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                note,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        end()
    }
}

/** Karıştırmanın biçimi; seçince sıradakiler hemen yeniden dizilir. Seçili olana yeniden dokunmak yeniden karar. */
@Composable
private fun ShuffleChips(selected: ShuffleMode?, onSelect: (ShuffleMode?) -> Unit, detail: Boolean) = Column(Modifier.padding(bottom = 6.dp)) {
    val colors = MaterialTheme.colorScheme
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(listOf<ShuffleMode?>(null) + ShuffleMode.entries) { mode ->
            val isOn = mode == selected
            val back by animateColorAsState(if (isOn) (if (Skin.flat) colors.primary else colors.onSurface) else colors.surfaceContainerHighest, Motion.defaultEffects(), label = "biçim")
            val front by animateColorAsState(if (isOn) (if (Skin.flat) colors.onPrimary else colors.surface) else colors.onSurface, Motion.defaultEffects(), label = "biçim yazısı")
            Row(
                Modifier.clip(CircleShape).background(back).selectable(isOn, role = Role.RadioButton) { onSelect(mode) }.padding(16.dp, 12.dp),
                Arrangement.spacedBy(6.dp),
                Alignment.CenterVertically,
            ) {
                if (isOn && mode != null) Icon(painterResource(R.drawable.ic_shuffle), null, Modifier.size(16.dp), tint = front)
                Text(stringResource(mode.label), color = front, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
    if (detail) Text(
        stringResource(selected.detail), Modifier.padding(20.dp, 8.dp),
        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
    )
}

private val ShuffleMode?.label
    get() = when (this) {
        null -> R.string.shuffle_none
        ShuffleMode.SMART -> R.string.shuffle_smart
        ShuffleMode.PURE -> R.string.shuffle_pure
        ShuffleMode.DISCOVER -> R.string.shuffle_discover
        ShuffleMode.FAVORITES -> R.string.shuffle_favorites
        ShuffleMode.FRESH -> R.string.shuffle_fresh
    }

private val ShuffleMode?.detail
    get() = when (this) {
        null -> R.string.shuffle_none_detail
        ShuffleMode.SMART -> R.string.shuffle_smart_detail
        ShuffleMode.PURE -> R.string.shuffle_pure_detail
        ShuffleMode.DISCOVER -> R.string.shuffle_discover_detail
        ShuffleMode.FAVORITES -> R.string.shuffle_favorites_detail
        ShuffleMode.FRESH -> R.string.shuffle_fresh_detail
    }
