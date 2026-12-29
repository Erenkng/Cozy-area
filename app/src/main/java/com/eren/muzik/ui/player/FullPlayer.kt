package com.eren.muzik.ui.player

import com.eren.muzik.ui.components.PlayPauseIcon
import androidx.compose.material3.ColorScheme
import com.eren.muzik.ui.components.Morphing
import com.eren.muzik.ui.components.GroupKey
import com.eren.muzik.ui.theme.Skin
import com.eren.muzik.ui.theme.OnSolid
import com.eren.muzik.ui.theme.Solid
import com.eren.muzik.ui.theme.Ink
import com.eren.muzik.ui.components.snowy
import androidx.compose.animation.scaleIn
import androidx.compose.animation.SizeTransform
import com.eren.muzik.ui.components.mixIndex
import com.eren.muzik.ui.components.GlowPill
import com.eren.muzik.ui.components.LocalMaking
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.basicMarquee
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.geometry.Rect
import com.eren.muzik.ui.components.raised
import com.eren.muzik.ui.dj.DjHorizon
import com.eren.muzik.ui.tablet.rememberTabletop
import com.eren.muzik.ui.dj.DjStage
import com.eren.muzik.ui.dj.DjSaying
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.runtime.key
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.DisposableEffect
import com.eren.muzik.player.BeatMeter
import android.os.SystemClock
import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay
import com.eren.muzik.ui.components.lightBlur
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.VectorConverter
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.eren.muzik.R
import com.eren.muzik.data.PlayableSong
import com.eren.muzik.player.AudioQuality
import com.eren.muzik.player.NowPlaying
import com.eren.muzik.player.QualityLabel
import com.eren.muzik.player.QueueState
import com.eren.muzik.player.RepeatMode
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.components.LikeButton
import com.eren.muzik.ui.components.LocalCovers
import com.eren.muzik.ui.components.MeltHeight
import com.eren.muzik.ui.components.MeltTop
import com.eren.muzik.ui.components.MeltingCover
import com.eren.muzik.ui.components.PlayButton
import com.eren.muzik.ui.components.ToggleIcon
import com.eren.muzik.ui.components.pressScale
import com.eren.muzik.ui.gesture.Haptics
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.motion.lerp
import com.eren.muzik.ui.motion.segment
import com.eren.muzik.ui.theme.ReadableColor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

data class PlayerActions(
    val toggle: () -> Unit,
    val next: () -> Unit,
    val previous: () -> Unit,
    val seek: (Long) -> Unit,
    val like: () -> Unit,
    val shuffle: () -> Unit,
    val repeat: () -> Unit,
    val openQueue: () -> Unit,
    val openSleep: () -> Unit,
    val openSound: () -> Unit,

    /** "Havayı değiştir"; yalnız DJ çalarken. */
    val dj: (() -> Unit)? = null,
    val addToPlaylist: () -> Unit,

    /** Çalan şarkıdan mix; şarkı kesilmez. */
    val mix: () -> Unit,
    /** Kapağa çift dokununca atlanan saniye. */
    val seekStep: Int,
    /** Ses efektleri paneli. */
    val openScene: () -> Unit,
    /** DJ paneli; çalan DJ'in değilse de. */
    val openDj: () -> Unit,
    val openArtist: () -> Unit,
    val openAlbum: () -> Unit,
    /** Başka sanatçılardaki yorumları. */
    val covers: () -> Unit,
    val neverPlay: () -> Unit,

    /** Yalnız çevrimiçi şarkıda. */
    val download: () -> Unit,
    val collapse: () -> Unit,
    /** Sıradaki öğeye geç; çalıyorsa çalmaya, duruyorsa durmaya devam eder. */
    val showItem: (Long) -> Unit,
    val toggleLyrics: () -> Unit,
    val lyrics: LyricsActions,
)

/**
 * Kapak kenardan kenara, zeminin tamamı kapağın renginde. Mini oynatıcıdan büyür: kapak mini kapağın yerinden
 * çıkıp yerine oturur, zemin alttan yükselir, yazılar ve düğmeler sonra belirir. Hepsi [sheet]'in tek değerinden
 * çizilir; yeniden ölçme yok [M01].
 */
