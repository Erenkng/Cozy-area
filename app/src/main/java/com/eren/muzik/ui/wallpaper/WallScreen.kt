package com.eren.muzik.ui.wallpaper

import android.app.Application
import android.app.WallpaperManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.eren.muzik.MuzikApp
import com.eren.muzik.R
import com.eren.muzik.ui.components.PercentSlider
import com.eren.muzik.ui.gesture.rememberHaptics
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.motion.Power
import com.eren.muzik.ui.settings.PageColumn
import com.eren.muzik.ui.settings.SwitchItem
import com.eren.muzik.ui.theme.BrandInk
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.pow

class WallViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as MuzikApp).container
    val tuning: StateFlow<WallTuning?> = container.settings.wall.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val song: StateFlow<WallSong> = WallFeed.songs(container).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WallSong(WallFeed.PLAIN, null))
    val playing: StateFlow<Boolean> = container.playing
    val beatMeter = container.beatMeter
    val beatPercent: StateFlow<Int> = container.settings.beatPercent.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 25)

    fun set(value: WallTuning) {
        viewModelScope.launch { container.settings.setWall(value) }
    }
}

internal val WallStyle.label: Int
    get() = when (this) {
        WallStyle.LIQUID -> R.string.wall_liquid
        WallStyle.SILK -> R.string.wall_silk
        WallStyle.AURORA -> R.string.wall_aurora
        WallStyle.PULSE -> R.string.wall_pulse
        WallStyle.RECORD -> R.string.wall_record
    }

/** Şu anki duvar kâğıdı bizimki mi? */
private fun isSet(context: Context): Boolean = WallpaperManager.getInstance(context).wallpaperInfo?.component?.className == WallService::class.java.name

private fun choose(context: Context): Boolean = try {
    context.startActivity(Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, ComponentName(context, WallService::class.java)))
    true
} catch (_: ActivityNotFoundException) {
    false
}

