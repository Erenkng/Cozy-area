package com.eren.muzik.ui.tablet.looks

import com.eren.muzik.ui.theme.Ink
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.eren.muzik.R
import com.eren.muzik.core.clockAfter
import com.eren.muzik.core.clockEnding
import com.eren.muzik.player.RepeatMode
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.motion.lerp
import com.eren.muzik.ui.motion.segment
import com.eren.muzik.ui.player.ProgressLine
import com.eren.muzik.ui.player.QueueEntry
import com.eren.muzik.ui.tablet.StageView
import com.eren.muzik.ui.tablet.bottomInset
import com.eren.muzik.ui.tablet.topInset
import kotlinx.coroutines.delay

private val Head = 92.dp
private val RowGround = Color(0xFF17171A)

/**
 * Akşam planı: sağda sıra bir saatin üstünde durur. Altta çalan şarkı, hemen üstünde sıradaki, yukarı doğru sonrası;
 * her birinin yanında çalacağı saat, tepede müziğin kaçta biteceği. Solda sayfa ya da sözler.
 */
@Composable
internal fun EveningLook(parts: LookParts) = BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
    val low = bottomInset()
    val window = maxWidth
    val high = maxHeight - low
    val song = parts.song
    val actions = parts.actions
    val wide = window >= 1_200.dp
    val column = if (song == null) 0.dp else if (wide) window / 3 else maxOf(362.dp, window / 2)
    val x = window - column
    val half = window / 2
    val opening = parts.opening
    val p = opening.amount
    val fromMini = opening.moves && !opening.full
    val fromFull = opening.moves && opening.full
    val edits = parts.view == StageView.QUEUE
    val block by animateFloatAsState((if (edits) 216.dp else minOf(high / 2, column + 30.dp)).value, glide(), label = "blok")
    val final = high.value - block
    // Çalan bloğun üst kenarı; satırlar ona bağlı gider.
    fun top(): Float = if (fromMini) lerp(high.value - 154f, final, p()) else if (fromFull) lerp(48f, final, p()) else final
    if (song != null && actions != null) Box(Modifier.at(x, 0.dp, column, maxHeight).clipToBounds()) {
        Crossfade(edits, Modifier.fillMaxSize(), if (Motion.enabled) tween(260) else snap(), label = "sıra") { editing ->
            if (editing) QueueStage(parts, Modifier.padding(start = 12.dp, top = Head, end = 12.dp).fillMaxWidth().height((final.dp - Head).coerceAtLeast(120.dp)))
            else Times(parts, column, final.dp, Modifier.graphicsLayer { translationY = (top() - final).dp.toPx() })
        }
        // Sıra kısaysa başlık boşluğun üstünde kalmaz, en üstteki satıra iner. Zemini hep doludur: satırlar altından geçer.
        val rows = parts.upcoming.withIndex().sumOf { (i, entry) -> rowHigh(entry.song.durationMs, i).toDouble() }.toFloat()
        val drop = if (edits || parts.upcoming.isEmpty()) 0f else (final - Head.value - rows).coerceAtLeast(0f)
        EveningHeader(parts, edits, Modifier.fillMaxWidth().graphicsLayer { translationY = drop.dp.toPx() + if (drop > 0f) (top() - final).dp.toPx() else 0f }, seen = { if (fromFull) segment(p(), 0f, 0.3f) else if (fromMini) segment(p(), 0.6f, 0.95f) else 1f })
    }
    if (fromFull && opening.running) Box(Modifier.width(x).fillMaxHeight().shown { 1f - segment(p(), 0.2f, 0.8f) }.background(parts.tone))
    // Sayfa açılırken sütunun üstünden sola kayar.
    val leftWide = if (wide && parts.view == StageView.LYRICS) x / 2 else x
    val glides = { segment(p(), 0f, 0.65f) }
    Box(
        Modifier.width(x).fillMaxHeight().then(if (fromMini) Modifier.comes(half, 0.dp, glides) else if (fromFull) Modifier.shown { segment(p(), 0.45f, 0.85f) } else Modifier).drawBehind {
            drawRect(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent), size.width, size.width + 14.dp.toPx()), Offset(size.width, 0f), Size(14.dp.toPx(), size.height))
        }.background(MaterialTheme.colorScheme.background),
    ) {
        Box(Modifier.width(leftWide).fillMaxHeight().clipToBounds()) { parts.page() }
        Crossfade(parts.view == StageView.LYRICS && song != null, Modifier.align(Alignment.TopEnd).width(if (wide) x / 2 else x).fillMaxHeight(), if (Motion.enabled) tween(300) else snap(), label = "sözler") { sings ->
            if (sings) Box(Modifier.fillMaxSize().background(parts.tone.copy(alpha = 0.7f).compositeOver(MaterialTheme.colorScheme.background))) {
                LyricsStage(parts, Modifier.fillMaxSize().padding(20.dp, topInset() + 8.dp, 20.dp, low + if (wide) 12.dp else 92.dp), bar = 56.dp)
            }
        }
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(150.dp + low).drawBehind { if (parts.view != StageView.LYRICS) drawRect(Brush.verticalGradient(0f to Color.Transparent, 0.8f to Color(0xFF121214))) })
        TabsRow(
            parts, Modifier.align(Alignment.BottomStart).padding(start = (leftWide - minOf(338.dp, leftWide - 24.dp)) / 2, bottom = low + 22.dp).size(minOf(338.dp, leftWide - 24.dp), 64.dp).clip(RoundedCornerShape(32.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(4.dp), back = false,
        )
    }
    if (song == null || actions == null) return@BoxWithConstraints
    val tone = parts.tone
    val cover = rememberLookCover(parts)
    val pill = with(LocalDensity.current) { { Rect((half + 12.dp - x).toPx(), (high.value - 154f - final).dp.toPx(), (half + 350.dp - x).toPx(), (high.value - 98f - final).dp.toPx()) } }
    val late = { if (fromMini) segment(p(), 0.6f, 0.92f) else 1f }
    Box(
        Modifier.at(x, final.dp, column, if (fromFull && opening.running) high + low else block.dp + low).graphicsLayer { if (fromFull) translationY = (top() - final).dp.toPx(); clip = !fromMini }.then(if (fromMini) Modifier.grows(tone, pill, 28.dp, p) else Modifier.background(tone)),
    ) {
        Box(Modifier.size(column)) { if (fromMini) GrowingCover(parts, half + 12.dp - x, (high.value - 154f - final).dp, column, { segment(p(), 0f, 0.85f) }) { LookCover(parts, cover, column) } else LookCover(parts, cover, column) }
        val bottom = block
        Box(Modifier.fillMaxSize().shown { if (fromMini) segment(p(), 0.35f, 0.65f) else if (fromFull) segment(p(), 0.1f, 0.5f) else 1f }.veil(tone, { bottom - 315f }) { bottom - 105f })
        // Telefonda yazılar kapağın altındaydı; bloğa onunla birlikte iner.
        Box(Modifier.fillMaxWidth().height(block.dp).then(if (fromFull) Modifier.comes(0.dp, 220.dp, p) else Modifier)) {
            Row(Modifier.align(Alignment.BottomStart).padding(start = 24.dp, end = 12.dp, bottom = if (edits) 146.dp else 150.dp).fillMaxWidth().shown(late), verticalAlignment = Alignment.CenterVertically) {
                Names(parts, if (edits) lookName() else lookTitle(), MaterialTheme.typography.bodyLarge, Modifier.weight(1f), lines = if (edits) 1 else 2)
                ViewKey(parts, StageView.LYRICS)
                LikeKey(parts)
            }
            ProgressLine(parts.positionMs, song.durationMs, Ink, actions.seek, Modifier.align(Alignment.BottomCenter).padding(bottom = 88.dp).fillMaxWidth().padding(horizontal = 24.dp).shown(late), waves = parts.now.isPlaying)
            Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 32.dp).fillMaxWidth().padding(horizontal = 12.dp).shown(late), Arrangement.SpaceBetween) {
                ShuffleKey(parts)
                RepeatKey(parts)
            }
        }
    }
    if (fromMini) MiniWords(parts, half + 12.dp, high, 0.dp)
    // Çalma düğmeleri blokla kırpılmaz: açılışın her anında görünür ve basılır.
    Transport(
        parts, 76.dp, 56.dp, 4.dp,
        Modifier.at(x + column / 2 - 98.dp, high - 94.dp, 196.dp, 76.dp).graphicsLayer {
            if (fromMini) {
                lerp(0.6f, 1f, p()).let { scaleX = it; scaleY = it }
                translationX = (half + 322.dp - x - column / 2).toPx() * (1f - p())
                translationY = -70.dp.toPx() * (1f - segment(p(), 0.4f, 1f))
            } else if (fromFull) translationY = -116.dp.toPx() * (1f - p())
        },
    )
}