@Composable
fun FullPlayer(
    song: PlayableSong,
    now: NowPlaying,
    queue: QueueState,
    songOf: (Long) -> Flow<PlayableSong?>,
    listName: String,
    positionMs: () -> Long,
    sheet: PlayerSheetState,
    haptics: Haptics,
    sleepMinutes: Int?,
    sleepOn: Boolean,
    lyrics: LyricsView,
    translation: TranslationView,
    lyricsOpen: Boolean,
    /** Oynatıcının o anki konumu; [positionMs] saniyede dört kez yenilenir, söz için yetmez. */
    liveMs: () -> Long,
    beat: BeatMeter,
    beatPercent: Int,
    /** Kapak yana, çekilen denetimler yukarı kaydırınca gelsin mi? */
    swipe: Boolean,
    /** Aşağı çekince kapanma açık mı? */
    pull: Boolean,
    /** DJ konuşuyorsa söylediği. */
    saying: DjSaying?,
    /** Kapağın altında söylenen satır. */
    showLyricLine: Boolean,
    actions: PlayerActions,
    modifier: Modifier = Modifier,
) {
    val items by rememberUpdatedState(queue.items)
    // Kapalıyken de kuruludur ama uyur: hiçbir saat işlemez. Açılırken de kapağın canlılığı yerine oturmasını bekler.
    val awake = sheet.visible
    val settled by remember(sheet) { derivedStateOf { sheet.progress >= 0.999f } }
    val playing = now.isPlaying && awake
    val cover = rememberCoverPagerState(queue, haptics)
    val fallback = MaterialTheme.colorScheme.surfaceVariant.toArgb()
    // Sayfaların zemin rengi; kapaklar yüklendikçe dolar.
    val pageColors = remember { mutableStateMapOf<Long, Color>() }
    val pageCovers = remember { mutableStateMapOf<Long, String>() }
    // Düz görünüşte zemin temanın yüzeyidir; kapak onun içinde erir.
    val flowing = rememberFlowingColor(cover, Color(ReadableColor.ambient(song.coverColor ?: fallback))) { page ->
        items.getOrNull(page)?.let { pageColors[it.id] }
    }
    val ground = rememberUpdatedState(MaterialTheme.colorScheme.surface)
    val background: State<Color> = if (Skin.flat) ground else flowing
    FollowSongEnd(
        cover.mix,
        next = (queue.currentIndex + 1).takeIf { it in items.indices } ?: -1,
        nextId = items.getOrNull(queue.currentIndex + 1)?.id,
        song.durationMs,
        playing,
        // Şarkı bitince duracaksa ya da baştan çalacaksa sıradaki kapak belirmesin.
        allowed = now.repeat != RepeatMode.ONE && !(sleepOn && sleepMinutes == null) && !lyricsOpen,
        liveMs,
    )
    val growing = remember { GrowState() }
    val hasLyrics = lyrics.saved?.lyrics != null
    // Sözler açıkken denetimler 5 saniye dokunulmazsa çekilir; bulundukları yere ya da altta kalan ada dokununca, yukarı çekince döner.
    val touched = remember { longArrayOf(0L) }
    val controls = rememberControlsState()
    val screenReader = LocalContext.current.getSystemService(AccessibilityManager::class.java).isTouchExplorationEnabled
    LaunchedEffect(lyricsOpen && awake, hasLyrics, controls.hidden) {
        if (!lyricsOpen || !awake || !hasLyrics || screenReader) {
            controls.hidden = false
            return@LaunchedEffect
        }
        touched[0] = SystemClock.uptimeMillis()
        while (!controls.hidden) {
            delay(250)
            if (growing.open != null || sheet.progress < 1f) touched[0] = SystemClock.uptimeMillis()
            if (SystemClock.uptimeMillis() - touched[0] > CONTROLS_MS) controls.hidden = true
        }
    }
    // İzin verilince çıkış yeniden okunur.
    var permissionTurn by remember { mutableIntStateOf(0) }
    val output = rememberOutput(permissionTurn)
    LaunchedEffect(growing) { snapshotFlow { sheet.progress < 0.98f }.collect { if (it) growing.close() } }
    val context = LocalContext.current
    val clock = rememberCoverClock(playing && settled)
    // Sözler açılınca kapak, zeminde akan renklere karışır.
    val reading by animateFloatAsState(if (lyricsOpen) 1f else 0f, Motion.colorFlow(), label = "sözler")
    // DJ konuşurken kapağın yerini küre alır; sözler açıksa rahatsız etmez.
    val speaking = animateFloatAsState(if (saying != null && !lyricsOpen) 1f else 0f, Motion.colorFlow(), label = "dj")
    val stage by remember { derivedStateOf { speaking.value > 0f } }
    var lastSaying by remember { mutableStateOf(saying) }
    val mixing = LocalMixing.current
    LaunchedEffect(saying) { if (saying != null) lastSaying = saying }
    CompositionLocalProvider(LocalContentColor provides Ink) {
        // Kapalıyken yerleştirilmez: çizilmez, dokunulmaz, ekran okuyucu görmez. Ama ölçülmüş ve hazırdır.
        BoxWithConstraints(modifier.fillMaxSize().layout { inside, room -> inside.measure(room).run { layout(width, height) { if (sheet.visible) place(0, 0) } } }) {
            // Kısa ekranda ya da büyük yazıda kapak küçülür, düğmeler hep görünür kalır.
            val width = maxWidth
            // Yarı açık katlanabilirde kapak kıvrımın üstünde, ad ve düğmeler altında.
            val side = minOf(width, if (rememberTabletop()) maxHeight / 2 - MeltTop - MeltHeight else (maxHeight - MeltTop) * 0.5f)
            val coverHeight = with(LocalDensity.current) { (MeltTop + side).toPx() }
            Box(
                Modifier.fillMaxSize().playerGestures(sheet, cover, if (lyricsOpen || !swipe) 0f else coverHeight, pull) { page ->
                    items.getOrNull(page)?.let { actions.showItem(it.id) }
                },
            ) {
                Box(
                    Modifier.fillMaxSize().growsFromMini(sheet).drawBehind { drawRect(background.value) },
                ) {
                    Ambient(cover, { page -> items.getOrNull(page)?.let { pageCovers[it.id] } }, song.coverKey, Modifier)
                    if (stage) DjHorizon(
                        song.coverKey, song.coverColor, playing, saying != null, working = false, (saying ?: lastSaying)?.word ?: 0, (saying ?: lastSaying)?.line, remember { BeatFlow() },
                        Modifier.fillMaxSize().graphicsLayer { alpha = speaking.value },
                    )
                    if (awake && (lyricsOpen || reading > 0f)) LiquidGround(rememberMeshColors(song.coverKey, song.coverColor, exact = true, atOnce = true), song.id, clock, rememberBeatFlow(beat, beatPercent, lyricsOpen && playing)) { reading }
                }
                Box(Modifier.graphicsLayer { alpha = 1f - maxOf(reading, speaking.value) }) {
                    CoverArea(song, queue, songOf, side, width, sheet, cover, Modifier, positionMs, haptics, actions, skips = !lyricsOpen && saying == null) { itemId, shown ->
                        pageColors[itemId] = Color(ReadableColor.ambient(shown.coverColor ?: fallback))
                        pageCovers[itemId] = shown.coverKey.orEmpty()
                    }
                }
                (saying ?: lastSaying)?.takeIf { stage }?.let {
                    DjStage(
                        it, saying != null, speaking,
                        Modifier.fillMaxWidth().padding(top = 60.dp).height(MeltTop + side + MeltHeight - 60.dp).graphicsLayer { alpha = segment(sheet.progress, 0.6f, 1f) },
                    )
                }
                val lineSlot = Modifier.padding(top = MeltTop + side - 44.dp - LyricBleed).height(MeltHeight + 30.dp + LyricBleed * 2)
                if (showLyricLine && !lyricsOpen && saying == null) LiveLyric(
                    lyrics, translation, liveMs, playing, actions.toggleLyrics,
                    // Kapağın zemine eridiği yerde durur, düzeni itmez.
                    lineSlot.graphicsLayer { alpha = segment(sheet.progress, 0.85f, 1f) * (1f - maxOf(reading, speaking.value)) },
                )
                if (awake && (lyricsOpen || reading > 0f)) {
                    val short = MeltTop + side + MeltHeight - 60.dp
                    val shortPx = with(LocalDensity.current) { short.toPx() }
                    // Uzun hali: altta yalnız şarkının adı kalana dek.
                    val tall = with(LocalDensity.current) { controls.height.toDp() } + short
                    LyricsPanel(
                        lyrics, translation, liveMs, playing, actions.seek, actions.lyrics,
                        above = short * 0.26f,
                        bottomPx = { shortPx + controls.height * controls.amount },
                        Modifier.fillMaxWidth().padding(top = 60.dp).height(if (hasLyrics) tall else short)
                            .graphicsLayer { alpha = reading * segment(sheet.progress, 0.6f, 1f) },
                    )
                }
                Column(
                    // Alttaki bütün alan, kenarlar ve en alt da sayılır. Ad kayar ama bu kaymaz; parmak buna göre ölçülür.
                    Modifier.fillMaxSize().padding(top = MeltTop + side + MeltHeight).bringsControls(controls, swipe).navigationBarsPadding().graphicsLayer {
                        val p = sheet.progress
                        alpha = segment(p, 0.45f, 0.95f)
                        translationY = (1 - p) * sheet.miniTopPx.floatValue * 0.4f
                    }.padding(horizontal = 20.dp).padding(bottom = 12.dp),
                ) {
                    Row(
                        // Denetimler çekilince aşağı iner; dokunma katmanının üstünde kalır.
                        Modifier.zIndex(1f).graphicsLayer { translationY = controls.amount * controls.height }.catchesTaps(lyricsOpen && !controls.hidden),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.weight(1f)) {
                            SongTitle(song, now, queue.currentIndex, actions.openArtist, Modifier.fillMaxWidth())
                            // Denetimler çekiliyken ada dokunmak sanatçıyı değil onları açar.
                            if (controls.hidden) Box(Modifier.matchParentSize().bringsControls(controls, swipe = false))
                        }
                        AnimatedContent(
                            lyricsOpen && hasLyrics, Modifier.offset(x = 10.dp),
                            transitionSpec = { fadeIn(Motion.defaultEffects()) togetherWith fadeOut(Motion.fade()) }, label = "ad düğmeleri",
                        ) { reading ->
                            // Sözlerde büyük ekrandaki gibi koyu bir hapın içinde durur.
                            Row(if (reading) Modifier.padding(end = 10.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.28f)).padding(4.dp) else Modifier, Arrangement.spacedBy(if (reading) 4.dp else 0.dp)) {
                                if (reading) {
                                    TranslateButton(translation, actions.lyrics.translate)
                                    lyrics.saved?.let { LyricsMenu(it, translation, beatPercent, liveMs, actions.lyrics) }
                                } else {
                                    IconAction(R.drawable.ic_playlist_add, stringResource(R.string.add_to_playlist), actions.addToPlaylist)
                                    LikeButton(song.id, song.liked, Ink, onClick = { haptics.confirm(); actions.like() })
                                }
                            }
                        }
                    }
                    Box(Modifier.weight(1f).onSizeChanged { controls.height = it.height.toFloat() }) {
                        Column(
                            Modifier.fillMaxSize().graphicsLayer {
                                alpha = 1f - segment(controls.amount, 0f, 0.7f)
                                translationY = controls.amount * 48.dp.toPx()
                            }.pointerInput(Unit) {
                                awaitPointerEventScope {
                                    while (true) {
                                        awaitPointerEvent(PointerEventPass.Initial)
                                        touched[0] = SystemClock.uptimeMillis()
                                    }
                                }
                            }.catchesTaps(lyricsOpen),
                            verticalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Spacer(Modifier)
                            ProgressLine(positionMs, song.durationMs, Ink, actions.seek, waves = playing) {
                                // Şarkılar karışırken ya da mix hazırlanırken burada yalnız o yazar; yan yana sığmazlar.
                                AnimatedContent(mixing.on to LocalMaking.current, contentAlignment = Alignment.Center, transitionSpec = { (fadeIn(Motion.defaultEffects()) + scaleIn(Motion.defaultSpatial(), 0.85f)) togetherWith fadeOut(Motion.fade()) using SizeTransform(clip = false) }, label = "hap") { (mixes, making) ->
                                    if (mixes) MixingPill(mixing, Modifier.minimumInteractiveComponentSize())
                                    else if (making != null) GlowPill(stringResource(R.string.mix_making), mixIndex(making), Modifier.minimumInteractiveComponentSize())
                                    else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        DjPill(song, clock, fresh = actions.dj != null, actions.dj ?: actions.openDj)
                                        QualityChip(song, now.quality, growing)
                                    }
                                }
                            }
                            MainControls(now, background, haptics, actions)
                            BottomPills(output, growing, sleepMinutes, sleepOn, lyricsOpen, hasLyrics, actions)
                        }
                        if (controls.hidden) Box(Modifier.matchParentSize().bringsControls(controls, swipe = false))
                    }
                }
                TopBar(
                    listName,
                    growing,
                    actions,
                    Modifier.graphicsLayer {
                        alpha = segment(sheet.progress, 0.75f, 1f)
                        translationY = sheet.miniTopPx.floatValue * (1 - sheet.progress)
                    },
                )
                GrowCard(growing, { Ink.copy(alpha = 0.16f).compositeOver(background.value) }) { which ->
                    when (which) {
                        Growing.OUTPUT -> OutputCard(output, { permissionTurn++ }) {
                            growing.close()
                            openOutputSwitcher(context)
                        }
                        Growing.QUALITY -> QualityCard(song, now.quality)
                        Growing.MENU -> MenuCard(
                            song.title,
                            listOfNotNull(
                                MenuLine(R.drawable.ic_download, stringResource(R.string.download)) { growing.close(); actions.download() }.takeIf { song.online },
                                // Sözler açıkken kalbin yerinde çeviri durur; beğenme buradan.
                                MenuLine(if (song.liked) R.drawable.ic_heart_filled else R.drawable.ic_heart, stringResource(if (song.liked) R.string.unlike else R.string.like)) { growing.close(); haptics.confirm(); actions.like() },
                                MenuLine(R.drawable.ic_smart, stringResource(R.string.radio_from_song)) { growing.close(); actions.mix() },
                                MenuLine(R.drawable.ic_headphones, stringResource(R.string.dj)) { growing.close(); actions.openDj() },
                                MenuLine(R.drawable.ic_effect, stringResource(R.string.scene_title)) { growing.close(); actions.openScene() },
                                MenuLine(R.drawable.ic_volume, stringResource(R.string.sound_title)) { growing.close(); actions.openSound() },
                                MenuLine(R.drawable.ic_quality, stringResource(R.string.file_info)) { growing.open(Growing.QUALITY) },
                                MenuLine(R.drawable.ic_playlist_add, stringResource(R.string.add_to_playlist)) { growing.close(); actions.addToPlaylist() },
                                MenuLine(R.drawable.ic_search, stringResource(R.string.covers_find)) { growing.close(); actions.covers() },
                                MenuLine(R.drawable.ic_headphones, stringResource(R.string.open_artist)) { growing.close(); actions.openArtist() },
                                MenuLine(R.drawable.ic_library, stringResource(R.string.open_album)) { growing.close(); actions.openAlbum() },
                                MenuLine(R.drawable.ic_remove, stringResource(if (song.neverPlay) R.string.allow_play else R.string.never_play)) { growing.close(); actions.neverPlay() },
                            ),
                        )
                    }
                }
                LanguageBloom(translation, MaterialTheme.colorScheme.surfaceContainerHighest, actions.lyrics.downloadLanguages, actions.lyrics.dismissLanguages)
            }
        }
    }
}

