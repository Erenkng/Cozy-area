package com.eren.muzik.ui.sound

import com.eren.muzik.ui.theme.OnSolid
import com.eren.muzik.ui.theme.Solid
import com.eren.muzik.ui.theme.Ink
import com.eren.muzik.player.DeviceBook
import com.eren.muzik.player.SoundDevice
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.graphicsLayer
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.components.PercentSlider
import com.eren.muzik.ui.settings.Item
import com.eren.muzik.haptics.BassTuning
import com.eren.muzik.player.HearingProfile
import com.eren.muzik.player.RoomPlace
import com.eren.muzik.player.RoomShelf
import com.eren.muzik.player.RoomTuning
import com.eren.muzik.player.SceneTuning
import com.eren.muzik.mix.MixMode
import androidx.compose.material3.TextButton
import com.eren.muzik.data.db.MeasuredCount
import com.eren.muzik.player.LevelTarget
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted
import android.app.Application
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.eren.muzik.MuzikApp
import com.eren.muzik.R
import com.eren.muzik.player.Equalizer
import com.eren.muzik.player.SoundPreset
import com.eren.muzik.player.SoundTuning
import com.eren.muzik.ui.gesture.rememberHaptics
import com.eren.muzik.ui.settings.PageColumn
import com.eren.muzik.ui.settings.SwitchItem
import com.eren.muzik.ui.theme.BrandInk
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

class SoundViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as MuzikApp).container
    private val _tuning = MutableStateFlow<SoundTuning?>(null)
    val tuning: StateFlow<SoundTuning?> = _tuning
    val speed: StateFlow<Float> = container.playerConnection.speed
    private var saving: Job? = null
    private val _room = MutableStateFlow<RoomTuning?>(null)
    val room: StateFlow<RoomTuning?> = _room
    private var savingRoom: Job? = null

    init {
        container.deviceSounds.start()
        // Kulaklık değişince ayar da değişir; parmak gezerken yazılan geri gelip kaydırıcıyı titretmesin.
        viewModelScope.launch { container.settings.sound.collect { if (saving?.isActive != true) _tuning.value = it } }
        viewModelScope.launch { container.settings.room.collect { if (savingRoom?.isActive != true) _room.value = it } }
    }

    fun set(tuning: SoundTuning) {
        _tuning.value = tuning
        saving?.cancel()
        // Parmak gezerken saniyede birkaç kez yazılır; ses yine de hemen değişir.
        saving = viewModelScope.launch {
            delay(60)
            container.settings.setSound(tuning)
        }
    }

    val mix: StateFlow<MixMode> = container.settings.mixMode.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MixMode.ALWAYS)
    fun setMix(mode: MixMode) {
        viewModelScope.launch { container.settings.setMixMode(mode) }
    }

    val level: StateFlow<LevelTarget> = container.settings.levelTarget.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LevelTarget.NORMAL)
    val measured: StateFlow<MeasuredCount> = container.soundScan.counts.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MeasuredCount(0, 0))
    val measuring: StateFlow<Boolean> = container.soundScan.running
    fun setLevel(target: LevelTarget) {
        viewModelScope.launch { container.settings.setLevelTarget(target) }
    }

    fun toggleMeasuring() = container.soundScan.toggle()

    val scene: StateFlow<SceneTuning> = container.settings.scene.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SceneTuning())
    fun setScene(value: SceneTuning) {
        viewModelScope.launch { container.settings.setScene(value) }
    }

    /** Parmak gezerken ses hemen, kayıt biraz sonra değişir. */
    fun setRoom(value: RoomTuning) {
        _room.value = value
        if (savingRoom?.isActive == true) return
        savingRoom = viewModelScope.launch {
            do {
                val now = _room.value ?: return@launch
                container.settings.setRoom(now)
                delay(70)
            } while (_room.value != now)
        }
    }

    val shelf: StateFlow<RoomShelf> = container.settings.roomShelf.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RoomShelf())
    fun toggleShelf(room: RoomTuning) {
        viewModelScope.launch { container.settings.toggleShelf(room) }
    }

    val device: StateFlow<SoundDevice?> = container.deviceSounds.device
    val deviceSounds: StateFlow<Boolean> = container.settings.deviceSounds.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)
    val deviceBook: StateFlow<DeviceBook> = container.settings.deviceBook.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DeviceBook())
    fun setDeviceSounds(on: Boolean) {
        viewModelScope.launch { container.settings.setDeviceSounds(on) }
    }

    fun forgetDevice(key: String) {
        viewModelScope.launch { container.settings.forgetDevice(key) }
    }

    val hearing: StateFlow<HearingProfile> = container.settings.hearing.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HearingProfile())
    val playing: StateFlow<Boolean> = container.playing
    fun togglePlay() = container.playerConnection.togglePlay()

    val treble: StateFlow<Boolean> = container.settings.treble.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)
    val trebleFrom: StateFlow<Int?> = container.trebleFrom
    fun setTreble(on: Boolean) {
        viewModelScope.launch { container.settings.setTreble(on) }
    }

    val bass: StateFlow<BassTuning> = container.settings.bass.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BassTuning())
    fun setBass(value: BassTuning) {
        viewModelScope.launch { container.settings.setBass(value) }
    }

    fun setSpeed(value: Float) = container.playerConnection.setSpeed(value)
}

