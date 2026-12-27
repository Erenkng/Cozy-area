package com.eren.muzik.ui.deck

import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Button
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.eren.muzik.R
import com.eren.muzik.deck.DeckEngine
import com.eren.muzik.deck.DeckPad
import com.eren.muzik.mix.BeatGrid
import com.eren.muzik.mix.Pcm
import com.eren.muzik.mix.Wave
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.components.RoundAction
import com.eren.muzik.ui.gesture.rememberHaptics
import com.eren.muzik.ui.mix.Chip
import com.eren.muzik.ui.settings.PageColumn
import com.eren.muzik.ui.theme.BrandInk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil

/** Çalan şarkı elle çevrilen bir plakta: tut, geri çevir, döndür, kekelet, süz. */
@Composable
fun DeckScreen(onBack: () -> Unit, viewModel: DeckViewModel = viewModel()) {
    LaunchedEffect(Unit) { viewModel.open() }
    DisposableEffect(Unit) { onDispose { viewModel.leave() } }
    // Uygulamadan çıkınca plak oynatıcıya döner: ses arka planda da sürsün.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.leave() }
    // Şarkıyı oynatıcı geri aldıysa plak kendiliğinden araya girmez.
    LifecycleEventEffect(Lifecycle.Event.ON_START) { if (viewModel.trouble.value != DeckTrouble.GIVEN) viewModel.open() }
    val deck by viewModel.deck.collectAsStateWithLifecycle()
    val wave by viewModel.wave.collectAsStateWithLifecycle()
    val trouble by viewModel.trouble.collectAsStateWithLifecycle()
    val touch by viewModel.touch.collectAsStateWithLifecycle()
    PageColumn(stringResource(R.string.deck_title), onBack) {
        val now = deck
        if (now == null) {
            Box(Modifier.fillMaxWidth().padding(24.dp, 80.dp), Alignment.Center) {
                val wrong = trouble
                if (wrong == null) CircularProgressIndicator(color = Color.White)
                else Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(stringResource(wrong.text), textAlign = TextAlign.Center)
                    if (wrong == DeckTrouble.GIVEN) Button(viewModel::open, colors = ButtonDefaults.buttonColors(Color.White, BrandInk)) { Text(stringResource(R.string.deck_take)) }
                }
            }
            return@PageColumn
        }
        val engine = now.engine
        val place = produceState(engine.place, engine) { while (true) withFrameNanos { value = engine.place } }
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) {
            Strip(wave, place, now.beat)
            Record(now, place, touch)
            Loops(engine, now.beat != null)
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                Pad(engine, DeckPad.SCRATCH, R.string.deck_scratch)
                Pad(engine, DeckPad.REVERSE, R.string.deck_reverse)
                var turning by remember(engine) { mutableStateOf(engine.motor) }
                RoundAction(if (turning) R.drawable.ic_pause else R.drawable.ic_play, stringResource(if (turning) R.string.deck_brake else R.string.play), true) { turning = !turning; engine.motor = turning }
                Pad(engine, DeckPad.STUTTER, R.string.deck_stutter)
                Pad(engine, DeckPad.ECHO, R.string.deck_echo)
            }
            Filter(engine)
            Text(stringResource(if (touch) R.string.deck_help else R.string.deck_help_buttons), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
        }
    }
}

private val DeckTrouble.text: Int
    get() = when (this) {
        DeckTrouble.NOTHING -> R.string.deck_nothing
        DeckTrouble.AWAY -> R.string.deck_away
        DeckTrouble.UNREADABLE -> R.string.deck_unreadable
        DeckTrouble.GIVEN -> R.string.deck_given
    }

