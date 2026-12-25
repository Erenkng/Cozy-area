package com.eren.muzik.ui.player

import com.eren.muzik.ui.components.LocalDepth
import androidx.compose.ui.graphics.asComposeRenderEffect
import com.eren.muzik.ui.components.WaitingRing
import com.eren.muzik.ui.components.edgeHaze
import androidx.compose.animation.core.spring
import com.eren.muzik.translate.TranslationModel
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import com.eren.muzik.ui.components.PercentSlider
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.derivedStateOf
import com.eren.muzik.ui.components.SheetRow
import com.eren.muzik.ui.components.SongSheet
import kotlin.math.roundToInt
import kotlin.math.sign
import androidx.compose.ui.unit.Dp
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import kotlin.math.sin

/** Sözün ekrandaki hali. */
data class LyricsView(val songId: Long? = null, val saved: SongLyrics? = null, val searching: Boolean = false, val offline: Boolean = false)

data class LyricsActions(
    val search: () -> Unit,
    val nextVersion: () -> Unit,
    val shift: (deltaMs: Long) -> Unit,
    val hide: () -> Unit,
    /** Bilgisayardaki ya da telefondaki .lrc dosyasından. */
    val load: () -> Unit,
    val save: () -> Unit,
    val translate: () -> Unit,
    val downloadLanguages: () -> Unit,
    val dismissLanguages: () -> Unit,
    val translationFirst: (Boolean) -> Unit,
    val beat: (Int) -> Unit,
    /** Satırın yeri ve yeni çevirisi. */
    val editLine: (Int, String) -> Unit,
    val redo: (TranslationModel) -> Unit,
    /** DeepL anahtarının girildiği sayfa. */
    val deepL: () -> Unit,
)

/** Ekrandaki bir satır; [line] null ise sözsüz ara. */
internal class LyricRow(
    val startMs: Long,
    val endMs: Long,
    val line: LyricLine?,
    val translation: String? = null,
    /** Sözdeki yeri; sözsüz arada -1. */
    val index: Int = -1,
)

/**
 * Uzun sözsüz bölümler (giriş dahil) üç nokta olur. [swapped] ise çevirisi olan satırda çeviri büyük, özgün söz altında
 * durur; kelime zamanları özgün söze ait olduğu için o satır bütün olarak parlar.
 */
internal fun lyricRows(lyrics: Lyrics, translation: List<String>? = null, swapped: Boolean = false): List<LyricRow> = buildList {
    val lines = lyrics.lines
    lines.firstOrNull()?.takeIf { it.startMs > 5_000 && it.text.isNotBlank() }?.let { add(LyricRow(0, it.startMs, null)) }
    lines.forEachIndexed { i, line ->
        val end = lines.getOrNull(i + 1)?.startMs ?: (line.startMs + 8_000)
        val other = translation?.getOrNull(i)?.takeIf { it.isNotBlank() && it != line.text }
        if (line.text.isNotBlank()) {
            add(if (swapped && other != null) LyricRow(line.startMs, end, LyricLine(line.startMs, other, emptyList()), line.text, i) else LyricRow(line.startMs, end, line, other, i))
        }
        else if (i < lines.lastIndex && end - line.startMs > 4_000) add(LyricRow(line.startMs, end, null))
    }
}

/** [time] anında söylenen satır; henüz başlamadıysa -1. */
internal fun activeRow(rows: List<LyricRow>, time: Long): Int = rows.indexOfLast { it.startMs <= time }

/**
 * Kapağın yerini alan sözler. [liveMs] her karede sorulan gerçek konum. Panel hep en uzun haliyle ölçülür; ne kadarının
 * göründüğünü [bottomPx] söyler, böylece denetimler gizlenirken liste yeniden yerleşmez. [above] söylenen satırın yeri.
 */
