package com.eren.muzik.pc.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eren.muzik.R
import com.eren.muzik.data.PlayableSong
import com.eren.muzik.mix.SongShape
import com.eren.muzik.player.DJ
import com.eren.muzik.player.SoundTuning
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.dj.SpokenLine
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.theme.LyricStyle
import com.eren.muzik.ui.theme.ReadableColor
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Karıştırma masası: solda çalan, sağda sıradaki plak; altlarında ses dalgaları, ortada bas, orta ve tiz kolları. DJ
 * geçişi burada göz önünde olur. En alttaki kolu iten kişi geçişi kendisi yapar.
 */
@Composable
fun DeskPage() {
    val shell = LocalShell.current
    val app = shell.app
    val engine = app.player.engine
    val state by app.player.state.collectAsState()
    val on by app.player.playing.collectAsState()
    val pair = listOfNotNull(state.current, state.items.getOrNull(state.currentIndex + 1))
    val songs by produceState(emptyList<PlayableSong>(), pair.map { it.songId }) { value = pair.mapNotNull { app.library.playable(listOf(it.songId)).firstOrNull() } }
    val shapes by remember(songs) { app.songDao.shapes(songs.map { it.id }).map { rows -> rows.associate { it.songId to it.shape() } } }.collectAsState(emptyMap())
    val mixing by engine.mixing.collectAsState()
    val hand by engine.byHand.collectAsState()
    val position by rememberPosition()
    // Kolun yeri: elle tutuluyorsa el, karışım sürüyorsa karışım.
    val passed = hand ?: mixing?.progress(engine.heard.value.item, position) ?: 0f
    val fader by animateFloatAsState(passed, Motion.fastSpatial(), label = "kol")
    val dj by app.dj.state.collectAsState()
    val talking by app.dj.talking.collectAsState()
    val word by app.speaker.word.collectAsState()
    val active = state.context == DJ
    val now = songs.firstOrNull()
    val next = songs.getOrNull(1)
    val left = Color(ReadableColor.background(now?.coverColor ?: 0xFF4A4946.toInt()))
    val right = Color(ReadableColor.background(next?.coverColor ?: 0xFF33333A.toInt()))
    val ground = MaterialTheme.colorScheme.background
    BoxWithConstraints(Modifier.fillMaxSize().drawBehind {
        drawRect(Brush.horizontalGradient(0f to left, 0.42f to ground, 0.58f to ground, 1f to right))
        drawRect(Brush.verticalGradient(0.45f to Color.Transparent, 1f to ground))
    }) {
        val wide = maxWidth
        val disc = minOf(wide * 0.33f, maxHeight * 0.5f)
        Column(Modifier.fillMaxSize().padding(34.dp, 16.dp, 34.dp, HazeHeight + 6.dp)) {
            Row(Modifier.fillMaxWidth().weight(1f), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Deck(now, shapes[now?.id], on, disc, false, Modifier.width(disc))
                Column(Modifier.weight(1f).fillMaxHeight().padding(horizontal = 26.dp), Arrangement.spacedBy(16.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                    Box(Modifier.height(130.dp), Alignment.Center) {
                        when {
                            mixing != null || hand != null -> Text(stringResource(R.string.mixing), style = LyricStyle, textAlign = TextAlign.Center)
                            active && dj.line != null -> SpokenLine(dj.line!!, word, talking, LyricStyle.copy(fontSize = 21.sp, lineHeight = 27.sp, textAlign = TextAlign.Center))
                            else -> Text(stringResource(R.string.dj_hello), style = LyricStyle.copy(fontSize = 25.sp, lineHeight = 32.sp), textAlign = TextAlign.Center)
                        }
                    }
                    Knobs()
                }
                Deck(next, shapes[next?.id], (mixing != null || hand != null) && on, disc, true, Modifier.width(disc))
            }
            Row(Modifier.fillMaxWidth().padding(top = 18.dp).height(64.dp), Arrangement.spacedBy(22.dp)) {
                Wave(now, Color(ReadableColor.accent(now?.coverColor ?: -1, 0xFF121214.toInt())), Modifier.weight(1f), { (position.toFloat() / (now?.durationMs ?: 1L).coerceAtLeast(1)).coerceIn(0f, 1f) }) { app.player.seekTo((it * (now?.durationMs ?: 0)).toLong()) }
                Wave(next, Color(ReadableColor.accent(next?.coverColor ?: -1, 0xFF121214.toInt())), Modifier.weight(1f), { 0f }, null)
            }
            Fader(fader, next != null, Modifier.align(Alignment.CenterHorizontally).padding(top = 18.dp).widthIn(max = 620.dp).fillMaxWidth()) { engine.slide(it) }
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
                var wish by remember { mutableStateOf("") }
                fun ask() {
                    val text = wish.trim().ifEmpty { return }
                    wish = ""
                    app.scope.launch { app.dj.ask(text) }
                }
                if (active) {
                    SideButton(stringResource(R.string.dj_less), R.drawable.ic_remove, enabled = !dj.working) { app.scope.launch { app.dj.less() } }
                    SideButton(stringResource(R.string.dj_change), R.drawable.ic_refresh, enabled = !dj.working) { app.scope.launch { app.dj.change() } }
                } else MainButton(stringResource(if (dj.working) R.string.dj_working else R.string.dj_start), R.drawable.ic_play, !dj.working) { app.scope.launch { app.dj.start() } }
                Field(wish, { wish = it.take(80) }, stringResource(R.string.dj_ask) + " " + stringResource(R.string.dj_ask_hint), Modifier.width(360.dp), R.drawable.ic_smart, onDone = ::ask)
            }
        }
    }
}