/** Canlı duvar kâğıdının ayarları: üstte telefonun küçük bir hali, altında görünümler. */
@Composable
fun WallScreen(onBack: () -> Unit, viewModel: WallViewModel = viewModel()) = PageColumn(stringResource(R.string.wall_title), onBack) {
    val tuning = viewModel.tuning.collectAsStateWithLifecycle().value ?: return@PageColumn
    val song by viewModel.song.collectAsStateWithLifecycle()
    val playing by viewModel.playing.collectAsStateWithLifecycle()
    val percent by viewModel.beatPercent.collectAsStateWithLifecycle()
    val haptics = rememberHaptics()
    val context = LocalContext.current
    var set by remember { mutableStateOf(isSet(context)) }
    var missing by remember { mutableStateOf(false) }
    // Sistemin sayfasından dönünce yeniden bakılır.
    LifecycleResumeEffect(Unit) {
        set = isSet(context)
        onPauseOrDispose { }
    }
    val view = rememberWallView(song, playing, tuning.always, percent, viewModel)
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Phone(view, tuning, song.cover)
        // Seçili görünüm sayfa açılınca görünürde olsun.
        val row = rememberScrollState()
        val step = with(LocalDensity.current) { 98.dp.roundToPx() }
        LaunchedEffect(Unit) { row.scrollTo((tuning.style.ordinal - 1).coerceAtLeast(0) * step) }
        Row(Modifier.fillMaxWidth().horizontalScroll(row).selectableGroup().padding(horizontal = 16.dp), Arrangement.spacedBy(10.dp)) {
            WallStyle.entries.forEach { style ->
                val on = style == tuning.style
                val shape = RoundedCornerShape(20.dp)
                Column(
                    Modifier.clip(shape).background(Color.White.copy(alpha = if (on) 0.2f else 0.08f)).then(if (on) Modifier.border(2.dp, Color.White, shape) else Modifier)
                        .selectable(on, role = Role.RadioButton) { haptics.click(); viewModel.set(tuning.copy(style = style)) }.padding(7.dp),
                    Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally,
                ) {
                    val painter = remember { WallPainter() }
                    Canvas(Modifier.size(74.dp, 112.dp).clip(RoundedCornerShape(14.dp))) { wall(painter, view, tuning.copy(style = style, shade = 0), song.cover) }
                    Text(stringResource(style.label), Modifier.width(74.dp).padding(bottom = 4.dp), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, maxLines = 1)
                }
            }
        }
        Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(14.dp)) {
            Button(
                { haptics.click(); missing = !choose(context) }, Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = CircleShape, colors = ButtonDefaults.buttonColors(Color.White, BrandInk),
            ) { Text(stringResource(if (set) R.string.wall_again else R.string.wall_set), style = MaterialTheme.typography.titleMedium) }
            Text(
                stringResource(if (missing) R.string.wall_missing else if (set) R.string.wall_is_set else R.string.wall_how), Modifier.padding(horizontal = 6.dp),
                MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
            )
            PercentSlider(stringResource(R.string.wall_shade), tuning.shade, { viewModel.set(tuning.copy(shade = it)) }, Modifier.padding(horizontal = 6.dp))
            Column(Modifier.clip(RoundedCornerShape(24.dp)), Arrangement.spacedBy(2.dp)) {
                SwitchItem(stringResource(R.string.wall_always), stringResource(R.string.wall_always_note), tuning.always) { viewModel.set(tuning.copy(always = it)) }
                SwitchItem(stringResource(R.string.wall_tap), stringResource(R.string.wall_tap_note), tuning.tapPlays) { viewModel.set(tuning.copy(tapPlays = it)) }
            }
            Text(stringResource(R.string.wall_battery), Modifier.padding(6.dp, 0.dp, 6.dp, 8.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** Önizlemenin sahnesi; [frame] okunan yer her karede yeniden çizilir. */
private class WallView(val scene: WallScene) {
    val frame = mutableIntStateOf(0)
}

@Composable
private fun rememberWallView(song: WallSong, playing: Boolean, always: Boolean, percent: Int, viewModel: WallViewModel): WallView {
    val view = remember { WallView(WallScene(song.colors)) }
    val flow = WallPace.flow(playing, always, Power.saver.flows && Motion.enabled)
    val measures = playing && Power.saver.beats && Motion.enabled && percent > 0
    val beat by rememberUpdatedState { if (measures) viewModel.beatMeter.pulse(android.os.SystemClock.elapsedRealtime()) * (percent / 100f).pow(0.6f) else 0f }
    DisposableEffect(measures) {
        if (measures) viewModel.beatMeter.use()
        onDispose { if (measures) viewModel.beatMeter.release() }
    }
    LaunchedEffect(song) {
        view.scene.recolor(song.colors, soft = Motion.enabled && view.frame.intValue > 0)
        view.frame.intValue++
    }
    LaunchedEffect(flow, song, always, view.scene.ripples.size) {
        var last = withFrameMillis { it }
        do {
            delay(24)
            withFrameMillis { now ->
                view.scene.step((now - last) / 1_000f, flow, beat())
                last = now
                view.frame.intValue++
            }
        } while (flow > 0f || !view.scene.still)
    }
    return view
}

private fun DrawScope.wall(painter: WallPainter, view: WallView, tuning: WallTuning, cover: Bitmap?) {
    view.frame.intValue
    drawIntoCanvas { painter.draw(it.nativeCanvas, size.width.toInt(), size.height.toInt(), view.scene, tuning, cover) }
}

/** Telefonun küçük bir hali: saat, simgelerin yeri. Dokununca halka yayılır. */
@Composable
private fun Phone(view: WallView, tuning: WallTuning, cover: Bitmap?) = Box(Modifier.fillMaxWidth(), Alignment.Center) {
    val painter = remember { WallPainter() }
    val locale = LocalLocale.current.platformLocale
    val shape = RoundedCornerShape(34.dp)
    Box(Modifier.width(158.dp).aspectRatio(0.468f).border(3.dp, Color(0xFF3A3A40), shape).padding(3.dp).clip(RoundedCornerShape(31.dp))) {
        Canvas(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { view.scene.touch(it.x, it.y); view.frame.intValue++ } }) { wall(painter, view, tuning, cover) }
        Column(Modifier.align(Alignment.TopCenter).padding(top = 26.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm", locale)), color = Color.White, style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold))
            Text(LocalDate.now().format(DateTimeFormatter.ofPattern("d MMMM EEEE", locale)), color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp))
        }
        Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp), Arrangement.spacedBy(14.dp)) {
            repeat(2) { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    repeat(4) { Box(Modifier.size(23.dp).background(Color.White.copy(alpha = if (row == 1) 0.34f else 0.22f), RoundedCornerShape(9.dp))) }
                }
            }
        }
    }
}