@Composable
fun LyricsPanel(view: LyricsView, translation: TranslationView, liveMs: () -> Long, isPlaying: Boolean, onSeek: (Long) -> Unit, actions: LyricsActions, above: Dp, bottomPx: () -> Float, modifier: Modifier = Modifier) {
    val saved = view.saved
    val lyrics = saved?.lyrics
    val turkish = saved?.translation?.takeIf { translation.on }
    val screen = LocalView.current
    DisposableEffect(isPlaying && lyrics != null) {
        screen.keepScreenOn = isPlaying && lyrics != null
        onDispose { screen.keepScreenOn = false }
    }
    var editing by remember(view.songId) { mutableIntStateOf(-1) }
    if (lyrics != null && editing >= 0) {
        val original = lyrics.lines.getOrNull(editing)?.text.orEmpty()
        EditTranslation(original, saved.translation?.getOrNull(editing).orEmpty(), { editing = -1 }) {
            actions.editLine(editing, it)
            editing = -1
        }
    }
    Box(modifier) {
        when {
            lyrics != null && lyrics.timed -> Flowing(lyrics, turkish, translation.first, saved.offsetMs, view.songId, liveMs, isPlaying, above, bottomPx, onSeek) { index -> editing = index }
            lyrics != null -> Column(Modifier.fillMaxSize().softEdges(bottomPx).verticalScroll(rememberScrollState()).padding(24.dp, 40.dp, 24.dp, 300.dp), Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.lyrics_untimed), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.7f))
                lyrics.plain.orEmpty().split('\n').forEachIndexed { i, line ->
                    val other = turkish?.getOrNull(i)?.takeIf { it.isNotBlank() && it != line }
                    Column(Modifier.animateContentSize(Motion.defaultSpatial())) {
                        Text(if (translation.first && other != null) other else line, style = LyricStyle.copy(fontSize = 25.sp, lineHeight = 32.sp))
                        other?.let { Text(if (translation.first) line else it, style = MaterialTheme.typography.titleMedium, color = Color.White.copy(alpha = 0.72f)) }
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
                if (!view.searching) {
                    TextButton(actions.search) { Text(stringResource(R.string.lyrics_search), color = Color.White) }
                    TextButton(actions.load) { Text(stringResource(R.string.lyrics_load), color = Color.White) }
                }
            }
        }
    }
}

@Composable
private fun Flowing(lyrics: Lyrics, translation: List<String>?, swapped: Boolean, offsetMs: Long, songId: Long?, liveMs: () -> Long, isPlaying: Boolean, above: Dp, bottomPx: () -> Float, onSeek: (Long) -> Unit, onEdit: (Int) -> Unit) {
    val rows = remember(lyrics, translation, swapped) { lyricRows(lyrics, translation, swapped) }
    val live by rememberUpdatedState(liveMs)
    val offset by rememberUpdatedState(offsetMs)
    var time by remember(songId) { mutableLongStateOf(liveMs() + offsetMs) }
    var frame by remember { mutableLongStateOf(0L) }
    var active by remember(rows) { mutableIntStateOf(activeRow(rows, time)) }
    val springs = remember(rows) { LyricSprings(rows.size) }
    var heldUntil by remember { mutableLongStateOf(0L) }
    // Her karede değil, yalnız değişince: aksi halde bütün panel saniyede 60 kez yeniden kurulur.
    val held by remember { derivedStateOf { heldUntil > frame } }
    val list = rememberLazyListState(active.coerceAtLeast(0))
    val depth = LocalDepth.current
    LaunchedEffect(list) {
        list.interactionSource.interactions.collect { if (it is DragInteraction.Start) heldUntil = frame + 4_000 }
    }
    BoxWithConstraints(Modifier.fillMaxSize().softEdges(bottomPx)) {
        LaunchedEffect(rows, isPlaying) {
            var placed = -2
            var browsing = false
            var gliding = false
            var last = 0L
            while (true) {
                // Ayarlar açıkken sözler durur; kapanınca söylenen satırdan sürer.
                depth.clear()
                withFrameMillis { now ->
                    val dt = now - last
                    last = now
                    frame = now
                    time = live() + offset
                    // Satır, söz başlamadan az önce öne gelir ki göz yetişsin.
                    active = activeRow(rows, time + 180)
                    val target = active.coerceAtLeast(0)
                    if (now < heldUntil) {
                        browsing = true
                        gliding = false
                        return@withFrameMillis
                    }
                    val shown = list.layoutInfo.visibleItemsInfo
                    val item = shown.find { it.index == target }
                    val screen = list.layoutInfo.viewportSize.height.toFloat()
                    if (placed == -2 || !Motion.enabled && (target != placed || browsing)) {
                        list.requestScrollToItem(target)
                        springs.jump()
                    } else if (browsing || target != placed && (item == null || abs(item.offset) > screen * 0.8f)) {
                        // Elle gezildi ya da şarkı sarıldı: satıra kayarak dönülür.
                        springs.jump()
                        gliding = true
                    } else if (target != placed && !gliding && item != null) {
                        val next = rows.getOrNull(target + 1)?.startMs ?: Long.MAX_VALUE
                        springs.move(list.dispatchRawDelta(item.offset.toFloat()), target, (next - time).coerceIn(0, 60_000), now)
                    }
                    placed = target
                    browsing = false
                    if (gliding && shown.isNotEmpty()) {
                        val near = shown.minBy { abs(it.index - target) }
                        val rowsLeft = target - near.index
                        if (abs(rowsLeft) > FAR_ROWS) {
                            // Bütün şarkıyı baştan sona geçmesin; yakınına konup kalanını kayar.
                            list.requestScrollToItem(target - rowsLeft.sign * FAR_ROWS / 2)
                        } else {
                            val left = near.offset + rowsLeft * (shown.sumOf { it.size }.toFloat() / shown.size)
                            val step = glideStep(left, dt, screen)
                            val moved = list.dispatchRawDelta(step)
                            if (abs(left - moved) < 1f || moved == 0f) gliding = false
                        }
                    }
                    springs.advance(now)
                }
                if (!isPlaying && springs.settled && !gliding) delay(120)
            }
        }
        LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(top = above, bottom = maxHeight * 0.7f)) {
            itemsIndexed(rows) { i, row ->
                val distance = i - active
                // Söylenen satırın çevresi açılır: üsttekiler biraz yukarı, alttakiler biraz aşağı çekilir.
                val apart by animateFloatAsState(distance.sign.toFloat(), if (Motion.enabled) spring(dampingRatio = 0.9f, stiffness = 90f) else tween(0), label = "aralık")
                val place = Modifier.graphicsLayer {
                    // Her karede yenilensin diye kare saati okunur.
                    if (frame >= 0) translationY = springs.offset(i) + apart * FOCUS_GAP.dp.toPx()
                }
                if (row.line == null) Gap(row, distance == 0, place) { time }
                else Line(row, row.line, distance, held, place, { time }, { onEdit(row.index) }) { onSeek((row.startMs - offset).coerceAtLeast(0)) }
            }
        }
    }
}

