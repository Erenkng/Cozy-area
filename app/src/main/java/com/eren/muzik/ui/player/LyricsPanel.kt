package com.eren.muzik.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import com.eren.muzik.ui.theme.LyricStyle
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.ResolvedTextDirection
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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/** Sözün ekrandaki hali. */
data class LyricsView(val songId: Long? = null, val saved: SongLyrics? = null, val searching: Boolean = false, val offline: Boolean = false)

data class LyricsActions(
    val search: () -> Unit,
    val nextVersion: () -> Unit,
    val shift: (deltaMs: Long) -> Unit,
    val hide: () -> Unit,
    val translate: () -> Unit,
    val downloadLanguages: () -> Unit,
    val dismissLanguages: () -> Unit,
)

/** Ekrandaki bir satır; [line] null ise sözsüz ara. */
internal class LyricRow(val startMs: Long, val endMs: Long, val line: LyricLine?, val translation: String? = null)

/** Uzun sözsüz bölümler (giriş dahil) üç nokta olur. */
internal fun lyricRows(lyrics: Lyrics, translation: List<String>? = null): List<LyricRow> = buildList {
    val lines = lyrics.lines
    lines.firstOrNull()?.takeIf { it.startMs > 5_000 && it.text.isNotBlank() }?.let { add(LyricRow(0, it.startMs, null)) }
    lines.forEachIndexed { i, line ->
        val end = lines.getOrNull(i + 1)?.startMs ?: (line.startMs + 8_000)
        if (line.text.isNotBlank()) add(LyricRow(line.startMs, end, line, translation?.getOrNull(i)?.takeIf { it.isNotBlank() && it != line.text }))
        else if (i < lines.lastIndex && end - line.startMs > 4_000) add(LyricRow(line.startMs, end, null))
    }
}

/** [time] anında söylenen satır; henüz başlamadıysa -1. */
internal fun activeRow(rows: List<LyricRow>, time: Long): Int = rows.indexOfLast { it.startMs <= time }

/** Kapağın yerini alan sözler. [liveMs] her karede sorulan gerçek konum. */
@Composable
fun LyricsPanel(view: LyricsView, translation: TranslationView, liveMs: () -> Long, isPlaying: Boolean, onSeek: (Long) -> Unit, actions: LyricsActions, modifier: Modifier = Modifier) {
    val saved = view.saved
    val lyrics = saved?.lyrics
    val turkish = saved?.translation?.takeIf { translation.on }
    val screen = LocalView.current
    DisposableEffect(isPlaying && lyrics != null) {
        screen.keepScreenOn = isPlaying && lyrics != null
        onDispose { screen.keepScreenOn = false }
    }
    Box(modifier) {
        when {
            lyrics != null && lyrics.timed -> Flowing(lyrics, turkish, saved.offsetMs, view.songId, liveMs, isPlaying, onSeek)
            lyrics != null -> Column(Modifier.fillMaxSize().softEdges().verticalScroll(rememberScrollState()).padding(24.dp, 40.dp), Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.lyrics_untimed), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.7f))
                lyrics.plain.orEmpty().split('\n').forEachIndexed { i, line ->
                    Column(Modifier.animateContentSize(Motion.defaultSpatial())) {
                        Text(line, style = LyricStyle.copy(fontSize = 25.sp, lineHeight = 32.sp))
                        turkish?.getOrNull(i)?.takeIf { it.isNotBlank() && it != line }?.let { Text(it, style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.72f)) }
                    }
                }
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
        if (lyrics != null) {
            Row(Modifier.align(Alignment.BottomEnd).padding(end = 8.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
                TranslateButton(translation, actions.translate)
                LyricsMenu(saved, actions)
            }
        }
    }
}

/**
 * Listenin bir satır ilerlemesi. Liste yerine hemen geçer, satırlar ise [deltaPx] kadar geriden yaylanarak gelir;
 * alttakiler biraz geç kalkar, dalga gibi. Hepsi tek saatten hesaplanır.
 */
