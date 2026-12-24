package com.eren.muzik.ui.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eren.muzik.R
import com.eren.muzik.data.LyricLine
import com.eren.muzik.data.Lyrics
import com.eren.muzik.data.LyricsState
import com.eren.muzik.data.SongLyrics
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.motion.lerp
import kotlinx.coroutines.delay

/** Sözün ekrandaki hali. */
data class LyricsView(val songId: Long? = null, val saved: SongLyrics? = null, val searching: Boolean = false, val offline: Boolean = false)

data class LyricsActions(
    val search: () -> Unit,
    val nextVersion: () -> Unit,
    val shift: (deltaMs: Long) -> Unit,
    val hide: () -> Unit,
)

/** Ekrandaki bir satır; [line] null ise sözsüz ara. */
internal class LyricRow(val startMs: Long, val endMs: Long, val line: LyricLine?)

/** Uzun sözsüz bölümler (giriş dahil) üç nokta olur. */
internal fun lyricRows(lyrics: Lyrics): List<LyricRow> = buildList {
    val lines = lyrics.lines
    lines.firstOrNull()?.takeIf { it.startMs > 5_000 && it.text.isNotBlank() }?.let { add(LyricRow(0, it.startMs, null)) }
    lines.forEachIndexed { i, line ->
        val end = lines.getOrNull(i + 1)?.startMs ?: (line.startMs + 8_000)
        if (line.text.isNotBlank()) add(LyricRow(line.startMs, end, line)) else if (i < lines.lastIndex && end - line.startMs > 4_000) add(LyricRow(line.startMs, end, null))
    }
}

/** [time] anında söylenen satır; henüz başlamadıysa -1. */
internal fun activeRow(rows: List<LyricRow>, time: Long): Int = rows.indexOfLast { it.startMs <= time }

/** Satırın dolan kısmı: tamamı söylenen harf sayısı ve söylenmekte olan kelimenin payı. */
internal class Fill(val done: Int, val wordEnd: Int, val part: Float)

internal fun fillOf(line: LyricLine, endMs: Long, time: Long): Fill {
    var chars = 0
    line.words.forEachIndexed { i, word ->
        val next = line.words.getOrNull(i + 1)?.startMs ?: endMs
        // Kelime, sonraki uzaksa bile en çok bir saniyede dolar.
        val end = minOf(next, word.startMs + 1_000)
        val wordEnd = (chars + word.text.trimEnd().length).coerceAtMost(line.text.length)
        if (time < end) return Fill(chars, wordEnd, ((time - word.startMs).toFloat() / (end - word.startMs).coerceAtLeast(1)).coerceIn(0f, 1f))
        chars = (chars + word.text.length).coerceAtMost(line.text.length)
    }
    return Fill(line.text.length, line.text.length, 0f)
}

/** Kapağın yerini alan sözler. [liveMs] her karede sorulan gerçek konum. */
@Composable
fun LyricsPanel(view: LyricsView, liveMs: () -> Long, isPlaying: Boolean, onSeek: (Long) -> Unit, actions: LyricsActions, modifier: Modifier = Modifier) {
    val saved = view.saved
    val lyrics = saved?.lyrics
    val screen = LocalView.current
    DisposableEffect(isPlaying && lyrics != null) {
        screen.keepScreenOn = isPlaying && lyrics != null
        onDispose { screen.keepScreenOn = false }
    }
    Box(modifier) {
        when {
            lyrics != null && lyrics.timed -> Flowing(lyrics, saved.offsetMs, view.songId, liveMs, isPlaying, onSeek)
            lyrics != null -> Column(Modifier.fillMaxSize().softEdges().verticalScroll(rememberScrollState()).padding(24.dp, 40.dp), Arrangement.spacedBy(18.dp)) {
                Text(stringResource(R.string.lyrics_untimed), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.7f))
                Text(lyrics.plain.orEmpty(), style = MaterialTheme.typography.titleMedium.copy(fontSize = 22.sp, lineHeight = 34.sp))
            }
            else -> Column(
                Modifier.fillMaxSize().padding(32.dp),
                Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
                Alignment.CenterHorizontally,
            ) {
                val text = when {
                    view.searching -> R.string.lyrics_searching
                    saved?.state == LyricsState.INSTRUMENTAL -> R.string.lyrics_instrumental
                    saved == null && view.offline -> R.string.lyrics_offline
                    else -> R.string.lyrics_none
                }
                Text(stringResource(text), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                if (!view.searching) TextButton(actions.search) { Text(stringResource(R.string.lyrics_search), color = Color.White) }
            }
        }
        if (lyrics != null) LyricsMenu(saved, actions, Modifier.align(Alignment.BottomEnd))
    }
}

