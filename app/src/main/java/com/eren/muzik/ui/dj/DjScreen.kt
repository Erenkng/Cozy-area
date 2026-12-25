package com.eren.muzik.ui.dj

import com.eren.muzik.ui.theme.ReadableColor
import androidx.compose.animation.animateColorAsState
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.requiredSize
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.ExperimentalCoroutinesApi
import com.eren.muzik.ui.components.SongSheet
import com.eren.muzik.ui.components.LocalBottomSpace
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.data.PlayableSong
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawBehind
import androidx.compose.material3.Icon
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.border
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.core.animateDpAsState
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
import com.eren.muzik.ui.settings.SwitchItem
import com.eren.muzik.ui.theme.BrandInk
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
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

    /** Çalan bölümün şarkıları, çalınacakları sırayla. */
    val songs: StateFlow<List<PlayableSong>> = state.map { it.songs }.distinctUntilChanged().mapLatest { ids -> container.libraryRepo.playable(ids).associateBy { it.id }.let { known -> ids.mapNotNull(known::get) } }.shared(emptyList())

    fun play(songId: Long) {
        container.playerConnection.queueState.value.items.findLast { it.songId == songId }?.let { container.playerConnection.jumpTo(it.id) }
    }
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

/**
 * DJ'in sahnesi: ekranın tamamı onundur. Ortada kendisi, altında ne çaldığı ve neden, bölümün şarkıları ve başparmağın
 * altında üç büyük düğme. İstek ve ayarlar kendi panellerinde açılır, sahneyi kalabalıklaştırmaz.
 */