/** Eşitleyici ve çalma hızı. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SoundScreen(onBack: () -> Unit, /** Bas titreşiminin ayar sayfası. */ onBass: () -> Unit, onRoom: () -> Unit, onHearing: () -> Unit, viewModel: SoundViewModel = viewModel()) = PageColumn(stringResource(R.string.sound_title), onBack) {
    val tuning = viewModel.tuning.collectAsStateWithLifecycle().value ?: return@PageColumn
    val speed by viewModel.speed.collectAsStateWithLifecycle()
    val haptics = rememberHaptics()
    Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(18.dp)) {
        DevicePart(viewModel)
        val room by viewModel.room.collectAsStateWithLifecycle()
        val hearing by viewModel.hearing.collectAsStateWithLifecycle()
        Column(Modifier.clip(RoundedCornerShape(24.dp)), Arrangement.spacedBy(2.dp)) {
            Item(stringResource(R.string.room_title), room?.place?.takeIf { it != RoomPlace.OFF }?.let { stringResource(R.string.room_now, stringResource(it.look.name)) } ?: stringResource(R.string.room_item), onRoom)
            Item(stringResource(R.string.hearing_title), stringResource(if (hearing.on) R.string.hearing_on else if (hearing.tested) R.string.hearing_off else R.string.hearing_item), onHearing)
        }
        val scene by viewModel.scene.collectAsStateWithLifecycle()
        Text(stringResource(R.string.scene_title), style = MaterialTheme.typography.titleMedium)
        val shelf by viewModel.shelf.collectAsStateWithLifecycle()
        room?.let { SceneChoice(scene, viewModel::setScene, it, shelf, viewModel::setRoom, onRoom) }
        BassPart(viewModel, onBass)
        LevelPart(viewModel)
        MixPart(viewModel)
        val treble by viewModel.treble.collectAsStateWithLifecycle()
        val from by viewModel.trebleFrom.collectAsStateWithLifecycle()
        Column(Modifier.clip(RoundedCornerShape(24.dp))) {
            SwitchItem(
                stringResource(R.string.treble_on),
                from?.takeIf { treble }?.let { stringResource(R.string.treble_working, bandName((it / 500f).roundToInt() * 500f)) } ?: stringResource(R.string.treble_note), treble, viewModel::setTreble,
            )
        }
        Column(Modifier.clip(RoundedCornerShape(24.dp))) {
            SwitchItem(stringResource(R.string.eq_on), stringResource(R.string.eq_note), tuning.on) { viewModel.set(tuning.copy(on = it)) }
        }
        Curve(tuning) { band, gain ->
            // Sıfırı kolay bulsun.
            val next = if (abs(gain) < 0.6f) 0f else (gain * 2).roundToInt() / 2f
            if (next != tuning.gains[band]) {
                if (next == 0f) haptics.click() else haptics.tick()
                viewModel.set(SoundTuning(true, tuning.gains.toMutableList().also { it[band] = next }))
            }
        }
        FlowRow(Modifier.selectableGroup(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
            SoundPreset.entries.forEach { preset ->
                Choice(stringResource(preset.label), tuning.on && tuning.gains == preset.gains) { haptics.click(); viewModel.set(SoundTuning(true, preset.gains)) }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.speed_title), style = MaterialTheme.typography.titleMedium)
            Row(Modifier.fillMaxWidth().selectableGroup(), Arrangement.spacedBy(6.dp)) {
                SPEEDS.forEach { value -> Choice(speedText(value), abs(speed - value) < 0.01f, Modifier.weight(1f)) { haptics.click(); viewModel.setSpeed(value) } }
            }
            Text(stringResource(R.string.speed_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Bası hisset: aç kapa, güç ve ayar sayfası. İlk açılışta önce telefona göre ayarlanır. */
@Composable
private fun BassPart(viewModel: SoundViewModel, onTune: () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    val bass by viewModel.bass.collectAsStateWithLifecycle()
    Column(Modifier.clip(RoundedCornerShape(24.dp)), Arrangement.spacedBy(2.dp)) {
        SwitchItem(stringResource(R.string.bass_title), stringResource(R.string.bass_note), bass.on) { on -> if (on && !bass.tuned) onTune() else viewModel.setBass(bass.copy(on = on)) }
        Item(stringResource(R.string.bass_tune), stringResource(if (bass.tuned) R.string.bass_tuned else R.string.bass_untuned), onTune)
    }
    if (bass.on) {
        PercentSlider(stringResource(R.string.bass_strength), bass.power, { viewModel.setBass(bass.copy(power = it)) }, Modifier.padding(horizontal = 6.dp))
        TasteRow(bass, viewModel::setBass)
    }
}

/** Ses şu an nereden çıkıyor ve hangi aygıtların sesi hatırlanıyor. */
@Composable
private fun DevicePart(viewModel: SoundViewModel) {
    val device = viewModel.device.collectAsStateWithLifecycle().value ?: return
    val on by viewModel.deviceSounds.collectAsStateWithLifecycle()
    val book by viewModel.deviceBook.collectAsStateWithLifecycle()
    var open by rememberSaveable { mutableStateOf(false) }
    val haptics = rememberHaptics()
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Ink.copy(alpha = 0.09f)).padding(18.dp, 16.dp), Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth().toggleable(on, role = Role.Switch) { haptics.click(); viewModel.setDeviceSounds(it) }, Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Box(Modifier.size(46.dp).background(Solid, CircleShape), Alignment.Center) { Icon(painterResource(device.icon), null, Modifier.size(24.dp), BrandInk) }
            Column(Modifier.weight(1f)) {
                Text(deviceName(device), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(stringResource(if (on) R.string.device_own else R.string.device_shared), color = quiet, style = MaterialTheme.typography.bodySmall)
            }
            Switch(on, null)
        }
        val others = if (on) book.sounds.filter { it.device.key != book.current } else emptyList()
        if (others.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { open = !open }.heightIn(min = 44.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text(pluralStringResource(R.plurals.device_others, others.size, others.size), style = MaterialTheme.typography.bodyMedium)
                val turn by animateFloatAsState(if (open) 180f else 0f, Motion.defaultEffects(), label = "ok")
                Icon(painterResource(R.drawable.ic_collapse), null, Modifier.size(20.dp).graphicsLayer { rotationZ = turn }, quiet)
            }
            if (open) others.forEach { one ->
                Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                    Icon(painterResource(one.device.icon), null, Modifier.size(22.dp), quiet)
                    Column(Modifier.weight(1f)) {
                        Text(deviceName(one.device), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val has = listOfNotNull(stringResource(R.string.device_eq).takeIf { !one.sound.flat }, stringResource(R.string.hearing_title).takeIf { one.hearing.tested })
                        Text(has.ifEmpty { listOf(stringResource(R.string.device_plain)) }.joinToString(" · "), color = quiet, style = MaterialTheme.typography.bodySmall)
                    }
                    IconAction(R.drawable.ic_trash, stringResource(R.string.device_forget, deviceName(one.device)), { haptics.click(); viewModel.forgetDevice(one.device.key) }, size = 44.dp, iconSize = 20.dp, tint = quiet)
                }
            }
        }
    }
}

private val SoundDevice.icon: Int get() = if (kind == SoundDevice.Kind.PHONE || kind == SoundDevice.Kind.OTHER) R.drawable.ic_speaker else R.drawable.ic_headphones

@Composable
private fun deviceName(device: SoundDevice): String = device.name.ifEmpty { stringResource(if (device.kind == SoundDevice.Kind.PHONE) R.string.device_phone else R.string.device_wired) }

/** Eşit ses: hedef ve ölçümün durumu. */
@Composable
private fun LevelPart(viewModel: SoundViewModel) = Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    val level by viewModel.level.collectAsStateWithLifecycle()
    val measured by viewModel.measured.collectAsStateWithLifecycle()
    val measuring by viewModel.measuring.collectAsStateWithLifecycle()
    val haptics = rememberHaptics()
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    Text(stringResource(R.string.level_title), style = MaterialTheme.typography.titleMedium)
    Row(Modifier.fillMaxWidth().selectableGroup(), Arrangement.spacedBy(6.dp)) {
        LevelTarget.entries.forEach { target -> Choice(stringResource(target.label), target == level, Modifier.weight(1f)) { haptics.click(); viewModel.setLevel(target) } }
    }
    Text(stringResource(R.string.level_note), style = MaterialTheme.typography.bodySmall, color = quiet)
    val mix by viewModel.mix.collectAsStateWithLifecycle()
    if ((level != LevelTarget.OFF || mix != MixMode.OFF) && measured.done < measured.total) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.level_progress, measured.done, measured.total), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = quiet)
        TextButton({ haptics.click(); viewModel.toggleMeasuring() }) { Text(stringResource(if (measuring) R.string.level_stop else R.string.level_now)) }
    }
}