private const val CONTROLS_MS = 5_000L

/** Zemin: mini oynatıcının hapından başlar, hızla ekranın enine ve boyuna açılır. */
internal fun Modifier.growsFromMini(sheet: PlayerSheetState): Modifier = graphicsLayer {
        val p = sheet.progress
        translationY = sheet.miniTopPx.floatValue * (1 - p)
        alpha = segment(p, 0f, 0.12f)
        // Hapın yerinden ve biçiminden başlar, hızla ekranın enine açılır.
        val open = segment(p, 0f, 0.24f)
        shape = PlayerWindow(
            inset = lerp(MiniMargin.toPx(), 0f, open),
            bottom = lerp(sheet.miniHeightPx.floatValue, size.height + 32.dp.toPx(), open),
            radius = lerp(MiniHeight.toPx() / 2, 28.dp.toPx() * sin(p * PI).toFloat(), open),
        )
        clip = true
    }

/** Boşluğa dokunmak alttaki sözlere geçmesin; sürükleme oynatıcıya gitmeye devam eder. */
private fun Modifier.catchesTaps(on: Boolean) = if (on) pointerInput(Unit) { detectTapGestures {} } else this

/** Mini kapağın yerinden tam boya büyüyen kapak şeridi; kendi içinde yana kayar. */
@Composable
private fun CoverArea(
    song: PlayableSong,
    queue: QueueState,
    songOf: (Long) -> Flow<PlayableSong?>,
    side: Dp,
    width: Dp,
    sheet: PlayerSheetState,
    cover: CoverPagerState,
    /** Kapağın kendi hareketi; giden ve gelen kapakta aynı. */
    modifier: Modifier,
    positionMs: () -> Long,
    haptics: Haptics,
    actions: PlayerActions,
    /** Kapak görünmüyorsa (sözler, DJ sahnesi) dokunuş atlamaz. */
    skips: Boolean,
    onShown: (itemId: Long, song: PlayableSong) -> Unit,
) {
    val melt = remember(sheet) { { segment(sheet.progress, 0.72f, 1f) } }
    val duration by rememberUpdatedState(song.durationMs)
    val taps = rememberSkipTaps()
    Box(
        Modifier
            .fillMaxWidth()
            .height(MeltTop + side + MeltHeight)
            .graphicsLayer {
                val p = sheet.progress
                val left = (width - side).toPx() / 2
                val scale = lerp(MiniCoverSize / side, 1f, p)
                transformOrigin = TransformOrigin(0f, 0f)
                scaleX = scale
                scaleY = scale
                // Önce ortaya gelir, sonra ortada büyür.
                val centered = (width - side * scale).toPx() / 2
                translationX = lerp(MiniCoverLeft.toPx(), centered, segment(p, 0f, 0.55f)) - scale * left
                // Şeridin içinde kapak bulanık payın altından başlar; ölçeklenince o pay da küçülür.
                val top = MeltTop.toPx()
                val miniTop = sheet.miniTopPx.floatValue + (sheet.miniHeightPx.floatValue - MiniCoverSize.toPx()) / 2
                translationY = lerp(miniTop, top, p) - scale * top
                shape = CoverWindow(
                    inset = lerp(left, 0f, p),
                    top = lerp(top, 0f, melt()),
                    bottom = lerp(top + side.toPx(), size.height, melt()),
                    // Yolda kart gibi yuvarlak köşeli, iki uçta yerine uygun.
                    radius = lerp(MiniCoverCorner.toPx() / scale, 0f, p) + 26.dp.toPx() * sin(p * PI).toFloat(),
                )
                clip = true
            }
            .skipTaps(taps, if (skips) actions.seekStep else 0) { seconds ->
                haptics.click()
                actions.seek((positionMs() + seconds * 1_000L).coerceIn(0, duration))
            },
    ) {
        MixingCovers(cover, queue, song, songOf, side, narrow = side < width, melt, modifier, onShown)
        SkipShow(taps, Modifier.graphicsLayer { alpha = melt() })
    }
}

