package com.eren.muzik.ui.dj

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eren.muzik.R
import com.eren.muzik.ui.gesture.rememberHaptics
import com.eren.muzik.mix.DjMixing
import com.eren.muzik.ui.settings.SwitchItem
import com.eren.muzik.ui.mix.label
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.theme.Ink
import com.eren.muzik.ui.theme.OnSolid
import com.eren.muzik.ui.theme.Solid
import kotlin.math.abs
import kotlin.math.sin

/** DJ'in geçişleri: çizim ne olacağını gösterir, hazır biçimler tek dokunuşla, altında her ayar ayrı. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DjMixingSheet(viewModel: DjViewModel) = Column(Modifier.navigationBarsPadding().verticalScroll(rememberScrollState()).padding(bottom = 20.dp), Arrangement.spacedBy(20.dp)) {
    val haptics = rememberHaptics()
    val pro by viewModel.pro.collectAsStateWithLifecycle()
    val mixing by viewModel.mixing.collectAsStateWithLifecycle()
    val mash by viewModel.mash.collectAsStateWithLifecycle()
    fun set(next: DjMixing) { haptics.click(); viewModel.setMixing(next) }
    val edge = Modifier.padding(horizontal = 16.dp)

    Text(stringResource(R.string.mixing_title), Modifier.padding(horizontal = 20.dp).semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
    Column(edge.clip(RoundedCornerShape(24.dp))) { SwitchItem(stringResource(R.string.dj_pro), stringResource(if (pro) R.string.dj_pro_on else R.string.dj_pro_off), pro, viewModel::setPro) }
    // Kapalıyken ayarlar solar ama okunur; dokununca açılır.
    Column(Modifier.alpha(if (pro) 1f else 0.45f), Arrangement.spacedBy(20.dp)) {
        MixingSketch(mixing, edge.fillMaxWidth().height(156.dp).clip(RoundedCornerShape(24.dp)).background(Ink.copy(alpha = 0.07f)).padding(16.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), Arrangement.spacedBy(10.dp)) {
            for (preset in DjMixing.Preset.entries) PresetCard(preset, mixing.preset == preset) { if (!pro) viewModel.setPro(true); set(preset.mixing) }
        }
        Picks(R.string.mixing_leave, DjMixing.Leave.entries, mixing.leave, { it.label }, stringResource(mixing.leave.note), edge) { set(mixing.copy(leave = it)) }
        Picks(R.string.mixing_enter, DjMixing.Enter.entries, mixing.enter, { it.label }, stringResource(mixing.enter.note), edge) { set(mixing.copy(enter = it)) }
        Picks(R.string.mixing_length, DjMixing.Length.entries, mixing.length, { it.label }, stringResource(mixing.length.note), edge) { set(mixing.copy(length = it)) }
        Column(edge, Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.mixing_effects), Modifier.padding(horizontal = 4.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (style in DjMixing.EFFECTS) EffectChip(stringResource(style.label), style !in mixing.off) { on -> set(mixing.copy(off = if (on) mixing.off - style else mixing.off + style)) }
            }
            Text(
                stringResource(if (mixing.off.size == DjMixing.EFFECTS.size) R.string.mixing_effects_none else R.string.mixing_effects_note), Modifier.padding(horizontal = 4.dp),
                MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
            )
        }
        Column(edge.clip(RoundedCornerShape(24.dp)), Arrangement.spacedBy(2.dp)) {
            SwitchItem(stringResource(R.string.mixing_ride), stringResource(R.string.mixing_ride_note), mixing.ride) { set(mixing.copy(ride = it)) }
            SwitchItem(stringResource(R.string.dj_mash), stringResource(R.string.dj_mash_note), mash, viewModel::setMash)
            SwitchItem(stringResource(R.string.mixing_echo), stringResource(R.string.mixing_echo_note), mixing.echo) { set(mixing.copy(echo = it)) }
        }
    }
}

@Composable
private fun PresetCard(preset: DjMixing.Preset, on: Boolean, onClick: () -> Unit) {
    val back by animateColorAsState(if (on) Solid else Ink.copy(alpha = 0.09f), Motion.defaultEffects(), label = "biçim")
    val front = if (on) OnSolid else Ink
    Column(
        Modifier.width(148.dp).heightIn(min = 124.dp).clip(RoundedCornerShape(22.dp)).background(back).selectable(on, role = Role.RadioButton, onClick = onClick).padding(16.dp),
        Arrangement.spacedBy(6.dp),
    ) {
        Icon(painterResource(preset.icon), null, Modifier.size(22.dp), front)
        Text(stringResource(preset.label), color = front, style = MaterialTheme.typography.titleSmall)
        Text(stringResource(preset.note), color = front.copy(alpha = 0.75f), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun <T> Picks(@StringRes title: Int, all: List<T>, chosen: T, label: (T) -> Int, note: String, modifier: Modifier, onPick: (T) -> Unit) = Column(modifier, Arrangement.spacedBy(10.dp)) {
    Text(stringResource(title), Modifier.padding(horizontal = 4.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
    Row(Modifier.fillMaxWidth().clip(CircleShape).background(Ink.copy(alpha = 0.09f)).padding(4.dp)) {
        for (one in all) {
            val on = one == chosen
            val back by animateColorAsState(if (on) Solid else Color.Transparent, Motion.defaultEffects(), label = "seçim")
            Box(Modifier.weight(1f).heightIn(min = 44.dp).clip(CircleShape).background(back).selectable(on, role = Role.RadioButton) { onPick(one) }.padding(horizontal = 4.dp), Alignment.Center) {
                Text(stringResource(label(one)), color = if (on) OnSolid else Ink, style = MaterialTheme.typography.labelLarge, maxLines = 1)
            }
        }
    }
    Text(note, Modifier.padding(horizontal = 4.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun EffectChip(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    val back by animateColorAsState(if (on) Solid else Ink.copy(alpha = 0.09f), Motion.defaultEffects(), label = "efekt")
    Row(Modifier.clip(CircleShape).background(back).toggleable(on, role = Role.Checkbox, onValueChange = onChange).heightIn(min = 44.dp).padding(horizontal = 16.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        if (on) Icon(painterResource(R.drawable.ic_check), null, Modifier.size(16.dp), OnSolid)
        Text(label, color = if (on) OnSolid else Ink, style = MaterialTheme.typography.labelLarge)
    }
}

private val Going = Color(0xFFFF8FA3)
private val Coming = Color(0xFF8FD3FF)

/** Şarkının çizimdeki nakaratları, 0-1. */
private val CHORUSES = listOf(0.24f..0.40f, 0.60f..0.80f)

