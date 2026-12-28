package com.eren.muzik.ui.tablet

import com.eren.muzik.ui.motion.segment
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.runtime.SideEffect
import com.eren.muzik.ui.theme.ReadableColor
import com.eren.muzik.player.BeatMeter
import com.eren.muzik.ui.player.rememberBeatFlow
import com.eren.muzik.ui.player.rememberCoverClock
import com.eren.muzik.ui.player.rememberMeshColors
import com.eren.muzik.ui.player.LiquidGround
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.eren.muzik.R
import com.eren.muzik.data.PlayableSong
import com.eren.muzik.ui.dj.DjSaying
import com.eren.muzik.player.NowPlaying
import com.eren.muzik.player.RepeatMode
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.gesture.Haptics
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.components.LikeButton
import com.eren.muzik.ui.components.LocalCovers
import com.eren.muzik.ui.components.PlayButton
import com.eren.muzik.ui.components.WithSongColors
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.dj.DjStage
import com.eren.muzik.ui.player.LanguageBloom
import com.eren.muzik.ui.player.LiveLyric
import com.eren.muzik.ui.player.LyricBleed
import com.eren.muzik.ui.player.LyricsMenu
import com.eren.muzik.ui.player.LyricsPanel
import com.eren.muzik.ui.player.LyricsView
import com.eren.muzik.ui.player.PlayerActions
import com.eren.muzik.ui.player.ProgressLine
import com.eren.muzik.ui.player.SongTitle
import com.eren.muzik.ui.player.TranslateButton
import com.eren.muzik.ui.player.TranslationView

/** Yayılan oynatıcının öteki yarısında ne var. [COVER] yalnız masada: açıkken kapak zaten oynatıcının yarısındadır. */
internal enum class StageView(val label: Int) {
    COVER(R.string.stage_cover), LYRICS(R.string.stage_lyrics), QUEUE(R.string.queue);

    companion object {
        fun on(shape: TabletShape?): List<StageView> = if (shape == TabletShape.TABLETOP) entries else listOf(LYRICS, QUEUE)

        /** Masadan kalkınca kapak kendi yarısına döner, yeri söze kalır. */
        fun shown(view: StageView, shape: TabletShape?): StageView = if (view in on(shape)) view else LYRICS
    }
}

/**
 * Büyük ekranda oynatıcı bütün ekrana yayılınca kapağın karşısındaki yarı: sözler ya da sıra. Zemini yoktur, iki yarının
 * arkasındaki tek zemin görünür. Düğmeleri altta, başparmağın altındadır; masadaysa kıvrımın altına, [DeskPlayer]'a iner.
 */
@Composable
internal fun PlayerStage(
    view: StageView,
    shape: TabletShape,
    song: PlayableSong,
    isPlaying: Boolean,
    lyrics: LyricsView,
    translation: TranslationView,
    liveMs: () -> Long,
    beatPercent: Int,
    left: Boolean,
    saying: DjSaying?,
    lyricLine: Boolean,
    actions: PlayerActions,
    unfold: Unfold,
    /** Ne kadar açıldı; çizerken okunur. */
    turn: () -> Float,
    onView: (StageView) -> Unit,
    onClose: () -> Unit,
    queue: @Composable (Modifier) -> Unit,
) = BoxWithConstraints(
    // Altında kalan sayfaya dokunulmasın.
    Modifier.fillMaxSize().pointerInput(Unit) {}
        // Plak kapağının iç yüzü gibi menteşeden açılır; masada üst yarı ayağa kalkar.
        .swings(if (shape == TabletShape.TABLETOP || shape == TabletShape.PORTRAIT) Hinge.BOTTOM else if (left) Hinge.LEFT else Hinge.RIGHT, amount = turn).padding(top = topInset()),
) {
    val desk = shape == TabletShape.TABLETOP
    val bar = if (desk) 0.dp else StageBar + Gap * 2 + if (shape == TabletShape.PORTRAIT) 0.dp else bottomInset()
    val room = maxHeight
    CompositionLocalProvider(LocalContentColor provides Color.White) {
        Crossfade(view, Modifier.fillMaxSize(), Motion.fade(), label = "sahne") { now ->
            when (now) {
                StageView.COVER -> StageCover(song, isPlaying, lyrics, translation, liveMs, saying, lyricLine, actions, unfold, turn)
                StageView.LYRICS -> Box(Modifier.fillMaxSize()) {
                    val end = with(LocalDensity.current) { (room - bar).toPx() }
                    LyricsPanel(
                        lyrics, translation, liveMs, isPlaying, actions.seek, actions.lyrics, above = (room - bar) * 0.3f, bottomPx = { end },
                        Modifier.fillMaxSize().padding(horizontal = ((this@BoxWithConstraints.maxWidth - 720.dp) / 2).coerceAtLeast(12.dp)),
                    )
                }
                StageView.QUEUE -> WithSongColors(glass = true) { queue(Modifier.align(Alignment.TopCenter).widthIn(max = 720.dp).fillMaxHeight().padding(top = Gap, bottom = bar)) }
            }
        }
        if (!desk) Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(Gap, Gap, Gap, bar - StageBar - Gap).height(StageBar), Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
        ) {
            // Kapat hep dış kenarda, sekmelerin durduğu köşededir.
            // Tablette sekmelerin geri düğmesi aynı işi görür.
            val close = @Composable { if (shape == TabletShape.BOOK) CloseStage(onClose) }
            val tools = @Composable { Box(Modifier.weight(1f), if (left) Alignment.CenterStart else Alignment.CenterEnd) { LyricTools(view, lyrics, translation, beatPercent, liveMs, actions) } }
            if (left) tools() else close()
            StageTabs(StageView.on(shape), view, onView)
            if (left) close() else tools()
        }
        if (view == StageView.LYRICS) LanguageBloom(translation, MaterialTheme.colorScheme.surfaceContainerHighest, actions.lyrics.downloadLanguages, actions.lyrics.dismissLanguages)
    }
}