/**
 * Sıradaki kapakların şeridi ve üstünde beliren: şarkı değişince biri ötekine karışarak geçer, kenarları zemine erir.
 * Telefonun tam ekranında ve büyük ekranın oynatıcı panelinde aynısı. [modifier] iki kapağa birden uygulanır.
 */
@Composable
internal fun MixingCovers(
    cover: CoverPagerState,
    queue: QueueState,
    song: PlayableSong,
    songOf: (Long) -> Flow<PlayableSong?>,
    side: Dp,
    narrow: Boolean,
    melt: () -> Float,
    modifier: Modifier,
    onShown: (itemId: Long, song: PlayableSong) -> Unit,
) {
    // Yandaki kapaklar zaten yüklü; sıradakine geçerken veritabanı beklenmez.
    val known = remember { HashMap<Long, PlayableSong>() }
    // İki kapak kendi katmanında toplanır.
    Box(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
    HorizontalPager(
        cover.pager,
        Modifier.mixes(coming = false) { cover.mix.amount }.then(modifier),
        userScrollEnabled = false,
        beyondViewportPageCount = 1,
        key = { page -> queue.items.getOrNull(page)?.id ?: -page.toLong() },
    ) { page ->
        val item = queue.items.getOrNull(page)
        val shown by remember(item?.songId) { songOf(item?.songId ?: -1) }
            .collectAsStateWithLifecycle(if (item?.songId == song.id) song else null)
        LaunchedEffect(item?.id, shown) {
            if (item != null) shown?.let {
                onShown(item.id, it)
                known[it.id] = it
            }
        }
        DisposableEffect(item?.id) { onDispose { item?.let { cover.mix.landed -= it.id } } }
        MeltingCover(shown?.coverKey, shown?.coverColor, side, melt, narrow = narrow) { if (item != null && shown != null) cover.mix.landed[item.id] = Unit }
    }
    val coming = queue.items.getOrNull(cover.mix.page)
    if (coming != null) {
        val shown by remember(coming.songId) { songOf(coming.songId) }.collectAsStateWithLifecycle(known[coming.songId])
        LaunchedEffect(coming.id, shown) { shown?.let { onShown(coming.id, it) } }
        if (shown != null) MeltingCover(shown?.coverKey, shown?.coverColor, side, melt, Modifier.mixes(coming = true) { cover.mix.amount }.then(modifier), narrow = narrow) { cover.mix.ready = true }
    }
    }
}

