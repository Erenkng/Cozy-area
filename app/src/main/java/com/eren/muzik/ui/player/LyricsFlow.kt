package com.eren.muzik.ui.player

import com.eren.muzik.ui.theme.Skin
import com.eren.muzik.ui.theme.Ink
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import com.eren.muzik.data.LyricWord
import com.eren.muzik.ui.motion.Effects
import com.eren.muzik.ui.components.LocalDepth
import androidx.compose.ui.graphics.asComposeRenderEffect
import com.eren.muzik.ui.components.edgeHaze
import androidx.compose.animation.core.spring
import androidx.compose.foundation.combinedClickable
import androidx.compose.material3.Button
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.derivedStateOf
import kotlin.math.roundToInt
import kotlin.math.sign
import androidx.compose.ui.unit.Dp
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.size
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eren.muzik.R
import com.eren.muzik.data.LyricLine
import com.eren.muzik.data.Lyrics
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.motion.lerp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** Ekrandaki bir satır; [line] null ise sözsüz ara. */
internal class LyricRow(
    val startMs: Long,
    val endMs: Long,
    val line: LyricLine?,
    /** Kelimeleri asıl sözle birlikte ilerler. */
    val translation: LyricLine? = null,
    /** Sözdeki yeri; sözsüz arada -1. */
    val index: Int = -1,
    /** Parantez içinde yazılmış arka ses; [line] ile aynı dilde, altında, küçük. */
    val back: LyricLine? = null,
    /** Alttaki dilin arka sesi; [back] ile aynıysa yok. */
    val translationBack: LyricLine? = null,
)

/**
 * Uzun sözsüz bölümler (giriş dahil) üç nokta olur. [swapped] ise çevirisi olan satırda çeviri büyük, özgün söz altında
 * durur. Çevirinin kelime zamanı olmaz: ışığı asıl sözün neresindeyse oradadır.
 */
internal fun lyricRows(lyrics: Lyrics, translation: List<String>? = null, swapped: Boolean = false): List<LyricRow> = buildList {
    val lines = lyrics.lines
    lines.firstOrNull()?.takeIf { it.startMs > 5_000 && it.text.isNotBlank() }?.let { add(LyricRow(0, it.startMs, null)) }
    lines.forEachIndexed { i, line ->
        val end = lines.getOrNull(i + 1)?.startMs ?: (line.startMs + 8_000)
        val other = translation?.getOrNull(i)?.takeIf { it.isNotBlank() && it != line.text }
        if (line.text.isNotBlank()) {
            val (main, back) = splitBack(line)
            if (other == null) add(LyricRow(line.startMs, end, main, null, i, back))
            else {
                // Çevirinin parantezi de ayrılır: her dilin arka sesi kendi satırının altında durur, diller karışmaz.
                val (turnedText, turnedBackText) = splitBack(LyricLine(line.startMs, other)).let { it.first.text to it.second?.text }
                val turned = follow(turnedText, main, end)
                val turnedBack = turnedBackText?.let { follow(it, back ?: main, end) }
                fun under(low: LyricLine?, high: LyricLine?) = low?.takeIf { !it.text.equals(high?.text, ignoreCase = true) }
                add(
                    if (swapped) LyricRow(line.startMs, end, turned, main, i, turnedBack, under(back, turnedBack))
                    else LyricRow(line.startMs, end, main, turned, i, back, under(turnedBack, back)),
                )
            }
        }
        else if (i < lines.lastIndex && end - line.startMs > 4_000) add(LyricRow(line.startMs, end, null))
    }
}