/** Plağın altından geçen ses: ortadaki çizgi iğnedir. */
@Composable
private fun Strip(wave: Wave?, place: State<Double>, beat: BeatGrid?) = Canvas(Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.06f))) {
    val at = place.value / Pcm.RATE
    val perSecond = size.width / 6f
    val middle = size.width / 2
    if (beat != null) {
        var t = beat.first + ceil((at - 3 - beat.first) / beat.period) * beat.period
        while (t < at + 3) {
            val x = middle + ((t - at) * perSecond).toFloat()
            drawLine(Color.White, Offset(x, 0f), Offset(x, size.height), 1f, alpha = 0.18f)
            t += beat.period
        }
    }
    val gap = 3.dp.toPx()
    val bars = ceil(size.width / gap).toInt() + 1
    // Çubuklar sesle birlikte kayar, yerinde titremez.
    val each = gap / perSecond
    val first = ceil((at - 3) / each)
    if (wave != null) for (i in 0 until bars) {
        val t = (first + i) * each
        val k = ((t - wave.start) * Wave.RATE).toInt()
        var high = 0f
        var low = 0f
        for (j in k until k + maxOf(1, (each * Wave.RATE).toInt())) if (j in wave.high.indices) {
            high = maxOf(high, wave.high[j])
            low = maxOf(low, wave.low[j])
        }
        val x = middle + ((t - at) * perSecond).toFloat()
        val past = x < middle
        for ((tall, alpha) in listOf(high to 0.45f, low to 1f)) {
            val h = (tall * 0.88f * size.height).coerceAtLeast(1.5f)
            drawRoundRect(if (past) Color.White else Color(0xFFFF9F6B), Offset(x, (size.height - h) / 2), Size(gap * 0.6f, h), CornerRadius(gap), alpha = alpha * if (past) 0.5f else 1f)
        }
    }
    drawLine(Color.White, Offset(middle, 0f), Offset(middle, size.height), 2.dp.toPx())
}

@Composable
private fun Record(now: DeckView, place: State<Double>, touch: Boolean) {
    val engine = now.engine
    val haptics = rememberHaptics()
    val hold = stringResource(R.string.deck_record)
    Box(
        Modifier.widthIn(max = 300.dp).fillMaxWidth(0.68f).aspectRatio(1f).semantics { contentDescription = hold }.then(
            if (!touch) Modifier else Modifier.pointerInput(engine) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val middle = Offset(size.width / 2f, size.height / 2f)
                    // Köşelerden sayfa kaydırılabilsin.
                    if ((down.position - middle).getDistance() > size.width / 2f) return@awaitEachGesture
                    down.consume()
                    engine.grab()
                    haptics.tick()
                    var angle = turnOf(down.position - middle)
                    try {
                        while (true) {
                            val change = awaitPointerEvent().changes.find { it.id == down.id } ?: break
                            if (!change.pressed) break
                            if (change.positionChange() != Offset.Zero) {
                                val next = change.position - middle
                                // Göbeğe çok yakınken açı sıçrar.
                                if (next.getDistance() > size.width * 0.06f) {
                                    val to = turnOf(next)
                                    engine.turn(((to - angle + 540) % 360 - 180) * DeckEngine.DEGREE)
                                    angle = to
                                }
                                change.consume()
                            }
                        }
                    } finally {
                        engine.letGo()
                    }
                }
            },
        ),
        Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2
            drawCircle(Color(0xFF0B0B0D), r)
            for (i in 0..16) drawCircle(Color.White, r * (0.44f + 0.032f * i), alpha = if (i % 4 == 0) 0.10f else 0.045f, style = Stroke(1f))
            drawCircle(Color.White, r - 1, alpha = 0.18f, style = Stroke(2f))
            // Işık plakla dönmez.
            val shine = Color.White.copy(alpha = 0.16f)
            drawCircle(Brush.sweepGradient(listOf(Color.Transparent, shine, Color.Transparent, Color.Transparent, Color.Transparent, shine, Color.Transparent, Color.Transparent, Color.Transparent)), r, alpha = 0.7f)
        }
        Box(Modifier.fillMaxSize(0.42f).graphicsLayer { rotationZ = ((place.value / DeckEngine.DEGREE) % 360).toFloat() }) {
            Cover(now.song.coverKey, now.song.coverColor, Modifier.fillMaxSize(), large = true, shape = CircleShape)
        }
        // Dönüşü gösteren çentik.
        Canvas(Modifier.fillMaxSize().graphicsLayer { rotationZ = ((place.value / DeckEngine.DEGREE) % 360).toFloat() }) {
            val r = size.minDimension / 2
            drawLine(Color.White, Offset(center.x, center.y - r * 0.94f), Offset(center.x, center.y - r * 0.78f), 3.dp.toPx(), StrokeCap.Round)
        }
        Box(Modifier.size(12.dp).background(Color(0xFF0B0B0D), CircleShape))
    }
}

