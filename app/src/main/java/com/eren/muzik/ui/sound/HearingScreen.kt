package com.eren.muzik.ui.sound

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.combine
import java.time.format.DateTimeFormatter
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.material3.AlertDialog
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.player.DeviceSound
import android.app.Application
import android.content.Context
import android.media.AudioManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.eren.muzik.MuzikApp
import com.eren.muzik.R
import com.eren.muzik.player.HearingProfile
import com.eren.muzik.player.HearingRun
import com.eren.muzik.player.HearingTest
import com.eren.muzik.player.TestTone
import com.eren.muzik.ui.components.PercentSlider
import com.eren.muzik.ui.gesture.rememberHaptics
import com.eren.muzik.ui.player.Output
import com.eren.muzik.ui.player.OutputKind
import com.eren.muzik.ui.player.rememberOutput
import com.eren.muzik.ui.settings.PageColumn
import com.eren.muzik.ui.settings.SwitchItem
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.random.Random

class HearingViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as MuzikApp).container
    val profile: StateFlow<HearingProfile?> = container.settings.hearing.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val playing: StateFlow<Boolean> = container.playing

    /** Sonucu duran aygıtlar; şu anki dışında. */
    val others: StateFlow<List<DeviceSound>> = combine(container.settings.deviceBook, container.settings.deviceSounds) { book, on -> if (on) book.sounds.filter { it.hearing.tested && it.device.key != book.current } else emptyList() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init { container.deviceSounds.start() }

    /** [key] null: bütün aygıtlar. */
    fun clear(key: String?) {
        viewModelScope.launch { container.settings.clearHearing(key) }
    }

    fun clearCurrent() {
        viewModelScope.launch {
            val book = container.settings.deviceBook.first()
            if (book.current == null) container.settings.setHearing(HearingProfile()) else container.settings.clearHearing(book.current)
        }
    }

    fun set(value: HearingProfile) {
        viewModelScope.launch { container.settings.setHearing(value) }
    }

    fun quiet() {
        if (container.playing.value) container.playerConnection.togglePlay()
    }

    fun togglePlay() = container.playerConnection.togglePlay()
}

private enum class HearingStep { INTRO, TEST, RESULT }

/** Kulak testi: her kulağa yedi ses, duyulduğu anda dokunulur; sonuç müziğe uygulanır. */
@Composable
fun HearingScreen(onBack: () -> Unit, viewModel: HearingViewModel = viewModel()) {
    val profile = viewModel.profile.collectAsStateWithLifecycle().value
    var asked by remember { mutableStateOf<HearingStep?>(null) }
    var trouble by remember { mutableIntStateOf(0) }
    val step = asked ?: if (profile?.tested == true) HearingStep.RESULT else HearingStep.INTRO
    BackHandler(step == HearingStep.TEST) { asked = null }
    PageColumn(stringResource(R.string.hearing_title), { if (step == HearingStep.TEST) asked = null else onBack() }) {
        if (profile == null) return@PageColumn
        val output = rememberOutput(Unit)
        AnimatedContent(step, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "kulak testi") { now ->
            Column(Modifier.fillMaxWidth().padding(20.dp, 12.dp), Arrangement.spacedBy(18.dp), Alignment.CenterHorizontally) {
                when (now) {
                    HearingStep.INTRO -> {
                        HearingIntro(output, trouble) { viewModel.quiet(); trouble = 0; asked = HearingStep.TEST }
                        SavedResults(viewModel, null) { }
                    }
                    HearingStep.TEST -> HearingTake(output) { found ->
                        // Kulaklık çıktıysa ya da hiçbir şey duyulmadıysa sonuç yoktur.
                        if (found == null) trouble = R.string.hearing_unplugged
                        else if ((found.left + found.right).count { it != null } < 8) trouble = R.string.hearing_nothing
                        else viewModel.set(found)
                        asked = if (trouble == 0) HearingStep.RESULT else HearingStep.INTRO
                    }
                    HearingStep.RESULT -> HearingResult(viewModel, profile) { asked = HearingStep.INTRO }
                }
            }
        }
    }
}

private val Output.onEars get() = kind == OutputKind.HEADPHONES || kind == OutputKind.WIRED || kind == OutputKind.OTHER

