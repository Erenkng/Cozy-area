package com.eren.muzik.ui.tablet

import com.eren.muzik.ui.motion.segment
import androidx.compose.ui.layout.onSizeChanged
import android.content.pm.PackageManager
import com.eren.muzik.ui.player.skipTaps
import com.eren.muzik.ui.player.rememberSkipTaps
import com.eren.muzik.ui.player.rememberOutput
import com.eren.muzik.ui.player.qualityText
import com.eren.muzik.ui.player.openOutputSwitcher
import com.eren.muzik.ui.player.icon
import com.eren.muzik.ui.player.SkipShow
import com.eren.muzik.ui.player.QualityCard
import com.eren.muzik.ui.player.OutputCard
import com.eren.muzik.ui.player.DjPill
import com.eren.muzik.ui.components.SongSheet
import com.eren.muzik.ui.components.Cover
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.staticCompositionLocalOf
import com.eren.muzik.ui.components.mixIndex
import com.eren.muzik.ui.components.GlowPill
import com.eren.muzik.ui.components.LocalMaking
import androidx.compose.ui.unit.sp
import com.eren.muzik.ui.player.LocalMixing
import com.eren.muzik.ui.player.MixingPill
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
        /**
         * Ölçüler dp. [tabletop] kıvrım yatay ve yarı açık, [book] kıvrım dikey ve yarı açık. [upright] ortadan dikey bir kıvrım
         * geçiyor, düz dursa da: 4:3 açılan geniş katlanabilir tablet sanılırsa sayfalar kıvrımdan bölünmez.
         */
        fun of(width: Float, height: Float, tabletop: Boolean, book: Boolean, upright: Boolean = false): TabletShape? = when {
            upright && width >= 660 && height >= 520 -> BOOK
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

/** Ekranın düzeni; telefonda null. */
internal val LocalTabletShape = staticCompositionLocalOf<TabletShape?> { null }

/** Köşede geri ve Ayarlar da olan sekme sütunu var; sayfanın kendi düğmeleri yinelenmez. */
internal val TabletShape?.hasCorner get() = this != null && this != TabletShape.BOOK

@Composable
internal fun rememberTabletShape(): TabletShape? {
    val size = LocalWindowInfo.current.containerSize
    val tabletop = rememberTabletop()
    val book = rememberBook()
    val upright = rememberUpright()
    return with(LocalDensity.current) { TabletShape.of(size.width.toDp().value, size.height.toDp().value, tabletop, book, upright) }
}

/** Pencerenin ortasından dikey kıvrım geçiyor mu? Sistem kıvrımı bildirmezse menteşesi olan geniş ekranda öyle sayılır. */
@OptIn(ExperimentalMediaQueryApi::class)
@Composable
private fun rememberUpright(): Boolean {
    val context = LocalContext.current
    val hinge = remember { context.packageManager.hasSystemFeature(PackageManager.FEATURE_SENSOR_HINGE_ANGLE) }
    val size = LocalWindowInfo.current.containerSize
    val folds = mediaQuery { windowPosture.folds.isNotEmpty() }
    val vertical = mediaQuery { windowPosture.folds.any { it.orientation == UiMediaScope.FoldOrientation.Vertical } }
    return vertical || hinge && !folds && size.width > size.height * 1.22f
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
internal fun TabletFrame(shape: TabletShape, left: Boolean, unfold: Unfold, /** Oynatıcı bütün ekrana ne kadar yayıldı, 0-1; çizerken okunur. */ spread: () -> Float, isSpread: Boolean, /** İki yarının arkasındaki tek zemin. */ ground: @Composable () -> Unit,
    /** Masada, yayılmışken alt yarı. */ desk: @Composable () -> Unit, touched: (Fold.Side) -> Unit, tabs: @Composable (wide: Boolean) -> Unit, player: @Composable (Modifier) -> Unit, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().pours(spread) { unfold.placed }) { if (isSpread || spread() > 0f) ground() }
    when (shape) {
        TabletShape.WIDE -> Row(Modifier.fillMaxSize().touches(touched)) {
            val side = @Composable { Box(Modifier.width(TabsWidth).fillMaxHeight().landingTabs(unfold), Alignment.BottomCenter) { tabs(false) } }
            val now = @Composable { player(Modifier.weight(1f).padding(Gap, topInset(), Gap, Gap + bottomInset()).fillMaxHeight()) }
            if (left) now() else side()
            // Yanındaki panel yuvarlak; sayfanın rengi dik bir çizgiyle bitmesin.
            Box(Modifier.weight(1f).fillMaxHeight().settling(unfold, if (left) -1 else 1).clip(RoundedCornerShape(topStart = PanelCorner, topEnd = PanelCorner))) { content() }
            if (left) side() else now()
        }
        TabletShape.BOOK -> Row(
            Modifier.fillMaxSize().touches(touched),
        ) {
            val now = @Composable { player(Modifier.weight(1f).padding(Gap, topInset(), Gap, Gap + bottomInset()).fillMaxHeight()) }
            if (left) now()
            Box(Modifier.weight(1f).fillMaxHeight().swings(if (left) Hinge.LEFT else Hinge.RIGHT, shaded = true) { if (unfold.fromPhone) segment(unfold.amount.value, 0.04f, 0.72f) else 1f }.clipToBounds()) {
                content()
                // İçerik yüzen sekmelerin altında keskin bitmez, zemine karışır.
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(wideTabsHeight() + 28.dp).graphicsLayer { alpha = 1f - spread() }.background(Brush.verticalGradient(0f to Color.Transparent, 0.75f to MaterialTheme.colorScheme.background)))
                // Dış kenara yaslı: kıvrıma yakın düğmeye uzanmak zordur.
                // Oynatıcı yayılınca sekmelerin yerini onun düğmeleri alır.
                androidx.compose.animation.AnimatedVisibility(!isSpread, Modifier.align(if (left) Alignment.BottomEnd else Alignment.BottomStart), enter = fadeIn(Motion.fade()), exit = fadeOut(Motion.fade())) { Box(Modifier.landingTabs(unfold).padding(horizontal = Gap)) { tabs(true) } }
            }
            if (!left) now()
        }
        TabletShape.PORTRAIT, TabletShape.TABLETOP -> Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth().settling(unfold, 0).clipToBounds()) { content() }
            if (shape == TabletShape.TABLETOP && isSpread) return@Column Box(Modifier.weight(1f).fillMaxWidth()) { desk() }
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

/** Alttan açılan panel parmağın olduğu yanda açılsın diye. */
private fun Modifier.touches(touched: (Fold.Side) -> Unit) = pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        touched(if (down.position.x < size.width / 2) Fold.Side.LEFT else Fold.Side.RIGHT)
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
internal fun topInset(): Dp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding().coerceAtLeast(Gap)

/** Alt köşede sekmeler; açık sayfa varsa en uçta geri. Alt alta 76 x 68 ve sonda Ayarlar; [wide] ise yan yana, Ayarlar sığmaz. */
@Composable
internal fun ThumbTabs(selected: Tab, accent: Color, onBack: (() -> Unit)?, wide: Boolean, inSettings: Boolean, onSettings: () -> Unit, /** DJ paneli; ayarlarda null. */ onDj: (() -> Unit)?, djOn: Boolean, onSelect: (Tab) -> Unit) {
    val panel = Modifier.padding(bottom = Gap + bottomInset()).clip(RoundedCornerShape(PanelCorner)).background(MaterialTheme.colorScheme.surfaceContainerLow).padding(6.dp)
    // Masada yarım ekran kalır: altı düğme sığsın. Yan yanayken de sayfanın enine.
    val high = if (LocalTabletShape.current == TabletShape.TABLETOP) 52.dp else 68.dp
    val across = if (wide) 66.dp else 76.dp
    val back = @Composable { IconAction(R.drawable.ic_back, stringResource(R.string.back), { onBack?.invoke() }, size = high, iconSize = 28.dp) }
    val button = @Composable { icon: Int, label: Int, isOn: Boolean, onClick: () -> Unit ->
        val ground by animateColorAsState(if (isOn) accent else Color.Transparent, Motion.defaultEffects(), label = "sekme zemini")
        val tint = if (isOn) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
        Column(
            // Panelin köşesi 36 - boşluk 6.
            Modifier.size(across, high).clip(RoundedCornerShape(PanelCorner - 6.dp)).background(ground).selectable(isOn, role = Role.Tab, onClick = onClick),
            Arrangement.spacedBy(4.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
        ) {
            Icon(painterResource(icon), null, Modifier.size(26.dp), tint = tint)
            Text(stringResource(label), style = MaterialTheme.typography.labelMedium, color = tint, maxLines = 1)
        }
    }
    // Ayarlar açıkken altındaki sekme değil o yanar.
    val tabs = @Composable { Tab.shown.forEach { tab -> button(tab.icon, tab.label, tab == selected && (wide || !inSettings)) { onSelect(tab) } } }
    val dj = @Composable { onDj?.let { button(R.drawable.ic_headphones, R.string.dj, djOn, it) } }
    if (wide) Row(panel, verticalAlignment = Alignment.CenterVertically) {
        AnimatedVisibility(onBack != null, enter = expandHorizontally(Motion.defaultSpatial()) + fadeIn(Motion.fade()), exit = shrinkHorizontally(Motion.defaultSpatial()) + fadeOut(Motion.fade())) { back() }
        tabs()
        dj()
    } else Column(panel, horizontalAlignment = Alignment.CenterHorizontally) {
        AnimatedVisibility(onBack != null, enter = expandVertically(Motion.defaultSpatial()) + fadeIn(Motion.fade()), exit = shrinkVertically(Motion.defaultSpatial()) + fadeOut(Motion.fade())) { back() }
        tabs()
        dj()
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
    /** Öteki yarıda açık olan; yayılmamışsa null. */
    stage: StageView?,
    spread: () -> Float,
    sleepOn: Boolean,
    /** Uykuya kalan dakika; kurulu değilse ya da şarkı sonundaysa null. */
    sleepMinutes: Int?,
    /** Şarkı bitince duracak. */
    sleepAtEnd: Boolean,
    /** Kapağın yerine geçen denetimler: masada duran katlanabilirde DJ'inkiler. */
    deck: (@Composable (Modifier) -> Unit)?,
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
    val plain = MaterialTheme.colorScheme.surfaceContainerLow
    val cover = rememberCoverPagerState(queue, haptics)
    val colors = remember { mutableStateMapOf<Long, Color>() }
    val covers = remember { mutableStateMapOf<Long, String>() }
    val background = rememberFlowingColor(cover, song?.coverColor?.let { Color(ReadableColor.ambient(it)) } ?: plain) { page -> queue.items.getOrNull(page)?.let { colors[it.id] } }
    FollowSongEnd(
        cover.mix, (queue.currentIndex + 1).takeIf { it in queue.items.indices } ?: -1, queue.items.getOrNull(queue.currentIndex + 1)?.id, song?.durationMs ?: 0, now.isPlaying,
        allowed = song != null && now.repeat != RepeatMode.ONE && !sleepAtEnd, liveMs,
    )
    BoxWithConstraints(modifier.revealing(unfold).clip(RoundedCornerShape(PanelCorner)).drawBehind { drawRect(background.value, alpha = 1f - spread()) }) {
        if (song == null || actions == null) {
            Column(Modifier.fillMaxSize().padding(24.dp), Arrangement.spacedBy(20.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                Canvas(Modifier.size(140.dp)) { drawRecord(center, size.minDimension / 2, plain) }
                Text(stringResource(R.string.nothing_playing), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            }
            return@BoxWithConstraints
        }
        var menu by remember { mutableStateOf(false) }
        var card by remember { mutableStateOf<PanelCard?>(null) }
        var permissionTurn by remember { mutableIntStateOf(0) }
        val output = rememberOutput(permissionTurn)
        val taps = rememberSkipTaps()
        val clock = rememberCoverClock(now.isPlaying)
        val tall = maxHeight > maxWidth
        Ambient(cover, { page -> queue.items.getOrNull(page)?.let { covers[it.id] } }, song.coverKey, Modifier.graphicsLayer { alpha = 1f - spread() })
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
                    if (!beside) actions.dj?.let { DjPill(song, clock, fresh = true, it) }
                    if (!beside) IconAction(R.drawable.ic_more, stringResource(R.string.more), { menu = true }, size = 56.dp)
                }
            }
            // Ses biçimi, çıkış ve uyku: dokununca ayrıntısı açılır.
            val quality = qualityText(song, now.quality)
            val infos = listOfNotNull<@Composable (Modifier) -> Unit>(
                quality?.let { (icon, text) -> { place -> PanelPill(icon, text, place) { card = PanelCard.QUALITY } } },
                { place -> PanelPill(output.kind.icon, listOfNotNull(output.name ?: stringResource(R.string.audio_output), output.battery?.let { "%$it" }).joinToString(" "), place) { card = PanelCard.OUTPUT } },
                if (!sleepOn) null else { place -> PanelPill(R.drawable.ic_moon_filled, sleepMinutes?.let { stringResource(R.string.minutes_short, it) } ?: stringResource(R.string.sleep_timer), place, actions.openSleep) },
            )
            // Ad ve rozetler iki sıraya taşınca söz satırı onların üstüne çıkar.
            var foot by remember { mutableStateOf(0.dp) }
            val speaking = animateFloatAsState(if (saying != null) 1f else 0f, Motion.colorFlow(), label = "dj")
            var last by remember { mutableStateOf(saying) }
            LaunchedEffect(saying) { if (saying != null) last = saying }
            if (speaking.value > 0f) DjHorizon(
                song.coverKey, song.coverColor, now.isPlaying, saying != null, working = false, (saying ?: last)?.word ?: 0, (saying ?: last)?.line, remember { BeatFlow() },
                Modifier.fillMaxSize().graphicsLayer { alpha = speaking.value },
            )
            if (deck != null && !tall) deck(Modifier.align(if (left) Alignment.TopEnd else Alignment.TopStart).width(width).fillMaxHeight())
            else Box(Modifier.align(if (!tall && left) Alignment.TopEnd else Alignment.TopStart).width(width).height(MeltTop + side + MeltHeight + (if (beside) 0.dp else 60.dp) - above)) {
                Box(
                    Modifier.offset(y = -above).requiredHeight(MeltTop + side + MeltHeight).align(Alignment.TopCenter)
                        .then(if (side < 200.dp || saying != null) Modifier else Modifier.skipTaps(taps, actions.seekStep) { seconds -> haptics.click(); actions.seek((liveMs() + seconds * 1_000L).coerceIn(0, song.durationMs)) }).graphicsLayer {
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
                    SkipShow(taps)
                }
                (saying ?: last)?.takeIf { speaking.value > 0f }?.let {
                    DjStage(it, saying != null, speaking, Modifier.fillMaxWidth().height(MeltTop + side + MeltHeight - above))
                }
                val lineSlot = Modifier.align(Alignment.BottomStart).padding(bottom = if (beside) (foot - (this@BoxWithConstraints.maxHeight - (MeltTop + side + MeltHeight - above))).coerceAtLeast(0.dp) else 72.dp - LyricBleed).height(66.dp + LyricBleed * 2)
                if (lyricLine != null && stage != StageView.LYRICS && saying == null) LiveLyric(
                    lyricLine.first, lyricLine.second, liveMs, now.isPlaying, actions.toggleLyrics,
                    lineSlot.graphicsLayer { alpha = 1f - speaking.value },
                )
                // Üç nokta kadranın en üst düğmesiyle aynı hizada.
                if (!beside) words(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(60.dp).padding(start = 20.dp, end = 18.dp))
            }
            if (beside) Column(
                Modifier.align(if (left) Alignment.BottomEnd else Alignment.BottomStart).width(panel - DialSize).padding(start = if (left) 0.dp else 20.dp, end = if (left) 20.dp else 0.dp, bottom = 20.dp)
                    .onSizeChanged { foot = with(density) { it.height.toDp() } + 20.dp },
                Arrangement.spacedBy(18.dp),
            ) {
                FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
                    actions.dj?.let { DjPill(song, clock, fresh = true, it) }
                    infos.forEach { it(Modifier) }
                }
                words(Modifier.fillMaxWidth())
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                    Clock(positionMs, song.durationMs, Modifier)
                    IconAction(R.drawable.ic_more, stringResource(R.string.more), { menu = true }, size = 56.dp)
                }
            } else if (tall) {
                Clock(positionMs, song.durationMs, Modifier.align(if (left) Alignment.BottomEnd else Alignment.BottomStart).padding(20.dp))
                // Kadranın düğmeleri köşeye doğru açılır: yukarı çıktıkça yanında daha çok yer kalır.
                Column(
                    Modifier.align(if (left) Alignment.BottomEnd else Alignment.BottomStart).padding(20.dp, 0.dp, 20.dp, 84.dp), Arrangement.spacedBy(4.dp),
                    if (left) Alignment.End else Alignment.Start,
                ) { infos.forEachIndexed { i, info -> info(Modifier.widthIn(max = panel - (if (infos.size - i == 1) 238 else if (infos.size - i == 2) 210 else 160).dp)) } }
                // Dik tablette kapakla kadranın arası boş kalırdı.
                val gap = maxHeight - (MeltTop + side + MeltHeight + 60.dp) - DialSize
                if (gap >= 200.dp && stage != StageView.QUEUE) NextUp(queue, songOf, ((gap - 64.dp) / 60.dp).toInt().coerceIn(1, 5), actions.openQueue, Modifier.align(Alignment.TopStart).padding(top = MeltTop + side + MeltHeight + 68.dp))
            } else if (deck == null) Row(Modifier.align(if (left) Alignment.TopEnd else Alignment.TopStart).padding(14.dp), Arrangement.spacedBy(8.dp)) { infos.forEach { it(Modifier) } }
            val making = LocalMaking.current
            AnimatedVisibility(mixing.on || making != null, Modifier.align(if (left) Alignment.TopStart else Alignment.TopEnd).padding(22.dp), enter = fadeIn(Motion.defaultEffects()), exit = fadeOut(Motion.fade())) {
                val mixes = remember { mixing.on }
                if (mixes) MixingPill(mixing) else GlowPill(stringResource(R.string.mix_making), mixIndex(remember { making.orEmpty() }))
            }
            val click = { action: () -> Unit -> { haptics.click(); action() } }
            Box(Modifier.align(if (left) Alignment.BottomStart else Alignment.BottomEnd)) {
                ThumbDial(
                    positionMs, song.durationMs, left, actions.seek,
                    play = { PlayButton(now.isPlaying, Color.Transparent, Color.White, 100.dp, click(actions.toggle), connecting = now.connecting) },
                    around = listOf(
                        {
                            IconAction(
                                R.drawable.ic_queue, stringResource(R.string.queue), actions.openQueue,
                                if (stage == StageView.QUEUE) Modifier.background(Color.White, CircleShape) else Modifier, size = DialButton, tint = if (stage == StageView.QUEUE) Color.Black else Color.White,
                            )
                        },
                        { IconAction(R.drawable.ic_previous, stringResource(R.string.previous), click(actions.previous), size = DialButton, iconSize = 36.dp) },
                        { LikeButton(song.id, song.liked, Color.White, onClick = { haptics.confirm(); actions.like() }, modifier = Modifier.size(DialButton)) },
                        { IconAction(R.drawable.ic_next, stringResource(R.string.next), click(actions.next), size = DialButton, iconSize = 36.dp) },
                        {
                            IconAction(
                                R.drawable.ic_lyrics, stringResource(if (stage == StageView.LYRICS) R.string.lyrics_close else R.string.lyrics_open), actions.toggleLyrics,
                                if (stage == StageView.LYRICS) Modifier.background(Color.White, CircleShape) else Modifier, size = DialButton, tint = if (stage == StageView.LYRICS) Color.Black else Color.White,
                            )
                        },
                    ),
                )
            }
        }
        card?.let { which ->
            SongSheet({ card = null }) {
                Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding()) {
                    val context = LocalContext.current
                    if (which == PanelCard.QUALITY) QualityCard(song, now.quality) else OutputCard(output, { permissionTurn++ }) { card = null; openOutputSwitcher(context) }
                }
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
                    line(R.drawable.ic_search, stringResource(R.string.covers_find), actions.covers),
                    line(R.drawable.ic_headphones, stringResource(R.string.open_artist), actions.openArtist),
                    line(R.drawable.ic_library, stringResource(R.string.open_album), actions.openAlbum),
                    line(R.drawable.ic_effect, stringResource(R.string.scene_title), actions.openScene),
                    line(R.drawable.ic_volume, stringResource(R.string.sound_title), actions.openSound),
                    line(R.drawable.ic_quality, stringResource(R.string.file_info)) { card = PanelCard.QUALITY },
                    line(R.drawable.ic_download, stringResource(R.string.download), actions.download).takeIf { song.online },
                    line(R.drawable.ic_remove, stringResource(if (song.neverPlay) R.string.allow_play else R.string.never_play), actions.neverPlay),
                ),
                onDismiss = { menu = false },
            )
        }
    }
}

