package com.eren.muzik.ui.sound

import androidx.compose.material3.SliderState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.material3.SliderDefaults
import android.app.Application
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.eren.muzik.MuzikApp
import com.eren.muzik.R
import com.eren.muzik.haptics.BassTaste
import com.eren.muzik.haptics.BassTuning
import com.eren.muzik.haptics.FeelSearch
import com.eren.muzik.haptics.KickLoop
import com.eren.muzik.haptics.MotorReading
import com.eren.muzik.haptics.Outlet
import com.eren.muzik.haptics.PhoneShaker
import com.eren.muzik.haptics.measureMotor
import com.eren.muzik.haptics.outlet
import com.eren.muzik.ui.components.PercentSlider
import com.eren.muzik.ui.settings.PageColumn
import com.eren.muzik.ui.theme.BrandInk
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class BassViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as MuzikApp).container
    val shaker = PhoneShaker(app)
    val tuning: StateFlow<BassTuning?> = container.settings.bass.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun set(value: BassTuning) {
        viewModelScope.launch { container.settings.setBass(value) }
    }

    /** Ölçerken müziğin kendisi de titreşmesin. */
    fun quiet() {
        if (container.playing.value) container.playerConnection.togglePlay()
    }
}

private enum class BassStep { INTRO, MOTOR, FEEL, TIMING, POWER }

/** Bası hissetmenin telefona ve ele göre ayarı: motoru ölç, elin sınırını bul, sesle eşle, gücünü seç. */
@Composable
fun BassScreen(onBack: () -> Unit, viewModel: BassViewModel = viewModel()) {
    var step by rememberSaveable { mutableStateOf(BassStep.INTRO) }
    // Gücü ayarlanamayan motorda en hafif titreşimi aramanın anlamı yok.
    val steps = remember { BassStep.entries.filter { it != BassStep.FEEL || viewModel.shaker.graded } }
    fun back() { step = steps[steps.indexOf(step) - 1] }
    BackHandler(step != BassStep.INTRO, ::back)
    PageColumn(stringResource(R.string.bass_title), { if (step == BassStep.INTRO) onBack() else back() }) {
        val tuning = viewModel.tuning.collectAsStateWithLifecycle().value ?: return@PageColumn
        if (!viewModel.shaker.works) return@PageColumn Said(stringResource(R.string.bass_no_motor))
        LinearProgressIndicator({ steps.indexOf(step) / (steps.size - 1f) }, Modifier.fillMaxWidth().padding(horizontal = 20.dp), Color.White, Color.White.copy(alpha = 0.18f), drawStopIndicator = {})
        AnimatedContent(step, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "adım") { now ->
            Column(Modifier.fillMaxWidth().padding(20.dp, 24.dp), Arrangement.spacedBy(18.dp), Alignment.CenterHorizontally) {
                fun next() { step = steps[steps.indexOf(now) + 1] }
                when (now) {
                    BassStep.INTRO -> Intro(viewModel) { viewModel.quiet(); next() }
                    BassStep.MOTOR -> Motor(viewModel, tuning, ::next)
                    BassStep.FEEL -> Feel(viewModel, tuning, ::next)
                    BassStep.TIMING -> Timing(viewModel, tuning, ::next)
                    BassStep.POWER -> Power(viewModel, tuning, onBack)
                }
            }
        }
    }
}

@Composable
private fun Said(text: String) = Text(text, Modifier.fillMaxWidth().padding(20.dp), style = MaterialTheme.typography.bodyLarge)

@Composable
internal fun Head(title: Int, text: Int) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
    Text(stringResource(title), style = MaterialTheme.typography.headlineSmall)
    Text(stringResource(text), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
}

@Composable
internal fun Go(text: Int, enabled: Boolean = true, onClick: () -> Unit) = Button(
    onClick, Modifier.fillMaxWidth().heightIn(min = 56.dp), enabled, CircleShape, ButtonDefaults.buttonColors(Color.White, BrandInk),
) { Text(stringResource(text), style = MaterialTheme.typography.titleMedium) }