@Composable
private fun HearingIntro(output: Output, trouble: Int, onStart: () -> Unit) {
    if (trouble != 0) Text(stringResource(trouble), Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.12f)).padding(16.dp), style = MaterialTheme.typography.bodyMedium)
    Head(R.string.hearing_intro, R.string.hearing_intro_text)
    listOf(R.drawable.ic_headphones to R.string.hearing_tip_wear, R.drawable.ic_moon to R.string.hearing_tip_quiet, R.drawable.ic_target to R.string.hearing_tip_tap).forEach { (icon, text) ->
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).background(Color.White.copy(alpha = 0.12f), CircleShape), Alignment.Center) { Icon(painterResource(icon), null, Modifier.size(22.dp), tint = Color.White) }
            Text(stringResource(text), style = MaterialTheme.typography.bodyLarge)
        }
    }
    Text(
        if (output.onEars) stringResource(R.string.hearing_ready, output.name ?: stringResource(R.string.hearing_headphones)) else stringResource(R.string.hearing_plug), Modifier.fillMaxWidth(),
        style = MaterialTheme.typography.titleMedium,
    )
    Go(R.string.hearing_start, output.onEars, onStart)
    Text(stringResource(R.string.hearing_not_medical), Modifier.fillMaxWidth(), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
}

/** Test sürerken: her duyulan seste büyük daireye dokunulur, duyulmayan sesin geçmesi beklenir. */
@Composable
private fun HearingTake(output: Output, onDone: (HearingProfile?) -> Unit) {
    val run = remember { HearingRun() }
    val tone = remember { TestTone() }
    val haptics = rememberHaptics()
    val audio = LocalContext.current.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    val view = LocalView.current
    val half = remember { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC) / 2 }
    var turn by remember { mutableIntStateOf(0) }
    var taps by remember { mutableIntStateOf(0) }
    var early by remember { mutableStateOf(false) }
    var tappedAt by remember { mutableLongStateOf(0L) }
    var works by remember { mutableStateOf(true) }
    // Ses yarıya alınır, bitince eski yerine döner; ekran sönmez.
    DisposableEffect(Unit) {
        val before = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, half, 0)
        view.keepScreenOn = true
        works = tone.start()
        onDispose {
            tone.release()
            view.keepScreenOn = false
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, before, 0)
        }
    }
    LaunchedEffect(output.onEars) {
        // Ad değişirken bir an boş görünebilir.
        if (!output.onEars) { delay(1_500); onDone(null) }
    }
    LaunchedEffect(Unit) {
        delay(1_500)
        // Bluetooth sesi geç ulaştırır; cevabın süresi ona göre kayar.
        val late = if (output.bluetooth) 250L else 60L
        /** Sessizlik; bu arada dokunulursa boşa basıştır. */
        suspend fun rest(ms: Long) {
            val before = taps
            delay(ms)
            if (taps > before) {
                run.falseTap()
                early = true
            }
        }
        while (!run.done) {
            // Arada bir hiç ses verilmez: ritme göre basan burada yakalanır.
            if (Random.nextInt(9) == 0) rest(PULSES * 2 * PULSE_MS)
            if (audio.getStreamVolume(AudioManager.STREAM_MUSIC) != half) audio.setStreamVolume(AudioManager.STREAM_MUSIC, half, 0)
            val before = taps
            val began = System.nanoTime()
            var heard = false
            // Üç kısa ses, 1,2 saniye; cevap ses bittikten 0,8 saniye sonrasına dek geçerli. Süreler saatten okunur.
            val end = late + PULSES * 2 * PULSE_MS + 800
            var at = 0L
            while (at < end && !heard) {
                val part = at / PULSE_MS
                if (part < PULSES * 2 && part % 2 == 0L) tone.play(run.hz, run.search.level, run.rightEar) else tone.hush()
                delay(POLL_MS)
                at = (System.nanoTime() - began) / 1_000_000
                heard = taps > before && (tappedAt - began) / 1_000_000 > late + QUICKEST_MS
            }
            tone.hush()
            if (heard) early = false
            run.answer(heard)
            turn = run.turn
            // Çift dokunuş yanlış sayılmasın.
            delay(450)
            rest(Random.nextLong(500, 1_600))
        }
        onDone(run.profile(output.name.orEmpty(), LocalDate.now().toEpochDay()))
    }
    val progress by animateFloatAsState(turn / run.total.toFloat(), tween(400), label = "ilerleme")
    LinearProgressIndicator({ progress }, Modifier.fillMaxWidth(), Color.White, Color.White.copy(alpha = 0.18f), drawStopIndicator = {})
    val right = turn >= run.total / 2
    Text(stringResource(if (right) R.string.hearing_right else R.string.hearing_left), style = MaterialTheme.typography.headlineSmall)
    TapCircle(right, taps) {
        tappedAt = System.nanoTime()
        taps++
        haptics.click()
    }
    Text(
        stringResource(if (!works) R.string.bass_no_sound else if (early) R.string.hearing_early else R.string.hearing_tap), Modifier.heightIn(min = 48.dp),
        style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
    )
    Text(stringResource(R.string.hearing_silence), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
}

