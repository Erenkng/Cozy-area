package com.eren.muzik.ui.dj

import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.eren.muzik.MuzikApp
import com.eren.muzik.R
import com.eren.muzik.dj.DjMemory
import com.eren.muzik.dj.DjProblem
import com.eren.muzik.dj.DjState
import com.eren.muzik.dj.DjTaste
import com.eren.muzik.player.NowPlaying
import com.eren.muzik.ui.components.PlayButton
import com.eren.muzik.ui.components.pressScale
import com.eren.muzik.ui.gesture.rememberHaptics
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.player.BeatFlow
import com.eren.muzik.ui.player.rememberBeatFlow
import com.eren.muzik.ui.settings.PageColumn
import com.eren.muzik.ui.settings.SwitchItem
import com.eren.muzik.ui.theme.BrandInk
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class DjViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as MuzikApp).container
    private val dj = container.dj
    val state: StateFlow<DjState> = dj.state
    val talking: StateFlow<Boolean> = dj.talking
    val word: StateFlow<Int> = container.djVoice.word
    val beat = container.beatMeter
    val active: StateFlow<Boolean> = dj.active.shared(false)
    val now: StateFlow<NowPlaying> = container.playerConnection.nowPlaying.shared(NowPlaying())
    val voice: StateFlow<Boolean> = container.settings.djVoice.shared(true)
    val taste: StateFlow<DjTaste> = container.settings.djTaste.shared(DjTaste.BALANCED)
    val rest: StateFlow<Int> = container.settings.djRest.shared(3)

    /** Telefonda Türkçe ses var mı? Bakılana dek var sayılır. */
    val canTalk: StateFlow<Boolean> = flow { emit(container.djVoice.ready()) }.shared(true)

    fun start() = run { dj.start() }
    fun change() = run { dj.change() }
    fun less() = run { dj.less() }
    fun ask(text: String) = run { dj.ask(text) }
    fun toggle() = container.playerConnection.togglePlay()
    fun setVoice(on: Boolean) = run { container.settings.setDjVoice(on) }
    fun setTaste(taste: DjTaste) = run { container.settings.setDjTaste(taste) }
    fun setRest(days: Int) = run { container.settings.setDjRest(days) }
    fun forget() = run { container.settings.setDjMemory(DjMemory()) }

    private fun run(action: suspend () -> Unit) {
        viewModelScope.launch { action() }
    }

    private fun <T> Flow<T>.shared(first: T) = stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), first)
}

/** DJ: ne çaldığı ve neden, havayı değiştirme, istek ve ayarları. */
@Composable
fun DjScreen(onBack: () -> Unit, viewModel: DjViewModel = viewModel()) = PageColumn(stringResource(R.string.dj), onBack) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val active by viewModel.active.collectAsStateWithLifecycle()
    val talking by viewModel.talking.collectAsStateWithLifecycle()
    val now by viewModel.now.collectAsStateWithLifecycle()
    val word by viewModel.word.collectAsStateWithLifecycle()
    val haptics = rememberHaptics()
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(20.dp)) {
        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
            DjOrb(now.song?.coverKey, now.song?.coverColor, active && now.isPlaying, talking, state.working, word, state.line, rememberBeatFlow(viewModel.beat, BEAT, now.isPlaying && active), 280.dp)
            AnimatedContent(
                Triple(active, state.title, state.line), transitionSpec = { fadeIn(Motion.colorFlow()) togetherWith fadeOut(Motion.colorFlow()) }, label = "söz",
                // Konuşma sesle duyuluyorsa ekran okuyucu üstüne konuşmasın; sessizken okusun.
                modifier = Modifier.semantics { if (!talking) liveRegion = LiveRegionMode.Polite },
            ) { (playing, title, line) ->
                Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
                    if (playing && title != null) Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                    Text((if (playing) line else null) ?: stringResource(R.string.dj_intro), style = MaterialTheme.typography.bodyLarge, color = quiet, textAlign = TextAlign.Center)
                }
            }
        }
        state.problem?.let { problem ->
            Text(
                stringResource(
                    when (problem) {
                        DjProblem.EMPTY -> R.string.dj_empty
                        DjProblem.NOT_FOUND -> R.string.dj_not_found
                        DjProblem.OFFLINE -> R.string.dj_offline
                    },
                ),
                color = MaterialTheme.colorScheme.error,
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                { haptics.click(); if (active) viewModel.change() else viewModel.start() }, Modifier.fillMaxWidth().height(60.dp), !state.working, CircleShape, ButtonDefaults.buttonColors(Color.White, BrandInk),
            ) { Text(stringResource(if (state.working) R.string.dj_working else if (active) R.string.dj_change else R.string.dj_start), style = MaterialTheme.typography.titleMedium) }
            if (active) TextButton({ haptics.click(); viewModel.less() }, Modifier.fillMaxWidth().height(48.dp), !state.working) { Text(stringResource(R.string.dj_less), color = Color.White) }
        }
        Wish(!state.working) { haptics.click(); viewModel.ask(it) }
        val taste by viewModel.taste.collectAsStateWithLifecycle()
        Choices(stringResource(R.string.dj_taste), DjTaste.entries, taste, { stringResource(it.label) }) { haptics.click(); viewModel.setTaste(it) }
        val rest by viewModel.rest.collectAsStateWithLifecycle()
        Choices(stringResource(R.string.dj_rest), RESTS, rest, { pluralStringResource(R.plurals.dj_days, it, it) }) { haptics.click(); viewModel.setRest(it) }
        val voice by viewModel.voice.collectAsStateWithLifecycle()
        val canTalk by viewModel.canTalk.collectAsStateWithLifecycle()
        Column(Modifier.clip(RoundedCornerShape(24.dp))) { SwitchItem(stringResource(R.string.dj_voice), stringResource(R.string.dj_voice_note), voice, viewModel::setVoice) }
        if (voice && !canTalk) Column {
            val context = LocalContext.current
            Text(stringResource(R.string.dj_voice_missing), style = MaterialTheme.typography.bodySmall, color = quiet)
            TextButton({
                try {
                    context.startActivity(Intent("com.android.settings.TTS_SETTINGS"))
                } catch (_: ActivityNotFoundException) {
                    context.startActivity(Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }
            }) { Text(stringResource(R.string.dj_voice_settings)) }
        }
        var forgotten by remember { mutableStateOf(false) }
        if (forgotten) Text(stringResource(R.string.dj_forgotten), style = MaterialTheme.typography.bodySmall, color = quiet)
        else TextButton({ viewModel.forget(); forgotten = true }) { Text(stringResource(R.string.dj_forget)) }
    }
}