/**
 * Zemin rengi kapakla birlikte akar: kaydırırken iki kapağın renginin arasındadır, başka şarkıya atlanınca
 * 450 ms'de geçer [M07]. Yalnız çizenler okur; oynatıcı her karede yeniden kurulmaz.
 */
@Composable
internal fun rememberFlowingColor(cover: CoverPagerState, current: Color, colorOf: (Int) -> Color?): State<Color> {
    val animated = remember { Animatable(current, Color.VectorConverter(ColorSpaces.Srgb)) }
    val fallback by rememberUpdatedState(current)
    LaunchedEffect(cover) {
        snapshotFlow {
            val pager = cover.pager
            val position = (pager.currentPage + pager.currentPageOffsetFraction).coerceAtLeast(0f)
            val first = position.toInt()
            val from = colorOf(first) ?: fallback
            val color = if (position == first.toFloat()) from else lerp(from, colorOf(first + 1) ?: from, position - first)
            val mix = cover.mix
            if (mix.page >= 0) lerp(color, colorOf(mix.page) ?: color, mix.amount) to true else color to pager.isScrollInProgress
        }.collectLatest { (color, scrolling) ->
            if (scrolling || abs(cover.pager.currentPageOffsetFraction) > 0.001f) animated.snapTo(color) else animated.animateTo(color, Motion.colorFlow())
        }
    }
    return animated.asState()
}