/** Ses 200 ms açık, 200 ms kapalı, üç kez. */
private const val PULSES = 3
private const val PULSE_MS = 200L
private const val POLL_MS = 10L

/** Bundan hızlı tepki verilemez: önceki sessizliğe aittir. */
private const val QUICKEST_MS = 120L

/** Dokunulan büyük daire; dinlenen kulağın yanında dalgalar durur. Sesin çaldığı hiç belli edilmez. */
@Composable
private fun TapCircle(right: Boolean, taps: Int, onTap: () -> Unit) {
    val flash by animateFloatAsState(if (taps % 2 == 1) 1f else 0f, tween(220, easing = LinearEasing), label = "dokunuş")
    val color = if (right) RIGHT else LEFT
    Box(
        Modifier.size(270.dp).clip(CircleShape).clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClickLabel = stringResource(R.string.hearing_tap), onClick = onTap), Alignment.Center,
    ) {
        Canvas(Modifier.size(270.dp)) {
            for (i in 0..3) drawCircle(color, size.minDimension * (0.26f + i * 0.08f), alpha = (0.5f - i * 0.11f) * (0.55f + 0.45f * flash))
            val head = size.minDimension * 0.115f
            drawCircle(Color.White, head)
            for (one in listOf(-1, 1)) drawCircle(Color.White, head * 0.3f, center + Offset(one * head * 1.02f, 0f))
            val side = if (right) 1 else -1
            for (i in 0..2) {
                val r = head * (0.55f + i * 0.42f)
                val middle = center + Offset(side * head * 1.5f, 0f)
                drawArc(
                    Color.White, if (right) -42f else 138f, 84f, false, middle - Offset(r, r), Size(2 * r, 2 * r), alpha = 1f - i * 0.25f,
                    style = Stroke(4.dp.toPx(), cap = StrokeCap.Round),
                )
            }
        }
    }
}

private val LEFT = Color(0xFF5AB2FF)
private val RIGHT = Color(0xFFFF7A8A)

@Composable
private fun HearingResult(viewModel: HearingViewModel, profile: HearingProfile, onAgain: () -> Unit) {
    val (left, right) = remember(profile.left, profile.right) { HearingTest.losses(profile) }
    val playing by viewModel.playing.collectAsStateWithLifecycle()
    Head(hearingWord(left, right), R.string.hearing_result_text)
    if (!profile.steady) Text(stringResource(R.string.hearing_unsteady), Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.12f)).padding(16.dp), style = MaterialTheme.typography.bodyMedium)
    HearingChart(left, right)
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
        listOf(LEFT to R.string.hearing_left, RIGHT to R.string.hearing_right).forEach { (color, name) ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(12.dp).background(color, CircleShape))
                Text(stringResource(name), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
    Column(Modifier.clip(RoundedCornerShape(24.dp))) {
        SwitchItem(stringResource(R.string.hearing_apply), stringResource(R.string.hearing_apply_note), profile.on) { viewModel.set(profile.copy(on = it)) }
    }
    if (profile.on) PercentSlider(stringResource(R.string.hearing_amount), profile.amount, { viewModel.set(profile.copy(amount = it)) }, Modifier.padding(horizontal = 6.dp))
    Go(if (playing) R.string.pause else R.string.hearing_listen) { viewModel.togglePlay() }
    Text(
        listOfNotNull(profile.device.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.hearing_device, it) }, stringResource(R.string.hearing_method), stringResource(R.string.hearing_not_medical)).joinToString("\n\n"), Modifier.fillMaxWidth(),
        MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
    )
    Row {
        TextButton(onAgain) { Text(stringResource(R.string.hearing_again), color = Color.White) }
        TextButton({ viewModel.clearCurrent(); onAgain() }) { Text(stringResource(R.string.hearing_forget), color = Color.White) }
    }
    SavedResults(viewModel, profile, onAgain)
}