/** Dönen plak: göbeğinde kapak, üstünde ad, tempo ve ton. */
@Composable
private fun Deck(song: PlayableSong?, shape: SongShape?, turning: Boolean, size: Dp, end: Boolean, modifier: Modifier) = Column(modifier, Arrangement.spacedBy(14.dp), if (end) Alignment.End else Alignment.Start) {
    Column(horizontalAlignment = if (end) Alignment.End else Alignment.Start) {
        Text(song?.title ?: stringResource(R.string.pc_desk_next), style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(listOfNotNull(song?.artist, shape?.bpm?.let { stringResource(R.string.pc_desk_bpm, it) }, shape?.tone()).joinToString(" · "), color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.bodyMedium, maxLines = 1)
    }
    Vinyl(song, turning, Modifier.size(size))
}

internal val SongShape.bpm: Int? get() = (head ?: tail)?.bpm?.roundToInt()

private val TONES = listOf("Do", "Do♯", "Re", "Mi♭", "Mi", "Fa", "Fa♯", "Sol", "La♭", "La", "Si♭", "Si")

/** "La minör". */
@Composable
private fun SongShape.tone(): String? = key?.let { stringResource(if (it < 12) R.string.pc_desk_major else R.string.pc_desk_minor, TONES[it % 12]) }

@Composable
fun Vinyl(song: PlayableSong?, turning: Boolean, modifier: Modifier) {
    val angle = remember { mutableFloatStateOf(0f) }
    val speed by animateFloatAsState(if (turning) 1f else 0f, Motion.slowSpatial(), label = "devir")
    LaunchedEffect(turning) {
        var last = withFrameMillis { it }
        while (turning || speed > 0.01f) withFrameMillis {
            // 33⅓ devir: saniyede 200 derece.
            angle.floatValue = (angle.floatValue + (it - last).coerceAtMost(50) * 0.2f * speed.coerceIn(0f, 1f)) % 360f
            last = it
        }
    }
    Box(modifier.shadow(34.dp, CircleShape, ambientColor = Color.Black, spotColor = Color.Black).drawWithCache {
        val radius = size.minDimension / 2
        val middle = Offset(size.width / 2, size.height / 2)
        val shine = Brush.sweepGradient(0f to Color.Transparent, 0.08f to Color.White.copy(alpha = 0.16f), 0.16f to Color.Transparent, 0.5f to Color.Transparent, 0.58f to Color.White.copy(alpha = 0.12f), 0.66f to Color.Transparent, 1f to Color.Transparent)
        onDrawBehind {
            drawCircle(Color(0xFF121214), radius, middle)
            var r = radius * 0.46f
            while (r < radius * 0.98f) {
                drawCircle(Color.White.copy(alpha = 0.055f), r, middle, style = Stroke(1f))
                r += radius * 0.017f
            }
            drawCircle(shine, radius, middle)
        }
    }, Alignment.Center) {
        if (song != null) Cover(song.coverKey, song.coverColor, Modifier.fillMaxSize(0.42f).graphicsLayer { rotationZ = angle.floatValue }, large = true, shape = CircleShape, crop = true)
        Spacer(Modifier.size(11.dp).background(Color(0xFF121214), CircleShape))
    }
}

/** Sesin dalgası; tıklanan yere sarar. */
@Composable
private fun Wave(song: PlayableSong?, color: Color, modifier: Modifier, played: () -> Float, onSeek: ((Float) -> Unit)?) {
    val app = LocalShell.current.app
    val wave by produceState<FloatArray?>(null, song?.mediaUri) { value = null; value = song?.let { app.sound.wave(it.mediaUri) } }
    val grow by animateFloatAsState(if (wave == null) 0f else 1f, Motion.slowSpatial(), label = "dalga")
    val seek by rememberUpdatedState(onSeek)
    Spacer(modifier.fillMaxHeight().then(if (onSeek == null) Modifier else Modifier.pointerInput(Unit) { detectTapGestures { seek?.invoke((it.x / size.width).coerceIn(0f, 1f)) } }).drawBehind {
        val step = 5.dp.toPx()
        val count = (size.width / step).toInt().coerceAtLeast(1)
        val at = played()
        for (i in 0 until count) {
            val part = i.toFloat() / count
            val tall = (wave?.let { it[(part * it.size).toInt().coerceAtMost(it.lastIndex)] } ?: 0f) * grow
            val high = (size.height * (0.06f + 0.94f * tall)).coerceAtLeast(3f)
            drawRoundRect(if (part < at) color else Color.White.copy(alpha = 0.26f), Offset(i * step, (size.height - high) / 2), Size(step * 0.58f, high), CornerRadius(step))
        }
    })
}

/** Geçiş kolu. */
@Composable
private fun Fader(value: Float, enabled: Boolean, modifier: Modifier, onSlide: (Float) -> Unit) = Column(modifier, Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
    val slide by rememberUpdatedState(onSlide)
    val at by rememberUpdatedState(value)
    val name = stringResource(R.string.pc_desk_fader)
    BoxWithConstraints(Modifier.fillMaxWidth().height(52.dp).graphicsLayer { alpha = if (enabled) 1f else 0.4f }.semantics {
        contentDescription = name
        progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..1f)
        setProgress { slide(it); true }
    }.then(if (!enabled) Modifier else Modifier.pointerInput(Unit) {
        var held = 0f
        detectDragGestures(onDragStart = { held = at }) { change, by ->
            change.consume()
            held = (held + by.x / (size.width - 74.dp.toPx())).coerceIn(0f, 1f)
            // Kenara dayanınca tam sayılır.
            slide(if (held > 0.97f) 1f else if (held < 0.03f) 0f else held)
        }
    }), Alignment.CenterStart) {
        Box(Modifier.fillMaxWidth().height(12.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.16f)))
        Box(Modifier.offset(x = (maxWidth - 74.dp) * value.coerceIn(0f, 1f)).size(74.dp, 50.dp).shadow(12.dp, RoundedCornerShape(15.dp)).background(Brush.verticalGradient(listOf(Color.White, Color(0xFFC6C6CC))), RoundedCornerShape(15.dp)), Alignment.Center) {
            Box(Modifier.size(3.dp, 30.dp).background(Color(0xFF6A6A70), CircleShape))
        }
    }
    Text(stringResource(R.string.pc_desk_fader_note), color = Quiet, style = MaterialTheme.typography.bodySmall)
}