@Composable
internal fun SongTitle(song: PlayableSong, now: NowPlaying, index: Int, onArtist: () -> Unit, modifier: Modifier) {
    // İleri gidince soldan çıkar, geri gelince sağdan.
    val order = remember { intArrayOf(index, 1) }
    if (order[0] != index) {
        order[1] = if (index > order[0]) 1 else -1
        order[0] = index
    }
    val direction = order[1]
    AnimatedContent(
        song,
        modifier,
        contentKey = { it.id },
        transitionSpec = {
            (fadeIn(Motion.songIn()) + slideInHorizontally(Motion.songSlide()) { direction * it / 9 }) togetherWith
                (fadeOut(Motion.songOut()) + slideOutHorizontally(Motion.songSlide()) { -direction * it / 9 })
        },
        label = "ad",
    ) { shown ->
        Column(Modifier.fillMaxWidth()) {
            RunningTitle(shown.title)
            Text(
                songLine(now, shown),
                Modifier.clickable(enabled = shown.artistId != null || shown.online && shown.artist != null, onClickLabel = stringResource(R.string.open_artist), onClick = onArtist),
                style = MaterialTheme.typography.bodyLarge,
                color = Ink.copy(alpha = ReadableColor.SECONDARY_ALPHA),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Ad hep tek satırdır: ikinci satır üstündeki söze binerdi. Sığmayan ad üç kez yavaşça kayar, sonra başında durur;
 * sağ ucu solar. Animasyonlar kapalıysa üç nokta ile kesilir.
 */
@Composable
private fun RunningTitle(title: String) {
    val style = MaterialTheme.typography.headlineSmall
    if (!Motion.enabled) return Text(title, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
    var wide by remember(title) { mutableIntStateOf(0) }
    Text(
        title,
        Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
            drawContent()
            if (wide > size.width) drawRect(Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), size.width - 22.dp.toPx(), size.width), blendMode = BlendMode.DstIn)
        }.basicMarquee(iterations = 3, initialDelayMillis = 2_500, repeatDelayMillis = 2_500, velocity = 34.dp),
        style = style, maxLines = 1, softWrap = false, onTextLayout = { wide = it.size.width },
    )
}

/**
 * Kapağın bulanık hali bütün zemine yayılır; renk düz değil, kapağın dağılımındadır. Kapaklarla aynı anda, aynı oranda
 * değişir: kaydırırken parmakla, karışırken [CoverMix] ile.
 */
@Composable
internal fun Ambient(cover: CoverPagerState, coverOf: (Int) -> String?, current: String?, modifier: Modifier) {
    // Düz görünüşte oynatıcının tek bulanıklığı kapağın kenarındadır ([MeltingCover]).
    if (Skin.flat) return
    val covers = LocalCovers.current
    val fallback by rememberUpdatedState(current)
    // Sayfa ve payı; yalnız çizerken okunur.
    fun share(page: Int): Float {
        val position = (cover.pager.currentPage + cover.pager.currentPageOffsetFraction).coerceAtLeast(0f)
        val own = (1f - abs(position - page)).coerceIn(0f, 1f)
        val mix = cover.mix
        if (mix.page < 0) return own
        return own * (1f - mix.amount) + if (mix.page == page) mix.amount else 0f
    }
    val pages by remember(cover) {
        derivedStateOf {
            val at = cover.pager.currentPage
            listOf(at - 1, at, at + 1, cover.mix.page).filter { it >= 0 }.distinct()
        }
    }
    Box(modifier.fillMaxSize()) {
        pages.forEach { page ->
            key(page) {
                val shown = coverOf(page) ?: fallback.takeIf { page == cover.pager.currentPage }
                if (!shown.isNullOrEmpty()) {
                    AsyncImage(
                        covers.small(shown), null,
                        Modifier.fillMaxSize().graphicsLayer { alpha = ReadableColor.AMBIENT_ALPHA * share(page) }.lightBlur(72.dp),
                        contentScale = ContentScale.FillBounds,
                    )
                }
            }
        }
    }
}

@Composable
private fun TopBar(listName: String, growing: GrowState, actions: PlayerActions, modifier: Modifier) {
    // Kapak açık renk de olabilir; üstten inen gölge yazıyı ve durum çubuğunu okunur tutar.
    // Uzun ve yavaş söner ki şerit gibi görünmesin.
    val shade = remember {
        Brush.verticalGradient(*Array(9) { step -> (step / 8f).let { t -> t to Color.Black.copy(alpha = 0.52f * (1 - t) * (1 - t) * (1 + 2 * t)) } })
    }
    Row(
        modifier.fillMaxWidth().background(shade).statusBarsPadding().padding(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 96.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconAction(R.drawable.ic_collapse, stringResource(R.string.collapse_player), actions.collapse)
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.now_playing), style = MaterialTheme.typography.labelMedium)
            Text(listName, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconAction(R.drawable.ic_more, stringResource(R.string.more), { growing.open(Growing.MENU) }, Modifier.growsInto(growing, Growing.MENU))
    }
}

/** Dosyanın gerçek biçimi: "FLAC Hi-Res", "FLAC Kayıpsız", "MP3 320 kbps". */
@Composable
private fun QualityChip(song: PlayableSong, quality: AudioQuality?, growing: GrowState) {
    qualityText(song, quality)?.let { (icon, text) -> Pill(icon, text, growing) }
}

/** Biçimin simgesi ve yazısı; bilinmiyorsa null. */
@Composable
internal fun qualityText(song: PlayableSong, quality: AudioQuality?): Pair<Int, String>? {
    if (song.online) return R.drawable.ic_cloud to stringResource(R.string.online)
    val label = QualityLabel.of(song.codec, song.bitrate, quality) ?: return null
    val detail = when (label.kind) {
        QualityLabel.Kind.HI_RES -> stringResource(R.string.hi_res)
        QualityLabel.Kind.LOSSLESS -> stringResource(R.string.lossless)
        QualityLabel.Kind.LOSSY -> label.kbps?.let { stringResource(R.string.kbps, it) }
    }
    return R.drawable.ic_quality to listOfNotNull(label.format, detail).joinToString(" ")
}

@Composable
private fun Pill(@DrawableRes icon: Int, text: String, growing: GrowState) {
    Row(
        Modifier.minimumInteractiveComponentSize().growsInto(growing, Growing.QUALITY).clip(CircleShape).background(PillColor)
            .clickable(role = Role.Button) { growing.open(Growing.QUALITY) }.padding(horizontal = 12.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), null, Modifier.size(16.dp))
        Text(text, style = MaterialTheme.typography.labelMedium)
    }
}

/** DJ'in düğmesi: içinde sözlerin zeminindeki sıvı akar. Dokununca DJ havayı değiştirir. */
@Composable
internal fun DjPill(song: PlayableSong, clock: State<Float>, /** DJ çalıyor; dokununca hava değişir. Çalmıyorsa paneli açılır. */ fresh: Boolean, onClick: () -> Unit) {
    val label = stringResource(if (fresh) R.string.dj_change else R.string.dj_start)
    val mesh = rememberMeshColors(song.coverKey, song.coverColor, exact = true)
    // Beyaz yazı her kapakta okunsun diye renkler canlı ama koyuca.
    val colors = remember(mesh) { mesh.map { color -> derivedStateOf { Color(ReadableColor.vivid(color.value.toArgb())) } } }
    val liquid = remember { Liquid() }
    val calm = remember { BeatFlow() }
    Row(
        Modifier.minimumInteractiveComponentSize().clip(CircleShape).drawBehind { liquid.draw(this, Rect(0f, 0f, size.width, size.height), size.height / 2, colors, clock.value * 2.4f, calm) }.raised(Color.Transparent)
            .clickable(onClickLabel = label, role = Role.Button, onClick = onClick).padding(horizontal = 13.dp, vertical = 5.dp),
        Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
    ) {
        Icon(painterResource(if (fresh) R.drawable.ic_refresh else R.drawable.ic_headphones), label, Modifier.size(16.dp), tint = Ink)
        Text(stringResource(R.string.dj), style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold), color = Ink)
    }
}