/** Masada üst yarı: yalnız bakmak için. Söz varsa kapağın yanında, yer dikse altında söylenen satır. */
@Composable
private fun StageCover(
    song: PlayableSong, isPlaying: Boolean, lyrics: LyricsView, translation: TranslationView, liveMs: () -> Long, saying: DjSaying?, lyricLine: Boolean, actions: PlayerActions, unfold: Unfold,
    turn: () -> Float,
) = BoxWithConstraints(Modifier.fillMaxSize().padding(24.dp, Gap, 24.dp, 20.dp)) {
    val speaking = animateFloatAsState(if (saying != null) 1f else 0f, Motion.colorFlow(), label = "dj")
    var last by remember { mutableStateOf(saying) }
    LaunchedEffect(saying) { if (saying != null) last = saying }
    val sings = lyricLine && lyrics.saved?.lyrics != null
    val aside = sings && maxWidth >= maxHeight * 1.7f
    val side = minOf(if (sings && !aside) maxHeight - LineHigh else maxHeight, maxWidth).coerceAtLeast(96.dp)
    // Yarı daha dönerken ölçülen yer yanlış olurdu; uçan plak hesaplanan yere iner.
    val top = topInset() + Gap
    val center = if (aside) DpOffset(24.dp + side / 2, top + maxHeight / 2) else DpOffset(24.dp + maxWidth / 2, top + (maxHeight - side - if (sings) LineHigh else 0.dp) / 2 + side / 2)
    SideEffect { unfold.inPanel = null; unfold.placed = CoverSpot(center, side) }
    val out by animateFloatAsState(if (isPlaying) 1f else 0f, if (Motion.enabled) spring(dampingRatio = 0.72f, stiffness = 60f) else snap(), label = "plak")
    // Kapak yerleşince plak çıkar.
    val peek = { out * segment(turn(), 0.72f, 1f) }
    val spin = rememberCoverClock(isPlaying)
    val ink = song.coverColor?.let { Color(ReadableColor.ambient(it)) } ?: Color(0xFF26262B)
    val cover = @Composable {
        val covers = LocalCovers.current
        Box(
            Modifier.graphicsLayer {
                // Plak yana çıkınca ikisi birlikte ortada kalsın.
                if (!aside) translationX = -side.toPx() * PEEK / 2 * peek()
                // Uçan plak inene kadar kapak görünmez.
                if (unfold.from != null && unfold.running) alpha = segment(unfold.amount.value, 0.66f, 0.86f)
            },
        ) {
        Box(Modifier.size(side).graphicsLayer { translationX = side.toPx() * PEEK * peek() }.padding(side * 0.03f)) {
            Canvas(Modifier.fillMaxSize()) {
                val radius = size.minDimension / 2
                drawCircle(Color(0xFF0B0B0D), radius)
                for (i in 0..9) drawCircle(Color.White.copy(alpha = if (i % 3 == 0) 0.10f else 0.05f), radius * (0.46f + i * 0.055f), style = Stroke(1.dp.toPx()))
                // Işık plağın üstünde durur, plak altında döner.
                drawCircle(Brush.sweepGradient(0f to Color.Transparent, 0.10f to Color.White.copy(alpha = 0.16f), 0.2f to Color.Transparent, 0.5f to Color.Transparent, 0.6f to Color.White.copy(alpha = 0.16f), 0.7f to Color.Transparent, 1f to Color.Transparent), radius)
                drawCircle(ink, radius * 0.4f)
            }
            Cover(song.coverKey, song.coverColor, Modifier.align(Alignment.Center).size(side * 0.36f).graphicsLayer { rotationZ = spin.value * 72f % 360f }, shape = CircleShape)
            Box(Modifier.align(Alignment.Center).size(8.dp).background(Color(0xFF0B0B0D), CircleShape))
        }
        AnimatedContent(
            song, Modifier.size(side),
            contentKey = { it.coverKey ?: it.id },
            transitionSpec = { (fadeIn(Motion.colorFlow()) + scaleIn(Motion.colorFlow(), 0.94f)) togetherWith (fadeOut(Motion.colorFlow()) + scaleOut(Motion.colorFlow(), 1.04f)) }, label = "kapak",
        ) { shown ->
            Box(Modifier.fillMaxSize().shadow(24.dp, StageCorner).clip(StageCorner)) {
                Cover(shown.coverKey, shown.coverColor, Modifier.fillMaxSize(), shape = StageCorner)
                shown.coverKey?.let { AsyncImage(covers.large(it), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            }
        }
        }
    }
    val line = @Composable { place: Modifier -> LiveLyric(lyrics, translation, liveMs, isPlaying, actions.toggleLyrics, place, big = aside, place = if (aside) Alignment.CenterStart else Alignment.TopStart) }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - speaking.value }, Alignment.Center) {
        if (aside) Row(Modifier.fillMaxSize(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) { cover(); line(Modifier.graphicsLayer { translationX = side.toPx() * PEEK * peek() }.padding(end = side * PEEK).weight(1f).height(minOf(side, 220.dp))) }
        else Column(horizontalAlignment = Alignment.CenterHorizontally) { cover(); if (sings) line(Modifier.width(side + 40.dp).height(LineHigh)) }
    }
    if (speaking.value > 0f) (saying ?: last)?.let { DjStage(it, saying != null, speaking, Modifier.fillMaxSize()) }
}

/** Masada alt yarı: uzaktan da basılsın diye iri düğmeler. Üst yarıda ne görüneceği de buradan seçilir. */
@Composable
internal fun DeskPlayer(
    song: PlayableSong,
    now: NowPlaying,
    index: Int,
    view: StageView,
    lyrics: LyricsView,
    translation: TranslationView,
    beatPercent: Int,
    positionMs: () -> Long,
    liveMs: () -> Long,
    haptics: Haptics,
    actions: PlayerActions,
    turn: () -> Float,
    onView: (StageView) -> Unit,
    onClose: () -> Unit,
) = BoxWithConstraints(Modifier.fillMaxSize().padding(24.dp, 16.dp, 24.dp, Gap + bottomInset())) {
    val click = { action: () -> Unit -> { haptics.click(); action() } }
    // Alçak yarıda düğmeler sıkışmasın.
    val play = if (maxHeight < 320.dp) 84.dp else 108.dp
    val beside = play * 0.8f
    CompositionLocalProvider(LocalContentColor provides Color.White) {
        Column(Modifier.align(Alignment.Center).widthIn(max = 720.dp).fillMaxSize(), Arrangement.SpaceBetween, Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().dropsIn(turn, 0.18f, 0.6f), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                SongTitle(song, now, index, actions.openArtist, Modifier.weight(1f))
                LikeButton(song.id, song.liked, Color.White, onClick = { haptics.confirm(); actions.like() }, modifier = Modifier.size(56.dp))
            }
            ProgressLine(positionMs, song.durationMs, Color.White, actions.seek, Modifier.fillMaxWidth().dropsIn(turn, 0.28f, 0.7f))
            // Düğmeler ortadan kenarlara doğru sırayla gelir.
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Box(Modifier.dropsIn(turn, 0.58f, 0.96f)) { Toggle(R.drawable.ic_shuffle, if (now.shuffle) R.string.shuffle_on else R.string.shuffle_off, now.shuffle, click(actions.shuffle)) }
                Box(Modifier.dropsIn(turn, 0.48f, 0.88f)) { IconAction(R.drawable.ic_previous, stringResource(R.string.previous), click(actions.previous), size = beside, iconSize = beside * 0.66f) }
                Box(Modifier.dropsIn(turn, 0.38f, 0.8f)) { PlayButton(now.isPlaying, Color.Transparent, Color.White, play, click(actions.toggle), connecting = now.connecting) }
                Box(Modifier.dropsIn(turn, 0.48f, 0.88f)) { IconAction(R.drawable.ic_next, stringResource(R.string.next), click(actions.next), size = beside, iconSize = beside * 0.66f) }
                val repeat = when (now.repeat) { RepeatMode.OFF -> R.string.repeat_off; RepeatMode.ALL -> R.string.repeat_all; RepeatMode.ONE -> R.string.repeat_one }
                Box(Modifier.dropsIn(turn, 0.58f, 0.96f)) { Toggle(if (now.repeat == RepeatMode.ONE) R.drawable.ic_repeat_one else R.drawable.ic_repeat, repeat, now.repeat != RepeatMode.OFF, click(actions.repeat)) }
            }
            Row(Modifier.fillMaxWidth().height(StageBar).dropsIn(turn, 0.62f, 1f), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { CloseStage(onClose) }
                StageTabs(StageView.entries, view, onView)
                Box(Modifier.weight(1f), Alignment.CenterEnd) { LyricTools(view, lyrics, translation, beatPercent, liveMs, actions) }
            }
        }
    }
}