/** Bas, orta ve tiz kolları; Ayarlar'daki eşitleyicinin aynısıdır. */
@Composable
private fun Knobs() {
    val app = LocalShell.current.app
    val tuning by app.settings.sound.collectAsState(SoundTuning())
    Row(Modifier.clip(RoundedCornerShape(26.dp)).background(Color(0xFF1F1F22).copy(alpha = 0.85f)).padding(22.dp, 16.dp), Arrangement.spacedBy(22.dp)) {
        listOf(R.string.pc_desk_bass to 0..2, R.string.pc_desk_mid to 3..4, R.string.pc_desk_high to 5..7).forEach { (name, bands) ->
            val value = if (tuning.on) bands.map { tuning.gains[it] }.average().toFloat() else 0f
            Slider(stringResource(name), value) { to ->
                app.scope.launch {
                    val base = if (tuning.on) tuning.gains else tuning.gains.map { 0f }
                    app.settings.setSound(SoundTuning(true, base.mapIndexed { i, gain -> if (i in bands) to else gain }))
                }
            }
        }
    }
}

/** Dikey kol, -10 ile +10 desibel arası; ortasına çift tıklayınca sıfırlanır. */
@Composable
private fun Slider(name: String, value: Float, onChange: (Float) -> Unit) = Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
    val change by rememberUpdatedState(onChange)
    val now by rememberUpdatedState(value)
    var held by remember { mutableStateOf<Float?>(null) }
    val shown = held ?: value
    Box(Modifier.size(38.dp, 132.dp).semantics {
        contentDescription = name
        progressBarRangeInfo = ProgressBarRangeInfo(value, -10f..10f)
        setProgress { change(it); true }
    }.pointerInput(Unit) { detectTapGestures(onDoubleTap = { change(0f) }) }.pointerInput(Unit) {
        detectDragGestures({ held = now }, { held?.let(change); held = null }, { held = null }) { pointer, by ->
            pointer.consume()
            held = ((held ?: now) - by.y / size.height * 20f).coerceIn(-10f, 10f)
        }
    }.drawBehind {
        val x = size.width / 2
        drawRoundRect(Color.White.copy(alpha = 0.16f), Offset(x - 4.dp.toPx(), 0f), Size(8.dp.toPx(), size.height), CornerRadius(9.dp.toPx()))
        drawRect(Color.White.copy(alpha = 0.3f), Offset(x - 11.dp.toPx(), size.height / 2 - 1), Size(22.dp.toPx(), 2f))
        val y = size.height * (0.5f - shown / 20f)
        drawRoundRect(Color.White, Offset(x - 15.dp.toPx(), (y - 9.dp.toPx()).coerceIn(0f, size.height - 18.dp.toPx())), Size(30.dp.toPx(), 18.dp.toPx()), CornerRadius(6.dp.toPx()))
    })
    Text(name, color = Quiet, style = MaterialTheme.typography.labelMedium)
}