@Composable
private fun Flowing(lyrics: Lyrics, offsetMs: Long, songId: Long?, liveMs: () -> Long, isPlaying: Boolean, onSeek: (Long) -> Unit) {
    val rows = remember(lyrics) { lyricRows(lyrics) }
    val live by rememberUpdatedState(liveMs)
    val offset by rememberUpdatedState(offsetMs)
    var time by remember(songId) { mutableLongStateOf(liveMs() + offsetMs) }
    var active by remember(rows) { mutableIntStateOf(activeRow(rows, time)) }
    var heldUntil by remember { mutableLongStateOf(0L) }
    val list = rememberLazyListState((active - 1).coerceAtLeast(0))
    LaunchedEffect(rows, isPlaying) {
        while (true) {
            withFrameMillis {
                time = live() + offset
                // Satır, söz başlamadan az önce öne gelir ki göz yetişsin.
                active = activeRow(rows, time + 120)
            }
            if (!isPlaying) delay(200)
        }
    }
    // Kullanıcı elle gezerken liste kaçmasın.
    LaunchedEffect(list) {
        list.interactionSource.interactions.collect { if (it is DragInteraction.Start) heldUntil = System.nanoTime() / 1_000_000 + 4_000 }
    }
    BoxWithConstraints(Modifier.fillMaxSize().softEdges()) {
        val above = with(LocalDensity.current) { (maxHeight * 0.3f).roundToPx() }
        LaunchedEffect(active, rows) {
            val wait = heldUntil - System.nanoTime() / 1_000_000
            if (wait > 0) delay(wait)
            val target = active.coerceAtLeast(0)
            if (Motion.enabled) list.animateScrollToItem(target, -above) else list.scrollToItem(target, -above)
        }
        LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(top = maxHeight * 0.3f, bottom = maxHeight * 0.6f)) {
            itemsIndexed(rows) { i, row ->
                val state = if (i == active) 0 else if (i < active) -1 else 1
                if (row.line == null) Gap(row, state == 0) { time } else Line(row, row.line, state, { time }) { onSeek((row.startMs - offset).coerceAtLeast(0)) }
            }
        }
    }
}

/** [state]: -1 söylendi, 0 söyleniyor, 1 sırada. */
@Composable
private fun Line(row: LyricRow, line: LyricLine, state: Int, time: () -> Long, onClick: () -> Unit) {
    val glow by animateFloatAsState(if (state == 0) 1f else 0f, Motion.colorFlow(), label = "satır")
    val rest = if (state < 0) 0.5f else 0.38f
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val worded = line.words.isNotEmpty()
    Text(
        line.text,
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClickLabel = stringResource(R.string.lyrics_jump), role = Role.Button, onClick = onClick)
            .semantics { selected = state == 0 }
            .padding(horizontal = 24.dp, vertical = 9.dp)
            .graphicsLayer {
                val scale = lerp(0.95f, 1f, glow)
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(0f, 0.5f)
            }
            .drawWithContent {
                drawContent()
                val text = layout ?: return@drawWithContent
                if (glow <= 0f) return@drawWithContent
                if (!worded || state != 0) {
                    drawText(text, Color.White, alpha = glow)
                } else {
                    val fill = fillOf(line, row.endMs, time())
                    clipPath(filled(text, fill)) { drawText(text, Color.White) }
                }
            },
        color = Color.White.copy(alpha = rest),
        fontSize = 27.sp,
        lineHeight = 35.sp,
        fontWeight = FontWeight.Bold,
        onTextLayout = { layout = it },
    )
}

private fun filled(text: TextLayoutResult, fill: Fill): Path {
    val length = text.layoutInput.text.length
    val path = if (fill.done > 0) text.getPathForRange(0, fill.done.coerceAtMost(length)) else Path()
    if (fill.part > 0f && fill.wordEnd > fill.done && fill.done < length) {
        val first = text.getBoundingBox(fill.done)
        val last = text.getBoundingBox((fill.wordEnd - 1).coerceAtMost(length - 1))
        // Kelime satır sonunda bölünmez; bölündüyse ilk parçası dolar.
        val right = if (last.top == first.top) last.right else text.getLineRight(text.getLineForOffset(fill.done))
        path.addRect(Rect(first.left, first.top, lerp(first.left, right, fill.part), first.bottom))
    }
    return path
}

/** Sözsüz ara: üç nokta sırayla dolar. */
@Composable
private fun Gap(row: LyricRow, isActive: Boolean, time: () -> Long) = Box(
    Modifier.fillMaxWidth().padding(horizontal = 26.dp, vertical = 14.dp).drawBehind {
        val radius = 5.dp.toPx()
        val passed = if (isActive) ((time() - row.startMs).toFloat() / (row.endMs - row.startMs)).coerceIn(0f, 1f) * 3 else 0f
        repeat(3) { i ->
            val on = (passed - i).coerceIn(0f, 1f)
            drawCircle(Color.White, lerp(0.8f, 1.15f, on) * radius, Offset(radius + i * 22.dp.toPx(), size.height / 2), alpha = lerp(0.35f, 1f, on))
        }
    },
) { Text("", fontSize = 16.sp) }

private fun Modifier.softEdges() = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    drawRect(Brush.verticalGradient(0f to Color.Transparent, 0.12f to Color.Black, 0.82f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
}

@Composable
private fun LyricsMenu(saved: SongLyrics, actions: LyricsActions, modifier: Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier.padding(end = 8.dp)) {
        IconAction(R.drawable.ic_settings, stringResource(R.string.lyrics_options), { open = true })
        DropdownMenu(open, { open = false }) {
            if (saved.lyrics?.timed == true) {
                // Art arda basılabilsin diye menü kapanmaz.
                val shift = String.format(LocalLocale.current.platformLocale, "%+.1f", saved.offsetMs / 1000f)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton({ actions.shift(-500) }) { Text(stringResource(R.string.lyrics_later)) }
                    Text(stringResource(R.string.seconds, shift), style = MaterialTheme.typography.labelLarge)
                    TextButton({ actions.shift(500) }) { Text(stringResource(R.string.lyrics_earlier)) }
                }
            }
            DropdownMenuItem({ Text(stringResource(R.string.lyrics_other)) }, { open = false; actions.nextVersion() })
            DropdownMenuItem({ Text(stringResource(R.string.lyrics_wrong)) }, { open = false; actions.hide() })
        }
    }
}
