package com.eren.muzik.ui.dj

import com.eren.muzik.ui.components.WorkLine
import com.eren.muzik.ui.theme.plate
import com.eren.muzik.ui.theme.OnSolid
import com.eren.muzik.ui.theme.Solid
import com.eren.muzik.ui.theme.Ink
import com.eren.muzik.ui.tablet.TabletShape
import com.eren.muzik.ui.tablet.LocalTabletShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.FlowRow
import kotlinx.coroutines.flow.first
import androidx.compose.foundation.layout.height
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Slider
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.foundation.selection.toggleable
import com.eren.muzik.dj.DjMood
import com.eren.muzik.dj.DjBlend
import androidx.compose.animation.AnimatedVisibility
import com.eren.muzik.ui.components.snowyCard
import com.eren.muzik.ui.settings.SettingsFind
import kotlinx.coroutines.delay
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.key
import androidx.compose.runtime.LaunchedEffect
import com.eren.muzik.ui.components.snowy
import com.eren.muzik.ui.components.LocalSnow
import com.eren.muzik.ui.components.PercentSlider
import com.eren.muzik.dj.VoiceState
import com.eren.muzik.dj.VoicePack
import com.eren.muzik.ui.components.spins
import com.eren.muzik.ui.components.raised
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.unit.sp
import com.eren.muzik.ui.player.LocalMixing
import com.eren.muzik.ui.player.MixingPill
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
import com.eren.muzik.ui.mix.label
import com.eren.muzik.mix.MixStage
import com.eren.muzik.mix.DjMixing
import com.eren.muzik.mix.MixPlot
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.channelFlow
import com.eren.muzik.story.SongStory
import com.eren.muzik.dj.Hearing
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.DisposableEffect
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.activity.compose.rememberLauncherForActivityResult
import android.Manifest
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.runtime.produceState
import androidx.compose.foundation.Canvas
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.MutableStateFlow
import com.eren.muzik.data.SongListItem
import com.eren.muzik.dj.DjOrder
import com.eren.muzik.dj.DjSet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.combine
import com.eren.muzik.ui.settings.Item
import com.eren.muzik.dj.DjGuess
import com.eren.muzik.dj.DjPortrait
import com.eren.muzik.dj.DjWhy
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

    val blend: StateFlow<DjBlend> = container.settings.djBlend.shared(DjBlend())

    /** "Bu duyguyla çal": DJ kapalıysa başlar. */
    fun feel(blend: DjBlend) = run {
        dj.feel(blend)
        if (blend.parts.isNotEmpty() && !dj.active.first()) dj.start()
    }

    fun start() = run { dj.start() }
    /** Çalan şarkının hikâyesi; bilinmiyorsa bakılır, bulununca belirir. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val story: StateFlow<SongStory?> = combine(now.map { it.song }.distinctUntilChanged { a, b -> a?.id == b?.id }, container.settings.story) { song, on -> song.takeIf { on } }
        .flatMapLatest { song ->
            if (song == null) flowOf(null) else channelFlow<SongStory?> {
                launch { container.songStories.look(song.id, song.title, song.artist) }
                container.songStories.story(song.id).collect { send(it) }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val stories: StateFlow<Boolean> = container.settings.story.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)
    fun setStories(on: Boolean) { viewModelScope.launch { container.settings.setStory(on) } }

    val hearing: StateFlow<Hearing> = container.djEars.state
    val mayHear get() = container.djEars.allowed

    /** Dinlerken müzik susar; duyulan istek yazılmış gibi işlenir. */
    fun listen(onHeard: (String) -> Unit) {
        val playing = container.playing.value
        if (playing) container.playerConnection.togglePlay()
        container.djEars.listen { said -> onHeard(said) }
        viewModelScope.launch {
            container.djEars.state.first { it is Hearing.Idle || it is Hearing.Failed }
            if (playing && !container.playing.value) container.playerConnection.togglePlay()
        }
    }

    fun stopListening() = container.djEars.stop()
    override fun onCleared() = container.djEars.stop()
    val pro: StateFlow<Boolean> = container.settings.djPro.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)
    val mixing: StateFlow<DjMixing> = container.settings.djMixing.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DjMixing())
    fun setMixing(value: DjMixing) { viewModelScope.launch { container.settings.setDjMixing(value) } }

    /** Sıradaki geçişin az öncesine sarar ki beklemeden duyulsun. */
    fun hearMix() {
        val at = container.mixStatus.value.takeIf { it.stage == MixStage.READY }?.atMs ?: return
        if (at - HEAR_MS > container.playerConnection.positionMs) container.playerConnection.seekTo(at - HEAR_MS)
    }
    fun setPro(on: Boolean) { viewModelScope.launch { container.settings.setDjPro(on) } }

    /** Hazırlanan geçiş: DJ sahnede ne yapacağını söyler. */
    val plot: StateFlow<MixPlot?> = container.mixStatus.map { status -> status.plot.takeIf { status.stage == MixStage.READY } }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val mash: StateFlow<Boolean> = container.settings.mash.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)
    fun setMash(on: Boolean) { viewModelScope.launch { container.settings.setMash(on) } }
    fun build(set: DjSet) = run { dj.build(set) }
    fun rule(order: DjOrder) = run { dj.rule(order) }

    /** Oturumun kuralları, tek tek kaldırılabilsin diye adlarıyla. */
    fun parts(order: DjOrder) = container.djLines.parts(order)
    val stepsWork get() = container.stepMeter.works
    val stepsAllowed get() = container.stepMeter.allowed
    val pace: StateFlow<Int?> = container.stepMeter.pace
    fun position(): Long = container.playerConnection.positionMs
    fun find(text: String): Flow<List<SongListItem>> = if (text.isBlank()) flowOf(emptyList()) else container.libraryRepo.songs(text).map { it.take(5) }

    /** Dinlenen seti geçişleriyle listeye çevirir; listenin adını verir. */
    val saved = MutableStateFlow<String?>(null)
    fun saveSet(name: String) = run {
        val songs = dj.setlist()
        if (songs.size < 2) return@run
        val id = container.collectionRepo.create(name)
        container.collectionRepo.add(id, songs)
        // Duyulan geçişler listeyle saklanır.
        container.collectionRepo.setMix(id, true)
        songs.zipWithNext { a, b -> container.mixDirector.made(a, b)?.let { container.collectionRepo.setMixChoice(id, a, b, it) } }
        saved.value = name
    }
    fun change() = run { dj.change() }
    fun less() = run { dj.less() }
    fun ask(text: String) = run { dj.ask(text) }

    /** Çalan bölümün şarkıları, çalınacakları sırayla. */
    val songs: StateFlow<List<PlayableSong>> = state.map { it.songs }.distinctUntilChanged().mapLatest { ids -> container.libraryRepo.playable(ids).associateBy { it.id }.let { known -> ids.mapNotNull(known::get) } }.shared(emptyList())

    /** Çalan şarkının seçilme nedenleri; DJ'in seçtiği değilse null. */
    val why: StateFlow<List<DjWhy>?> = combine(state, now.map { it.song?.id }.distinctUntilChanged()) { state, id -> id?.takeIf { it in state.songs } }.distinctUntilChanged().mapLatest { id -> id?.let { withContext(Dispatchers.Default) { dj.why(it) } } }.shared(null)

    suspend fun portrait(): DjPortrait = dj.portrait()

    fun play(songId: Long) {
        container.playerConnection.queueState.value.items.findLast { it.songId == songId }?.let { container.playerConnection.jumpTo(it.id) }
    }
    fun toggle() = container.playerConnection.togglePlay()
    val volume: StateFlow<Int> = container.settings.djVolume.shared(100)
    val pack: StateFlow<VoiceState> = container.voicePack.state
    fun setVolume(percent: Int) = run { container.settings.setDjVolume(percent) }

    /** [asked]: kullanıcı istedi; ölçülü bağlantıda da iner. */
    fun fetchVoice(asked: Boolean) = if (asked) container.voicePack.fetch() else container.fetchVoice()
    fun removeVoice() = container.voicePack.remove()
    fun sample(line: String) = run { container.djVoice.say(line) }
    fun setVoice(on: Boolean) = run { container.settings.setDjVoice(on) }
    fun setTaste(taste: DjTaste) = run { container.settings.setDjTaste(taste) }
    fun setRest(days: Int) = run { container.settings.setDjRest(days) }
    fun forget() = run { container.settings.setDjMemory(DjMemory()); container.settings.setDjGuess(DjGuess()) }

    private fun run(action: suspend () -> Unit) {
        viewModelScope.launch { action() }
    }

    private fun <T> Flow<T>.shared(first: T) = stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), first)
}

