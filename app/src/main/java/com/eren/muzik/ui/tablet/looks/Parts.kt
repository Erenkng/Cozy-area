package com.eren.muzik.ui.tablet.looks

import com.eren.muzik.ui.components.PlayPauseIcon
import com.eren.muzik.ui.components.Morphing
import com.eren.muzik.ui.components.GroupKey
import com.eren.muzik.ui.theme.Skin
import com.eren.muzik.ui.theme.OnSolid
import com.eren.muzik.ui.theme.Solid
import com.eren.muzik.ui.theme.Ink
import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eren.muzik.R
import com.eren.muzik.data.PlayableSong
import com.eren.muzik.player.BeatMeter
import com.eren.muzik.player.NowPlaying
import com.eren.muzik.player.QueueState
import com.eren.muzik.player.RepeatMode
import com.eren.muzik.ui.Tab
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.components.LikeButton
import com.eren.muzik.ui.components.LocalCovers
import com.eren.muzik.ui.components.MeltHeight
import com.eren.muzik.ui.components.MeltTop
import com.eren.muzik.ui.components.MenuSheet
import com.eren.muzik.ui.components.PlayButton
import com.eren.muzik.ui.components.SheetLine
import com.eren.muzik.ui.components.SongSheet
import com.eren.muzik.ui.components.WithSongColors
import com.eren.muzik.ui.dj.DjSaying
import com.eren.muzik.ui.dj.DjStage
import com.eren.muzik.ui.gesture.Haptics
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.motion.lerp
import com.eren.muzik.ui.motion.segment
import com.eren.muzik.ui.player.CoverPagerState
import com.eren.muzik.ui.player.FollowSongEnd
import com.eren.muzik.ui.player.LanguageBloom
import com.eren.muzik.ui.player.LocalMixing
import com.eren.muzik.ui.player.LyricsMenu
import com.eren.muzik.ui.player.LyricsPanel
import com.eren.muzik.ui.player.LyricsView
import com.eren.muzik.ui.player.MixingCovers
import com.eren.muzik.ui.player.OutputCard
import com.eren.muzik.ui.player.PlayerActions
import com.eren.muzik.ui.player.QualityCard
import com.eren.muzik.ui.player.QueueEntry
import com.eren.muzik.ui.player.SkipShow
import com.eren.muzik.ui.player.TranslateButton
import com.eren.muzik.ui.player.TranslationView
import com.eren.muzik.ui.player.formatTime
import com.eren.muzik.ui.player.icon
import com.eren.muzik.ui.player.openOutputSwitcher
import com.eren.muzik.ui.player.rememberCoverPagerState
import com.eren.muzik.ui.player.rememberOutput
import com.eren.muzik.ui.player.rememberSkipTaps
import com.eren.muzik.ui.player.skipTaps
import com.eren.muzik.ui.player.songLine
import com.eren.muzik.ui.tablet.Opening
import com.eren.muzik.ui.tablet.StageView
import com.eren.muzik.ui.tablet.TabletShape
import com.eren.muzik.ui.theme.ReadableColor
import kotlinx.coroutines.flow.Flow