/** Karıştır, önceki, çal, sonraki, tekrar tek sırada. */
@Composable
private fun MainControls(now: NowPlaying, background: State<Color>, haptics: Haptics, actions: PlayerActions) {
    fun withClick(action: () -> Unit): () -> Unit = { haptics.click(); action() }
    Skin.paint?.let { return FlatControls(it, now, ::withClick, actions) }
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ToggleIcon(
            R.drawable.ic_shuffle, stringResource(if (now.shuffle) R.string.shuffle_on else R.string.shuffle_off),
            now.shuffle, Ink, actions.shuffle,
        )
        IconAction(R.drawable.ic_previous, stringResource(R.string.previous), withClick(actions.previous), size = 64.dp, iconSize = 42.dp)
        Box(Modifier.snowy(14, 38.dp, 7.dp)) { PlayButton(now.isPlaying, Color.Transparent, Ink, 76.dp, withClick(actions.toggle), connecting = now.connecting) }
        IconAction(R.drawable.ic_next, stringResource(R.string.next), withClick(actions.next), size = 64.dp, iconSize = 42.dp)
        ToggleIcon(
            if (now.repeat == RepeatMode.ONE) R.drawable.ic_repeat_one else R.drawable.ic_repeat,
            stringResource(
                when (now.repeat) {
                    RepeatMode.OFF -> R.string.repeat_off
                    RepeatMode.ALL -> R.string.repeat_all
                    RepeatMode.ONE -> R.string.repeat_one
                },
            ),
            now.repeat != RepeatMode.OFF, Ink, actions.repeat,
        )
    }
}