@Composable
private fun Intro(viewModel: BassViewModel, onNext: () -> Unit) {
    Head(R.string.bass_intro, R.string.bass_intro_text)
    if (!viewModel.shaker.graded) Text(stringResource(R.string.bass_flat), style = MaterialTheme.typography.bodyMedium)
    Go(R.string.bass_begin, onClick = onNext)
}

/** Telefon masada; motor kendi kendini ölçer. */
@Composable
private fun Motor(viewModel: BassViewModel, tuning: BassTuning, onNext: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var part by remember { mutableFloatStateOf(-1f) }
    var found by remember { mutableStateOf<MotorReading?>(null) }
    var failed by remember { mutableStateOf(false) }
    Head(R.string.bass_motor, R.string.bass_motor_text)
    if (part >= 0) LinearProgressIndicator({ part }, Modifier.fillMaxWidth(), Color.White, Color.White.copy(alpha = 0.18f))
    found?.let { Text(stringResource(R.string.bass_motor_found, it.lagMs), Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleMedium) }
    if (failed) Text(stringResource(R.string.bass_motor_failed), Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyMedium)
    if (found == null) Go(if (failed) R.string.bass_again else R.string.bass_measure, part < 0) {
        scope.launch {
            failed = false
            // Eli masadan çeksin.
            part = 0f
            delay(1_200)
            val reading = measureMotor(context, viewModel.shaker) { part = it }
            part = -1f
            found = reading
            failed = reading == null
            if (reading != null) viewModel.set(tuning.copy(lagMs = reading.lagMs, floor = reading.floor))
        }
    } else Go(R.string.bass_next, onClick = onNext)
    if (found == null && part < 0) TextButton(onNext) { Text(stringResource(R.string.bass_skip), color = Color.White) }
}