/** Düzenlerin yerleştirdiği her şey. Düzen yalnız yer verir; düğmelerin ne yaptığını bilmez. */
@Stable
internal class LookParts(
    val shape: TabletShape,
    val now: NowPlaying,
    val queue: QueueState,
    val songOf: (Long) -> Flow<PlayableSong?>,
    val positionMs: () -> Long,
    val liveMs: () -> Long,
    /** Şarkı yoksa null. */
    val actions: PlayerActions?,
    val lyrics: LyricsView,
    val translation: TranslationView,
    val beat: BeatMeter,
    val beatPercent: Int,
    val saying: DjSaying?,
    val lyricLine: Boolean,
    val sleepOn: Boolean,
    val sleepMinutes: Int?,
    val sleepAtEnd: Boolean,
    val haptics: Haptics,
    val tab: Tab,
    val inSettings: Boolean,
    val djOn: Boolean,
    /** Oynatıcı açık: telefondaki tam oynatıcının karşılığı. */
    val listening: Boolean,
    val listen: (Boolean) -> Unit,
    /** Oynatıcının yanında ne açık; yoksa null. */
    val view: StageView?,
    val show: (StageView?) -> Unit,
    val onTab: (Tab) -> Unit,
    val onDj: (() -> Unit)?,
    val onSettings: () -> Unit,
    /** Açık sayfa yoksa null. */
    val onBack: (() -> Unit)?,
    val opening: Opening,
    /** Sayfa; düzen değişse de baştan kurulmaz. */
    val page: @Composable () -> Unit,
    /** Yan yana sayfalarda en son soldakine mi dokunuldu; açılan sayfa oradan devam eder. */
    val touchedBehind: (Boolean) -> Unit,
    /** Çalandan sonrakiler, süreleriyle. */
    val upcoming: List<QueueEntry>,
    /** Çalan şarkının dalgası; hesaplanmadıysa ya da düzen kullanmıyorsa null. */
    val peaks: FloatArray?,
    /** Çalan listenin adı. */
    val listName: String,
    /** Sıradaki öğeyi çalar. */
    val jump: (Long) -> Unit,
    val queuePanel: @Composable (Modifier) -> Unit,
) {
    val song: PlayableSong? get() = now.song

    /** Kapağın koyu tonu: üstüne beyaz yazı her kapakta okunur. */
    val tone: Color get() = Skin.paint?.surface ?: song?.coverColor?.let { Color(ReadableColor.ambient(it)) } ?: Color(0xFF26262B)

    /** Kapağın yazıda ve küçük öğelerde kullanılan açık tonu. */
    val accent: Color get() = Skin.paint?.primary ?: song?.coverColor?.let { Color(ReadableColor.accent(it, ReadableColor.ambient(it))) } ?: Ink

    fun click(action: () -> Unit): () -> Unit = { haptics.click(); action() }
}

/** Dinleme halinin açılması; hedefi geçmez. */
@Composable
internal fun rememberListening(on: Boolean): State<Float> = animateFloatAsState(if (on) 1f else 0f, if (Motion.enabled) spring(1f, 260f) else snap(), label = "dinleme")

/** Önceki, çal, sonraki; tek parça durur ve birlikte taşınır. */
@Composable
internal fun Transport(parts: LookParts, play: Dp, side: Dp, gap: Dp, modifier: Modifier = Modifier, container: Color = Solid, ink: Color = if (Skin.flat) OnSolid else Color.Black, sideIcon: Dp = side * 0.58f) = Row(modifier, Arrangement.spacedBy(gap), Alignment.CenterVertically) {
    val actions = parts.actions ?: return@Row
    Skin.paint?.let { paint ->
        // Yeri aynı kalan, Expressive düğme takımı.
        val plays = parts.now.isPlaying || parts.now.connecting
        Row(Modifier.width(side * 2 + play + gap * 2).height(play), Arrangement.spacedBy(6.dp)) {
            GroupKey(R.drawable.ic_previous, stringResource(R.string.previous), paint.secondaryContainer, paint.onSecondaryContainer, 0.9f, play * 0.32f, play * 0.40f, parts.click(actions.previous))
            GroupKey(paint.primary, stringResource(if (plays) R.string.pause else R.string.play), 1.2f, if (plays) play * 0.30f else play / 2, parts.click(actions.toggle)) {
                if (parts.now.connecting) Morphing(Modifier.size(play * 0.6f), paint.onPrimary) else PlayPauseIcon(plays, paint.onPrimary, play * 0.48f)
            }
            GroupKey(R.drawable.ic_next, stringResource(R.string.next), paint.secondaryContainer, paint.onSecondaryContainer, 0.9f, play * 0.32f, play * 0.40f, parts.click(actions.next))
        }
        return@Row
    }
    IconAction(R.drawable.ic_previous, stringResource(R.string.previous), parts.click(actions.previous), size = side, iconSize = sideIcon, tint = Ink)
    PlayButton(parts.now.isPlaying, container, ink, play, parts.click(actions.toggle), connecting = parts.now.connecting)
    IconAction(R.drawable.ic_next, stringResource(R.string.next), parts.click(actions.next), size = side, iconSize = sideIcon, tint = Ink)
}

