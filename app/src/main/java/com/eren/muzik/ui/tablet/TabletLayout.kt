package com.eren.muzik.ui.tablet

import com.eren.muzik.ui.components.mixIndex
import com.eren.muzik.ui.components.GlowPill
import com.eren.muzik.ui.components.LocalMaking
import androidx.compose.ui.unit.sp
import com.eren.muzik.ui.player.LocalMixing
import com.eren.muzik.ui.player.MixingLine
import com.eren.muzik.ui.player.BeatFlow
import com.eren.muzik.ui.dj.DjHorizon
import com.eren.muzik.ui.player.LyricBleed
import com.eren.muzik.ui.player.LiveLyric
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.DpOffset
import kotlinx.coroutines.flow.Flow
import com.eren.muzik.ui.player.rememberFlowingColor
import com.eren.muzik.ui.player.rememberCoverPagerState
import com.eren.muzik.ui.player.SongTitle
import com.eren.muzik.ui.player.MixingCovers
import com.eren.muzik.ui.player.FollowSongEnd
import com.eren.muzik.ui.player.Ambient
import com.eren.muzik.ui.components.MeltTop
import com.eren.muzik.ui.components.MeltHeight
import com.eren.muzik.player.QueueState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.drawBehind
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.LaunchedEffect
import com.eren.muzik.ui.dj.DjStage
import com.eren.muzik.ui.dj.DjSaying
import androidx.compose.ui.draw.clipToBounds
import com.eren.muzik.ui.components.Fold
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.expandHorizontally
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.mediaQuery
import androidx.compose.ui.UiMediaScope
import androidx.compose.ui.ExperimentalMediaQueryApi
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.material3.LocalContentColor
import com.eren.muzik.R
import com.eren.muzik.data.PlayableSong
import com.eren.muzik.player.NowPlaying
import com.eren.muzik.player.RepeatMode
import com.eren.muzik.ui.Tab
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.components.LikeButton
import com.eren.muzik.ui.components.MenuSheet
import com.eren.muzik.ui.components.PlayButton
import com.eren.muzik.ui.components.SheetLine
import com.eren.muzik.ui.components.drawRecord
import com.eren.muzik.ui.gesture.Haptics
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.player.LanguageBloom
import com.eren.muzik.ui.player.LiquidGround
import com.eren.muzik.ui.player.LyricsMenu
import com.eren.muzik.ui.player.LyricsPanel
import com.eren.muzik.ui.player.LyricsView
import com.eren.muzik.ui.player.PlayerActions
import com.eren.muzik.ui.player.TranslateButton
import com.eren.muzik.ui.player.TranslationView
import com.eren.muzik.ui.player.formatTime
import com.eren.muzik.ui.player.rememberBeatFlow
import com.eren.muzik.ui.player.rememberCoverClock
import com.eren.muzik.ui.player.rememberMeshColors
import com.eren.muzik.ui.theme.ReadableColor
import com.eren.muzik.player.BeatMeter

/** Büyük ekran düzeni; telefonda ve kapalı katlanabilirde null. */
internal enum class TabletShape {
    /** Tablet: yanda sekmeler, sonra katlanabilirdeki gibi yan yana iki eşit sayfa. */
    WIDE,

    /** Dar ve dik tablet: iki sayfa sığmaz, oynatıcı altta bant. */
    PORTRAIT,

    /** Açık katlanabilir: kıvrımın iki yanında telefon genişliğinde iki sayfa. */
    BOOK,

    /** Yarı açık, masada duran katlanabilir: üst yarı bakmak, alt yarı dokunmak için. */
    TABLETOP;

    companion object {
        /** Ölçüler dp. [tabletop] kıvrım yatay ve yarı açık, [book] kıvrım dikey ve yarı açık. */
        fun of(width: Float, height: Float, tabletop: Boolean, book: Boolean): TabletShape? = when {
            minOf(width, height) < 600 -> null
            tabletop -> TABLETOP
            // Kareye yakın geniş ekran yalnız katlanabilirlerde vardır; ikiye bölününce iki yan da telefon eninde kalır.
            book || width >= 660 && width / height in 0.76f..1.22f -> BOOK
            // Sekmelerden kalan yer ikiye bölününce iki yan da telefon eninde kalmalı.
            width >= 780 -> WIDE
            else -> PORTRAIT
        }
    }
}