@Composable
private fun Toggle(icon: Int, label: Int, on: Boolean, onClick: () -> Unit) = IconAction(icon, stringResource(label), onClick, size = 60.dp, iconSize = 28.dp, tint = if (on) Color.White else Color.White.copy(alpha = 0.5f))

@Composable
private fun CloseStage(onClose: () -> Unit) = IconAction(R.drawable.ic_close, stringResource(R.string.stage_close), onClose, Modifier.background(Color.Black.copy(alpha = 0.28f), CircleShape), size = StageBar)

/** Sözler ya da Sıra; masada Kapak da. */
@Composable
private fun StageTabs(views: List<StageView>, selected: StageView, onView: (StageView) -> Unit) = Row(
    Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.28f)).padding(5.dp), Arrangement.spacedBy(2.dp), Alignment.CenterVertically,
) {
    views.forEach { view ->
        val on = view == selected
        val ground by animateColorAsState(if (on) Color.White else Color.Transparent, Motion.defaultEffects(), label = "sahne düğmesi")
        val ink by animateColorAsState(if (on) Color.Black else Color.White, Motion.defaultEffects(), label = "sahne yazısı")
        Box(Modifier.clip(CircleShape).background(ground).selectable(on, role = Role.Tab) { onView(view) }.heightIn(min = StageBar - 10.dp).padding(horizontal = 20.dp), Alignment.Center) {
            Text(stringResource(view.label), color = ink, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

/** Çeviri ve söz ayarları; yalnız söz görünürken. */
@Composable
private fun LyricTools(view: StageView, lyrics: LyricsView, translation: TranslationView, beatPercent: Int, liveMs: () -> Long, actions: PlayerActions) {
    val saved = lyrics.saved
    if (view != StageView.LYRICS || saved?.lyrics == null) return
    Row(Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.28f)).padding(4.dp), Arrangement.spacedBy(2.dp)) {
        TranslateButton(translation, actions.lyrics.translate)
        LyricsMenu(saved, translation, beatPercent, liveMs, actions.lyrics)
    }
}

/** Yayılan oynatıcının iki yarının arkasından geçen tek zemini. */
@Composable
internal fun StageGround(song: PlayableSong, isPlaying: Boolean, beat: BeatMeter, beatPercent: Int) = Box(Modifier.fillMaxSize().background(Color(ReadableColor.background(song.coverColor ?: 0xFF4A4946.toInt())))) {
    LiquidGround(rememberMeshColors(song.coverKey, song.coverColor, exact = true, atOnce = true), song.id, rememberCoverClock(isPlaying), rememberBeatFlow(beat, beatPercent, isPlaying)) { 1f }
}

/** Plağın kapağından çıkan payı. */
private const val PEEK = 0.38f
private val StageBar = 56.dp
private val StageCorner = RoundedCornerShape(28.dp)

/** Söylenen satırın yeri; altında ve üstünde gölgenin payı. */
private val LineHigh: Dp = 78.dp + LyricBleed * 2