/** "Gel (gel gel)": parantez içi arka ses olur. Bütünü parantezdeyse ya da parantez yoksa satır olduğu gibi kalır. */
internal fun splitBack(line: LyricLine): Pair<LyricLine, LyricLine?> {
    if ('(' !in line.text) return line to null
    val timed = line.words.isNotEmpty()
    val main = mutableListOf<LyricWord>()
    val back = mutableListOf<LyricWord>()
    var inside = false
    for (word in if (timed) line.words else listOf(LyricWord(line.startMs, line.text))) {
        val out = StringBuilder()
        val into = StringBuilder()
        for (letter in word.text) when (letter) {
            '(' -> { inside = true; into.append(' ') }
            ')' -> { inside = false; out.append(' '); into.append(' ') }
            else -> (if (inside) into else out).append(letter)
        }
        main.join(word.startMs, out)
        back.join(word.startMs, into)
    }
    fun line(words: List<LyricWord>): LyricLine? {
        val text = words.joinToString("") { it.text }.trimEnd()
        return LyricLine(words.firstOrNull()?.startMs ?: line.startMs, text, if (timed) words else emptyList()).takeIf { text.isNotEmpty() }
    }
    return (line(main) ?: return line to null) to line(back)
}

/** Sözcüğü ekler; çift boşluk ve satır başı boşluğu bırakmaz, yalnız boşluk olan parça öncekine katılır. */
private fun MutableList<LyricWord>.join(startMs: Long, part: CharSequence) {
    var text = part.replace(Regex("\\s+"), " ")
    if (isEmpty() || last().text.endsWith(' ')) text = text.trimStart()
    if (text.isEmpty()) return
    if (text.isBlank()) this[lastIndex] = last().copy(text = last().text + " ") else add(LyricWord(startMs, text))
}

/** [text]'in kelimelerine [source]'un temposunu verir: harflerinin yarısı, asıl sözün yarısı söylenince geçilmiş olur. */
internal fun follow(text: String, source: LyricLine, endMs: Long): LyricLine {
    if (source.words.isEmpty() || text.isBlank()) return LyricLine(source.startMs, text)
    val whole = source.words.sumOf { it.text.length }.toFloat()
    // Asıl sözün köşeleri: ne kadarı ne zaman söylenmiş.
    var passed = 0
    val marks = source.words.map { word -> (passed / whole to word.startMs).also { passed += word.text.length } } +
        (1f to minOf(endMs, source.words.last().startMs + LAST_WORD_MS).coerceAtLeast(source.words.last().startMs))
    fun at(share: Float): Long {
        val next = marks.indexOfFirst { it.first > share }.takeIf { it > 0 } ?: return marks[if (share <= 0f) 0 else marks.lastIndex].second
        val (a, from) = marks[next - 1]
        val (b, to) = marks[next]
        return from + ((to - from) * (share - a) / (b - a)).toLong()
    }
    return LyricLine(source.startMs, text, WORDS.findAll(text).map { LyricWord(at(it.range.first / text.length.toFloat()), it.value) }.toList())
}

private const val LAST_WORD_MS = 900L
private val WORDS = Regex("\\S+\\s*")

/** [time] anında söylenen satır; henüz başlamadıysa -1. */
internal fun activeRow(rows: List<LyricRow>, time: Long): Int = rows.indexOfLast { it.startMs <= time }