@Composable
internal fun rememberTabletShape(): TabletShape? {
    val size = LocalWindowInfo.current.containerSize
    val tabletop = rememberTabletop()
    val book = rememberBook()
    return with(LocalDensity.current) { TabletShape.of(size.width.toDp().value, size.height.toDp().value, tabletop, book) }
}

/** Kıvrım yatay ve ekran yarı açık mı? */
@OptIn(ExperimentalMediaQueryApi::class)
@Composable
internal fun rememberTabletop(): Boolean = mediaQuery { windowPosture.isTabletop }

@OptIn(ExperimentalMediaQueryApi::class)
@Composable
private fun rememberBook(): Boolean = mediaQuery { windowPosture.folds.any { it.state == UiMediaScope.FoldState.HalfOpened && it.orientation == UiMediaScope.FoldOrientation.Vertical } }

/**
 * Tableti iki elle, alt köşelerinden tutarken dokunulan her şey başparmakların altında: bir köşede sekmeler ve geri,
 * ötekinde kadran. Yukarısı yalnız bakılacak şeyler içindir. Tablette ve açık katlanabilirde yan yana iki eşit sayfa
 * (sekmeler tablette yanda, katlanabilirde altta), dar tablette oynatıcı altta bant.
 * Katlanabilirde hiçbir düğme kıvrımın üstüne gelmez. [left] solak: iki köşe yer değiştirir. [touched] dokunulan yan.
 * [unfold] katlanabilir açılırken geçiş.
 */
@Composable
internal fun TabletFrame(shape: TabletShape, left: Boolean, unfold: Unfold, touched: (Fold.Side) -> Unit, tabs: @Composable (wide: Boolean) -> Unit, player: @Composable (Modifier) -> Unit, content: @Composable () -> Unit) {
    when (shape) {
        TabletShape.WIDE -> Row(Modifier.fillMaxSize()) {
            val side = @Composable { Box(Modifier.width(TabsWidth).fillMaxHeight().landingTabs(unfold), Alignment.BottomCenter) { tabs(false) } }
            val now = @Composable { player(Modifier.weight(1f).padding(Gap, topInset(), Gap, Gap + bottomInset()).fillMaxHeight()) }
            if (left) now() else side()
            Box(Modifier.weight(1f).fillMaxHeight().settling(unfold, if (left) -1 else 1).clipToBounds()) { content() }
            if (left) side() else now()
        }
        TabletShape.BOOK -> Row(
            Modifier.fillMaxSize().pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    touched(if (down.position.x < size.width / 2) Fold.Side.LEFT else Fold.Side.RIGHT)
                }
            },
        ) {
            val now = @Composable { player(Modifier.weight(1f).padding(Gap, topInset(), Gap, Gap + bottomInset()).fillMaxHeight()) }
            if (left) now()
            Box(Modifier.weight(1f).fillMaxHeight().settling(unfold, if (left) -1 else 1).clipToBounds()) {
                content()
                // Dış kenara yaslı: kıvrıma yakın düğmeye uzanmak zordur.
                Box(Modifier.align(if (left) Alignment.BottomEnd else Alignment.BottomStart).landingTabs(unfold).padding(horizontal = Gap)) { tabs(true) }
            }
            if (!left) now()
        }
        TabletShape.PORTRAIT, TabletShape.TABLETOP -> Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth().settling(unfold, 0).clipToBounds()) { content() }
            Row(
                Modifier.fillMaxWidth().then(if (shape == TabletShape.TABLETOP) Modifier.weight(1f) else Modifier.height(DialSize + Gap * 2 + bottomInset())),
                verticalAlignment = Alignment.Bottom,
            ) {
                if (!left) Box(Modifier.width(TabsWidth).landingTabs(unfold), Alignment.BottomCenter) { tabs(false) }
                player(Modifier.weight(1f).padding(Gap, Gap, Gap, Gap + bottomInset()).fillMaxHeight())
                if (left) Box(Modifier.width(TabsWidth).landingTabs(unfold), Alignment.BottomCenter) { tabs(false) }
            }
        }
    }
}

/** Yan yana sekmelerin sayfanın altında kapladığı yer. */
@Composable
internal fun wideTabsHeight(): Dp = 80.dp + Gap + bottomInset()

/** Sistemin çubuğu ya da tabletin görev çubuğu; paneller ve sekmeler hep üstünde, aynı çizgide biter. */
@Composable
internal fun bottomInset(): Dp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