@Composable
internal fun ShuffleKey(parts: LookParts, size: Dp = 48.dp, iconSize: Dp = 24.dp) {
    val on = parts.now.shuffle
    IconAction(R.drawable.ic_shuffle, stringResource(if (on) R.string.shuffle_on else R.string.shuffle_off), parts.click { parts.actions?.shuffle() }, size = size, iconSize = iconSize, tint = if (on) Ink else Ink.copy(alpha = OFF))
}

@Composable
internal fun RepeatKey(parts: LookParts, size: Dp = 48.dp, iconSize: Dp = 24.dp) {
    val mode = parts.now.repeat
    IconAction(
        if (mode == RepeatMode.ONE) R.drawable.ic_repeat_one else R.drawable.ic_repeat, stringResource(repeatLabel(mode)), parts.click { parts.actions?.repeat() },
        size = size, iconSize = iconSize, tint = if (mode != RepeatMode.OFF) Ink else Ink.copy(alpha = OFF),
    )
}

private fun repeatLabel(mode: RepeatMode) = when (mode) {
    RepeatMode.OFF -> R.string.repeat_off
    RepeatMode.ALL -> R.string.repeat_all
    RepeatMode.ONE -> R.string.repeat_one
}

@Composable
internal fun LikeKey(parts: LookParts, size: Dp = 48.dp) {
    val song = parts.song ?: return
    LikeButton(song.id, song.liked, Ink, { parts.haptics.confirm(); parts.actions?.like() }, Modifier.size(size))
}

/** Sözler ve Sıra: açıkken dolu, yeniden basınca kapanır. */
@Composable
internal fun ViewKey(parts: LookParts, view: StageView, size: Dp = 48.dp, iconSize: Dp = 24.dp) {
    val on = parts.view == view
    val lyrics = view == StageView.LYRICS
    IconAction(
        if (lyrics) R.drawable.ic_lyrics else R.drawable.ic_queue,
        stringResource(if (!lyrics) R.string.queue else if (on) R.string.lyrics_close else R.string.lyrics_open),
        parts.click { parts.show(if (on) null else view) },
        if (on) Modifier.background(Solid, CircleShape) else Modifier, size = size, iconSize = iconSize, tint = if (!on) Ink else if (Skin.flat) OnSolid else Color.Black,
    )
}

@Composable
internal fun SleepKey(parts: LookParts, size: Dp = 48.dp, iconSize: Dp = 24.dp) =
    IconAction(if (parts.sleepOn) R.drawable.ic_moon_filled else R.drawable.ic_moon, stringResource(R.string.sleep_timer), parts.click { parts.actions?.openSleep() }, size = size, iconSize = iconSize, tint = Ink)

/** Sesin nereden çıktığı; dokununca seçilir. */
@Composable
internal fun OutputKey(parts: LookParts, size: Dp = 48.dp, iconSize: Dp = 24.dp) {
    var open by remember { mutableStateOf(false) }
    val output = rememberOutput(0)
    IconAction(output.kind.icon, output.name ?: stringResource(R.string.audio_output), parts.click { open = true }, size = size, iconSize = iconSize, tint = Ink)
    if (open) OutputSheet { open = false }
}

@Composable
private fun OutputSheet(onClose: () -> Unit) = SongSheet(onClose) {
    var turn by remember { mutableIntStateOf(0) }
    val output = rememberOutput(turn)
    val context = LocalContext.current
    Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding()) { OutputCard(output, { turn++ }) { onClose(); openOutputSwitcher(context) } }
}

