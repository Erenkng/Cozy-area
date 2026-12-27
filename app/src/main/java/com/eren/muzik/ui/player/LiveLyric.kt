package com.eren.muzik.ui.player

import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.Column
import com.eren.muzik.ui.motion.Effects
import com.eren.muzik.ui.components.LocalDepth
import androidx.compose.animation.core.snap
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eren.muzik.R
import com.eren.muzik.data.LyricLine
import com.eren.muzik.data.LyricWord
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.motion.lerp
import com.eren.muzik.ui.motion.segment
import com.eren.muzik.ui.theme.LyricStyle
import kotlinx.coroutines.delay
import kotlin.math.sin

/**
 * Oynatıcıda kapakla ad arasında, o an söylenen satır. Yeni satırın sözcükleri sırayla alttan netleşerek gelir, söylenince
 * dolar; biten satır yukarı süzülüp bulanıklaşır. Sözsüz arada üç nokta nefes alır. Dokununca bütün söz açılır.
 */
@Composable
internal fun LiveLyric(view: LyricsView, translation: TranslationView, liveMs: () -> Long, isPlaying: Boolean, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val saved = view.saved
    val lyrics = saved?.lyrics?.takeIf { it.timed } ?: return
    val rows = remember(lyrics, saved.translation, translation.on, translation.first) { lyricRows(lyrics, saved.translation?.takeIf { translation.on }, translation.first) }
    val live by rememberUpdatedState(liveMs)
    val offset by rememberUpdatedState(saved.offsetMs)
    var time by remember(view.songId) { mutableLongStateOf(liveMs() + saved.offsetMs) }
    var active by remember(rows) { mutableIntStateOf(activeRow(rows, time)) }
    val depth = LocalDepth.current
    LaunchedEffect(rows, isPlaying) {
        do {
            depth.clear()
            withFrameMillis {
                time = live() + offset
                // Satır, söz başlamadan az önce gelir ki göz yetişsin.
                active = activeRow(rows, time + EARLY_MS)
            }
            // Duraklatılmışken yalnız sarma izlenir.
            if (!isPlaying) delay(250)
        } while (true)
    }
    val source = remember { MutableInteractionSource() }
    Box(modifier.fillMaxWidth().clickable(source, null, onClickLabel = stringResource(R.string.lyrics_open), role = Role.Button, onClick = onOpen).padding(horizontal = 20.dp), Alignment.BottomStart) {
        AnimatedContent(
            // Aynı söz tekrarlansa da yeni satırdır.
            rows.getOrNull(active)?.let { active to it }, contentKey = { it?.first }, contentAlignment = Alignment.BottomStart, label = "söz satırı",
            // Hareketin hepsi satırın kendi çiziminde; burada yalnız giden, sönene dek ekranda tutulur.
            transitionSpec = { EnterTransition.None togetherWith ExitTransition.KeepUntilTransitionsFinished using SizeTransform(clip = false) { _, _ -> snap() } },
        ) { shown ->
            val leaving = transition.animateFloat({ tween(if (Motion.enabled) 420 else 120) }, label = "gidiş") { if (it == EnterExitState.PostExit) 1f else 0f }
            val row = shown?.second
            val fades = Modifier.graphicsLayer {
                val out = leaving.value
                alpha = (1f - out) * (1f - out)
                translationY = -26.dp.toPx() * out
                lerp(1f, 0.94f, out).let { scaleX = it; scaleY = it }
                val blur = 9.dp.toPx() * out
                renderEffect = if (Motion.enabled && Effects.softens && blur > 0.5f) BlurEffect(blur, blur, TileMode.Decal) else null
            }.padding(vertical = LyricBleed)
            when {
                row == null -> Box(Modifier)
                row.line == null -> Dots(row, fades) { time }
                else -> Column(fades) {
                    SungLine(row.line, row.endMs) { time }
                    row.back?.let { SungLine(it, row.endMs, small = true) { time } }
                }
            }
        }
    }
}