/**
 * DJ'in sahnesi: ekranın üstü kapağın ışığıdır, üstünde DJ'in sözü büyük yazıyla durur. Altta bölümün şarkıları ve
 * başparmağın altında üç büyük düğme. İstek ve ayarlar kendi panellerinde açılır, sahneyi kalabalıklaştırmaz.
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
    val mixing = LocalMixing.current
    val shape = LocalTabletShape.current
    // Ayarlardaki aramadan gelindiyse paneli açık gelir.
    var settings by rememberSaveable { mutableStateOf(SettingsFind.wanted != null) }
    LaunchedEffect(Unit) { SettingsFind.wanted = null }
    LaunchedEffect(Unit) { viewModel.fetchVoice(asked = false) }
    val beat = rememberBeatFlow(viewModel.beat, BEAT, now.isPlaying && active)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        DjHorizon(now.song?.coverKey, now.song?.coverColor, active && now.isPlaying, talking, state.working, word, state.line, beat, Modifier.matchParentSize())
        val tall = maxHeight
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = tall).statusBarsPadding().padding(bottom = LocalBottomSpace.current), Arrangement.SpaceBetween, Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().padding(6.dp, 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconAction(R.drawable.ic_back, stringResource(R.string.back), onBack, tint = Ink)
                Text(stringResource(R.string.dj), Modifier.weight(1f), Ink, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                IconAction(R.drawable.ic_settings, stringResource(R.string.dj_settings), { settings = true }, tint = Ink)
            }
            Box {
            AnimatedContent(
                Triple(active, state.title, state.line), transitionSpec = { (fadeIn(Motion.colorFlow()) + slideInVertically(Motion.slowSpatial()) { it / 4 }) togetherWith fadeOut(Motion.fade()) }, label = "söz",
                // Konuşma sesle duyuluyorsa ekran okuyucu üstüne konuşmasın; sessizken okusun.
                modifier = Modifier.padding(24.dp, if (shape == null) 20.dp else 12.dp).semantics { if (!talking) liveRegion = LiveRegionMode.Polite },
            ) { (playing, title, line) ->
                Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                    if (playing && title != null) Text(title, color = Ink.copy(alpha = 0.85f), style = MaterialTheme.typography.titleMedium, maxLines = if (shape == null) 2 else 1, overflow = TextOverflow.Ellipsis)
                    val big = (if (playing) line ?: title else null) ?: stringResource(R.string.dj_hello)
                    SpokenLine(big, word, playing && talking, stageStyle(big))
                    if (!playing) Text(stringResource(R.string.dj_intro), color = Ink.copy(alpha = 0.85f), style = MaterialTheme.typography.bodyLarge)
                }
            }
            }
            state.problem?.let { problem ->
                Text(
                    stringResource(problem.text),
                    Modifier.padding(24.dp, 8.dp, 24.dp, 0.dp), color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center,
                )
            }
            if (active) Box(contentAlignment = Alignment.TopCenter) {
                Row(Modifier.padding(12.dp, if (shape == null) 14.dp else 8.dp), Arrangement.spacedBy(if (shape == null) 10.dp else 6.dp), Alignment.CenterVertically) {
                    songs.forEachIndexed { i, song -> key(song.id) { SetCover(song, song.id == now.song?.id, Modifier.dealt(i)) { haptics.click(); viewModel.play(song.id) } } }
                }
                // Kapakların üst kenarına ilişir, düzeni itmez. Büyük ekranda oynatıcının köşesinde zaten yazar.
                androidx.compose.animation.AnimatedVisibility(mixing.on && shape == null, enter = fadeIn(Motion.defaultEffects()), exit = fadeOut(Motion.fade())) { MixingPill(mixing) }
            }
            val why by viewModel.why.collectAsStateWithLifecycle()
            if (active) WhyLine(why, Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            val story by viewModel.story.collectAsStateWithLifecycle()
            if (active) StoryLine(story, Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            val plot by viewModel.plot.collectAsStateWithLifecycle()
            var mixes by remember { mutableStateOf(false) }
            if (mixes) SongSheet({ mixes = false }) { DjMixingSheet(viewModel) }
            if (active) PlotLine(plot, { haptics.click(); viewModel.hearMix() }, { haptics.click(); mixes = true }, Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            if (active) SetProgress(viewModel, state, now.song?.durationMs ?: 0, Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            // Masada denetimler alt yarıdadır ([DjDeck]).
            if (shape != TabletShape.TABLETOP) DjControls(viewModel, Modifier.padding(16.dp, 6.dp, 16.dp, 16.dp))
        }
    }
    if (settings) SongSheet({ settings = false }) { DjSettings(viewModel) }
}

/** Başlatma ya da havayı değiştirme, duygular ve istek. Büyük ekranda çal düğmesi zaten kadrandadır. */
@Composable
private fun DjControls(viewModel: DjViewModel, modifier: Modifier) = Column(modifier.fillMaxWidth(), Arrangement.spacedBy(if (LocalTabletShape.current == null) 16.dp else 12.dp)) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val now by viewModel.now.collectAsStateWithLifecycle()
    val active by viewModel.active.collectAsStateWithLifecycle()
    val haptics = rememberHaptics()
    var asking by rememberSaveable { mutableStateOf(false) }
    var changing by remember { mutableStateOf(false) }
    val less = { haptics.click(); changing = false; viewModel.less() }
    val change = { haptics.click(); changing = true; viewModel.change() }
    if (!active) Button(
        { haptics.click(); viewModel.start() }, Modifier.fillMaxWidth().snowyCard("başlat", 34.dp, 9.dp).heightIn(min = 68.dp), !state.working, CircleShape, ButtonDefaults.buttonColors(Solid, OnSolid, Solid.copy(alpha = 0.5f), OnSolid),
    ) { Text(stringResource(if (state.working) R.string.dj_working else R.string.dj_start), style = MaterialTheme.typography.titleLarge) }
    // Yandaki düğmelerin ortası çalma düğmesininkiyle aynı hizada; yazıları altta.
    else if (LocalTabletShape.current == null) Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
        StageButton(R.drawable.ic_remove, R.string.dj_less, !state.working, onClick = less)
        PlayButton(now.isPlaying, Color.Transparent, Ink, 88.dp, { haptics.click(); viewModel.toggle() }, connecting = state.working)
        StageButton(R.drawable.ic_refresh, R.string.dj_change, !state.working, turning = changing && state.working, onClick = change)
    } else Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
        WidePill(R.drawable.ic_remove, R.string.dj_less, !state.working, false, Modifier.weight(1f), less)
        WidePill(R.drawable.ic_refresh, R.string.dj_change, !state.working, changing && state.working, Modifier.weight(1f), change)
    }
    val blend by viewModel.blend.collectAsStateWithLifecycle()
    Moods(blend, !state.working) { haptics.click(); viewModel.feel(it) }
    Row(
        Modifier.fillMaxWidth().snowyCard("istek", 29.dp, 7.dp).clip(CircleShape).background(ChipGround).clickable(!state.working, role = Role.Button) { asking = true }.heightIn(min = 56.dp).padding(horizontal = 22.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_search), null, Modifier.size(22.dp), tint = Ink)
        Text(stringResource(R.string.dj_ask), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.dj_ask_hint), Modifier.weight(1f), Ink.copy(alpha = 0.85f), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    var building by rememberSaveable { mutableStateOf(false) }
    val saved by viewModel.saved.collectAsStateWithLifecycle()
    val name = stringResource(R.string.set_saved_name, remember { java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("d MMMM", java.util.Locale.getDefault())) })
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
        WidePill(R.drawable.ic_target, R.string.set_title, !state.working, false, Modifier.weight(1f)) { haptics.click(); building = true }
        if (active && state.played >= 2) WidePill(if (saved != null) R.drawable.ic_check else R.drawable.ic_playlist_add, if (saved != null) R.string.set_saved else R.string.set_save, saved == null, false, Modifier.weight(1f)) { haptics.confirm(); viewModel.saveSet(name) }
    }
    if (building) SongSheet({ building = false }) { DjSetSheet(viewModel) { haptics.confirm(); building = false; viewModel.build(it) } }
    if (asking) SongSheet({ asking = false }) {
        Column(Modifier.navigationBarsPadding().padding(16.dp, 0.dp, 16.dp, 20.dp)) { Wish(viewModel, !state.working) { haptics.click(); asking = false; viewModel.ask(it) } }
    }
}