/** Tepede: müzik kaçta biter. Yanında uyku, sırayı düzenleme ve üç nokta. */
@Composable
internal fun EveningHeader(parts: LookParts, edits: Boolean, modifier: Modifier, seen: () -> Float, first: (@Composable () -> Unit)? = null) = Row(modifier.background(MaterialTheme.colorScheme.background).shown(seen).padding(start = if (first == null) 24.dp else 8.dp, top = maxOf(topInset(), 36.dp), end = 8.dp, bottom = 4.dp).height(52.dp), verticalAlignment = Alignment.CenterVertically) {
    val now by minute()
    val left = parts.upcoming.sumOf { it.song.durationMs } + ((parts.song?.durationMs ?: 0) - parts.positionMs()).coerceAtLeast(0)
    val sleeps = parts.sleepMinutes
    val text = when {
        !parts.now.isPlaying -> stringResource(R.string.evening_paused)
        parts.sleepAtEnd -> clockAfter(((parts.song?.durationMs ?: 0) - parts.positionMs()).coerceAtLeast(0), now).let { stringResource(R.string.evening_stops, it, clockEnding(it)) }
        sleeps != null -> clockAfter(sleeps * 60_000L, now).let { stringResource(R.string.evening_stops, it, clockEnding(it)) }
        parts.now.repeat != RepeatMode.OFF -> stringResource(R.string.evening_endless)
        else -> clockAfter(left, now).let { stringResource(R.string.evening_ends, it, clockEnding(it)) }
    }
    first?.invoke()
    Column(Modifier.weight(1f)) {
        Text(text, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            if (parts.upcoming.isEmpty()) stringResource(R.string.evening_last) else pluralStringResource(R.plurals.queue_left, parts.upcoming.size, parts.upcoming.size),
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, maxLines = 1,
        )
    }
    SleepKey(parts, 44.dp, 22.dp)
    IconAction(if (edits) R.drawable.ic_close else R.drawable.ic_queue, stringResource(if (edits) R.string.evening_done else R.string.evening_edit), parts.click { parts.show(if (edits) null else StageView.QUEUE) }, size = 44.dp, iconSize = 22.dp, tint = Ink)
    MoreKey(parts, 44.dp, 22.dp)
}