/** Ortadan bakınca parmağın açısı, derece. */
private fun turnOf(from: Offset) = Math.toDegrees(atan2(from.y, from.x).toDouble())

@Composable
private fun Loops(engine: DeckEngine, known: Boolean) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
    var chosen by remember(engine) { mutableDoubleStateOf(engine.loop) }
    Text(stringResource(if (known) R.string.deck_loop else R.string.deck_loop_guess), style = MaterialTheme.typography.labelLarge)
    Row(Modifier.fillMaxWidth().selectableGroup(), Arrangement.spacedBy(6.dp)) {
        listOf(4.0 to "4", 2.0 to "2", 1.0 to "1", 0.5 to "½", 0.25 to "¼").forEach { (beats, name) ->
            Chip(name, chosen == beats, Modifier.weight(1f)) { chosen = if (chosen == beats) 0.0 else beats; engine.loop = chosen }
        }
    }
}

/** Basılı tutulduğu sürece çalışan tuş. Ekran okuyucuyla dokununca bir saniye basılı kalır. */
@Composable
private fun RowScope.Pad(engine: DeckEngine, pad: DeckPad, name: Int) {
    val haptics = rememberHaptics()
    val scope: CoroutineScope = rememberCoroutineScope()
    var down by remember { mutableStateOf(false) }
    val text = stringResource(name)
    fun press(on: Boolean) {
        down = on
        engine.press(pad, on)
    }
    DisposableEffect(engine) { onDispose { engine.press(pad, false) } }
    Box(
        Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(if (down) Color.White else Color.White.copy(alpha = 0.12f)).heightIn(min = 58.dp)
            .pointerInput(engine) {
                awaitEachGesture {
                    awaitFirstDown().consume()
                    haptics.tick()
                    press(true)
                    try {
                        waitForUpOrCancellation()
                    } finally {
                        press(false)
                    }
                }
            }
            .semantics {
                role = Role.Button
                onClick { scope.launch { press(true); delay(1_000); press(false) }; true }
            },
        Alignment.Center,
    ) { Text(text, color = if (down) BrandInk else Color.White, style = MaterialTheme.typography.labelMedium, maxLines = 1) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Filter(engine: DeckEngine) {
    val state = remember(engine) { SliderState(engine.filter, 0, -1f..1f) }
    val label = stringResource(R.string.deck_filter)
    val colors = SliderDefaults.colors(activeTrackColor = Color.White.copy(alpha = 0.2f), inactiveTrackColor = Color.White.copy(alpha = 0.2f))
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Text(stringResource(R.string.deck_bass), style = MaterialTheme.typography.labelLarge)
        Slider(
            state = state,
            // Ortaya yakınken kendiliğinden kapanır.
            onValueChange = { state.value = if (abs(it) < 0.07f) 0f else it; engine.filter = state.value },
            onValueChangeFinished = {},
            modifier = Modifier.weight(1f).semantics { contentDescription = label },
            thumb = { Box(Modifier.size(24.dp).background(Color.White, CircleShape)) },
            track = { SliderDefaults.Track(it, Modifier.height(8.dp), colors = colors, drawStopIndicator = {}, thumbTrackGapSize = 0.dp) },
        )
        Text(stringResource(R.string.deck_treble), style = MaterialTheme.typography.labelLarge)
    }
}