/** Sıradaki geçiş: biçimi, kaç ölçü, hızlar. Hazır olunca belirir. */
@Composable
private fun PlotLine(plot: MixPlot?, onHear: () -> Unit, onSettings: () -> Unit, modifier: Modifier) = androidx.compose.animation.AnimatedVisibility(plot != null, modifier) {
    val last = remember { arrayOf(plot) }
    if (plot != null) last[0] = plot
    val shown = last[0] ?: return@AnimatedVisibility
    val from = shown.fromBpm
    val to = shown.toBpm
    val parts = listOfNotNull(
        stringResource(shown.style.label), if (shown.bars > 0) stringResource(R.string.plot_bars, shown.bars) else null,
        if (from != null && to != null) (if (from == to) stringResource(R.string.plot_bpm, from) else stringResource(R.string.plot_bpms, from, to)) else null,
    )
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(plate(0.22f)).padding(18.dp, 6.dp, 6.dp, 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Icon(painterResource(R.drawable.ic_shuffle), null, Modifier.size(18.dp), Ink.copy(alpha = 0.72f))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.plot_title), color = Ink.copy(alpha = 0.72f), style = MaterialTheme.typography.labelMedium)
            Text(parts.joinToString(" · "), color = Ink, style = MaterialTheme.typography.bodyMedium)
        }
        Row {
            IconAction(R.drawable.ic_headphones, stringResource(R.string.plot_hear), onHear, tint = Ink)
            IconAction(R.drawable.ic_settings, stringResource(R.string.mixing_title), onSettings, tint = Ink)
        }
    }
}