/** Telefon elde; en zayıf hissedilen titreşim aranır. */
@Composable
private fun Feel(viewModel: BassViewModel, tuning: BassTuning, onNext: () -> Unit) {
    var search by remember { mutableStateOf(FeelSearch()) }
    Head(R.string.bass_feel, R.string.bass_feel_text)
    if (!search.done) {
        LaunchedEffect(search) {
            delay(500)
            while (true) {
                viewModel.shaker.once(search.now, 90)
                delay(1_100)
            }
        }
        Text(stringResource(R.string.bass_feel_ask), Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Go(R.string.bass_feel_yes) { search = search.answer(true) }
        TextButton({ search = search.answer(false) }, Modifier.heightIn(min = 52.dp)) { Text(stringResource(R.string.bass_feel_no), color = Color.White, style = MaterialTheme.typography.titleMedium) }
    } else {
        LaunchedEffect(Unit) { viewModel.set(tuning.copy(floor = search.floor)) }
        Text(stringResource(R.string.bass_feel_found), Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleMedium)
        Go(R.string.bass_next, onClick = onNext)
        TextButton({ search = FeelSearch() }) { Text(stringResource(R.string.bass_again), color = Color.White) }
    }
}

/** Davul döner, telefon titrer; ikisi aynı ana gelene dek kaydırılır. Her çıkışın ayarı ayrı saklanır. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Timing(viewModel: BassViewModel, tuning: BassTuning, onNext: () -> Unit) {
    val context = LocalContext.current
    var place by remember { mutableStateOf(outlet(context)) }
    var shift by remember(place) { mutableIntStateOf(tuning.shift(place)) }
    val live by rememberUpdatedState(shift)
    val latest by rememberUpdatedState(tuning)
    var flash by remember { mutableFloatStateOf(0f) }
    val loop = remember { KickLoop() }
    var sounds by remember { mutableStateOf(true) }
    DisposableEffect(loop) {
        sounds = loop.play()
        onDispose { loop.release() }
    }
    LaunchedEffect(loop) {
        while (true) {
            place = outlet(context)
            val wait = loop.untilKick(System.nanoTime())
            if (wait == null && sounds) {
                delay(30)
                continue
            }
            // Ayar titreşimi öne alabilir: gerekirse bir sonraki vuruş beklenir.
            val until = ((wait ?: KickLoop.BEAT_MS) - latest.lagMs + live).let { if (it < 4) it + KickLoop.BEAT_MS else it }
            delay(until.toLong())
            latest.copy(power = 90).pulse(0.95f)?.let(viewModel.shaker::shake)
            flash = 1f
            delay(90)
            flash = 0f
            delay(120)
        }
    }
    Head(R.string.bass_timing, R.string.bass_timing_text)
    Canvas(Modifier.size(120.dp)) {
        drawCircle(Color.White, size.minDimension * (0.30f + 0.12f * flash), alpha = 0.25f + 0.6f * flash)
        drawCircle(Color.White, size.minDimension * 0.46f, alpha = 0.3f, style = Stroke(2.dp.toPx()), center = Offset(size.width / 2, size.height / 2))
    }
    if (!sounds) Text(stringResource(R.string.bass_no_sound), style = MaterialTheme.typography.bodyMedium)
    Text(stringResource(place.label), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    val label = stringResource(R.string.bass_timing)
    val colors = SliderDefaults.colors(activeTrackColor = Color.White.copy(alpha = 0.18f), inactiveTrackColor = Color.White.copy(alpha = 0.18f))
    val most = BassTuning.MOST_SHIFT.toFloat()
    val state = remember(place) { SliderState(shift.toFloat(), 0, -most..most) }
    // Düğmeyle değişince sürgü de yerine gider.
    LaunchedEffect(state, shift) { if (state.value.roundToInt() / 5 != shift / 5) state.value = shift.toFloat() }
    Slider(
        state = state,
        onValueChange = { state.value = it; shift = (it / 5).roundToInt() * 5 },
        onValueChangeFinished = { viewModel.set(tuning.shifted(place, shift)) },
        modifier = Modifier.semantics { contentDescription = label },
        thumb = { Box(Modifier.size(20.dp).background(Color.White, CircleShape)) },
        // Ortası sıfırdır: dolu bölüm değil, düz bir çizgi.
        track = { SliderDefaults.Track(it, Modifier.height(8.dp), colors = colors, drawStopIndicator = {}, thumbTrackGapSize = 0.dp) },
    )
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        TextButton({ shift = (shift - 10).coerceAtLeast(-BassTuning.MOST_SHIFT); viewModel.set(tuning.shifted(place, shift)) }) { Text(stringResource(R.string.bass_earlier), color = Color.White) }
        Text(stringResource(R.string.bass_ms, shift), style = MaterialTheme.typography.titleMedium)
        TextButton({ shift = (shift + 10).coerceAtMost(BassTuning.MOST_SHIFT); viewModel.set(tuning.shifted(place, shift)) }) { Text(stringResource(R.string.bass_later), color = Color.White) }
    }
    Go(R.string.bass_same) { viewModel.set(tuning.shifted(place, shift)); onNext() }
}

@Composable
private fun Power(viewModel: BassViewModel, tuning: BassTuning, onDone: () -> Unit) {
    Head(R.string.bass_power, R.string.bass_power_text)
    fun sample(value: BassTuning) { value.pulse(1f)?.let(viewModel.shaker::shake) }
    PercentSlider(stringResource(R.string.bass_strength), tuning.power, { value -> tuning.copy(power = value).let { viewModel.set(it); sample(it) } }, Modifier.fillMaxWidth())
    TasteRow(tuning) { viewModel.set(it) }
    Go(R.string.bass_done) { viewModel.set(tuning.copy(on = true, tuned = true)); onDone() }
}

@Composable
internal fun TasteRow(tuning: BassTuning, onChange: (BassTuning) -> Unit) = Row(Modifier.fillMaxWidth().selectableGroup(), Arrangement.spacedBy(6.dp)) {
    BassTaste.entries.forEach { taste -> Choice(stringResource(taste.label), taste == tuning.taste, Modifier.weight(1f)) { onChange(tuning.copy(taste = taste)) } }
}

private val BassTaste.label: Int
    get() = when (this) {
        BassTaste.STRONG -> R.string.bass_strong
        BassTaste.USUAL -> R.string.bass_usual
        BassTaste.ALL -> R.string.bass_every
    }

private val Outlet.label: Int
    get() = when (this) {
        Outlet.PHONE -> R.string.bass_phone
        Outlet.WIRED -> R.string.bass_wired
        Outlet.BLUETOOTH -> R.string.bass_bluetooth
    }