private const val BEAT = 60
private val RESTS = listOf(1, 3, 7, 14)

private val DjTaste.label: Int
    get() = when (this) {
        DjTaste.FAMILIAR -> R.string.dj_taste_familiar
        DjTaste.BALANCED -> R.string.dj_taste_balanced
        DjTaste.NEW -> R.string.dj_taste_new
    }

@Composable
private fun Wish(enabled: Boolean, onAsk: (String) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    var text by rememberSaveable { mutableStateOf("") }
    val focus = LocalFocusManager.current
    fun send(wish: String) {
        if (wish.isBlank() || !enabled) return
        focus.clearFocus()
        onAsk(wish)
        text = ""
    }
    OutlinedTextField(
        text, { text = it.take(80) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.dj_ask)) }, placeholder = { Text(stringResource(R.string.dj_ask_hint)) }, singleLine = true,
        shape = RoundedCornerShape(24.dp), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send), keyboardActions = KeyboardActions { send(text) },
        trailingIcon = if (text.isBlank()) null else ({ TextButton({ send(text) }, Modifier.padding(end = 6.dp)) { Text(stringResource(R.string.dj_ask_send)) } }),
    )
    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
        listOf(R.string.dj_wish_new, R.string.dj_wish_old, R.string.dj_wish_liked, R.string.dj_wish_90).forEach { wish ->
            val said = stringResource(wish)
            Box(Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.10f)).clickable(enabled, role = Role.Button) { send(said) }.heightIn(min = 48.dp).padding(horizontal = 18.dp), Alignment.Center) {
                Text(said, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun <T> Choices(title: String, options: List<T>, chosen: T, name: @Composable (T) -> String, onChoose: (T) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Text(title, style = MaterialTheme.typography.titleMedium)
    Row(Modifier.fillMaxWidth().selectableGroup(), Arrangement.spacedBy(6.dp)) {
        options.forEach { option ->
            val on = option == chosen
            Box(
                Modifier.weight(1f).clip(CircleShape).background(if (on) Color.White else Color.White.copy(alpha = 0.10f)).selectable(on, role = Role.RadioButton) { onChoose(option) }.heightIn(min = 48.dp),
                Alignment.Center,
            ) { Text(name(option), style = MaterialTheme.typography.labelLarge, color = if (on) BrandInk else Color.White, maxLines = 1) }
        }
    }
}

/** Ana ekrandaki kart: dokununca DJ açılır, düğmesi hemen çaldırır. */
@Composable
fun DjCard(onOpen: () -> Unit, viewModel: DjViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val active by viewModel.active.collectAsStateWithLifecycle()
    val talking by viewModel.talking.collectAsStateWithLifecycle()
    val now by viewModel.now.collectAsStateWithLifecycle()
    val word by viewModel.word.collectAsStateWithLifecycle()
    val source = remember { MutableInteractionSource() }
    Row(
        Modifier.padding(16.dp, 12.dp, 16.dp, 0.dp).fillMaxWidth().pressScale(source, 0.98f).clip(RoundedCornerShape(28.dp)).background(Color.White.copy(alpha = 0.06f))
            .clickable(source, null, role = Role.Button, onClick = onOpen).padding(8.dp, 8.dp, 12.dp, 8.dp),
        Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
    ) {
        DjOrb(now.song?.coverKey, now.song?.coverColor, active && now.isPlaying, talking, state.working, word, state.line, remember { BeatFlow() }, 76.dp)
        Column(Modifier.weight(1f)) {
            Text(listOfNotNull(stringResource(R.string.dj), state.title.takeIf { active }).joinToString(" · "), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                (if (active) state.line else null) ?: stringResource(if (state.problem == DjProblem.EMPTY) R.string.dj_empty else R.string.dj_card),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        PlayButton(active && now.isPlaying, Color.White, BrandInk, 52.dp, { if (active) viewModel.toggle() else viewModel.start() }, connecting = state.working)
    }
}