@Composable
internal fun FlowingLyrics(lyrics: Lyrics, translation: List<String>?, swapped: Boolean, offsetMs: Long, songId: Long?, liveMs: () -> Long, isPlaying: Boolean, above: Dp, bottomPx: () -> Float, onSeek: (Long) -> Unit, onEdit: (Int) -> Unit) {
    val rows = remember(lyrics, translation, swapped) { lyricRows(lyrics, translation, swapped) }
    val live by rememberUpdatedState(liveMs)
    val offset by rememberUpdatedState(offsetMs)
    var time by remember(songId) { mutableLongStateOf(liveMs() + offsetMs) }
    var frame by remember { mutableLongStateOf(0L) }
    // Yalnız satırlar kayarken artar. Duran satırların katmanı her karede yeniden kurulmaz: sözler çoğu zaman durur.
    var slide by remember { mutableLongStateOf(0L) }
    var active by remember(rows) { mutableIntStateOf(activeRow(rows, time)) }
    val springs = remember(rows) { LyricSprings(rows.size) }
    var heldUntil by remember { mutableLongStateOf(0L) }
    // Her karede değil, yalnız değişince: aksi halde bütün panel saniyede 60 kez yeniden kurulur.
    val held by remember { derivedStateOf { heldUntil > frame } }
    val list = rememberLazyListState(active.coerceAtLeast(0))
    val depth = LocalDepth.current
    val abovePx by rememberUpdatedState(with(LocalDensity.current) { above.toPx() })
    LaunchedEffect(list) {
        // Parmak kalkana dek bekler; sayım ancak bırakınca başlar.
        list.interactionSource.interactions.collect {
            if (it is DragInteraction.Start) heldUntil = Long.MAX_VALUE else if (it is DragInteraction.Stop || it is DragInteraction.Cancel) heldUntil = frame + 4_000
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize().softEdges(bottomPx)) {
        LaunchedEffect(rows, isPlaying) {
            var placed = -2
            var browsing = false
            var gliding = false
            // Uzun satırın yeri, satır ölçülünce ya da denetimler açılıp kapanınca değişir; o zaman kayarak düzelir.
            var lifted = 0f
            var last = 0L
            var moving = true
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
                        moving = true
                        gliding = false
                        return@withFrameMillis
                    }
                    val shown = list.layoutInfo.visibleItemsInfo
                    val item = shown.find { it.index == target }
                    val screen = list.layoutInfo.viewportSize.height.toFloat()
                    val lift = item?.let { tallLift(it.size, abovePx, bottomPx().coerceAtMost(screen)) } ?: 0f
                    if (placed == -2 || !Motion.enabled && (target != placed || browsing)) {
                        list.requestScrollToItem(target)
                        springs.jump()
                        lifted = 0f
                    } else if (browsing || target != placed && (item == null || abs(item.offset) > screen * 0.8f)) {
                        // Elle gezildi ya da şarkı sarıldı: satıra kayarak dönülür.
                        springs.jump()
                        gliding = true
                    } else if (target != placed && !gliding && item != null) {
                        val next = rows.getOrNull(target + 1)?.startMs ?: Long.MAX_VALUE
                        springs.move(list.dispatchRawDelta(item.offset + lift), target, (next - time).coerceIn(0, 60_000), now)
                        lifted = lift
                    } else if (item != null && !gliding && abs(lift - lifted) > 2f) {
                        if (Motion.enabled) gliding = true else list.dispatchRawDelta(item.offset + lift)
                        lifted = lift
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
                            val left = near.offset + rowsLeft * (shown.sumOf { it.size }.toFloat() / shown.size) + if (rowsLeft == 0) lift else 0f
                            if (rowsLeft == 0) lifted = lift
                            val step = glideStep(left, dt, screen)
                            val moved = list.dispatchRawDelta(step)
                            if (abs(left - moved) < 1f || moved == 0f) gliding = false
                        }
                    }
                    springs.advance(now)
                    // Son kare de çizilsin ki satırlar tam yerinde dursun.
                    val moves = !springs.settled
                    if (moves || moving) slide++
                    moving = moves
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
                    // Kaydıkça yenilensin diye sayaç okunur.
                    if (slide >= 0) translationY = springs.offset(i) + apart * FOCUS_GAP.dp.toPx()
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
    val blur by animateFloatAsState(if (held || isActive || !Effects.softens) 0f else (far * 1.2f).coerceAtMost(3.6f), tween(420), label = "bulanıklık")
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
                        drawText(text, Ink, alpha = glow)
                    }
                    else -> drawWords(pieces, line, row.endMs, time(), rest, glow)
                }
            },
            color = Ink.copy(alpha = rest),
            style = LyricStyle,
            onTextLayout = { layout = it },
        )
        row.back?.let { SubLine(it, row.endMs, glow, rest, distance, Modifier.padding(top = 2.dp), BackStyle, time) }
        AnimatedVisibility(row.translation != null, enter = fadeIn(tween(420)) + slideInVertically(Motion.defaultSpatial()) { -it / 2 }) {
            Column {
                row.translation?.let { SubLine(it, row.endMs, glow, rest, distance, Modifier.padding(top = 3.dp), MaterialTheme.typography.titleMedium.copy(lineHeight = 23.sp), time) }
                row.translationBack?.let { SubLine(it, row.endMs, glow, rest, distance, Modifier.padding(top = 1.dp), MaterialTheme.typography.bodyMedium, time) }
            }
        }
    }
}