/** Paneller saatin altında başlar; yazı ve kapak onunla üst üste binmez. */
@Composable
private fun topInset(): Dp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding().coerceAtLeast(Gap)

/** Alt köşede sekmeler; açık sayfa varsa en uçta geri. Alt alta 76 x 68 ve sonda Ayarlar; [wide] ise yan yana, Ayarlar sığmaz. */
@Composable
internal fun ThumbTabs(selected: Tab, accent: Color, onBack: (() -> Unit)?, wide: Boolean, inSettings: Boolean, onSettings: () -> Unit, onSelect: (Tab) -> Unit) {
    val panel = Modifier.padding(bottom = Gap + bottomInset()).clip(RoundedCornerShape(PanelCorner)).background(MaterialTheme.colorScheme.surfaceContainerLow).padding(6.dp)
    val back = @Composable { IconAction(R.drawable.ic_back, stringResource(R.string.back), { onBack?.invoke() }, size = 68.dp, iconSize = 28.dp) }
    val button = @Composable { icon: Int, label: Int, isOn: Boolean, onClick: () -> Unit ->
        val ground by animateColorAsState(if (isOn) accent else Color.Transparent, Motion.defaultEffects(), label = "sekme zemini")
        val tint = if (isOn) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
        Column(
            // Panelin köşesi 36 - boşluk 6.
            Modifier.size(76.dp, 68.dp).clip(RoundedCornerShape(PanelCorner - 6.dp)).background(ground).selectable(isOn, role = Role.Tab, onClick = onClick),
            Arrangement.spacedBy(4.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
        ) {
            Icon(painterResource(icon), null, Modifier.size(26.dp), tint = tint)
            Text(stringResource(label), style = MaterialTheme.typography.labelMedium, color = tint, maxLines = 1)
        }
    }
    // Ayarlar açıkken altındaki sekme değil o yanar.
    val tabs = @Composable { Tab.shown.forEach { tab -> button(tab.icon, tab.label, tab == selected && (wide || !inSettings)) { onSelect(tab) } } }
    if (wide) Row(panel, verticalAlignment = Alignment.CenterVertically) {
        AnimatedVisibility(onBack != null, enter = expandHorizontally(Motion.defaultSpatial()) + fadeIn(Motion.fade()), exit = shrinkHorizontally(Motion.defaultSpatial()) + fadeOut(Motion.fade())) { back() }
        tabs()
    } else Column(panel, horizontalAlignment = Alignment.CenterHorizontally) {
        AnimatedVisibility(onBack != null, enter = expandVertically(Motion.defaultSpatial()) + fadeIn(Motion.fade()), exit = shrinkVertically(Motion.defaultSpatial()) + fadeOut(Motion.fade())) { back() }
        tabs()
        button(R.drawable.ic_settings, R.string.settings, inSettings, onSettings)
    }
}

/** Oynatıcı: üstte kapak ve ad, alt köşede [ThumbDial]. Yer dikse kapak kadranın yanına geçer. */
@Composable
internal fun TabletPlayer(
    song: PlayableSong?,
    now: NowPlaying,
    queue: QueueState,
    songOf: (Long) -> Flow<PlayableSong?>,
    positionMs: () -> Long,
    liveMs: () -> Long,
    left: Boolean,
    lyricsOpen: Boolean,
    sleepOn: Boolean,
    /** Şarkı bitince duracak. */
    sleepAtEnd: Boolean,
    haptics: Haptics,
    /** DJ konuşuyorsa söylediği; kapağın yerini alır. */
    saying: DjSaying?,
    /** Şarkı yoksa null. */
    actions: PlayerActions?,
    /** Kapağın altında söylenen satır; kapalıysa null. */
    lyricLine: Pair<LyricsView, TranslationView>?,
    /** Katlanabilir açılırken kapağın geldiği yer buradan okunur. */
    unfold: Unfold,
    modifier: Modifier,
) {
    val mixing = LocalMixing.current
    val mixed = animateFloatAsState(if (mixing.on) 1f else 0f, Motion.colorFlow(), label = "karışım")
    val plain = MaterialTheme.colorScheme.surfaceContainerLow
    val cover = rememberCoverPagerState(queue, haptics)
    val colors = remember { mutableStateMapOf<Long, Color>() }
    val covers = remember { mutableStateMapOf<Long, String>() }
    val background = rememberFlowingColor(cover, song?.coverColor?.let { Color(ReadableColor.ambient(it)) } ?: plain) { page -> queue.items.getOrNull(page)?.let { colors[it.id] } }
    FollowSongEnd(
        cover.mix, (queue.currentIndex + 1).takeIf { it in queue.items.indices } ?: -1, song?.durationMs ?: 0, now.isPlaying,
        allowed = song != null && now.repeat != RepeatMode.ONE && !sleepAtEnd, liveMs,
    )
    BoxWithConstraints(modifier.revealing(unfold).clip(RoundedCornerShape(PanelCorner)).drawBehind { drawRect(background.value) }) {
        if (song == null || actions == null) {
            Column(Modifier.fillMaxSize().padding(24.dp), Arrangement.spacedBy(20.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                Canvas(Modifier.size(140.dp)) { drawRecord(center, size.minDimension / 2, plain) }
                Text(stringResource(R.string.nothing_playing), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            }
            return@BoxWithConstraints
        }
        var menu by remember { mutableStateOf(false) }
        val tall = maxHeight > maxWidth
        Ambient(cover, { page -> queue.items.getOrNull(page)?.let { covers[it.id] } }, song.coverKey, Modifier)
        val panel = maxWidth
        // Kadranın yanı adı alacak kadar genişse ad oraya iner, kapağa yer kalır.
        val beside = tall && panel >= 500.dp
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            // Kapak panelin tepesine dayanır, altı ada doğru erir. Yanda duruyorsa üstteki erime payı dışarıda kalır.
            val width = if (tall) panel else panel - DialSize
            val side = minOf(width, if (beside) maxHeight - DialSize - MeltTop - MeltHeight + 24.dp else if (tall) maxHeight - DialSize - MeltTop - MeltHeight - 52.dp else maxHeight - MeltHeight - 74.dp).coerceAtLeast(72.dp)
            val above = if (tall) 0.dp else MeltTop
            val spot = CoverSpot(DpOffset(if (!tall && left) panel - width / 2 else width / 2, MeltTop - above + side / 2), side)
            val density = LocalDensity.current
            Spacer(
                Modifier.fillMaxSize().onGloballyPositioned {
                    val at = it.positionInRoot()
                    unfold.inPanel = spot
                    unfold.placed = with(density) { spot.copy(center = spot.center + DpOffset(at.x.toDp(), at.y.toDp())) }
                },
            )
            val words = @Composable { wide: Modifier ->
                Row(wide, verticalAlignment = Alignment.CenterVertically) {
                    SongTitle(song, now, queue.currentIndex, actions.openArtist, Modifier.weight(1f))
                    if (!beside) IconAction(R.drawable.ic_more, stringResource(R.string.more), { menu = true }, size = 56.dp)
                }
            }
            val speaking = animateFloatAsState(if (saying != null) 1f else 0f, Motion.colorFlow(), label = "dj")
            var last by remember { mutableStateOf(saying) }
            LaunchedEffect(saying) { if (saying != null) last = saying }
            if (speaking.value > 0f) DjHorizon(
                song.coverKey, song.coverColor, now.isPlaying, saying != null, working = false, (saying ?: last)?.word ?: 0, (saying ?: last)?.line, remember { BeatFlow() },
                Modifier.fillMaxSize().graphicsLayer { alpha = speaking.value },
            )
            Box(Modifier.align(if (!tall && left) Alignment.TopEnd else Alignment.TopStart).width(width).height(MeltTop + side + MeltHeight + (if (beside) 0.dp else 60.dp) - above)) {
                Box(
                    Modifier.offset(y = -above).requiredHeight(MeltTop + side + MeltHeight).align(Alignment.TopCenter).graphicsLayer {
                        alpha = 1f - speaking.value
                        compositingStrategy = CompositingStrategy.Offscreen
                    }.drawWithContent {
                        drawContent()
                        // Kadranın yanında sert kenar kalmasın.
                        if (!tall) drawRect(Brush.horizontalGradient(if (left) listOf(Color.Transparent, Color.Black) else listOf(Color.Black, Color.Transparent), startX = if (left) 0f else size.width * 0.62f, endX = if (left) size.width * 0.38f else size.width), blendMode = BlendMode.DstIn)
                    },
                ) {
                    MixingCovers(cover, queue, song, songOf, side, narrow = side < width, { 1f }, Modifier) { itemId, shown ->
                        colors[itemId] = shown.coverColor?.let { Color(ReadableColor.ambient(it)) } ?: plain
                        covers[itemId] = shown.coverKey.orEmpty()
                    }
                }
                (saying ?: last)?.takeIf { speaking.value > 0f }?.let {
                    DjStage(it, saying != null, speaking, Modifier.fillMaxWidth().height(MeltTop + side + MeltHeight - above))
                }
                val lineSlot = Modifier.align(Alignment.BottomStart).padding(bottom = if (beside) 0.dp else 72.dp - LyricBleed).height(66.dp + LyricBleed * 2)
                if (saying == null) Box(lineSlot.fillMaxWidth().padding(horizontal = 20.dp, vertical = LyricBleed).graphicsLayer { alpha = 1f - speaking.value }, Alignment.BottomStart) { MixingLine(mixing, 28.sp) }
                if (lyricLine != null && !lyricsOpen && saying == null) LiveLyric(
                    lyricLine.first, lyricLine.second, liveMs, now.isPlaying, actions.toggleLyrics,
                    lineSlot.graphicsLayer { alpha = 1f - maxOf(speaking.value, mixed.value) },
                )
                // Üç nokta kadranın en üst düğmesiyle aynı hizada.
                if (!beside) words(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(60.dp).padding(start = 20.dp, end = 18.dp))
            }
            if (beside) Column(
                Modifier.align(if (left) Alignment.BottomEnd else Alignment.BottomStart).width(panel - DialSize).padding(start = if (left) 0.dp else 20.dp, end = if (left) 20.dp else 0.dp, bottom = 20.dp),
                Arrangement.spacedBy(18.dp),
            ) {
                words(Modifier.fillMaxWidth())
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                    Clock(positionMs, song.durationMs, Modifier)
                    IconAction(R.drawable.ic_more, stringResource(R.string.more), { menu = true }, size = 56.dp)
                }
            } else if (tall) Clock(positionMs, song.durationMs, Modifier.align(if (left) Alignment.BottomEnd else Alignment.BottomStart).padding(20.dp))
            val making = LocalMaking.current
            AnimatedVisibility(making != null, Modifier.align(if (left) Alignment.TopStart else Alignment.TopEnd).padding(22.dp), enter = fadeIn(Motion.defaultEffects()), exit = fadeOut(Motion.fade())) {
                GlowPill(stringResource(R.string.mix_making), mixIndex(remember { making.orEmpty() }))
            }
            val click = { action: () -> Unit -> { haptics.click(); action() } }
            Box(Modifier.align(if (left) Alignment.BottomStart else Alignment.BottomEnd)) {
                ThumbDial(
                    positionMs, song.durationMs, left, actions.seek,
                    play = { PlayButton(now.isPlaying, Color.White, background.value, 100.dp, click(actions.toggle), connecting = now.connecting) },
                    around = listOf(
                        { IconAction(R.drawable.ic_queue, stringResource(R.string.queue), actions.openQueue, size = DialButton) },
                        { IconAction(R.drawable.ic_previous, stringResource(R.string.previous), click(actions.previous), size = DialButton, iconSize = 36.dp) },
                        { LikeButton(song.id, song.liked, Color.White, onClick = { haptics.confirm(); actions.like() }, modifier = Modifier.size(DialButton)) },
                        { IconAction(R.drawable.ic_next, stringResource(R.string.next), click(actions.next), size = DialButton, iconSize = 36.dp) },
                        {
                            IconAction(
                                R.drawable.ic_lyrics, stringResource(if (lyricsOpen) R.string.lyrics_close else R.string.lyrics_open), actions.toggleLyrics,
                                if (lyricsOpen) Modifier.background(Color.White, CircleShape) else Modifier, size = DialButton, tint = if (lyricsOpen) Color.Black else Color.White,
                            )
                        },
                    ),
                )
            }
        }
        if (menu) {
            fun line(icon: Int, text: String, action: () -> Unit) = SheetLine(icon, text, onClick = action)
            MenuSheet(
                song.title,
                listOfNotNull(
                    actions.dj?.let { line(R.drawable.ic_smart, stringResource(R.string.dj_change), it) },
                    line(R.drawable.ic_shuffle, stringResource(if (now.shuffle) R.string.shuffle_on else R.string.shuffle_off), actions.shuffle),
                    line(
                        if (now.repeat == RepeatMode.ONE) R.drawable.ic_repeat_one else R.drawable.ic_repeat,
                        stringResource(
                            when (now.repeat) {
                                RepeatMode.OFF -> R.string.repeat_off
                                RepeatMode.ALL -> R.string.repeat_all
                                RepeatMode.ONE -> R.string.repeat_one
                            },
                        ),
                        actions.repeat,
                    ),
                    line(if (sleepOn) R.drawable.ic_moon_filled else R.drawable.ic_moon, stringResource(R.string.sleep_timer), actions.openSleep),
                    line(R.drawable.ic_smart, stringResource(R.string.radio_from_song), actions.mix),
                    line(R.drawable.ic_playlist_add, stringResource(R.string.add_to_playlist), actions.addToPlaylist),
                    line(R.drawable.ic_note, stringResource(R.string.open_artist), actions.openArtist),
                    line(R.drawable.ic_download, stringResource(R.string.download), actions.download).takeIf { song.online },
                    line(R.drawable.ic_remove, stringResource(if (song.neverPlay) R.string.allow_play else R.string.never_play), actions.neverPlay),
                ),
                onDismiss = { menu = false },
            )
        }
    }
}

/** Kadranın boş bıraktığı köşede süre; eş genişlikte rakam. */
@Composable
private fun Clock(positionMs: () -> Long, durationMs: Long, modifier: Modifier) = Column(modifier) {
    val digits = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum")
    Text(formatTime(positionMs()), style = digits)
    Text(formatTime(durationMs), style = digits, color = Color.White.copy(alpha = 0.6f))
}

/** Sözler sayfanın yerinde, geniş; kadran ve sekmeler yerinde kalır. Söz düğmeleri kadranın yanındaki alt köşede. */
@Composable
internal fun LyricsStage(
    song: PlayableSong,
    isPlaying: Boolean,
    living: Boolean,
    lyrics: LyricsView,
    translation: TranslationView,
    liveMs: () -> Long,
    beat: BeatMeter,
    beatPercent: Int,
    left: Boolean,
    actions: PlayerActions,
    /** Altta sekmelere bırakılan yer. */
    bottom: Dp = 0.dp,
) = BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(top = topInset(), bottom = Gap + bottom).clip(RoundedCornerShape(PanelCorner)).background(Color(ReadableColor.ambient(song.coverColor ?: MaterialTheme.colorScheme.surfaceVariant.toArgb())))) {
    val mixing = LocalMixing.current
    val mixed = animateFloatAsState(if (mixing.on) 1f else 0f, Motion.colorFlow(), label = "karışım")
    CompositionLocalProvider(LocalContentColor provides Color.White) {
        LiquidGround(rememberMeshColors(song.coverKey, song.coverColor, exact = true, atOnce = true), rememberCoverClock(living && isPlaying), rememberBeatFlow(beat, beatPercent, isPlaying)) { 1f }
        LyricsPanel(
            lyrics, translation, liveMs, isPlaying, actions.seek, actions.lyrics, above = maxHeight * 0.3f, bottomPx = { constraints.maxHeight.toFloat() },
            Modifier.fillMaxSize().padding(horizontal = ((maxWidth - 720.dp) / 2).coerceAtLeast(12.dp)).graphicsLayer { alpha = 1f - mixed.value },
        )
        MixingLine(mixing, 46.sp, Modifier.padding(start = ((maxWidth - 720.dp) / 2).coerceAtLeast(12.dp) + 24.dp, top = maxHeight * 0.3f))
        val saved = lyrics.saved
        if (saved?.lyrics != null) {
            Row(
                Modifier.align(if (left) Alignment.BottomStart else Alignment.BottomEnd).padding(14.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.28f)).padding(6.dp),
                Arrangement.spacedBy(4.dp),
            ) {
                TranslateButton(translation, actions.lyrics.translate)
                LyricsMenu(saved, translation, beatPercent, actions.lyrics)
            }
        }
        LanguageBloom(translation, MaterialTheme.colorScheme.surfaceContainerHighest, actions.lyrics.downloadLanguages, actions.lyrics.dismissLanguages)
        Spacer(Modifier)
    }
}

private val Gap = 12.dp
private val TabsWidth = 112.dp
private val PanelCorner = 36.dp
private val PanelPad = 14.dp
private val DialButton = 58.dp