private class Move(val startMs: Long, val deltaPx: Float) {
    fun offset(nowMs: Long, order: Int): Float {
        val t = (nowMs - startMs - order.coerceIn(0, 8) * 38L) / 1000f
        if (t <= 0f) return deltaPx
        if (t > 1.6f) return 0f
        // Sönümlü yay: hafifçe geçer, yumuşak oturur.
        val decay = exp(-DAMPING * STIFFNESS * t)
        val swing = STIFFNESS * sqrt(1 - DAMPING * DAMPING)
        return deltaPx * decay * (cos(swing * t) + DAMPING * STIFFNESS / swing * sin(swing * t))
    }

    private companion object {
        const val DAMPING = 0.84f
        const val STIFFNESS = 10.5f
    }
}

@Composable
private fun Flowing(lyrics: Lyrics, translation: List<String>?, offsetMs: Long, songId: Long?, liveMs: () -> Long, isPlaying: Boolean, onSeek: (Long) -> Unit) {
    val rows = remember(lyrics, translation) { lyricRows(lyrics, translation) }
    val live by rememberUpdatedState(liveMs)
    val offset by rememberUpdatedState(offsetMs)
    var time by remember(songId) { mutableLongStateOf(liveMs() + offsetMs) }
    var frame by remember { mutableLongStateOf(0L) }
    var active by remember(rows) { mutableIntStateOf(activeRow(rows, time)) }
    var move by remember(rows) { mutableStateOf<Move?>(null) }
    var heldUntil by remember { mutableLongStateOf(0L) }
    val held = heldUntil > frame
    val list = rememberLazyListState(active.coerceAtLeast(0))
    LaunchedEffect(list) {
        list.interactionSource.interactions.collect { if (it is DragInteraction.Start) heldUntil = frame + 4_000 }
    }
    BoxWithConstraints(Modifier.fillMaxSize().softEdges()) {
        val above = maxHeight * 0.26f
        LaunchedEffect(rows, isPlaying) {
            var placed = -2
            while (true) {
                withFrameMillis { now ->
                    frame = now
                    time = live() + offset
                    // Satır, söz başlamadan az önce öne gelir ki göz yetişsin.
                    active = activeRow(rows, time + 180)
                    val target = active.coerceAtLeast(0)
                    if (target != placed && now >= heldUntil) {
                        // Görünen satıra dalga gibi, uzağa (sarınca) doğrudan gidilir.
                        val item = list.layoutInfo.visibleItemsInfo.find { it.index == target }
                        if (item != null && Motion.enabled) {
                            val before = move?.offset(now, 0) ?: 0f
                            val moved = list.dispatchRawDelta(item.offset.toFloat())
                            move = Move(now, moved + before)
                        } else {
                            list.requestScrollToItem(target)
                            move = null
                        }
                        placed = target
                    }
                }
                if (!isPlaying && move?.let { frame - it.startMs > 2_000 } != false) delay(200)
            }
        }
        LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(top = above, bottom = maxHeight * 0.7f)) {
            itemsIndexed(rows) { i, row ->
                val distance = i - active
                val place = Modifier.graphicsLayer { translationY = move?.offset(frame, i - active + 1) ?: 0f }
                if (row.line == null) Gap(row, distance == 0, place) { time }
                else Line(row, row.line, distance, held, place, { time }) { onSeek((row.startMs - offset).coerceAtLeast(0)) }
            }
        }
    }
}