@Composable
fun DjScreen(onBack: () -> Unit, viewModel: DjViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val active by viewModel.active.collectAsStateWithLifecycle()
    val talking by viewModel.talking.collectAsStateWithLifecycle()
    val now by viewModel.now.collectAsStateWithLifecycle()
    val word by viewModel.word.collectAsStateWithLifecycle()
    val songs by viewModel.songs.collectAsStateWithLifecycle()
    val haptics = rememberHaptics()
    var asking by rememberSaveable { mutableStateOf(false) }
    var settings by rememberSaveable { mutableStateOf(false) }
    val beat = rememberBeatFlow(viewModel.beat, BEAT, now.isPlaying && active)
    val night = MaterialTheme.colorScheme.background
    val ground by animateColorAsState(now.song?.coverColor?.let { Color(ReadableColor.ambient(it)) } ?: MaterialTheme.colorScheme.surfaceContainerHigh, Motion.colorFlow(), label = "zemin")
    BoxWithConstraints(
        // Misketin koyu camı belli olsun diye zemin kapağın renginde ama sakin.
        Modifier.fillMaxSize().drawBehind { drawRect(Brush.verticalGradient(0f to ground, 0.62f to night, 1f to night)) }.statusBarsPadding().padding(bottom = LocalBottomSpace.current),
    ) {
        // Kısa ekranda küre küçülür, yine sığmazsa sayfa kayar.
        val orb = ((maxHeight - (if (active) 468.dp else 388.dp)) / HALO).coerceIn(170.dp, minOf(maxWidth * 0.94f, 430.dp))
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight), Arrangement.SpaceBetween, Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().padding(6.dp, 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconAction(R.drawable.ic_back, stringResource(R.string.back), onBack)
                Text(stringResource(R.string.dj), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                IconAction(R.drawable.ic_settings, stringResource(R.string.dj_settings), { settings = true })
            }
            // Dıştaki soluk ışık, başlığın ve adın arkasına taşar.
            Box(Modifier.fillMaxWidth().height(orb * HALO), Alignment.Center) { Box(Modifier.requiredSize(orb)) { DjOrb(now.song?.coverColor, active && now.isPlaying, talking, state.working, word, state.line, beat, orb) } }
            AnimatedContent(
                Triple(active, state.title, state.line), transitionSpec = { (fadeIn(Motion.colorFlow()) + slideInVertically(Motion.slowSpatial()) { it / 3 }) togetherWith fadeOut(Motion.fade()) }, label = "söz",
                // Konuşma sesle duyuluyorsa ekran okuyucu üstüne konuşmasın; sessizken okusun.
                modifier = Modifier.padding(horizontal = 24.dp).semantics { if (!talking) liveRegion = LiveRegionMode.Polite },
            ) { (playing, title, line) ->
                Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
                    Text((if (playing) title else null) ?: stringResource(R.string.dj_hello), style = MaterialTheme.typography.headlineLarge.copy(fontSize = 28.sp, lineHeight = 34.sp), textAlign = TextAlign.Center)
                    SpokenLine((if (playing) line else null) ?: stringResource(R.string.dj_intro), word, playing && talking, MaterialTheme.typography.bodyLarge)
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
                    Modifier.padding(24.dp, 8.dp, 24.dp, 0.dp), color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center,
                )
            }
            if (active) Row(Modifier.padding(16.dp, 14.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                songs.forEach { song -> SetCover(song, song.id == now.song?.id) { haptics.click(); viewModel.play(song.id) } }
            }
            Column(Modifier.fillMaxWidth().padding(16.dp, 6.dp, 16.dp, 16.dp), Arrangement.spacedBy(16.dp)) {
                if (active) Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
                    StageButton(R.drawable.ic_remove, R.string.dj_less, !state.working) { haptics.click(); viewModel.less() }
                    PlayButton(now.isPlaying, Color.White, BrandInk, 88.dp, { haptics.click(); viewModel.toggle() }, connecting = state.working)
                    StageButton(R.drawable.ic_refresh, R.string.dj_change, !state.working) { haptics.click(); viewModel.change() }
                } else Button(
                    { haptics.click(); viewModel.start() }, Modifier.fillMaxWidth().heightIn(min = 68.dp), !state.working, CircleShape, ButtonDefaults.buttonColors(Color.White, BrandInk, Color.White.copy(alpha = 0.5f), BrandInk),
                ) { Text(stringResource(if (state.working) R.string.dj_working else R.string.dj_start), style = MaterialTheme.typography.titleLarge) }
                Row(
                    Modifier.fillMaxWidth().clip(CircleShape).background(Color.White.copy(alpha = 0.12f)).clickable(!state.working, role = Role.Button) { asking = true }.heightIn(min = 58.dp).padding(horizontal = 22.dp),
                    Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
                ) {
                    Icon(painterResource(R.drawable.ic_search), null, Modifier.size(22.dp), tint = Color.White)
                    Text(stringResource(R.string.dj_ask), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.dj_ask_hint), Modifier.weight(1f), Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
    if (asking) SongSheet({ asking = false }) {
        Column(Modifier.navigationBarsPadding().padding(16.dp, 0.dp, 16.dp, 20.dp)) { Wish(!state.working) { haptics.click(); asking = false; viewModel.ask(it) } }
    }
    if (settings) SongSheet({ settings = false }) { DjSettings(viewModel) }
}

/** Bölümün şarkısı: çalan büyür ve çevresi parlar. */
@Composable
private fun SetCover(song: PlayableSong, playing: Boolean, onClick: () -> Unit) {
    val size by animateDpAsState(if (playing) 72.dp else 54.dp, Motion.defaultSpatial(), label = "çalan")
    val corner by animateDpAsState(if (playing) 24.dp else 16.dp, Motion.defaultSpatial(), label = "köşe")
    Box(Modifier.size(72.dp), Alignment.Center) {
        Cover(
            song.coverKey, song.coverColor,
            Modifier.size(size).then(if (playing) Modifier.border(3.dp, Color.White, RoundedCornerShape(corner)) else Modifier).clip(RoundedCornerShape(corner))
                .clickable(onClickLabel = stringResource(R.string.play), role = Role.Button, onClick = onClick).semantics { contentDescription = song.title; selected = playing },
            shape = RoundedCornerShape(corner),
        )
    }
}

@Composable
private fun StageButton(icon: Int, label: Int, enabled: Boolean, onClick: () -> Unit) = Column(Modifier.width(112.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
    val text = stringResource(label)
    val source = remember { MutableInteractionSource() }
    Box(
        Modifier.pressScale(source, 0.92f).size(64.dp).clip(RoundedCornerShape(24.dp)).background(Color.White.copy(alpha = 0.14f)).clickable(source, null, enabled, role = Role.Button, onClick = onClick).semantics { contentDescription = text },
        Alignment.Center,
    ) { Icon(painterResource(icon), null, Modifier.size(28.dp), tint = Color.White.copy(alpha = if (enabled) 1f else 0.4f)) }
    Text(text, Modifier.clearAndSetSemantics { }, Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, maxLines = 1)
}

@Composable
private fun DjSettings(viewModel: DjViewModel) = Column(Modifier.navigationBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp, 0.dp, 16.dp, 20.dp), Arrangement.spacedBy(20.dp)) {
    val haptics = rememberHaptics()
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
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

private const val BEAT = 60

/** Kürenin yerleşimde kapladığı pay. */
private const val HALO = 0.86f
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

/** Ana ekrandaki kart: dokununca sahnesi açılır, düğmesi hemen çaldırır. */
@Composable
fun DjCard(onOpen: () -> Unit, viewModel: DjViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val active by viewModel.active.collectAsStateWithLifecycle()
    val talking by viewModel.talking.collectAsStateWithLifecycle()
    val now by viewModel.now.collectAsStateWithLifecycle()
    val word by viewModel.word.collectAsStateWithLifecycle()
    val source = remember { MutableInteractionSource() }
    Row(
        Modifier.padding(16.dp, 12.dp, 16.dp, 0.dp).fillMaxWidth().pressScale(source, 0.98f).clip(RoundedCornerShape(32.dp)).background(Color.White.copy(alpha = 0.08f))
            .clickable(source, null, role = Role.Button, onClick = onOpen).padding(4.dp, 4.dp, 14.dp, 4.dp),
        Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
    ) {
        DjOrb(now.song?.coverColor, active && now.isPlaying, talking, state.working, word, state.line, remember { BeatFlow() }, 104.dp)
        Column(Modifier.weight(1f)) {
            Text(state.title.takeIf { active } ?: stringResource(R.string.dj), style = MaterialTheme.typography.titleLarge, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                (if (active) state.line else null) ?: stringResource(if (state.problem == DjProblem.EMPTY) R.string.dj_empty else R.string.dj_card),
                style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.86f), maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        PlayButton(active && now.isPlaying, Color.White, BrandInk, 56.dp, { if (active) viewModel.toggle() else viewModel.start() }, connecting = state.working)
    }
}