/** Satırın altındaki küçük yazı, çeviri ya da arka ses: büyüğü gibi kelime kelime ışıkla dolar. */
@Composable
private fun SubLine(line: LyricLine, endMs: Long, glow: Float, rest: Float, distance: Int, modifier: Modifier, style: TextStyle, time: () -> Long) {
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val near = abs(distance) <= 1
    val pieces = remember(layout, line, near) { layout?.takeIf { near && line.words.isNotEmpty() }?.let { wordPieces(it, line, measurer) } }
    Text(
        line.text,
        modifier.drawWithContent { if (pieces == null || glow <= 0f) drawContent() else drawWords(pieces, line, endMs, time(), rest, glow * 0.92f) },
        color = Ink.copy(alpha = if (line.words.isEmpty()) lerp(rest, 0.60f, glow) else rest),
        style = style, onTextLayout = { layout = it },
    )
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
        drawText(piece.text, Ink, alpha = rest, shadow = Shadow.None)
        if (part > 0f) {
            val shadow = if (halo > 0.02f) Shadow(Ink.copy(alpha = halo), blurRadius = 11.dp.toPx()) else Shadow.None
            val soft = SOFT.toPx()
            val width = piece.text.size.width.toFloat()
            val edge = lerp(-soft, width, part)
            val brush = when {
                part >= 1f -> SolidColor(Ink)
                piece.rtl -> Brush.horizontalGradient(0f to Color.Transparent, 1f to Ink, startX = width - edge - soft, endX = width - edge)
                else -> Brush.horizontalGradient(0f to Ink, 1f to Color.Transparent, startX = edge, endX = edge + soft)
            }
            drawText(piece.text, brush, alpha = glow, shadow = shadow)
        }
    }
}

private fun smooth(t: Float) = t * t * (3 - 2 * t)

private const val BLUR_STEP = 1.2f

/** Söylenen satırın üstünde ve altında fazladan boşluk (dp). */
private const val FOCUS_GAP = 14

/** Arka ses: asıl sözün yarısından biraz büyük. */
internal val BackStyle = LyricStyle.copy(fontSize = 19.sp, lineHeight = 24.sp, letterSpacing = (-0.2).sp)

/** Bundan uzaktaki satıra önce yaklaşılır, sonra kayılır. */
private const val FAR_ROWS = 24

/** Çok uzun satır alttaki bulanığa taşmasın diye ne kadar yukarıda durur; üstteki bulanığa da girmez. */
internal fun tallLift(height: Int, above: Float, end: Float): Float = (above + height - end * 0.76f).coerceIn(0f, (above - end * 0.2f).coerceAtLeast(0f))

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
            drawCircle(Ink, lerp(0.8f, 1.15f, on) * radius, Offset(radius + i * 22.dp.toPx(), size.height / 2), alpha = lerp(0.35f, 1f, on))
        }
    },
) { Text("", fontSize = 16.sp) }

/** Üstte ve [bottomPx]'te aşama aşama bulanıklaşıp kaybolur; altı hiç görünmez. */
internal fun Modifier.softEdges(bottomPx: () -> Float) = graphicsLayer {
    // Denetimler çekilirken son her karede değişir; o sırada bulanıklık basamak basamak yenilenir.
    val end = ((bottomPx() / 24f).roundToInt() * 24f).coerceAtMost(size.height)
    renderEffect = if (end > 1f && !Skin.flat) edgeHaze(9.dp.toPx(), end * 0.20f, end * 0.26f, end).asComposeRenderEffect() else null
    compositingStrategy = CompositingStrategy.Offscreen
}.drawWithContent {
    drawContent()
    val end = bottomPx().coerceIn(1f, size.height)
    val soft = (72.dp.toPx() / end).coerceAtMost(0.4f)
    drawRect(Brush.verticalGradient(0f to Color.Transparent, soft * 0.7f to Color.Black, 1f - soft to Color.Black, 1f to Color.Transparent, endY = end), blendMode = BlendMode.DstIn)
}
