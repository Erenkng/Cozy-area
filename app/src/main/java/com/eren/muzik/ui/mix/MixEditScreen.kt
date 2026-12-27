package com.eren.muzik.ui.mix

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.eren.muzik.R
import com.eren.muzik.data.PlayableSong
import com.eren.muzik.mix.BeatGrid
import com.eren.muzik.mix.MixChoice
import com.eren.muzik.mix.MixHand
import com.eren.muzik.mix.MixStyle
import com.eren.muzik.mix.Wave
import com.eren.muzik.mix.keyName
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.gesture.rememberHaptics
import com.eren.muzik.ui.settings.PageColumn
import com.eren.muzik.ui.theme.BrandInk
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

private val GOING = Color(0xFFFF9F6B)
private val COMING = Color(0xFF7FD6FF)

/** İki şarkının arası: dalgaları kaydır, efektini seç, dinle. Her değişiklik kendiliğinden saklanır. */
@Composable
fun MixEditScreen(list: Long, from: Long, to: Long, onBack: () -> Unit, viewModel: MixEditViewModel = viewModel()) {
    LaunchedEffect(list, from, to) { viewModel.open(list, from, to) }
    DisposableEffect(Unit) { onDispose { viewModel.quiet() } }
    val pair by viewModel.pair.collectAsStateWithLifecycle()
    val stage by viewModel.stage.collectAsStateWithLifecycle()
    val trouble by viewModel.trouble.collectAsStateWithLifecycle()
    val choice by viewModel.choice.collectAsStateWithLifecycle()
    val trial by viewModel.trial.collectAsStateWithLifecycle()
    PageColumn(stringResource(R.string.mix_edit), onBack) {
        val songs = pair ?: return@PageColumn
        val ready = stage
        if (ready == null) {
            SongLine(songs.from, null)
            SongLine(songs.to, null)
            Box(Modifier.fillMaxWidth().padding(24.dp, 40.dp), Alignment.Center) {
                val wrong = trouble
                if (wrong == null) Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    CircularProgressIndicator(color = Color.White)
                    Text(stringResource(R.string.mix_listening), textAlign = TextAlign.Center)
                } else Text(stringResource(if (wrong == MixTrouble.AWAY) R.string.mix_away else R.string.mix_unreadable), textAlign = TextAlign.Center)
            }
            return@PageColumn
        }
        val a = ready.sides.a
        val b = ready.sides.b
        // Elle seçim yoksa uygulamanınki görünür; o da yoksa art arda çalarlar.
        val shown = choice ?: ready.auto ?: MixChoice(null, 0, a.end, b.start)
        val stepA = MixHand.stepA(a)
        val stepB = MixHand.stepB(a, b)
        val halves = when {
            shown.style == null -> 0.0 to 0.0
            shown.style.cuts -> stepA to 0.0
            shown.style == MixStyle.FADE -> shown.length / 2.0 to shown.length / 2.0
            else -> shown.length / 8.0 * stepA to shown.length / 8.0 * stepB
        }
        val sight = maxOf(14.0, 2.6 * maxOf(halves.first, halves.second))
        val moves = shown.style != null
        SongLine(songs.from, facts(a.tail, a.key))
        WaveStrip(ready.going, if (moves) shown.leave else a.end, stepA.takeIf { a.tail != null }, sight, GOING, trial?.line, leaving = true, halves.first, moves) { viewModel.set(shown.copy(leave = it)) }
        WaveStrip(ready.coming, if (moves) shown.enter else b.start, stepB.takeIf { b.head != null }, sight, COMING, trial?.line, leaving = false, halves.second, moves) { viewModel.set(shown.copy(enter = it)) }
        SongLine(songs.to, facts(b.head, b.key))
        val playing = trial != null
        Button(
            viewModel::tryOut, Modifier.fillMaxWidth().padding(16.dp, 10.dp).heightIn(min = 54.dp), shape = CircleShape, colors = ButtonDefaults.buttonColors(Color.White, BrandInk),
        ) {
            Icon(painterResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play), null, Modifier.size(20.dp))
            Text(stringResource(if (playing) R.string.mix_stop else R.string.mix_try), Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleMedium)
        }
        Styles(choice, shown, MixHand.styles(a, b)) { style ->
            when (style) {
                Pick.Auto -> viewModel.set(null)
                Pick.None -> viewModel.set(shown.copy(style = null))
                is Pick.Of -> viewModel.set((if (shown.style == null) MixChoice(null, 0, a.bodyEnd, b.bodyStart) else shown).copy(style = style.style, length = shown.length.takeIf { it in MixHand.lengths(style.style) } ?: 0))
            }
        }
        val lengths = MixHand.lengths(shown.style)
        if (lengths.isNotEmpty()) Column(Modifier.padding(16.dp, 8.dp), Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.mix_length), style = MaterialTheme.typography.titleMedium)
            Row(Modifier.selectableGroup(), Arrangement.spacedBy(8.dp)) {
                lengths.forEach { length ->
                    Chip(pluralStringResource(if (shown.style == MixStyle.FADE) R.plurals.mix_seconds else R.plurals.mix_beats, length, length), length == shown.length) { viewModel.set(shown.copy(length = length)) }
                }
            }
        }
        if (!MixHand.together(a, b)) Text(stringResource(R.string.mix_far), Modifier.padding(20.dp, 6.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
}

/** "124 BPM · Am"; bilinmeyen yazılmaz. */
@Composable
private fun facts(grid: BeatGrid?, key: Int?): String? =
    listOfNotNull(grid?.let { stringResource(R.string.mix_bpm, (60 / it.period).roundToInt()) }, key?.let(::keyName)).takeIf { it.isNotEmpty() }?.joinToString(" · ")

@Composable
private fun SongLine(song: PlayableSong, facts: String?) = Row(Modifier.fillMaxWidth().padding(16.dp, 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
    Cover(song.coverKey, song.coverColor, Modifier.size(44.dp), name = song.title)
    Column(Modifier.weight(1f)) {
        Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
        Text(song.artist ?: stringResource(R.string.unknown_artist), maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
    if (facts != null) Text(facts, style = MaterialTheme.typography.labelLarge)
}

/**
 * Şarkının dalgası; ortadaki çizgi sahnenin el değiştirdiği andır ve [center] oraya denk gelir. Kaydırınca ölçü ölçü oturur,
 * iki yanındaki düğmeler aynı işi yapar. [half] üst üste binen bölümün yarısı, saniye.
 */
@Composable
private fun WaveStrip(wave: Wave, center: Double, bar: Double?, sight: Double, color: Color, line: Float?, leaving: Boolean, half: Double, moves: Boolean, onMove: (Double) -> Unit) {
    val haptics = rememberHaptics()
    var pulled by remember(center) { mutableFloatStateOf(0f) }
    val step = bar ?: 0.5
    val move by rememberUpdatedState(onMove)
    val now by rememberUpdatedState(center)
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        IconAction(R.drawable.ic_back, stringResource(R.string.mix_back_bar), { move(now - step) }, size = 44.dp, iconSize = 18.dp, tint = Color.White.copy(alpha = if (moves) 1f else 0.25f))
        Box(Modifier.weight(1f).height(92.dp).clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.06f)).clipToBounds()) {
            val width = remember { mutableFloatStateOf(1f) }
            val drag = rememberDraggableState { delta ->
                val before = (pulled / width.floatValue * sight / step).roundToInt()
                pulled += delta
                if ((pulled / width.floatValue * sight / step).roundToInt() != before) haptics.tick()
            }
            Canvas(
                Modifier.fillMaxSize().draggable(drag, Orientation.Horizontal, moves, onDragStopped = {
                    val steps = (pulled / width.floatValue * sight / step).roundToInt()
                    if (steps == 0) pulled = 0f else move(now - steps * step)
                }),
            ) {
                width.floatValue = size.width
                val perSecond = size.width / sight.toFloat()
                val middle = size.width / 2
                val at = center - pulled / perSecond
                // Üst üste binen bölüm.
                if (half > 0) drawRect(color, Offset(middle - (half * perSecond).toFloat(), 0f), Size((half * perSecond).toFloat() * if (leaving && half == step) 1f else 2f, size.height), alpha = 0.10f)
                if (bar != null) {
                    var x = middle + pulled
                    while (x > 0) x -= (bar * perSecond).toFloat()
                    while (x < size.width) {
                        drawLine(Color.White, Offset(x, 0f), Offset(x, size.height), 1f, alpha = 0.16f)
                        x += (bar * perSecond).toFloat()
                    }
                }
                val gap = 3.dp.toPx()
                val each = gap / perSecond
                val bars = ceil(size.width / gap).toInt()
                for (i in 0 until bars) {
                    val x = i * gap
                    val from = ((at + (x - middle) / perSecond - wave.start) * Wave.RATE).toInt()
                    val to = maxOf(from + 1, from + (each * Wave.RATE).toInt())
                    var high = 0f
                    var low = 0f
                    for (k in from until to) if (k in wave.high.indices) {
                        high = maxOf(high, wave.high[k])
                        low = maxOf(low, wave.low[k])
                    }
                    val away = (x - middle) / perSecond
                    val heard = if (leaving) away <= half.coerceAtLeast(0.0) && (away <= 0 || half != step) else away >= -half
                    val tall = (high * 0.86f * size.height).coerceAtLeast(2f)
                    drawRoundRect(color, Offset(x, (size.height - tall) / 2), Size(gap * 0.62f, tall), CornerRadius(gap), alpha = if (heard) 0.55f else 0.14f)
                    val deep = low * 0.86f * size.height
                    if (deep > 2f) drawRoundRect(color, Offset(x, (size.height - deep) / 2), Size(gap * 0.62f, deep), CornerRadius(gap), alpha = if (heard) 1f else 0.2f)
                }
                drawLine(Color.White, Offset(middle, 0f), Offset(middle, size.height), 2.dp.toPx())
                if (line != null && abs(line) < sight) drawLine(Color(0xFFFFE27A), Offset(middle + line * perSecond, 0f), Offset(middle + line * perSecond, size.height), 2.dp.toPx())
            }
        }
        IconAction(R.drawable.ic_forward, stringResource(R.string.mix_next_bar), { move(now + step) }, size = 44.dp, iconSize = 18.dp, tint = Color.White.copy(alpha = if (moves) 1f else 0.25f))
    }
}

private sealed interface Pick {
    data object Auto : Pick
    data object None : Pick
    data class Of(val style: MixStyle) : Pick
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Styles(choice: MixChoice?, shown: MixChoice, fitting: List<MixStyle>, onPick: (Pick) -> Unit) = Column(Modifier.fillMaxWidth().padding(vertical = 10.dp).animateContentSize(), Arrangement.spacedBy(10.dp)) {
    Text(stringResource(R.string.mix_style), Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.titleMedium)
    FlowRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp).selectableGroup(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
        Chip(stringResource(R.string.mix_auto), choice == null) { onPick(Pick.Auto) }
        fitting.forEach { style -> Chip(stringResource(style.label), choice?.style == style) { onPick(Pick.Of(style)) } }
        Chip(stringResource(R.string.mix_none), choice != null && choice.style == null) { onPick(Pick.None) }
    }
    val about = when {
        choice == null && shown.style != null -> stringResource(R.string.mix_auto_about, stringResource(shown.style.label))
        shown.style == null -> stringResource(R.string.mix_none_about)
        else -> stringResource(shown.style.about)
    }
    Text(about, Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
}

@Composable
internal fun Chip(text: String, chosen: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) = Box(
    modifier.clip(CircleShape).background(if (chosen) Color.White else Color.White.copy(alpha = 0.10f)).selectable(chosen, role = Role.RadioButton, onClick = onClick).heightIn(min = 44.dp).padding(horizontal = 16.dp),
    Alignment.Center,
) { Text(text, color = if (chosen) BrandInk else Color.White, style = MaterialTheme.typography.labelLarge, maxLines = 1) }