/** Sıradakiler aşağıdan yukarıya, her biri kendi saatinde. Uzun şarkı biraz daha çok yer tutar. */
@Composable
internal fun Times(parts: LookParts, column: Dp, bottom: Dp, modifier: Modifier) = Box(modifier.width(column).height(bottom).clipToBounds()) {
    val now by minute()
    val upcoming = parts.upcoming
    if (upcoming.isEmpty()) {
        Text(stringResource(R.string.evening_empty), Modifier.align(Alignment.BottomStart).padding(24.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        return@Box
    }
    val first = ((parts.song?.durationMs ?: 0) - parts.positionMs()).coerceAtLeast(0)
    val starts = remember(upcoming, first / 30_000) { var at = first; upcoming.map { entry -> at.also { at += entry.song.durationMs } } }
    val list = rememberLazyListState()
    // Şarkı bitince sütun bir satır iner.
    LaunchedEffect(upcoming.firstOrNull()?.item?.id) { if (list.firstVisibleItemIndex < 3) list.scrollToItem(0) }
    val steady = parts.now.isPlaying && parts.now.repeat == RepeatMode.OFF
    val stop = parts.sleepMinutes?.let { it * 60_000L } ?: if (parts.sleepAtEnd) first else null
    LazyColumn(Modifier.fillMaxSize().padding(top = Head), list, reverseLayout = true) {
        itemsIndexed(upcoming, key = { _, entry -> entry.item.id }) { index, entry ->
            val high = rowHigh(entry.song.durationMs, index).dp
            val start = starts.getOrElse(index) { 0L }
            Row(
                Modifier.animateItem().fillMaxWidth().height(high).padding(top = 1.dp).background(RowGround).clickable(role = Role.Button) { parts.jump(entry.item.id) }.padding(horizontal = 24.dp).graphicsLayer { alpha = if (stop != null && start >= stop) 0.4f else 1f },
                Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
            ) {
                Text(if (steady) clockAfter(start, now) else "--:--", Modifier.width(46.dp), if (steady) parts.accent else MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"), maxLines = 1)
                Column(Modifier.weight(1f)) {
                    if (index == 0) Text(stringResource(R.string.evening_next), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                    Text(entry.song.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (index != 0) Text(entry.song.artist.orEmpty(), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                SmallCover(entry.song.coverKey, entry.song.coverColor, Modifier.size(40.dp), RoundedCornerShape(8.dp))
            }
        }
    }
}

/** Uzun şarkı biraz daha yüksek; en alttaki, sıradaki, bir satır yazı daha taşır. */
private fun rowHigh(durationMs: Long, index: Int): Float = (52 + (durationMs / 60_000f - 3) * 8).coerceIn(52f, 88f) + if (index == 0) 8f else 0f

/** Saat; dakikada iki kez yenilenir. */
@Composable
private fun minute() = produceState(System.currentTimeMillis()) {
    while (true) {
        delay(30_000)
        value = System.currentTimeMillis()
    }
}