/** Aynı beş düğme Material 3 Expressive takımıyla: basılan genişler, komşuları daralır, köşeler biçim değiştirir. */
@Composable
private fun FlatControls(paint: ColorScheme, now: NowPlaying, click: (() -> Unit) -> () -> Unit, actions: PlayerActions) = Row(Modifier.fillMaxWidth().height(80.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
    @Composable
    fun Toggle(icon: Int, label: String, on: Boolean, action: () -> Unit) =
        GroupKey(icon, label, if (on) paint.tertiaryContainer else paint.surfaceContainerHigh, if (on) paint.onTertiaryContainer else paint.onSurfaceVariant, 0.62f, if (on) 14.dp else 26.dp, 24.dp, click(action))
    Toggle(R.drawable.ic_shuffle, stringResource(if (now.shuffle) R.string.shuffle_on else R.string.shuffle_off), now.shuffle, actions.shuffle)
    GroupKey(R.drawable.ic_previous, stringResource(R.string.previous), paint.secondaryContainer, paint.onSecondaryContainer, 0.9f, 26.dp, 32.dp, click(actions.previous))
    val plays = now.isPlaying || now.connecting
    GroupKey(paint.primary, stringResource(if (plays) R.string.pause else R.string.play), 1.35f, if (plays) 24.dp else 40.dp, click(actions.toggle)) {
        if (now.connecting) Morphing(Modifier.size(52.dp), paint.onPrimary) else PlayPauseIcon(plays, paint.onPrimary, 40.dp)
    }
    GroupKey(R.drawable.ic_next, stringResource(R.string.next), paint.secondaryContainer, paint.onSecondaryContainer, 0.9f, 26.dp, 32.dp, click(actions.next))
    Toggle(
        if (now.repeat == RepeatMode.ONE) R.drawable.ic_repeat_one else R.drawable.ic_repeat,
        stringResource(when (now.repeat) { RepeatMode.OFF -> R.string.repeat_off; RepeatMode.ALL -> R.string.repeat_all; RepeatMode.ONE -> R.string.repeat_one }), now.repeat != RepeatMode.OFF, actions.repeat,
    )
}

/** Altta iki hap: ses çıkışı; uyku zamanlayıcı ve sıra. */
@Composable
private fun BottomPills(output: Output, growing: GrowState, sleepMinutes: Int?, sleepOn: Boolean, lyricsOpen: Boolean, hasLyrics: Boolean, actions: PlayerActions) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val name = output.name ?: stringResource(R.string.audio_output)
        Pill(output.kind.icon, name, Modifier.weight(1f).growsInto(growing, Growing.OUTPUT), output.battery?.let { "%$it" }) { growing.open(Growing.OUTPUT) }
        // Hap 52, düğme 44, boşluk her yanda 4: seçili beyaz daire hapla eş merkezli.
        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) { Row(
            Modifier.clip(CircleShape).background(PillColor).height(52.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconAction(
                R.drawable.ic_lyrics,
                stringResource(if (lyricsOpen) R.string.lyrics_close else R.string.lyrics_open),
                actions.toggleLyrics,
                if (lyricsOpen) Modifier.background(Solid, CircleShape) else Modifier,
                size = 44.dp,
                tint = if (lyricsOpen) (if (Skin.flat) OnSolid else Color.Black) else Ink.copy(alpha = if (hasLyrics) 1f else 0.55f),
            )
            val sleep = stringResource(R.string.sleep_timer)
            Row(
                Modifier
                    .clip(CircleShape)
                    .clickable(onClickLabel = sleep, role = Role.Button, onClick = actions.openSleep)
                    .height(44.dp)
                    .padding(horizontal = 12.dp)
                    .animateContentSize(Motion.defaultSpatial()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(if (sleepOn) R.drawable.ic_moon_filled else R.drawable.ic_moon), sleep, Modifier.size(22.dp))
                if (sleepOn) {
                    Text(
                        if (sleepMinutes != null) stringResource(R.string.minutes_short, sleepMinutes) else stringResource(R.string.song_end_short),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
            IconAction(R.drawable.ic_queue, stringResource(R.string.queue), actions.openQueue, size = 44.dp)
        } }
    }
}

@Composable
private fun Pill(icon: Int, text: String, modifier: Modifier, detail: String?, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Row(
        modifier
            .pressScale(source)
            .clip(CircleShape)
            .background(PillColor)
            .clickable(source, LocalIndication.current, role = Role.Button, onClick = onClick)
            .heightIn(min = 52.dp)
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), null, Modifier.size(22.dp))
        Text(text, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (detail != null) Text(detail, style = MaterialTheme.typography.labelLarge, color = Ink.copy(alpha = 0.78f))
    }
}

private val PillColor get() = Skin.paint?.secondaryContainer ?: Ink.copy(alpha = 0.12f)

/** Oynatıcı zemininin görünen penceresi: miniyken hap, tam boyda ekranın tamamı. */
private class PlayerWindow(private val inset: Float, private val bottom: Float, private val radius: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Rounded(RoundRect(inset, 0f, size.width - inset, bottom, CornerRadius(radius)))
}

/** Kapak şeridinin görünen penceresi: miniyken yalnız kare kapak, tam boyda bütün şerit. */
internal class CoverWindow(
    private val inset: Float,
    private val top: Float,
    private val bottom: Float,
    private val radius: Float,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Rounded(RoundRect(inset, top, size.width - inset, bottom, CornerRadius(radius)))
}