/** Hatırlanan aygıtların sonuçları: tek tek ya da hepsi birden silinir. [own] şu ankinin sonucu varsa "hepsi" onu da kapsar. */
@Composable
private fun SavedResults(viewModel: HearingViewModel, own: HearingProfile?, onAllGone: () -> Unit) {
    val others by viewModel.others.collectAsStateWithLifecycle()
    if (others.isEmpty()) return
    val haptics = rememberHaptics()
    val locale = LocalLocale.current.platformLocale
    var asking by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color.White.copy(alpha = 0.09f)).padding(18.dp, 14.dp, 8.dp, 8.dp), Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.hearing_saved), Modifier.padding(bottom = 4.dp), style = MaterialTheme.typography.titleMedium)
        others.forEach { one ->
            Row(Modifier.fillMaxWidth().heightIn(min = 54.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_headphones), null, Modifier.size(22.dp), MaterialTheme.colorScheme.onSurfaceVariant)
                val name = one.device.name.ifEmpty { stringResource(R.string.device_wired) }
                Column(Modifier.weight(1f)) {
                    Text(name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (one.hearing.day > 0) Text(
                        LocalDate.ofEpochDay(one.hearing.day).format(DateTimeFormatter.ofPattern("d MMMM yyyy", locale)), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
                    )
                }
                IconAction(R.drawable.ic_trash, stringResource(R.string.hearing_clear_one, name), { haptics.click(); viewModel.clear(one.device.key) }, size = 46.dp, iconSize = 20.dp)
            }
        }
        if (others.size > 1 || own != null) TextButton({ asking = true }) { Text(stringResource(R.string.hearing_clear_all), color = Color.White) }
    }
    if (asking) AlertDialog(
        onDismissRequest = { asking = false },
        title = { Text(stringResource(R.string.hearing_clear_all)) },
        text = { Text(stringResource(R.string.hearing_clear_ask)) },
        confirmButton = { TextButton({ asking = false; haptics.click(); viewModel.clear(null); onAllGone() }) { Text(stringResource(R.string.hearing_clear_yes)) } },
        dismissButton = { TextButton({ asking = false }) { Text(stringResource(R.string.dismiss)) } },
    )
}

/** Sonucun tek cümlesi: önce kulak farkı, sonra tiz ve pes. */
private fun hearingWord(left: List<Double?>, right: List<Double?>): Int {
    fun late(all: List<Double?>, bands: IntRange) = all.slice(bands).map { it ?: HearingTest.UNHEARD_DB }.average()
    val whole = 0..6
    val apart = late(left, whole) - late(right, whole)
    val high = (late(left, 4..6) + late(right, 4..6)) / 2
    val low = (late(left, 0..1) + late(right, 0..1)) / 2
    return when {
        apart > 8 -> R.string.hearing_word_right
        apart < -8 -> R.string.hearing_word_left
        high > 10 -> R.string.hearing_word_high
        low > 12 -> R.string.hearing_word_low
        else -> R.string.hearing_word_even
    }
}

/** Yukarısı erken, aşağısı geç duyulan; kesik çizgi sıradan kulak. */
@Composable
private fun HearingChart(left: List<Double?>, right: List<Double?>) = Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Color.White.copy(alpha = 0.09f)).padding(18.dp, 16.dp), Arrangement.spacedBy(10.dp)) {
    Canvas(Modifier.fillMaxWidth().height(190.dp)) {
        fun y(late: Double) = size.height * (0.22f + (late.coerceIn(-10.0, 45.0) / 58.0).toFloat())
        fun x(i: Int) = size.width * (0.04f + 0.92f * i / (left.size - 1))
        for (i in left.indices) drawLine(Color.White.copy(alpha = 0.08f), Offset(x(i), 0f), Offset(x(i), size.height), 1.dp.toPx())
        drawLine(Color.White.copy(alpha = 0.5f), Offset(0f, y(0.0)), Offset(size.width, y(0.0)), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx())))
        for ((all, color) in listOf(left to LEFT, right to RIGHT)) {
            val path = Path()
            all.forEachIndexed { i, late ->
                val at = Offset(x(i), y(late ?: HearingTest.UNHEARD_DB))
                if (i == 0) path.moveTo(at.x, at.y) else {
                    val from = Offset(x(i - 1), y(all[i - 1] ?: HearingTest.UNHEARD_DB))
                    val middle = (from.x + at.x) / 2
                    path.cubicTo(middle, from.y, middle, at.y, at.x, at.y)
                }
            }
            drawPath(path, color, style = Stroke(3.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            // Duyulmayan ses içi boş durur.
            all.forEachIndexed { i, late -> if (late != null) drawCircle(color, 5.dp.toPx(), Offset(x(i), y(late))) else drawCircle(color, 5.dp.toPx(), Offset(x(i), y(HearingTest.UNHEARD_DB)), style = Stroke(2.dp.toPx())) }
        }
    }
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        listOf(R.string.hearing_low, R.string.hearing_mid, R.string.hearing_high).forEach { Text(stringResource(it), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium) }
    }
}