@Composable
private fun SungLine(line: LyricLine, endMs: Long, /** Arka ses. */ small: Boolean = false, time: () -> Long) {
    val arrive = remember { Animatable(0f) }
    LaunchedEffect(Unit) { arrive.animateTo(1f, tween(if (Motion.enabled) 620 else 120, easing = LinearEasing)) }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val timed = line.words.isNotEmpty()
    // Sözcük zamanı yoksa da sözcükler sırayla gelir, ama dolma taklidi yapılmaz.
    val words = remember(line) { if (timed) line else line.copy(words = WORD.findAll(line.text).map { LyricWord(line.startMs, it.value) }.toList()) }
    val pieces = remember(layout, words) { layout?.let { wordPieces(it, words, measurer) } }
    val size = if (small) 15 else if (line.text.length > 46) 19 else 23
    Text(
        line.text,
        Modifier.fillMaxWidth().drawWithContent { pieces?.let { drawArriving(it, words, endMs, timed, time(), arrive.value, if (timed) 1f else if (small) 0.55f else 0.80f) } },
        style = LyricStyle.copy(fontSize = size.sp, lineHeight = (size + if (small) 3 else 6).sp, letterSpacing = (-0.3).sp),
        color = Color.White, maxLines = if (small) 1 else Int.MAX_VALUE, overflow = TextOverflow.Ellipsis, onTextLayout = { layout = it },
    )
}

private fun DrawScope.drawArriving(pieces: List<WordPiece>, line: LyricLine, endMs: Long, timed: Boolean, time: Long, arrive: Float, /** Zamanı bilinmeyen satır dolmaz; söylenmiş gibi parlak durmasın. */ most: Float) {
    val last = pieces.lastOrNull()?.word ?: return
    // Kapağın üstünde de okunsun diye her sözcüğün altında yumuşak gölge.
    val shade = Shadow(Color.Black.copy(alpha = 0.45f), blurRadius = 14.dp.toPx())
    pieces.forEach { piece ->
        val start = if (last == 0) 0f else 0.5f * piece.word / last
        val come = segment(arrive, start, start + 0.5f).let { 1 - (1 - it) * (1 - it) * (1 - it) }
        if (come <= 0f) return@forEach
        val word = line.words[piece.word]
        val next = line.words.getOrNull(piece.word + 1)?.startMs ?: endMs
        val span = (minOf(next, word.startMs + 1_600) - word.startMs).coerceAtLeast(120)
        val sung = if (timed) ((time - word.startMs).toFloat() / span).coerceIn(0f, 1f) else 1f
        val part = ((sung - piece.from) / (piece.to - piece.from)).coerceIn(0f, 1f)
        translate(piece.at.x, piece.at.y + 18.dp.toPx() * (1 - come) - if (timed) 1.dp.toPx() * sung else 0f) {
            drawText(piece.text, Color.White, alpha = come * if (part >= 1f) most else 0.46f, shadow = shade)
            if (part > 0f && part < 1f) {
                val soft = 18.dp.toPx()
                val width = piece.text.size.width.toFloat()
                val edge = lerp(-soft, width, part)
                val brush = if (piece.rtl) Brush.horizontalGradient(0f to Color.Transparent, 1f to Color.White, startX = width - edge - soft, endX = width - edge)
                else Brush.horizontalGradient(0f to Color.White, 1f to Color.Transparent, startX = edge, endX = edge + soft)
                drawText(piece.text, brush, alpha = come, shadow = Shadow.None)
            }
        }
    }
}

@Composable
private fun Dots(row: LyricRow, modifier: Modifier, time: () -> Long) = Text(
    "",
    modifier.fillMaxWidth().drawWithContent {
        val passed = ((time() - row.startMs).toFloat() / (row.endMs - row.startMs)).coerceIn(0f, 1f) * 3
        val radius = 5.dp.toPx() * (1f + 0.12f * sin(time() / 420.0).toFloat())
        repeat(3) { i ->
            val on = (passed - i).coerceIn(0f, 1f)
            drawCircle(Color.White, lerp(0.8f, 1.15f, on) * radius, androidx.compose.ui.geometry.Offset(6.dp.toPx() + i * 20.dp.toPx(), size.height / 2), alpha = lerp(0.35f, 1f, on))
        }
    },
    style = LyricStyle.copy(fontSize = 23.sp, lineHeight = 29.sp),
)

/** Bulanıklık ve gölge katmanın kenarında kesilmesin diye satırın üstünde ve altında kalan pay. */
internal val LyricBleed = 12.dp

private const val EARLY_MS = 220L
private val WORD = Regex("\\S+\\s*")