/** Geçişten bu kadar önceye sarılır. */
private const val HEAR_MS = 8_000L

/** Kurulan setin gidişi ve kalan süresi; altında oturumun kuralları, dokununca kalkar. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SetProgress(viewModel: DjViewModel, state: DjState, durationMs: Long, modifier: Modifier) {
    val set = state.set
    val rules = remember(state.rules) { viewModel.parts(state.rules) }
    if (set == null && rules.isEmpty()) return
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(plate(0.22f)).padding(18.dp, 13.dp), Arrangement.spacedBy(10.dp)) {
        if (set != null) {
            val here by produceState(0L, state.setHeard, durationMs) { while (true) { value = state.setHeard + if (set.kind == DjSet.Kind.HOOKS) 0 else viewModel.position().coerceIn(0, durationMs.coerceAtLeast(0)); delay(1_000) } }
            val pace by viewModel.pace.collectAsStateWithLifecycle()
            val left = state.setLength - here
            val text = when {
                set.kind == DjSet.Kind.RUN -> pace?.let { stringResource(R.string.set_pace_now, it) } ?: stringResource(R.string.set_pace, set.pace ?: 160)
                set.kind == DjSet.Kind.JOURNEY -> stringResource(R.string.set_journey)
                left > 90_000 -> stringResource(R.string.set_left, (left / 60_000).toInt())
                else -> stringResource(R.string.set_ending)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text, Modifier.weight(1f), Ink, style = MaterialTheme.typography.titleSmall)
                if (set.kind == DjSet.Kind.SLEEP) Icon(painterResource(R.drawable.ic_moon), null, Modifier.size(18.dp), Ink.copy(alpha = 0.8f))
            }
            val length = state.setLength
            if (set.curve.isNotEmpty() && length > 0) Canvas(Modifier.fillMaxWidth().height(54.dp)) { drawCurve(set.curve, here.toFloat() / length) }
            else if (length > 0) WorkLine({ (here.toFloat() / length).coerceIn(0f, 1f) }, Modifier.fillMaxWidth(), Ink, Ink.copy(alpha = 0.16f))
        }
        if (rules.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            rules.forEach { (without, text) ->
                val drop = stringResource(R.string.order_drop, text)
                Row(
                    Modifier.clip(CircleShape).background(Ink.copy(alpha = 0.14f)).clickable(!state.working, onClickLabel = drop, role = Role.Button) { viewModel.rule(without) }.heightIn(min = 40.dp).padding(start = 14.dp, end = 10.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
                ) {
                    Text(text, color = Ink, style = MaterialTheme.typography.labelLarge)
                    Icon(painterResource(R.drawable.ic_close), null, Modifier.size(15.dp), Ink.copy(alpha = 0.8f))
                }
            }
        }
    }
}

@Composable
internal fun Flow<List<SongListItem>>.collectAsFound() = remember(this) { this }.collectAsStateWithLifecycle(emptyList())

/** DJ her sayfada elinin altında: bulunulan yerden çıkmadan başlatılır, havası değiştirilir ya da bir şey istenir. */
@Composable
internal fun DjSheet(onStage: () -> Unit, onDismiss: () -> Unit, viewModel: DjViewModel = viewModel()) = SongSheet(onDismiss) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val active by viewModel.active.collectAsStateWithLifecycle()
    Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(16.dp, 0.dp, 16.dp, 8.dp), Arrangement.spacedBy(12.dp)) {
        Column(Modifier.padding(horizontal = 6.dp), Arrangement.spacedBy(4.dp)) {
            Text(state.title?.takeIf { active } ?: stringResource(R.string.dj), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val said = state.problem?.let { stringResource(it.text) } ?: state.line?.takeIf { active } ?: stringResource(R.string.dj_intro)
            Text(said, color = if (state.problem != null) MaterialTheme.colorScheme.error else Ink.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyMedium, maxLines = 4, overflow = TextOverflow.Ellipsis)
        }
        val why by viewModel.why.collectAsStateWithLifecycle()
        if (active) WhyLine(why)
        DjControls(viewModel, Modifier)
        TextButton(onStage, Modifier.align(Alignment.CenterHorizontally).heightIn(min = 48.dp)) { Text(stringResource(R.string.dj_stage), color = Ink) }
    }
}

