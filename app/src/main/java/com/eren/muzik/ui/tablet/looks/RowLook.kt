package com.eren.muzik.ui.tablet.looks

import com.eren.muzik.ui.theme.Ink
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eren.muzik.R
import com.eren.muzik.player.QueueItem
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.motion.lerp
import com.eren.muzik.ui.motion.segment
import com.eren.muzik.ui.player.ProgressLine
import com.eren.muzik.ui.player.formatTime
import com.eren.muzik.ui.tablet.StageView
import com.eren.muzik.ui.tablet.bottomInset
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/** Çalan satırın hali: sayfanın altına yanaşmış, listenin içinde açık, bütün ekrana açılmış. */
private enum class RowState { DOCKED, LIST, WHOLE }

private val RowOpen = 276.dp
private val RowDocked = 96.dp
private val RowBar = 80.dp
private val RowLine = 48.dp

/**
 * Açılan satır: ayrı oynatıcı yoktur, çalan şarkı listenin açık satırıdır. Yeri hiç değişmez, liste arkasından kayar;
 * önceki şarkılar üstünde, sonrakiler altında durur. Başka sayfadayken aynı satır alta yanaşır.
 */
@Composable
internal fun RowLook(parts: LookParts) = BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
    val low = bottomInset()
    val window = maxWidth
    val high = maxHeight - low
    val half = window / 2
    val song = parts.song
    val opening = parts.opening
    val p = opening.amount
    val fromMini = opening.moves && !opening.full
    val fromFull = opening.moves && opening.full
    val state = if (song != null && parts.view != null) RowState.WHOLE else if (song != null && parts.listening) RowState.LIST else RowState.DOCKED
    Box(Modifier.fillMaxWidth().height(high - (RowBar - 8.dp) - if (song == null) 0.dp else RowDocked).clipToBounds().pageGlides(parts, half).then(if (fromFull) Modifier.shown { segment(p(), 0.95f, 1f) } else Modifier)) { parts.page() }
    if (song != null) {
        Crossfade(state != RowState.DOCKED, Modifier.fillMaxSize().shown { if (fromFull) segment(p(), 0.3f, 0.9f) else 1f }, if (Motion.enabled) tween(240) else snap(), label = "liste") { listed ->
            if (listed) RowTable(parts, window, high)
        }
    }
    // Alt çubuk: sekmeler ve ayarlar.
    Box(Modifier.offset(y = high - RowBar).fillMaxWidth().height(RowBar + low).shown { if (opening.moves) segment(p(), 0f, 0.4f) else 1f }.background(MaterialTheme.colorScheme.background))
    ComingTabs(parts, Modifier.at(20.dp, high - 72.dp, 326.dp, 64.dp).then(if (fromMini) Modifier.comes(half - 8.dp, (-14).dp, p) else if (fromFull) Modifier.shown { segment(p(), 0.5f, 0.9f) } else Modifier), p)
    Box(Modifier.at(window - 63.dp, high - 64.dp, 48.dp, 48.dp).shown { if (opening.moves) segment(p(), 0.45f, 0.85f) else 1f }) {
        IconAction(R.drawable.ic_settings, stringResource(R.string.settings), parts.onSettings, tint = Ink.copy(alpha = if (parts.inSettings) 1f else 0.72f))
    }
    if (song == null) return@BoxWithConstraints
    val actions = parts.actions ?: return@BoxWithConstraints
    // Satırın üstü, boyu ve kapağı; hepsi tek hareketle değişir.
    val whole = minOf(half, (high - RowLine * 2) * 0.62f)
    val top by animateFloatAsState(when (state) { RowState.DOCKED -> high - RowBar - RowDocked; RowState.LIST -> high - 136.dp - RowOpen; RowState.WHOLE -> RowLine }.value, glide(), label = "satır")
    val tall by animateFloatAsState(when (state) { RowState.DOCKED -> RowDocked; RowState.LIST -> RowOpen; RowState.WHOLE -> high - RowLine * 2 }.value, glide(), label = "satır boyu")
    val picture by animateFloatAsState(when (state) { RowState.DOCKED -> RowDocked; RowState.LIST -> RowOpen; RowState.WHOLE -> whole }.value, glide(), label = "satır kapağı")
    val tone = parts.tone
    fun y(): Float = if (fromMini) lerp(high.value - 154f, top, p()) else if (fromFull) lerp(0f, top, p()) else top
    fun h(): Float = if (fromMini) lerp(56f, tall, p()) else if (fromFull) lerp((high + low).value, tall, p()) else tall
    Box(
        Modifier.fillMaxSize().drawBehind {
            val x = if (fromMini) lerp((half + 12.dp).toPx(), 0f, p()) else 0f
            val end = if (fromMini) lerp((half + 350.dp).toPx(), size.width, p()) else size.width
            drawRoundRect(tone, Offset(x, y().dp.toPx()), Size(end - x, h().dp.toPx()), CornerRadius(if (fromMini) 28.dp.toPx() * (1f - segment(p(), 0.5f, 1f)) else 0f))
        },
    )
    // Satırın boş yeri: yanaşıkken listeyi açar; açıkken altındaki listeye dokunulmasın.
    Box(
        Modifier.offset(y = when (state) { RowState.DOCKED -> high - RowBar - RowDocked; RowState.LIST -> high - 136.dp - RowOpen; RowState.WHOLE -> RowLine }).fillMaxWidth().height(if (state == RowState.DOCKED) RowDocked else if (state == RowState.LIST) RowOpen else high - RowLine * 2)
            .clickable(remember { MutableInteractionSource() }, null, state == RowState.DOCKED, stringResource(R.string.now_playing), onClick = parts.click { parts.listen(true) }),
    )
    if (fromMini) MiniWords(parts, half + 12.dp, high, -(half + 12.dp))
    val cover = rememberLookCover(parts)
    val biggest = maxOf(whole, RowOpen)
    Box(
        Modifier.size(biggest).graphicsLayer {
            transformOrigin = TransformOrigin(0f, 0f)
            val side = if (fromMini) lerp(44f, picture, p()) else if (fromFull) lerp(half.value, picture, p()) else picture
            (side / biggest.value).let { scaleX = it; scaleY = it }
            translationX = if (fromMini) (half + 18.dp).toPx() * (1f - p()) else if (fromFull) half.toPx() * (1f - segment(p(), 0f, 0.45f)) else 0f
            translationY = (if (fromMini) lerp(high.value - 148f, top, p()) else if (fromFull) lerp(48f, top, p()) else top).dp.toPx()
        }.fadesSide(right = { 0.36f * segment(picture, RowDocked.value, RowOpen.value) }, bottom = { if (state == RowState.WHOLE) 0.3f * segment(picture, RowOpen.value, maxOf(whole.value, RowOpen.value + 1f)) else 0f }),
    ) { LookCover(parts, cover, biggest) }
    // Çalma düğmeleri tek öbektir; üç halde de sağ sayfada kalır.
    val playX by animateFloatAsState((if (state == RowState.DOCKED) half + 112.dp else half + 179.dp).value, glide(), label = "çal x")
    val playY by animateFloatAsState((when (state) { RowState.DOCKED -> high - 128.dp; RowState.LIST -> high - 196.dp; RowState.WHOLE -> high - 100.dp }).value, glide(), label = "çal y")
    val playSize by animateFloatAsState(if (state == RowState.DOCKED) 0.7f else 1f, glide(), label = "çal boyu")
    Transport(
        parts, 76.dp, 56.dp, 6.dp,
        Modifier.size(200.dp, 76.dp).graphicsLayer {
            scaleX = playSize
            scaleY = playSize
            val x = if (fromMini) lerp(half.value + 322f, playX, p()) else playX
            val y = if (fromMini) lerp(high.value - 126f, playY, p()) else if (fromFull) lerp(high.value - 172f, playY, p()) else playY
            translationX = (x - 100f).dp.toPx()
            translationY = (y - 38f).dp.toPx()
        },
    )
    Crossfade(state, Modifier.fillMaxSize().shown { if (fromMini) segment(p(), 0.82f, 1f) else 1f }, if (Motion.enabled) tween(260) else snap(), label = "satır yazıları") { now ->
        Box(Modifier.fillMaxSize()) {
            when (now) {
                RowState.DOCKED -> {
                    val y = high - RowBar - RowDocked
                    Names(parts, lookName(), MaterialTheme.typography.bodySmall, Modifier.at(112.dp, y + 26.dp, half - 136.dp, 48.dp), lines = 1)
                    Row(Modifier.at(window - 183.dp + 14.dp, y + 24.dp, 160.dp, 48.dp)) {
                        LikeKey(parts)
                        ViewKey(parts, StageView.LYRICS)
                        ViewKey(parts, StageView.QUEUE)
                    }
                    val length = song.durationMs.coerceAtLeast(1)
                    Box(Modifier.at(half + 24.dp, y + 80.dp, half - 52.dp, 4.dp).drawBehind {
                        drawRoundRect(Ink.copy(alpha = 0.22f), cornerRadius = CornerRadius(2.dp.toPx()))
                        drawRoundRect(Ink, size = Size(size.width * (parts.positionMs().toFloat() / length).coerceIn(0f, 1f), size.height), cornerRadius = CornerRadius(2.dp.toPx()))
                    })
                }
                RowState.LIST -> {
                    val y = high - 136.dp - RowOpen
                    Row(Modifier.at(half + 24.dp, y + 20.dp, half - 40.dp, 96.dp).then(if (fromFull) Modifier.comes(0.dp, high - 362.dp - y, p) else Modifier)) {
                        Names(parts, lookTitle(), MaterialTheme.typography.bodyLarge, Modifier.weight(1f))
                        LikeKey(parts)
                        MoreKey(parts)
                    }
                    ProgressLine(parts.positionMs, song.durationMs, Ink, actions.seek, Modifier.at(half + 24.dp, y + 122.dp, half - 52.dp, 74.dp).then(if (fromFull) Modifier.comes(0.dp, 20.dp, p) else Modifier), waves = parts.now.isPlaying)
                    Row(Modifier.at(half + 11.dp, y + 192.dp, half - 26.dp, 48.dp).shown { if (fromFull) segment(p(), 0.6f, 0.9f) else 1f }, Arrangement.SpaceBetween) {
                        ViewKey(parts, StageView.LYRICS)
                        ViewKey(parts, StageView.QUEUE)
                    }
                }
                RowState.WHOLE -> {
                    // Komşu şarkılar hep görünür: satır listeden kopmamıştır.
                    val columns = RowColumns(window)
                    val ground = MaterialTheme.colorScheme.background
                    parts.queue.items.getOrNull(parts.queue.currentIndex - 1).let { Box(Modifier.fillMaxWidth().height(RowLine).background(ground)) { it?.let { SongLine(parts, it, columns) } } }
                    parts.queue.items.getOrNull(parts.queue.currentIndex + 1).let { Box(Modifier.offset(y = high - RowLine).fillMaxWidth().height(RowLine + low).background(ground)) { it?.let { SongLine(parts, it, columns) } } }
                    Row(Modifier.at(28.dp, high - 264.dp, half - 48.dp, 96.dp), verticalAlignment = Alignment.CenterVertically) {
                        Names(parts, lookTitle(), MaterialTheme.typography.bodyLarge, Modifier.weight(1f))
                        LikeKey(parts)
                    }
                    ProgressLine(parts.positionMs, song.durationMs, Ink, actions.seek, Modifier.at(half + 24.dp, high - 198.dp, half - 52.dp, 74.dp), waves = parts.now.isPlaying)
                    Row(Modifier.at(half + 11.dp, high - 124.dp, half - 26.dp, 48.dp), Arrangement.SpaceBetween) {
                        ViewKey(parts, StageView.LYRICS)
                        ViewKey(parts, StageView.QUEUE)
                    }
                    Row(Modifier.at(15.dp, high - 124.dp, half - 26.dp, 48.dp), Arrangement.SpaceBetween) {
                        IconAction(R.drawable.ic_collapse, stringResource(R.string.collapse_player), parts.click { parts.show(null) }, tint = Ink)
                        ShuffleKey(parts)
                        RepeatKey(parts)
                        OutputKey(parts)
                        SleepKey(parts)
                        MoreKey(parts)
                    }
                    Crossfade(parts.view, Modifier.at(half + 12.dp, RowLine + 12.dp, half - 24.dp, high - RowLine - 220.dp), Motion.fade(), label = "satır paneli") { view ->
                        if (view == StageView.QUEUE) QueueStage(parts, Modifier.fillMaxSize()) else LyricsStage(parts, Modifier.fillMaxSize(), bar = 60.dp)
                    }
                }
            }
        }
    }
}