/** Şarkılar birbirine karışsın mı? */
@Composable
private fun MixPart(viewModel: SoundViewModel) = Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    val mix by viewModel.mix.collectAsStateWithLifecycle()
    val room by viewModel.room.collectAsStateWithLifecycle()
    val waits = room?.on == true && mix != MixMode.OFF
    val haptics = rememberHaptics()
    Text(stringResource(R.string.mix_title), style = MaterialTheme.typography.titleMedium)
    Row(Modifier.fillMaxWidth().selectableGroup(), Arrangement.spacedBy(6.dp)) {
        MixMode.entries.forEach { mode -> Choice(stringResource(mode.label), mode == mix, Modifier.weight(1f)) { haptics.click(); viewModel.setMix(mode) } }
    }
    Text(stringResource(if (waits) R.string.mix_waits else R.string.mix_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private val MixMode.label: Int
    get() = when (this) {
        MixMode.OFF -> R.string.level_off
        MixMode.DJ -> R.string.mix_dj
        MixMode.ALWAYS -> R.string.mix_always
    }

private val LevelTarget.label: Int
    get() = when (this) {
        LevelTarget.OFF -> R.string.level_off
        LevelTarget.QUIET -> R.string.level_quiet
        LevelTarget.NORMAL -> R.string.level_normal
        LevelTarget.LOUD -> R.string.level_loud
    }

private val SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

private fun speedText(value: Float) = (if (value % 1f == 0f) value.toInt().toString() else value.toString().replace('.', ',')) + "×"

@Composable
internal fun Choice(text: String, chosen: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) = Box(
    modifier.clip(CircleShape).background(if (chosen) Solid else Ink.copy(alpha = 0.10f)).selectable(chosen, role = Role.RadioButton, onClick = onClick)
        .heightIn(min = 48.dp).padding(horizontal = if (modifier === Modifier) 18.dp else 2.dp),
    Alignment.Center,
) { Text(text, style = MaterialTheme.typography.labelLarge, color = if (chosen) OnSolid else Ink, maxLines = 1) }

/** Kulağa gidecek eğri. Her bandın sütununda parmak yukarı aşağı gezer; nokta parmağı izler. */
@Composable
private fun Curve(tuning: SoundTuning, onGain: (Int, Float) -> Unit) {
    val change by rememberUpdatedState(onGain)
    val shown = tuning.gains.mapIndexed { i, gain -> animateFloatAsState(gain, label = "bant $i") }
    val strength by animateFloatAsState(if (tuning.on) 1f else 0.35f, label = "açık")
    val accent = MaterialTheme.colorScheme.primary
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.fillMaxWidth().height(230.dp).clip(RoundedCornerShape(24.dp)).background(Ink.copy(alpha = 0.06f))) {
            Canvas(Modifier.fillMaxSize()) {
                fun y(db: Float) = size.height / 2 - db / Equalizer.MOST_DB * (size.height / 2 - PAD.dp.toPx())
                val gains = shown.map { it.value }
                for (db in listOf(-6f, 0f, 6f)) drawLine(Ink.copy(alpha = if (db == 0f) 0.18f else 0.07f), Offset(0f, y(db)), Offset(size.width, y(db)), 1.dp.toPx())
                val line = Path()
                val steps = 96
                for (i in 0..steps) {
                    val x = i.toFloat() / steps
                    val at = Offset(x * size.width, y(Equalizer.response(gains, hzAt(x)).coerceIn(-Equalizer.MOST_DB * 1.1f, Equalizer.MOST_DB * 1.1f)))
                    if (i == 0) line.moveTo(at.x, at.y) else line.lineTo(at.x, at.y)
                }
                val under = Path().apply {
                    addPath(line)
                    lineTo(size.width, size.height)
                    lineTo(0f, size.height)
                    close()
                }
                drawPath(under, Brush.verticalGradient(listOf(accent.copy(alpha = 0.38f * strength), Color.Transparent)))
                drawPath(line, Ink.copy(alpha = strength), style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
                gains.forEachIndexed { i, gain -> drawCircle(Ink.copy(alpha = strength), 8.dp.toPx(), Offset(size.width * (i + 0.5f) / gains.size, y(gain))) }
            }
            Row(Modifier.fillMaxSize()) {
                Equalizer.BANDS.forEachIndexed { i, hz ->
                    val name = stringResource(R.string.eq_band, bandName(hz))
                    Box(
                        Modifier.weight(1f).fillMaxHeight().semantics {
                            contentDescription = name
                            progressBarRangeInfo = ProgressBarRangeInfo(tuning.gains[i], -Equalizer.MOST_DB..Equalizer.MOST_DB, 23)
                            setProgress { change(i, it); true }
                        }.pointerInput(i) {
                            fun gainAt(y: Float): Float {
                                val pad = PAD.dp.toPx()
                                return ((size.height / 2f - y) / (size.height / 2f - pad) * Equalizer.MOST_DB).coerceIn(-Equalizer.MOST_DB, Equalizer.MOST_DB)
                            }
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                // Sayfa kaymasın; parmak bandı tuttu.
                                down.consume()
                                change(i, gainAt(down.position.y))
                                drag(down.id) {
                                    it.consume()
                                    change(i, gainAt(it.position.y))
                                }
                            }
                        },
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth()) {
            Equalizer.BANDS.forEach { Text(bandName(it), Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
        }
    }
}

private const val PAD = 20

private fun bandName(hz: Float) = if (hz < 1_000) hz.toInt().toString() else (hz / 1_000).let { if (it % 1f == 0f) "${it.toInt()}k" else "${it.toString().replace('.', ',')}k" }

/** Ekranın [x] payındaki sıklık: noktalar bantların tam üstünde olsun diye bantların arasında logaritmik. */
private fun hzAt(x: Float): Float {
    val bands = Equalizer.BANDS
    val at = x * bands.size - 0.5f
    val i = at.toInt().coerceIn(0, bands.size - 2)
    return bands[i] * (bands[i + 1] / bands[i]).toDouble().pow((at - i).toDouble()).toFloat()
}

private val SoundPreset.label: Int
    get() = when (this) {
        SoundPreset.FLAT -> R.string.eq_flat
        SoundPreset.BASS -> R.string.eq_bass
        SoundPreset.VOCAL -> R.string.eq_vocal
        SoundPreset.BRIGHT -> R.string.eq_bright
        SoundPreset.ROCK -> R.string.eq_rock
        SoundPreset.ELECTRONIC -> R.string.eq_electronic
        SoundPreset.ACOUSTIC -> R.string.eq_acoustic
        SoundPreset.SMALL_SPEAKER -> R.string.eq_small
    }