/** Kadranın boş bıraktığı köşede süre; eş genişlikte rakam. */
private enum class PanelCard { QUALITY, OUTPUT }

/** Oynatıcı panelindeki küçük bilgi; kapağın üstünde de okunur. */
@Composable
private fun PanelPill(icon: Int, text: String, modifier: Modifier, onClick: () -> Unit) = Row(
    modifier.minimumInteractiveComponentSize().clip(CircleShape).background(Color.Black.copy(alpha = 0.34f)).clickable(role = Role.Button, onClick = onClick).padding(12.dp, 7.dp),
    Arrangement.spacedBy(7.dp), Alignment.CenterVertically,
) {
    Icon(painterResource(icon), null, Modifier.size(16.dp), Color.White)
    Text(text, color = Color.White, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** Sıradaki şarkılar; dokununca sıra açılır. */
@Composable
private fun NextUp(queue: QueueState, songOf: (Long) -> Flow<PlayableSong?>, count: Int, onOpen: () -> Unit, modifier: Modifier) {
    val next = queue.items.drop(queue.currentIndex + 1).take(count)
    if (next.isEmpty()) return
    Column(modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(24.dp)).clickable(onClickLabel = stringResource(R.string.queue), role = Role.Button, onClick = onOpen).padding(8.dp, 6.dp)) {
        Text(stringResource(R.string.up_next), Modifier.padding(bottom = 4.dp), Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelLarge)
        next.forEach { item ->
            val song by remember(item.songId) { songOf(item.songId) }.collectAsStateWithLifecycle(null)
            Row(Modifier.fillMaxWidth().height(60.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Cover(song?.coverKey, song?.coverColor, Modifier.size(44.dp))
                Column(Modifier.weight(1f)) {
                    Text(song?.title.orEmpty(), color = Color.White, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(song?.artist.orEmpty(), color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun Clock(positionMs: () -> Long, durationMs: Long, modifier: Modifier) = Column(modifier) {
    val digits = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum")
    Text(formatTime(positionMs()), style = digits)
    Text(formatTime(durationMs), style = digits, color = Color.White.copy(alpha = 0.6f))
}

internal val Gap = 12.dp
internal val TabsWidth = 112.dp
private val PanelCorner = 36.dp
private val PanelPad = 14.dp
private val DialButton = 58.dp