/** Üç nokta: oynatıcının bütün seçenekleri. Düzenin dışarıda bıraktığı her şey burada vardır. */
@Composable
internal fun MoreKey(parts: LookParts, size: Dp = 48.dp, iconSize: Dp = 24.dp, tint: Color = Ink) {
    val song = parts.song ?: return
    val actions = parts.actions ?: return
    val now = parts.now
    var menu by remember { mutableStateOf(false) }
    var quality by remember { mutableStateOf(false) }
    IconAction(R.drawable.ic_more, stringResource(R.string.more), parts.click { menu = true }, size = size, iconSize = iconSize, tint = tint)
    var output by remember { mutableStateOf(false) }
    if (output) OutputSheet { output = false }
    if (quality) SongSheet({ quality = false }) { Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding()) { QualityCard(song, now.quality) } }
    if (!menu) return
    fun line(icon: Int, text: String, action: () -> Unit) = SheetLine(icon, text, onClick = action)
    MenuSheet(
        song.title,
        listOfNotNull(
            actions.dj?.let { line(R.drawable.ic_smart, stringResource(R.string.dj_change), it) },
            line(R.drawable.ic_headphones, stringResource(R.string.dj), actions.openDj).takeIf { actions.dj == null },
            line(R.drawable.ic_shuffle, stringResource(if (now.shuffle) R.string.shuffle_on else R.string.shuffle_off), actions.shuffle),
            line(if (now.repeat == RepeatMode.ONE) R.drawable.ic_repeat_one else R.drawable.ic_repeat, stringResource(repeatLabel(now.repeat)), actions.repeat),
            line(if (parts.sleepOn) R.drawable.ic_moon_filled else R.drawable.ic_moon, stringResource(R.string.sleep_timer), actions.openSleep),
            line(R.drawable.ic_undo, stringResource(R.string.skip_back)) { actions.seek((parts.liveMs() - 10_000L).coerceAtLeast(0)) },
            line(R.drawable.ic_redo, stringResource(R.string.skip_on)) { actions.seek((parts.liveMs() + 10_000L).coerceAtMost(song.durationMs)) },
            line(R.drawable.ic_headphones, stringResource(R.string.audio_output)) { output = true },
            line(R.drawable.ic_smart, stringResource(R.string.radio_from_song), actions.mix),
            line(R.drawable.ic_playlist_add, stringResource(R.string.add_to_playlist), actions.addToPlaylist),
            line(R.drawable.ic_search, stringResource(R.string.covers_find), actions.covers),
            line(R.drawable.ic_headphones, stringResource(R.string.open_artist), actions.openArtist),
            line(R.drawable.ic_library, stringResource(R.string.open_album), actions.openAlbum),
            line(R.drawable.ic_effect, stringResource(R.string.scene_title), actions.openScene),
            line(R.drawable.ic_volume, stringResource(R.string.sound_title), actions.openSound),
            line(R.drawable.ic_quality, stringResource(R.string.file_info)) { quality = true },
            line(R.drawable.ic_download, stringResource(R.string.download), actions.download).takeIf { song.online },
            line(R.drawable.ic_remove, stringResource(if (song.neverPlay) R.string.allow_play else R.string.never_play), actions.neverPlay),
        ),
        onDismiss = { menu = false },
    )
}

/** Geçen ve kalan süre, eş genişlikte rakamla. */
@Composable
internal fun Times(parts: LookParts, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.labelMedium) = Row(modifier, Arrangement.SpaceBetween) {
    val digits = style.copy(fontFeatureSettings = "tnum")
    val length = parts.song?.durationMs ?: 0
    val quiet = Ink.copy(alpha = ReadableColor.SECONDARY_ALPHA)
    Text(formatTime(parts.positionMs()), color = quiet, style = digits)
    Text("-" + formatTime((length - parts.positionMs()).coerceAtLeast(0)), color = quiet, style = digits)
}