private val DjProblem.text
    get() = when (this) {
        DjProblem.EMPTY -> R.string.dj_empty
        DjProblem.NOT_FOUND -> R.string.dj_not_found
        DjProblem.OFFLINE -> R.string.dj_offline
        DjProblem.NARROW -> R.string.dj_narrow
    }

/** Masada duran katlanabilirin alt yarısında, kadranın yanında. */
@Composable
internal fun DjDeck(modifier: Modifier, viewModel: DjViewModel = viewModel()) =
    Column(modifier.verticalScroll(rememberScrollState()).padding(16.dp, 14.dp), Arrangement.Center) { CompositionLocalProvider(LocalContentColor provides Ink) { DjControls(viewModel, Modifier) } }

@Composable
private fun WidePill(icon: Int, label: Int, enabled: Boolean, turning: Boolean, modifier: Modifier, onClick: () -> Unit) = Row(
    modifier.clip(CircleShape).background(ChipGround).clickable(enabled, role = Role.Button, onClick = onClick).heightIn(min = 52.dp).padding(horizontal = 8.dp),
    Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
) {
    Icon(painterResource(icon), null, Modifier.size(20.dp).spins(turning), tint = Ink.copy(alpha = if (enabled || turning) 1f else 0.4f))
    Text(stringResource(label), color = Ink.copy(alpha = if (enabled) 1f else 0.5f), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** Beyaz yazı her kapağın renginde okunsun diye zemin aydınlatılmaz, koyulaştırılır. */
private val ChipGround get() = plate(0.28f)

/**
 * Duygular: en çok üçü seçilip harmanlanır. İki duyguda paylarını kaydırıcı belirler. Seçerken müzik değişmez; düğmeye
 * basınca DJ yeni havaya geçer.
 */
@Composable
private fun Moods(chosen: DjBlend, enabled: Boolean, onFeel: (DjBlend) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    var draft by remember(chosen) { mutableStateOf(chosen) }
    val haptics = rememberHaptics()
    val chip = @Composable { mood: DjMood ->
            val on = mood in draft.parts
            val lit by animateFloatAsState(if (on) 1f else 0f, Motion.defaultEffects(), label = "duygu")
            Row(
                Modifier.clip(CircleShape).drawBehind {
                    drawRect(ChipGround, alpha = 1f - lit)
                    drawRect(Color(mood.color), alpha = lit)
                }.toggleable(on, role = Role.Checkbox) { haptics.click(); draft = draft.toggle(mood) }.heightIn(min = 48.dp).padding(horizontal = 16.dp),
                Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
            ) {
                Box(Modifier.size(10.dp).drawBehind { drawCircle(lerp(Color(mood.color), BrandInk, lit)) })
                Text(stringResource(mood.label), color = lerp(Ink, BrandInk, lit), style = MaterialTheme.typography.labelLarge)
            }
    }
    // Tablette hepsi görünür. Dar yerde iki sıra birlikte kayar; on iki duygu tek sırada uzak kalıyordu.
    if (LocalTabletShape.current == TabletShape.WIDE) FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { DjMood.entries.forEach { chip(it) } }
    else Column(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
        DjMood.entries.chunked(DjMood.entries.size / 2).forEach { part -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { part.forEach { chip(it) } } }
    }
    AnimatedVisibility(draft.parts.size == 2) {
        val (first, second) = if (draft.parts.size == 2) draft.moods else listOf(DjMood.CALM, DjMood.SAD)
        val share = draft.parts[first] ?: 50
        val said = stringResource(R.string.mood_share, stringResource(first.label), share, stringResource(second.label), 100 - share)
        val name = stringResource(R.string.mood_mix)
        // Şerit iki duygunun rengiyle dolar; kaydırınca payları değişir.
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().height(48.dp), Alignment.Center) {
            Box(Modifier.fillMaxWidth().height(14.dp).clip(CircleShape).drawBehind {
                val at = share / 100f
                drawRect(Brush.horizontalGradient((at - 0.18f).coerceIn(0f, 1f) to Color(first.color), (at + 0.18f).coerceIn(0f, 1f) to Color(second.color)))
            })
            Slider(
                share.toFloat(), { draft = draft.share(it.toInt()) }, Modifier.semantics { contentDescription = name; stateDescription = said }, valueRange = 10f..90f,
                colors = SliderDefaults.colors(thumbColor = Ink, activeTrackColor = Color.Transparent, inactiveTrackColor = Color.Transparent),
            )
        }
        Text(said, Modifier.clearAndSetSemantics { }, Ink.copy(alpha = 0.9f), style = MaterialTheme.typography.labelMedium)
        }
    }
    AnimatedVisibility(draft != chosen) {
        Button({ onFeel(draft) }, Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled, CircleShape, ButtonDefaults.buttonColors(Solid, OnSolid)) {
            Text(stringResource(if (draft.parts.isEmpty()) R.string.mood_clear else R.string.mood_apply), style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** Yeni bölümün kapakları masaya sırayla dağıtılır. */
@Composable
private fun Modifier.dealt(index: Int): Modifier {
    val out = remember { Animatable(if (Motion.enabled) 0f else 1f) }
    LaunchedEffect(Unit) {
        delay(120L + index * 95L)
        out.animateTo(1f, spring(dampingRatio = 0.66f, stiffness = 170f))
    }
    return graphicsLayer {
        val away = 1f - out.value
        translationX = (1.5f - index) * 60.dp.toPx() * away
        translationY = 120.dp.toPx() * away
        rotationZ = (if (index % 2 == 0) -26f else 22f) * away
        scaleX = 0.6f + 0.4f * out.value
        scaleY = scaleX
        alpha = (out.value * 2.5f).coerceIn(0f, 1f)
    }
}

/** Bölümün şarkısı: çalan büyür ve çevresi parlar. */
@Composable
private fun SetCover(song: PlayableSong, playing: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val size by animateDpAsState(if (playing) 72.dp else 54.dp, Motion.defaultSpatial(), label = "çalan")
    val corner by animateDpAsState(if (playing) 24.dp else 16.dp, Motion.defaultSpatial(), label = "köşe")
    Box(modifier.size(72.dp), Alignment.Center) {
        Cover(
            song.coverKey, song.coverColor,
            Modifier.size(size).then(if (playing) Modifier.border(3.dp, Ink, RoundedCornerShape(corner)) else Modifier).clip(RoundedCornerShape(corner))
                .clickable(onClickLabel = stringResource(R.string.play), role = Role.Button, onClick = onClick).semantics { contentDescription = song.title; selected = playing },
            shape = RoundedCornerShape(corner),
        )
    }
}

@Composable
private fun StageButton(icon: Int, label: Int, enabled: Boolean, turning: Boolean = false, onClick: () -> Unit) = Column(Modifier.width(112.dp).padding(top = 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
    val text = stringResource(label)
    val source = remember { MutableInteractionSource() }
    Box(
        Modifier.pressScale(source, 0.92f).size(64.dp).clip(CircleShape).raised().clickable(source, null, enabled, role = Role.Button, onClick = onClick).semantics { contentDescription = text },
        Alignment.Center,
    ) { Icon(painterResource(icon), null, Modifier.size(28.dp).spins(turning), tint = Ink.copy(alpha = if (enabled || turning) 1f else 0.4f)) }
    Text(text, Modifier.clearAndSetSemantics { }, Ink.copy(alpha = 0.8f), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, maxLines = 1)
}

@Composable
private fun DjSettings(viewModel: DjViewModel) = Column(Modifier.navigationBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp, 0.dp, 16.dp, 20.dp), Arrangement.spacedBy(20.dp)) {
    val haptics = rememberHaptics()
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    var knows by remember { mutableStateOf(false) }
    if (knows) SongSheet({ knows = false }) { DjPortraitSheet(viewModel::portrait) }
    Column(Modifier.clip(RoundedCornerShape(24.dp))) { Item(stringResource(R.string.dj_knows), stringResource(R.string.dj_knows_note)) { haptics.click(); knows = true } }
    val taste by viewModel.taste.collectAsStateWithLifecycle()
    Choices(stringResource(R.string.dj_taste), DjTaste.entries, taste, { stringResource(it.label) }) { haptics.click(); viewModel.setTaste(it) }
    val rest by viewModel.rest.collectAsStateWithLifecycle()
    Choices(stringResource(R.string.dj_rest), RESTS, rest, { pluralStringResource(R.plurals.dj_days, it, it) }) { haptics.click(); viewModel.setRest(it) }
    val voice by viewModel.voice.collectAsStateWithLifecycle()
    val canTalk by viewModel.canTalk.collectAsStateWithLifecycle()
    Column(Modifier.clip(RoundedCornerShape(24.dp))) { SwitchItem(stringResource(R.string.dj_voice), stringResource(R.string.dj_voice_note), voice, viewModel::setVoice) }
    val pro by viewModel.pro.collectAsStateWithLifecycle()
    val mixing by viewModel.mixing.collectAsStateWithLifecycle()
    var mixes by remember { mutableStateOf(false) }
    if (mixes) SongSheet({ mixes = false }) { DjMixingSheet(viewModel) }
    Column(Modifier.clip(RoundedCornerShape(24.dp))) { Item(stringResource(R.string.mixing_title), if (pro) stringResource(R.string.mixing_item, stringResource(mixing.preset.label)) else stringResource(R.string.dj_pro_off)) { haptics.click(); mixes = true } }
    val stories by viewModel.stories.collectAsStateWithLifecycle()
    Column(Modifier.clip(RoundedCornerShape(24.dp))) { SwitchItem(stringResource(R.string.dj_story_title), stringResource(R.string.dj_story_note), stories, viewModel::setStories) }
    val pack by viewModel.pack.collectAsStateWithLifecycle()
    if (voice) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Ink.copy(alpha = 0.06f)).padding(18.dp), Arrangement.spacedBy(14.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.dj_jessica), style = MaterialTheme.typography.titleMedium)
                val part = pack.part
                Text(
                    if (pack.ready) stringResource(R.string.dj_jessica_ready) else if (part != null) stringResource(R.string.dj_jessica_loading, (part * 100).toInt())
                    else if (pack.failed) stringResource(R.string.dj_jessica_failed) else stringResource(R.string.dj_jessica_note, VoicePack.MEGABYTES),
                    style = MaterialTheme.typography.bodySmall, color = quiet,
                )
            }
            if (!pack.ready && pack.part == null) IconAction(R.drawable.ic_download, stringResource(R.string.download), { haptics.click(); viewModel.fetchVoice(asked = true) }, Modifier.background(Ink.copy(alpha = 0.12f), CircleShape), tint = Ink)
        }
        pack.part?.let { part -> WorkLine({ part }, Modifier.fillMaxWidth()) }
        val volume by viewModel.volume.collectAsStateWithLifecycle()
        key(volume) { PercentSlider(stringResource(R.string.dj_volume), volume, viewModel::setVolume) }
        Text(stringResource(R.string.dj_volume_note), style = MaterialTheme.typography.bodySmall, color = quiet)
        val sample = stringResource(R.string.dj_sample_line)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton({ haptics.click(); viewModel.sample(sample) }) { Text(stringResource(R.string.dj_sample)) }
            if (pack.ready) TextButton({ haptics.click(); viewModel.removeVoice() }) { Text(stringResource(R.string.dj_jessica_remove)) }
        }
    }
    if (voice && !canTalk && !pack.ready) Column {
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
private val RESTS = listOf(1, 3, 7, 14)

private val DjTaste.label: Int
    get() = when (this) {
        DjTaste.FAMILIAR -> R.string.dj_taste_familiar
        DjTaste.BALANCED -> R.string.dj_taste_balanced
        DjTaste.NEW -> R.string.dj_taste_new
    }

@Composable
private fun Wish(viewModel: DjViewModel, enabled: Boolean, onAsk: (String) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
        trailingIcon = if (text.isBlank()) ({ Mic(viewModel, enabled, ::send) }) else ({ TextButton({ send(text) }, Modifier.padding(end = 6.dp)) { Text(stringResource(R.string.dj_ask_send)) } }),
    )
    val hearing by viewModel.hearing.collectAsStateWithLifecycle()
    val said = when (val now = hearing) {
        Hearing.Idle -> null
        is Hearing.Listening -> now.text.ifEmpty { stringResource(R.string.dj_listening) }
        is Hearing.Fetching -> now.percent?.let { stringResource(R.string.dj_hearing_fetch_percent, it) } ?: stringResource(R.string.dj_hearing_fetch)
        is Hearing.Failed -> stringResource(if (now.why == Hearing.Why.MISSING) R.string.dj_hearing_missing else R.string.dj_hearing_silence)
    }
    if (said != null) Text(said, Modifier.padding(horizontal = 18.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyLarge)
    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
        listOf(R.string.dj_wish_new, R.string.dj_wish_old, R.string.dj_wish_liked, R.string.dj_wish_90).forEach { wish ->
            val said = stringResource(wish)
            Box(Modifier.clip(CircleShape).background(Ink.copy(alpha = 0.10f)).clickable(enabled, role = Role.Button) { send(said) }.heightIn(min = 48.dp).padding(horizontal = 18.dp), Alignment.Center) {
                Text(said, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/** Mikrofon: basınca dinler, yeniden basınca vazgeçer. İzin ilk basışta istenir. */
@Composable
private fun Mic(viewModel: DjViewModel, enabled: Boolean, onHeard: (String) -> Unit) {
    val haptics = rememberHaptics()
    val heard by rememberUpdatedState(onHeard)
    val hearing by viewModel.hearing.collectAsStateWithLifecycle()
    val busy = hearing is Hearing.Listening || hearing is Hearing.Fetching
    val ask = rememberLauncherForActivityResult(RequestPermission()) { if (it) viewModel.listen { said -> heard(said) } }
    DisposableEffect(Unit) { onDispose { viewModel.stopListening() } }
    IconAction(
        if (busy) R.drawable.ic_close else R.drawable.ic_mic, stringResource(if (busy) R.string.dj_mic_stop else R.string.dj_mic),
        {
            haptics.click()
            if (busy) viewModel.stopListening() else if (!enabled) Unit else if (viewModel.mayHear) viewModel.listen { said -> heard(said) } else ask.launch(Manifest.permission.RECORD_AUDIO)
        },
        tint = Ink,
    )
}

@Composable
private fun <T> Choices(title: String, options: List<T>, chosen: T, name: @Composable (T) -> String, onChoose: (T) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Text(title, style = MaterialTheme.typography.titleMedium)
    Row(Modifier.fillMaxWidth().selectableGroup(), Arrangement.spacedBy(6.dp)) {
        options.forEach { option ->
            val on = option == chosen
            Box(
                Modifier.weight(1f).clip(CircleShape).background(if (on) Solid else Ink.copy(alpha = 0.10f)).selectable(on, role = Role.RadioButton) { onChoose(option) }.heightIn(min = 48.dp),
                Alignment.Center,
            ) { Text(name(option), style = MaterialTheme.typography.labelLarge, color = if (on) OnSolid else Ink, maxLines = 1) }
        }
    }
}