/**
 * İki şarkı üst üste: üstteki çalan, alttaki sıradaki. Yüksek çubuklar nakarat. Çalan seçilen yerde sönümlenir, sıradaki
 * seçilen yerinden o ana kayar; aradaki ortak bölüm geçişin uzunluğudur.
 */
@Composable
internal fun MixingSketch(mixing: DjMixing, modifier: Modifier) = Column(modifier, Arrangement.spacedBy(8.dp)) {
    val leave by animateFloatAsState(when (mixing.leave) { DjMixing.Leave.CHORUS -> 0.42f; DjMixing.Leave.LAST_CHORUS -> 0.82f; DjMixing.Leave.END -> 0.97f }, Motion.slowSpatial(), label = "çıkış")
    val enter by animateFloatAsState(if (mixing.enter == DjMixing.Enter.CHORUS) 0.20f else 0f, Motion.slowSpatial(), label = "giriş")
    val long by animateFloatAsState(when (mixing.length) { DjMixing.Length.SHORT -> 0.03f; DjMixing.Length.AUTO -> 0.09f; DjMixing.Length.LONG -> 0.18f }, Motion.slowSpatial(), label = "uzunluk")
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    Row(Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.mixing_now), Modifier.weight(1f), Going, style = MaterialTheme.typography.labelMedium)
        Text(stringResource(R.string.mixing_next), color = Coming, style = MaterialTheme.typography.labelMedium)
    }
    Canvas(Modifier.fillMaxWidth().weight(1f)) {
        // Çizim, çalan şarkının tamamını ve sıradakinin başını alır.
        val scale = size.width / 1.32f
        val start = (leave - long).coerceAtLeast(0f)
        val row = size.height / 2
        bars(0f, 1f, scale, row * 0.5f, row * 0.42f) { at -> if (at < start) Going else if (at < leave) Going.copy(alpha = 0.95f - 0.75f * (at - start) / (leave - start).coerceAtLeast(0.01f)) else Going.copy(alpha = 0.13f) }
        bars(start - enter, 1f, scale, row * 1.5f, row * 0.42f) { at -> if (at < enter) Coming.copy(alpha = 0.13f) else if (at < enter + long) Coming.copy(alpha = 0.3f + 0.65f * (at - enter) / long.coerceAtLeast(0.01f)) else Coming }
        // Geçişin kendisi.
        drawRoundRect(Color.White.copy(alpha = 0.10f), Offset(start * scale, 0f), Size((leave - start) * scale, size.height), CornerRadius(6.dp.toPx()))
        drawLine(quiet, Offset(start * scale, 0f), Offset(start * scale, size.height), 1.5.dp.toPx())
    }
}