/** [distance]: söylenen satıra uzaklık; eksi ise söylendi. Uzaklaştıkça solar ve bulanıklaşır; elle gezerken netleşir. */
@Composable
private fun Line(row: LyricRow, line: LyricLine, distance: Int, held: Boolean, modifier: Modifier, time: () -> Long, onClick: () -> Unit) {
    val isActive = distance == 0
    val glow by animateFloatAsState(if (isActive) 1f else 0f, tween(if (isActive) 260 else 520), label = "satır")
    val far = abs(distance)
    val blur by animateFloatAsState(if (held || isActive) 0f else (far * 1.1f).coerceAtMost(5f), tween(420), label = "bulanıklık")
    val rest by animateFloatAsState(if (held) 0.6f else if (far <= 1) 0.42f else 0.3f, tween(420), label = "solukluk")
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val measurer = rememberTextMeasurer(cacheSize = 0)
    // Sırası gelmeden bir satır önce ölçülür ki öne geçerken kare kaçmasın.
    val pieces = remember(layout, line, far <= 1) { layout?.takeIf { far <= 1 && line.words.isNotEmpty() }?.let { wordPieces(it, line, measurer) } }
    Column(
        modifier
            .fillMaxWidth()
            // İçeriğini kırptığı için boşluğun dışında durur; yoksa ışıltı satırın kenarında kesilir.
            .animateContentSize(Motion.defaultSpatial())
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClickLabel = stringResource(R.string.lyrics_jump), role = Role.Button, onClick = onClick)
            .semantics { selected = isActive }
            .padding(horizontal = 24.dp, vertical = 11.dp)
            .graphicsLayer {
                val scale = lerp(0.93f, 1f, glow)
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(0f, 0.5f)
                renderEffect = if (blur > 0.2f) BlurEffect(blur.dp.toPx(), blur.dp.toPx(), TileMode.Decal) else null
            },
    ) {
        Text(
            line.text,
            Modifier.drawWithContent {
                val text = layout
                when {
                    text == null || glow <= 0f -> drawContent()
                    pieces == null -> {
                        drawContent()
                        drawText(text, Color.White, alpha = glow)
                    }
                    else -> drawWords(pieces, line, row.endMs, time(), rest, glow)
                }
            },
            color = Color.White.copy(alpha = rest),
            style = LyricStyle,
            onTextLayout = { layout = it },
        )
        AnimatedVisibility(row.translation != null, enter = fadeIn(tween(420)) + slideInVertically(Motion.defaultSpatial()) { -it / 2 }) {
            Text(
                row.translation.orEmpty(),
                Modifier.padding(top = 3.dp),
                color = Color.White.copy(alpha = lerp(rest, 0.86f, glow)),
                style = MaterialTheme.typography.titleMedium.copy(lineHeight = 23.sp),
            )
        }
    }
}

/** Kapalıyken boş, açıkken dolu; dil eksikse köşesinde nokta. Söz zaten Türkçeyse soluk. */
@Composable
private fun TranslateButton(view: TranslationView, onClick: () -> Unit) = Box(contentAlignment = Alignment.Center) {
    val filled = view.on && view.missing.isEmpty() && view.needed
    IconAction(
        R.drawable.ic_translate,
        stringResource(if (view.on) R.string.translate_off else R.string.translate_on),
        onClick,
        if (filled) Modifier.background(Color.White, CircleShape) else Modifier,
        tint = if (filled) Color.Black else Color.White.copy(alpha = if (view.on && !view.needed) 0.4f else 1f),
    )
    if (view.working) CircularProgressIndicator(Modifier.size(44.dp), if (filled) Color.Black else Color.White, 2.dp)
    if (view.on && view.missing.isNotEmpty()) Box(Modifier.align(Alignment.TopEnd).padding(9.dp).size(9.dp).background(Color.White, CircleShape))
}

/** Bir kelimenin tek satırdaki parçası; satıra sığmayıp bölünen kelimenin birden çok parçası olur. */
private class WordPiece(val word: Int, val text: TextLayoutResult, val at: Offset, /** Kelimenin neresi: 0-1. */ val from: Float, val to: Float, val rtl: Boolean)