/** [distance]: söylenen satıra uzaklık; eksi ise söylendi. Uzaklaştıkça solar ve bulanıklaşır; elle gezerken netleşir. */
@Composable
private fun Line(row: LyricRow, line: LyricLine, distance: Int, held: Boolean, modifier: Modifier, time: () -> Long, onHold: () -> Unit, onClick: () -> Unit) {
    val isActive = distance == 0
    val glow by animateFloatAsState(if (isActive) 1f else 0f, tween(if (isActive) 260 else 520), label = "satır")
    val far = abs(distance)
    // Sıradakiler söylenmişlerden biraz daha küçük; öne gelen büyür.
    val size by animateFloatAsState(if (isActive) 1f else if (distance > 0) 0.84f else 0.9f, if (Motion.enabled) spring(dampingRatio = 0.9f, stiffness = 90f) else tween(0), label = "boy")
    val blur by animateFloatAsState(if (held || isActive) 0f else (far * 1.2f).coerceAtMost(3.6f), tween(420), label = "bulanıklık")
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
            .combinedClickable(onClickLabel = stringResource(R.string.lyrics_jump), role = Role.Button, onLongClickLabel = stringResource(R.string.edit_translation), onLongClick = onHold, onClick = onClick)
            .semantics { selected = isActive }
            .padding(horizontal = 24.dp, vertical = 11.dp)
            .graphicsLayer {
                scaleX = size
                scaleY = size
                transformOrigin = TransformOrigin(0f, 0.5f)
                // Basamak basamak: her karede yeni bulanıklık hesaplanmaz, aynı basamakta hazır resim kullanılır.
                val level = (blur / BLUR_STEP).roundToInt() * BLUR_STEP
                renderEffect = if (level > 0f) BlurEffect(level.dp.toPx(), level.dp.toPx(), TileMode.Decal) else null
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
internal fun TranslateButton(view: TranslationView, onClick: () -> Unit) = Box(contentAlignment = Alignment.Center) {
    val filled = view.on && view.missing.isEmpty() && view.needed
    IconAction(
        R.drawable.ic_translate,
        stringResource(if (view.on) R.string.translate_off else R.string.translate_on),
        onClick,
        if (filled) Modifier.background(Color.White, CircleShape) else Modifier,
        tint = if (filled) Color.Black else Color.White.copy(alpha = if (view.on && !view.needed) 0.4f else 1f),
    )
    if (view.working) WaitingRing(Modifier.size(44.dp), if (filled) Color.Black else Color.White, 2.dp)
    if (view.on && view.missing.isNotEmpty()) Box(Modifier.align(Alignment.TopEnd).padding(9.dp).size(9.dp).background(Color.White, CircleShape))
}

/** Bir kelimenin tek satırdaki parçası; satıra sığmayıp bölünen kelimenin birden çok parçası olur. */
internal class WordPiece(val word: Int, val text: TextLayoutResult, val at: Offset, /** Kelimenin neresi: 0-1. */ val from: Float, val to: Float, val rtl: Boolean)

/** Kelimeleri tek tek ölçer. Böylece ışıltı ve yükselme komşu harflere bulaşmaz, kırpmaya da gerek kalmaz. */
internal fun wordPieces(text: TextLayoutResult, line: LyricLine, measurer: TextMeasurer): List<WordPiece> = buildList {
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

private const val BLUR_STEP = 1.2f

/** Söylenen satırın üstünde ve altında fazladan boşluk (dp). */
private const val FOCUS_GAP = 14

/** Bundan uzaktaki satıra önce yaklaşılır, sonra kayılır. */
private const val FAR_ROWS = 24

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

/** Üstte ve [bottomPx]'te aşama aşama bulanıklaşıp kaybolur; altı hiç görünmez. */
private fun Modifier.softEdges(bottomPx: () -> Float) = graphicsLayer {
    // Denetimler çekilirken son her karede değişir; o sırada bulanıklık basamak basamak yenilenir.
    val end = ((bottomPx() / 24f).roundToInt() * 24f).coerceAtMost(size.height)
    renderEffect = if (end > 1f) edgeHaze(9.dp.toPx(), end * 0.20f, end * 0.26f, end).asComposeRenderEffect() else null
    compositingStrategy = CompositingStrategy.Offscreen
}.drawWithContent {
    drawContent()
    val end = bottomPx().coerceIn(1f, size.height)
    val soft = (72.dp.toPx() / end).coerceAtMost(0.4f)
    drawRect(Brush.verticalGradient(0f to Color.Transparent, soft * 0.7f to Color.Black, 1f - soft to Color.Black, 1f to Color.Transparent, endY = end), blendMode = BlendMode.DstIn)
}

/** Söz ayarları: şarkı panelleri gibi alttan, şarkının renginde çıkar. */
@Composable
internal fun LyricsMenu(saved: SongLyrics, translation: TranslationView, beatPercent: Int, actions: LyricsActions) {
    var open by remember { mutableStateOf(false) }
    var redo by remember { mutableStateOf(false) }
    IconAction(R.drawable.ic_settings, stringResource(R.string.lyrics_options), { open = true })
    if (redo) RedoSheet(saved, translation.cloud, { redo = false }, actions)
    if (!open) return
    SongSheet({ open = false }) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 12.dp)) {
            Text(stringResource(R.string.lyrics_options), Modifier.padding(22.dp, 0.dp, 22.dp, 10.dp), style = MaterialTheme.typography.titleMedium)
            if (saved.lyrics?.timed == true) {
                // Art arda basılabilsin diye panel kapanmaz. Kart köşesi 28 = düğme 20 + boşluk 8.
                Row(
                    Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Color.White.copy(alpha = 0.10f)).padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val shift = String.format(LocalLocale.current.platformLocale, "%+.1f", saved.offsetMs / 1000f)
                    ShiftButton(R.string.lyrics_later) { actions.shift(-500) }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(R.string.seconds, shift), style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"))
                        Text(stringResource(R.string.lyrics_timing), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    ShiftButton(R.string.lyrics_earlier) { actions.shift(500) }
                }
            }
            if (translation.on && translation.needed) MainLyricChoice(translation.first, actions.translationFirst)
            SheetRow(R.drawable.ic_translate, stringResource(if (translation.on) R.string.translate_off else R.string.translate_on)) { open = false; actions.translate() }
            if (translation.on && saved.translation != null) SheetRow(R.drawable.ic_refresh, stringResource(R.string.redo_translation)) { open = false; redo = true }
            PercentSlider(stringResource(R.string.beat_title), beatPercent, actions.beat, Modifier.padding(22.dp, 8.dp))
            SheetRow(R.drawable.ic_refresh, stringResource(R.string.lyrics_other)) { open = false; actions.nextVersion() }
            SheetRow(R.drawable.ic_folder, stringResource(R.string.lyrics_load)) { open = false; actions.load() }
            if (saved.lyrics != null) SheetRow(R.drawable.ic_download, stringResource(R.string.lyrics_save)) { open = false; actions.save() }
            SheetRow(R.drawable.ic_close, stringResource(R.string.lyrics_wrong)) { open = false; actions.hide() }
        }
    }
}