/** Ad en çok iki satır, sonra üç nokta; sanatçıya dokununca sayfası açılır. */
@Composable
internal fun Names(parts: LookParts, title: TextStyle, artist: TextStyle, modifier: Modifier = Modifier, lines: Int = 2, align: TextAlign = TextAlign.Start) {
    val song = parts.song ?: return
    Column(modifier, Arrangement.spacedBy(2.dp)) {
        Text(song.title, Modifier.fillMaxWidth(), Ink, style = title, maxLines = lines, overflow = TextOverflow.Ellipsis, textAlign = align)
        Text(songLine(parts.now, song), Modifier.fillMaxWidth(), Ink.copy(alpha = ReadableColor.SECONDARY_ALPHA), style = artist, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = align)
    }
}

/** Kapakların ortak durumu: şarkı karışırken kapaklar da karışır. Düzende bir kez kurulur. */
@Composable
internal fun rememberLookCover(parts: LookParts): CoverPagerState {
    val cover = rememberCoverPagerState(parts.queue, parts.haptics)
    val queue = parts.queue
    val song = parts.song
    FollowSongEnd(
        cover.mix, (queue.currentIndex + 1).takeIf { it in queue.items.indices } ?: -1, queue.items.getOrNull(queue.currentIndex + 1)?.id, song?.durationMs ?: 0, parts.now.isPlaying,
        allowed = song != null && parts.now.repeat != RepeatMode.ONE && !parts.sleepAtEnd, parts.liveMs,
    )
    return cover
}

/**
 * Çalan şarkının kapağı. [melts] ise üst ve alt kenarı zemine erir ve [side]'ın üstüne [MeltTop], altına [MeltHeight]
 * kadar taşar; değilse kare ve kenarları düzdür. Çift dokununca ileri geri atlar; DJ konuşurken yerini ona verir.
 */
@Composable
internal fun LookCover(parts: LookParts, cover: CoverPagerState, side: Dp, modifier: Modifier = Modifier, melts: Boolean = false) {
    val song = parts.song ?: return
    val actions = parts.actions ?: return
    val taps = rememberSkipTaps()
    val speaking = animateFloatAsState(if (parts.saying != null) 1f else 0f, Motion.colorFlow(), label = "dj")
    var last by remember { mutableStateOf(parts.saying) }
    LaunchedEffect(parts.saying) { if (parts.saying != null) last = parts.saying }
    val full = MeltTop + side + MeltHeight
    // Kapağın kendisi [MeltTop] kadar aşağıda durur; kare düzende o pay ve alttaki dışarıda kalıp kırpılır.
    Box(if (melts) modifier.size(side).wrapContentHeight(Alignment.Top, unbounded = true).offset(y = -MeltTop).size(side, full) else modifier.size(side).clipToBounds()) {
        Box(
            (if (melts) Modifier.fillMaxSize() else Modifier.fillMaxSize().wrapContentHeight(Alignment.Top, unbounded = true).offset(y = -MeltTop).size(side, full)).skipTaps(taps, if (side >= 200.dp && parts.saying == null) actions.seekStep else 0) { seconds ->
                parts.haptics.click()
                actions.seek((parts.liveMs() + seconds * 1_000L).coerceIn(0, song.durationMs))
            }.graphicsLayer { alpha = 1f - speaking.value },
        ) {
            MixingCovers(cover, parts.queue, song, parts.songOf, side, narrow = false, { if (melts) 1f else 0f }, Modifier) { _, _ -> }
            SkipShow(taps)
        }
        if (speaking.value > 0f) (parts.saying ?: last)?.let { DjStage(it, parts.saying != null, speaking, Modifier.fillMaxSize()) }
    }
}