/** [from] şarkının çizimde başladığı yer; [color] şarkının içindeki yere (0-1) göre. */
private fun DrawScope.bars(from: Float, length: Float, scale: Float, middle: Float, high: Float, color: (Float) -> Color) {
    val step = 5.dp.toPx()
    var x = 0f
    while (x < length * scale) {
        val at = x / scale
        val place = from * scale + x
        if (place in 0f..size.width - step) {
            val loud = if (CHORUSES.any { at in it }) 1f else if (at < 0.05f || at > 0.94f) 0.28f else 0.52f
            val tall = high * loud * (0.62f + 0.38f * abs(sin(x * 0.61f)))
            drawRoundRect(color(at), Offset(place, middle - tall), Size(step * 0.55f, tall * 2), CornerRadius(step * 0.28f))
        }
        x += step
    }
}

private val DjMixing.Leave.label get() = when (this) { DjMixing.Leave.CHORUS -> R.string.leave_chorus; DjMixing.Leave.LAST_CHORUS -> R.string.leave_last; DjMixing.Leave.END -> R.string.leave_end }
private val DjMixing.Leave.note get() = when (this) { DjMixing.Leave.CHORUS -> R.string.leave_chorus_note; DjMixing.Leave.LAST_CHORUS -> R.string.leave_last_note; DjMixing.Leave.END -> R.string.leave_end_note }
private val DjMixing.Enter.label get() = if (this == DjMixing.Enter.START) R.string.enter_start else R.string.enter_chorus
private val DjMixing.Enter.note get() = if (this == DjMixing.Enter.START) R.string.enter_start_note else R.string.enter_chorus_note
private val DjMixing.Length.label get() = when (this) { DjMixing.Length.AUTO -> R.string.length_auto; DjMixing.Length.SHORT -> R.string.length_short; DjMixing.Length.LONG -> R.string.length_long }
private val DjMixing.Length.note get() = when (this) { DjMixing.Length.AUTO -> R.string.length_auto_note; DjMixing.Length.SHORT -> R.string.length_short_note; DjMixing.Length.LONG -> R.string.length_long_note }

@get:StringRes
internal val DjMixing.Preset?.label get() = when (this) {
    DjMixing.Preset.MASTER -> R.string.preset_master
    DjMixing.Preset.CHORUS -> R.string.preset_chorus
    DjMixing.Preset.CLUB -> R.string.preset_club
    DjMixing.Preset.FAST -> R.string.preset_fast
    DjMixing.Preset.CALM -> R.string.preset_calm
    null -> R.string.preset_own
}

@get:StringRes
private val DjMixing.Preset.note get() = when (this) {
    DjMixing.Preset.MASTER -> R.string.preset_master_note
    DjMixing.Preset.CHORUS -> R.string.preset_chorus_note
    DjMixing.Preset.CLUB -> R.string.preset_club_note
    DjMixing.Preset.FAST -> R.string.preset_fast_note
    DjMixing.Preset.CALM -> R.string.preset_calm_note
}

@get:DrawableRes
private val DjMixing.Preset.icon get() = when (this) {
    DjMixing.Preset.MASTER -> R.drawable.ic_smart
    DjMixing.Preset.CHORUS -> R.drawable.ic_mic
    DjMixing.Preset.CLUB -> R.drawable.ic_shuffle
    DjMixing.Preset.FAST -> R.drawable.ic_next
    DjMixing.Preset.CALM -> R.drawable.ic_moon
}