/** Çeviri beğenilmediyse: neyle yenilensin? Şimdiki işaretlidir. */
@Composable
private fun RedoSheet(saved: SongLyrics, cloud: Boolean, onDismiss: () -> Unit, actions: LyricsActions) = SongSheet(onDismiss) {
    val now = TranslationModel.entries.find { it.source == saved.translatedBy } ?: TranslationModel.PHONE
    Column(Modifier.navigationBarsPadding().padding(16.dp, 0.dp, 16.dp, 16.dp), Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.redo_translation), Modifier.padding(6.dp, 0.dp), style = MaterialTheme.typography.titleMedium)
        // Kartın köşesi 28, satırlar arası 2.
        Column(Modifier.clip(RoundedCornerShape(28.dp)), Arrangement.spacedBy(2.dp)) {
            TranslationModel.entries.forEach { model ->
                val locked = model != TranslationModel.PHONE && !cloud
                Row(
                    Modifier.fillMaxWidth().background(Color.White.copy(alpha = if (model == now) 0.18f else 0.10f))
                        .clickable(role = Role.Button) { onDismiss(); if (locked) actions.deepL() else actions.redo(model) }.padding(18.dp, 13.dp),
                    Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(model.title), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(if (locked) R.string.model_locked else model.note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (model == now) Text(stringResource(R.string.model_now), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        Text(
            stringResource(if (saved.translationEdited) R.string.redo_note_edited else R.string.redo_note), Modifier.padding(6.dp, 0.dp),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Büyük yazılan hangisi: iki yarımlı hap, seçilenin altındaki beyaz parça kayar. Hap 48, parça 40, boşluk 4. */
@Composable
private fun MainLyricChoice(translationFirst: Boolean, onChoose: (Boolean) -> Unit) = Column(Modifier.padding(16.dp, 14.dp, 16.dp, 6.dp), Arrangement.spacedBy(8.dp)) {
    Text(stringResource(R.string.main_lyric), Modifier.padding(start = 6.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    val place by animateFloatAsState(if (translationFirst) 1f else 0f, Motion.defaultSpatial(), label = "büyük yazılan")
    Row(
        Modifier.fillMaxWidth().height(48.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.10f)).padding(4.dp).drawBehind {
            val half = size.width / 2
            drawRoundRect(Color.White, Offset(half * place, 0f), Size(half, size.height), CornerRadius(size.height / 2))
        }.selectableGroup(),
    ) {
        listOf(false to R.string.main_lyric_original, true to R.string.main_lyric_translation).forEach { (value, label) ->
            Box(Modifier.weight(1f).fillMaxHeight().selectable(translationFirst == value, null, null, role = Role.RadioButton) { onChoose(value) }, Alignment.Center) {
                Text(stringResource(label), style = MaterialTheme.typography.labelLarge, color = if (translationFirst == value) Color.Black else Color.White)
            }
        }
    }
}

@Composable
private fun ShiftButton(text: Int, onClick: () -> Unit) = Box(
    Modifier.height(40.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.16f)).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp),
    Alignment.Center,
) { Text(stringResource(text), style = MaterialTheme.typography.labelLarge) }

/** Satıra basılı tutunca: özgün söz üstte, çevirisi yazılabilir kutuda. */
@Composable
private fun EditTranslation(original: String, current: String, onDismiss: () -> Unit, onSave: (String) -> Unit) = SongSheet(onDismiss) {
    var text by remember { mutableStateOf(TextFieldValue(current, TextRange(current.length))) }
    Column(Modifier.imePadding().navigationBarsPadding().padding(22.dp, 0.dp, 22.dp, 16.dp), Arrangement.spacedBy(14.dp)) {
        Text(stringResource(R.string.edit_translation), style = MaterialTheme.typography.titleMedium)
        Text(original, style = MaterialTheme.typography.headlineSmall.copy(lineHeight = 32.sp))
        // Kutunun köşesi 20; altındaki düğme tam yuvarlak.
        TextField(
            text, { text = it }, Modifier.fillMaxWidth(), placeholder = { Text(stringResource(R.string.edit_translation_hint)) }, shape = RoundedCornerShape(20.dp),
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), keyboardActions = KeyboardActions { onSave(text.text) },
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.White.copy(alpha = 0.12f), unfocusedContainerColor = Color.White.copy(alpha = 0.12f),
                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, cursorColor = Color.White,
            ),
        )
        Text(stringResource(R.string.edit_translation_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button({ onSave(text.text) }, Modifier.fillMaxWidth().height(52.dp), shape = CircleShape, colors = ButtonDefaults.buttonColors(Color.White, Color.Black)) { Text(stringResource(R.string.save)) }
    }
}