/** Küçük, karışmayan kapak. */
@Composable
internal fun SmallCover(key: String?, color: Int?, modifier: Modifier, shape: Shape) = Cover(key, color, modifier, shape = shape)

/** Söz paneli ve ayarları. [bar] altta düğmelere bırakılan yer. */
@Composable
internal fun LyricsStage(parts: LookParts, modifier: Modifier, bar: Dp, tools: Boolean = true) = BoxWithConstraints(modifier) {
    val actions = parts.actions ?: return@BoxWithConstraints
    val room = maxHeight
    CompositionLocalProvider(LocalContentColor provides Ink) {
        val end = with(LocalDensity.current) { (room - bar).toPx() }
        LyricsPanel(parts.lyrics, parts.translation, parts.liveMs, parts.now.isPlaying, actions.seek, actions.lyrics, above = (room - bar) * 0.3f, bottomPx = { end }, Modifier.fillMaxSize())
        if (tools) LyricTools(parts, Modifier.align(Alignment.BottomEnd).padding(bottom = (bar - 56.dp).coerceAtLeast(0.dp) / 2))
        LanguageBloom(parts.translation, MaterialTheme.colorScheme.surfaceContainerHighest, actions.lyrics.downloadLanguages, actions.lyrics.dismissLanguages)
    }
}

/** Çeviri ve söz ayarları; söz yoksa yoktur. */
@Composable
internal fun LyricTools(parts: LookParts, modifier: Modifier = Modifier) {
    val saved = parts.lyrics.saved ?: return
    val actions = parts.actions ?: return
    if (saved.lyrics == null) return
    Row(modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.28f)).padding(4.dp), Arrangement.spacedBy(2.dp)) {
        TranslateButton(parts.translation, actions.lyrics.translate)
        LyricsMenu(saved, parts.translation, parts.beatPercent, parts.liveMs, actions.lyrics)
    }
}

@Composable
internal fun QueueStage(parts: LookParts, modifier: Modifier) = WithSongColors(glass = true) { parts.queuePanel(modifier.fadesSide(bottom = { 0.06f })) }

/** Sekmelerin birer düğmesi: Ana, Ara, Kitaplık, DJ ve istenirse Ayarlar. */
internal class LookTab(val icon: Int, val label: Int, val on: Boolean, val onClick: () -> Unit)

internal fun LookParts.tabs(settings: Boolean): List<LookTab> = buildList {
    Tab.shown.forEach { one -> add(LookTab(one.icon, one.label, one == tab && !(settings && inSettings)) { onTab(one) }) }
    onDj?.let { add(LookTab(R.drawable.ic_headphones, R.string.dj, djOn, it)) }
    if (settings) add(LookTab(R.drawable.ic_settings, R.string.settings, inSettings, onSettings))
}