/** Çalan liste, sütunlarıyla. Açık satırın yeri boş bırakılır; elle kaydırılınca beş saniye sonra yerine döner. */
@Composable
private fun RowTable(parts: LookParts, window: Dp, high: Dp) = Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    val columns = RowColumns(window)
    val items = parts.queue.items
    val current = parts.queue.currentIndex.coerceAtLeast(0)
    val head = 132.dp
    val list = rememberLazyListState(current)
    LaunchedEffect(current) {
        val far = kotlin.math.abs(list.firstVisibleItemIndex - current) > 12
        if (!Motion.enabled || far) list.scrollToItem(current) else list.animateScrollToItem(current)
    }
    LaunchedEffect(list, current) {
        snapshotFlow { list.isScrollInProgress }.collectLatest { moving ->
            if (moving) return@collectLatest
            delay(5_000)
            if (list.firstVisibleItemIndex != current || list.firstVisibleItemScrollOffset != 0) if (Motion.enabled) list.animateScrollToItem(current) else list.scrollToItem(current)
        }
    }
    LazyColumn(
        Modifier.offset(y = head).fillMaxWidth().height(high - 136.dp + RowLine - head), list,
        // Açık satır hep aynı yerde: ilk şarkı da oraya iner.
        contentPadding = PaddingValues(top = high - 136.dp - RowOpen - head, bottom = RowLine),
    ) {
        itemsIndexed(items, key = { _, item -> item.id }) { index, item ->
            if (index == current) Spacer(Modifier.fillMaxWidth().height(RowOpen)) else SongLine(parts, item, columns)
        }
    }
    // Çalandan önce az şarkı varsa başlık boşluğun üstünde kalmaz, ilk satırın hemen üstüne iner.
    val drop by remember(list) { derivedStateOf { list.layoutInfo.let { info -> info.visibleItemsInfo.firstOrNull()?.takeIf { it.index == 0 }?.let { (it.offset - info.viewportStartOffset).coerceAtLeast(0) } ?: 0 } } }
    Box(Modifier.fillMaxWidth().height(head).graphicsLayer { translationY = drop.toFloat() }.background(MaterialTheme.colorScheme.background)) {
        Row(Modifier.padding(start = 16.dp, top = 40.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconAction(R.drawable.ic_back, stringResource(R.string.back), parts.click { parts.listen(false) })
            Text(parts.listName, Modifier.weight(1f).padding(end = 28.dp), style = MaterialTheme.typography.headlineMedium.copy(fontFamily = MaterialTheme.typography.headlineLarge.fontFamily, fontWeight = MaterialTheme.typography.headlineLarge.fontWeight), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        val style = MaterialTheme.typography.labelMedium
        for ((x, name) in listOf(columns.name to R.string.column_title, columns.artist to R.string.column_artist, columns.album to R.string.column_album)) Text(stringResource(name), Modifier.offset(x, 104.dp), quiet, style = style)
        Text(stringResource(R.string.column_time), Modifier.align(Alignment.TopEnd).offset((-28).dp, 104.dp), quiet, style = style)
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(1.dp).background(Ink.copy(alpha = 0.12f)))
    }
}

/** Sütunların soldan yeri. Ad kıvrımın solunda biter, sanatçı sağında başlar. */
private class RowColumns(window: Dp) {
    val name = 78.dp
    val nameWidth = window / 2 - 90.dp
    val artist = window / 2 + 24.dp
    val album = window - minOf(window * 0.24f, 300.dp)
    val artistWidth = album - artist - 12.dp
    val albumWidth = window - album - 84.dp
}

@Composable
private fun SongLine(parts: LookParts, item: QueueItem, columns: RowColumns) {
    val song by remember(item.songId) { parts.songOf(item.songId) }.collectAsStateWithLifecycle(null)
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    Box(Modifier.fillMaxWidth().height(RowLine).clickable(role = Role.Button) { parts.jump(item.id) }.drawBehind { drawRect(Ink.copy(alpha = 0.07f), Offset(columns.name.toPx(), size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx())) }) {
        SmallCover(song?.coverKey, song?.coverColor, Modifier.align(Alignment.CenterStart).padding(start = 28.dp).size(36.dp), RoundedCornerShape(8.dp))
        val middle = Modifier.align(Alignment.CenterStart)
        Text(song?.title.orEmpty(), middle.offset(x = columns.name).width(columns.nameWidth), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(song?.artist.orEmpty(), middle.offset(x = columns.artist).width(columns.artistWidth), quiet, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(song?.album.orEmpty(), middle.offset(x = columns.album).width(columns.albumWidth), quiet, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        song?.let { Text(formatTime(it.durationMs), Modifier.align(Alignment.CenterEnd).padding(end = 28.dp), quiet, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")) }
    }
}