/** Kelimeleri tek tek ölçer. Böylece ışıltı ve yükselme komşu harflere bulaşmaz, kırpmaya da gerek kalmaz. */
private fun wordPieces(text: TextLayoutResult, line: LyricLine, measurer: TextMeasurer): List<WordPiece> = buildList {
    val full = text.layoutInput.text.text
    var start = 0
    line.words.forEachIndexed { index, word ->
        val end = (start + word.text.trimEnd().length).coerceAtMost(full.length)
        var from = start
        while (from < end) {
            val row = text.getLineForOffset(from)
            val to = text.getLineEnd(row).coerceIn(from + 1, end)
            val measured = measurer.measure(full.substring(from, to), text.layoutInput.style, softWrap = false, maxLines = 1)
            val left = minOf(text.getBoundingBox(from).left, text.getBoundingBox(to - 1).left)
            val length = (end - start).toFloat()
            add(
                WordPiece(
                    index, measured, Offset(left, text.getLineBaseline(row) - measured.firstBaseline), (from - start) / length, (to - start) / length,
                    text.getBidiRunDirection(from) == ResolvedTextDirection.Rtl,
                ),
            )
            from = to
        }
        start = (start + word.text.length).coerceAtMost(full.length)
    }
}

/** Kelime söylenirken yumuşak kenarla dolar, hafifçe yükselir; uzun söylenen kelime ışıldar. */
private fun DrawScope.drawWords(pieces: List<WordPiece>, line: LyricLine, endMs: Long, time: Long, rest: Float, glow: Float) = pieces.forEach { piece ->
    val word = line.words[piece.word]
    val next = line.words.getOrNull(piece.word + 1)?.startMs ?: endMs
    val span = (minOf(next, word.startMs + 1_600) - word.startMs).coerceAtLeast(120)
    val sung = ((time - word.startMs).toFloat() / span).coerceIn(0f, 1f)
    val part = ((sung - piece.from) / (piece.to - piece.from)).coerceIn(0f, 1f)
    val halo = if (span > 700) sin(sung * PI).toFloat() * 0.5f * glow else 0f
    translate(piece.at.x, piece.at.y - 2.dp.toPx() * smooth(sung) * glow) {
        // Gölge her seferinde açıkça verilir: null bırakılınca Compose bir önceki çizimin gölgesini sürdürür.
        drawText(piece.text, Color.White, alpha = rest, shadow = Shadow.None)
        if (part > 0f) {
            val shadow = if (halo > 0.02f) Shadow(Color.White.copy(alpha = halo), blurRadius = 11.dp.toPx()) else Shadow.None
            val soft = SOFT.toPx()
            val width = piece.text.size.width.toFloat()
            val edge = lerp(-soft, width, part)
            val brush = when {
                part >= 1f -> SolidColor(Color.White)
                piece.rtl -> Brush.horizontalGradient(0f to Color.Transparent, 1f to Color.White, startX = width - edge - soft, endX = width - edge)
                else -> Brush.horizontalGradient(0f to Color.White, 1f to Color.Transparent, startX = edge, endX = edge + soft)
            }
            drawText(piece.text, brush, alpha = glow, shadow = shadow)
        }
    }
}

private fun smooth(t: Float) = t * t * (3 - 2 * t)

/** Dolan kenarın yumuşaklığı. */
private val SOFT = 22.dp

/** Sözsüz ara: üç nokta sırayla dolar. */
@Composable
private fun Gap(row: LyricRow, isActive: Boolean, modifier: Modifier, time: () -> Long) = Box(
    modifier.fillMaxWidth().padding(horizontal = 26.dp, vertical = 14.dp).drawBehind {
        // Beklerken nefes alır gibi büyüyüp küçülür.
        val breath = if (isActive) 1f + 0.12f * sin(time() / 420.0).toFloat() else 0.8f
        val radius = 6.dp.toPx() * breath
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
private fun LyricsMenu(saved: SongLyrics, actions: LyricsActions) {
    var open by remember { mutableStateOf(false) }
    Box {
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