/** Yan yana sekmeler; simge ve altında adı. Açık sayfa varsa başta geri. */
@Composable
internal fun TabsRow(parts: LookParts, modifier: Modifier, settings: Boolean = false, back: Boolean = true, names: Boolean = true) = Row(modifier, verticalAlignment = Alignment.CenterVertically) {
    AnimatedVisibility(back && parts.onBack != null, enter = fadeIn(Motion.fade()), exit = fadeOut(Motion.fade())) {
        IconAction(R.drawable.ic_back, stringResource(R.string.back), { parts.onBack?.invoke() }, size = 48.dp)
    }
    parts.tabs(settings).forEach { one ->
        Column(
            Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(16.dp)).background(if (one.on) Ink.copy(alpha = 0.14f) else Color.Transparent).selectable(one.on, role = Role.Tab, onClick = one.onClick).heightIn(min = 48.dp),
            Arrangement.spacedBy(3.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
        ) {
            val ink = Ink.copy(alpha = if (one.on) 1f else 0.72f)
            Icon(painterResource(one.icon), if (names) null else stringResource(one.label), Modifier.size(22.dp), ink)
            if (names) Text(stringResource(one.label), color = ink, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
    }
}

/** Hiçbir şey çalmıyor: [height] kadar yerde bir cümle. */
@Composable
internal fun BoxScope.Quiet(modifier: Modifier = Modifier) = Text(
    stringResource(R.string.nothing_playing), modifier.align(Alignment.Center).padding(24.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
)

/** Çalan şarkının adı: 28, sığmazsa iki satır, sonra üç nokta. */
@Composable
internal fun lookTitle() = MaterialTheme.typography.headlineLarge.copy(fontSize = 28.sp, lineHeight = 34.sp)

/** Şeritteki ad. */
@Composable
internal fun lookName() = MaterialTheme.typography.titleMedium

/** [from] uzaklığından yerine gelir; [amount] 1 iken yerindedir. Çizerken okunur. */
internal fun Modifier.comes(x: Dp, y: Dp, amount: () -> Float): Modifier = graphicsLayer {
    val left = 1f - amount()
    translationX = x.toPx() * left
    translationY = y.toPx() * left
}

/** Sayfa telefonda sağ yarıdaydı; açılırken kendi yerine, sola kayar. */
internal fun Modifier.pageGlides(parts: LookParts, half: Dp): Modifier = if (!parts.opening.moves || parts.opening.full) this else comes(half, 0.dp, parts.opening.amount)

/** Yukarıdan aşağı koyulaşan perde: yazı kapağın üstünde de okunur. [from] ile [to] çizenin içinde, dp. */
internal fun Modifier.veil(color: Color, from: () -> Float, to: () -> Float): Modifier = drawBehind {
    val top = from().dp.toPx()
    val end = to().dp.toPx()
    drawRect(Brush.verticalGradient(0f to color.copy(alpha = 0f), 0.52f to color.copy(alpha = 0.8f), 1f to color, startY = top, endY = end), Offset(0f, top), Size(size.width, size.height - top))
}

/** Kapağın ekranda alabileceği en büyük boy: az pikselli kapak büyütülünce bulanıklaşmasın. */
@Composable
internal fun coverLimit(key: String?): Dp {
    val covers = LocalCovers.current
    val density = LocalDensity.current
    val pixels by produceState(KNOWN[key] ?: 1_080, key) {
        value = if (key == null) 0 else KNOWN[key] ?: withContext(Dispatchers.IO) {
            BitmapFactory.Options().apply { inJustDecodeBounds = true }.also { BitmapFactory.decodeFile(covers.large(key).path, it) }.let { minOf(it.outWidth, it.outHeight).coerceAtLeast(0) }
        }.also { KNOWN[key] = it }
    }
    return with(density) { (pixels * 2.2f).toDp() }
}

private val KNOWN = HashMap<String?, Int>()

/** Kenarı [part] kadar içeri doğru erir; çizerken okunur. */
internal fun Modifier.fadesSide(left: () -> Float = { 0f }, right: () -> Float = { 0f }, bottom: () -> Float = { 0f }): Modifier = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    val l = left()
    val r = right()
    val b = bottom()
    if (l > 0f) drawRect(Brush.horizontalGradient(0f to Color.Transparent, l to Color.Black), blendMode = BlendMode.DstIn)
    if (r > 0f) drawRect(Brush.horizontalGradient(1f - r to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
    if (b > 0f) drawRect(Brush.verticalGradient(1f - b to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
}

/**
 * Yuvarlak köşeli bir dikdörtgenden kendi boyuna açılan yüzey: mini oynatıcı büyüyüp yerine oturur. [from] çizenin
 * köşesine göre; içerik o dikdörtgene kırpılır ve zemini [color] olur.
 */
@Composable
internal fun Modifier.grows(color: Color, from: () -> Rect, round: Dp, amount: () -> Float): Modifier {
    val path = remember { Path() }
    return drawWithContent {
        val t = amount()
        if (t >= 1f) {
            drawRect(color)
            return@drawWithContent drawContent()
        }
        val start = from()
        val place = Rect(lerp(start.left, 0f, t), lerp(start.top, 0f, t), lerp(start.right, size.width, t), lerp(start.bottom, size.height, t))
        path.rewind()
        path.addRoundRect(RoundRect(place, CornerRadius(round.toPx() * (1f - segment(t, 0.5f, 1f)))))
        clipPath(path) { drawRect(color, place.topLeft, place.size); this@drawWithContent.drawContent() }
    }
}

/** Sol üst köşesi [x], [y] uzağında ve [side] boyundayken yerine büyür. */
internal fun Modifier.swells(x: Dp, y: Dp, side: Dp, whole: Dp, amount: () -> Float): Modifier = graphicsLayer {
    val t = amount()
    transformOrigin = TransformOrigin(0f, 0f)
    lerp(side / whole, 1f, t).let { scaleX = it; scaleY = it }
    translationX = x.toPx() * (1f - t)
    translationY = y.toPx() * (1f - t)
}

/** Mini oynatıcının yazısı: yeni yazı gelmeden söner, ikisi üst üste binmez. [from] mini oynatıcının sol kenarı. */
@Composable
internal fun MiniWords(parts: LookParts, left: Dp, high: Dp, drift: Dp) {
    val song = parts.song ?: return
    if (!parts.opening.running) return
    val p = parts.opening.amount
    Column(Modifier.at(left + 62.dp, high - 145.dp, 190.dp, 42.dp).graphicsLayer {
        alpha = 1f - segment(p(), 0.2f, 0.35f)
        translationX = drift.toPx() * segment(p(), 0f, 0.6f)
    }) {
        Text(song.title, color = Ink, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(song.artist.orEmpty(), color = Ink.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * Büyürken kapak: küçük resim söner, yerini bloğun bütün enini kaplayan kapak alır; yanında boş şerit kalmaz.
 * [x], [y] mini oynatıcının sol üstü, bloğun köşesine göre.
 */
@Composable
internal fun GrowingCover(parts: LookParts, x: Dp, y: Dp, whole: Dp, amount: () -> Float, cover: @Composable () -> Unit) {
    Box(Modifier.swells(x, y, 338.dp, whole, amount).graphicsLayer { alpha = segment(amount(), 0.05f, 0.4f) }) { cover() }
    if (parts.opening.running) SmallCover(parts.song?.coverKey, parts.song?.coverColor, Modifier.at(x + 6.dp, y + 6.dp, 44.dp, 44.dp).graphicsLayer {
        val t = amount()
        alpha = 1f - segment(t, 0.05f, 0.35f)
        translationX = -x.toPx() * t
        translationY = -y.toPx() * t
    }, RoundedCornerShape(22.dp))
}

/** Telefonun sekme çubuğu: açılırken yeni yerine kayar, zemini söner. [amount] yolun payı. */
@Composable
internal fun ComingTabs(parts: LookParts, modifier: Modifier, amount: () -> Float, settings: Boolean = false, names: Boolean = true) = Box(modifier) {
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = if (parts.opening.moves) 1f - segment(amount(), 0.6f, 1f) else 0f }.background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(32.dp)))
    TabsRow(parts, Modifier.fillMaxSize().padding(4.dp), settings = settings, back = false, names = names)
}

/** Verilen dikdörtgene koyar. */
internal fun Modifier.at(x: Dp, y: Dp, width: Dp, height: Dp): Modifier = offset(x, y).size(width, height)

/** Yalnız çizerken okunan saydamlık. */
internal fun Modifier.shown(amount: () -> Float): Modifier = graphicsLayer { alpha = amount().coerceIn(0f, 1f) }

/** Rengi [color] olan zemin; çizerken okunur. */
internal fun Modifier.ground(color: () -> Color): Modifier = drawBehind { drawRect(color()) }

private const val OFF = 0.5f
