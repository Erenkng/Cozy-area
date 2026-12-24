package com.eren.muzik.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.VectorConverter
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eren.muzik.R
import com.eren.muzik.data.PlayableSong
import com.eren.muzik.player.NowPlaying
import com.eren.muzik.player.QueueState
import com.eren.muzik.player.RepeatMode
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.components.LikeButton
import com.eren.muzik.ui.components.MeltHeight
import com.eren.muzik.ui.components.MeltingCover
import com.eren.muzik.ui.components.PlayButton
import com.eren.muzik.ui.components.SeekHint
import com.eren.muzik.ui.components.ToggleIcon
import com.eren.muzik.ui.gesture.Haptics
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.motion.lerp
import com.eren.muzik.ui.motion.segment
import com.eren.muzik.ui.theme.ReadableColor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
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
    val collapse: () -> Unit,
    /** Sıradaki öğeye geç; çalıyorsa çalmaya, duruyorsa durmaya devam eder. */
    val showItem: (Long) -> Unit,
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
    actions: PlayerActions,
    modifier: Modifier = Modifier,
) {
    val items by rememberUpdatedState(queue.items)
    val cover = rememberCoverPagerState(queue, haptics)
    val fallback = MaterialTheme.colorScheme.surfaceVariant.toArgb()
    // Sayfaların zemin rengi; kapaklar yüklendikçe dolar.
    val pageColors = remember { mutableStateMapOf<Long, Color>() }
    val background = rememberFlowingColor(cover, Color(ReadableColor.background(song.coverColor ?: fallback))) { page ->
        items.getOrNull(page)?.let { pageColors[it.id] }
    }
    CompositionLocalProvider(LocalContentColor provides Color.White) {
        BoxWithConstraints(modifier.fillMaxSize()) {
            // Kısa ekranda ya da büyük yazıda kapak küçülür, düğmeler hep görünür kalır.
            val width = maxWidth
            val side = minOf(width, maxHeight * 0.52f)
            val coverHeight = with(LocalDensity.current) { side.toPx() }
            Box(
                Modifier.fillMaxSize().playerGestures(sheet, cover, coverHeight) { page ->
                    items.getOrNull(page)?.let { actions.showItem(it.id) }
                },
            ) {
                Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        val p = sheet.progress
                        translationY = sheet.miniTopPx.floatValue * (1 - p)
                        alpha = segment(p, 0f, 0.12f)
                        // Yolda köşeleri yuvarlanır, iki uçta düzdür.
                        shape = TopRounded(28.dp.toPx() * sin(p * PI).toFloat())
                        clip = true
                    }.drawBehind { drawRect(background.value) },
                )
                Column(
                    Modifier.fillMaxSize().navigationBarsPadding().padding(top = side + MeltHeight).graphicsLayer {
                        val p = sheet.progress
                        alpha = segment(p, 0.45f, 0.95f)
                        translationY = (1 - p) * sheet.miniTopPx.floatValue * 0.4f
                    }.padding(horizontal = 20.dp).padding(bottom = 12.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    SongTitle(song, now.waitingForTap, queue.currentIndex)
                    ProgressLine(positionMs, song.durationMs, now.isPlaying, Color.White, actions.seek)
                    MainControls(now.isPlaying, background, haptics, actions)
                    SecondaryControls(song, now, haptics, actions)
                }
                CoverArea(song, queue, songOf, side, width, sheet, cover, positionMs, haptics, actions) { itemId, color ->
                    pageColors[itemId] = Color(ReadableColor.background(color ?: fallback))
                }
                TopBar(
                    listName,
                    actions,
                    Modifier.graphicsLayer {
                        alpha = segment(sheet.progress, 0.75f, 1f)
                        translationY = sheet.miniTopPx.floatValue * (1 - sheet.progress)
                    },
                )
            }
        }
    }
}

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
    positionMs: () -> Long,
    haptics: Haptics,
    actions: PlayerActions,
    onColor: (itemId: Long, color: Int?) -> Unit,
) {
    val melt = remember(sheet) { { segment(sheet.progress, 0.72f, 1f) } }
    val duration by rememberUpdatedState(song.durationMs)
    val scope = rememberCoroutineScope()
    val hint = remember { Animatable(0f) }
    var hintSide by remember { mutableIntStateOf(1) }
    Box(
        Modifier
            .fillMaxWidth()
            .height(side + MeltHeight)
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
                translationY = lerp(sheet.miniTopPx.floatValue + (sheet.miniHeightPx.floatValue - MiniCoverSize.toPx()) / 2, 0f, p)
                shape = CoverWindow(
                    inset = lerp(left, 0f, p),
                    bottom = lerp(side.toPx(), size.height, melt()),
                    // Yolda kart gibi yuvarlak köşeli, iki uçta yerine uygun.
                    radius = lerp(MiniCoverCorner.toPx() / scale, 0f, p) + 26.dp.toPx() * sin(p * PI).toFloat(),
                )
                clip = true
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = { at ->
                        // Sağ yarı ileri, sol yarı geri; 10 saniye [J11].
                        hintSide = if (at.x > size.width / 2) 1 else -1
                        haptics.click()
                        actions.seek((positionMs() + hintSide * 10_000).coerceIn(0, duration))
                        scope.launch {
                            hint.snapTo(0f)
                            hint.animateTo(1f, Motion.colorFlow())
                        }
                    },
                )
            },
    ) {
        HorizontalPager(
            cover.pager,
            userScrollEnabled = false,
            beyondViewportPageCount = 1,
            key = { page -> queue.items.getOrNull(page)?.id ?: -page.toLong() },
        ) { page ->
            val item = queue.items.getOrNull(page)
            val shown by remember(item?.songId) { songOf(item?.songId ?: -1) }
                .collectAsStateWithLifecycle(if (item?.songId == song.id) song else null)
            LaunchedEffect(item?.id, shown) { if (item != null && shown != null) onColor(item.id, shown?.coverColor) }
            MeltingCover(shown?.coverKey, shown?.coverColor, side, melt)
        }
        SeekHint(
            { hint.value },
            { Text(stringResource(if (hintSide > 0) R.string.seek_forward else R.string.seek_back), style = MaterialTheme.typography.labelLarge) },
            Modifier.align(if (hintSide > 0) Alignment.CenterEnd else Alignment.CenterStart).padding(horizontal = 40.dp),
        )
    }
}

/**
 * Zemin rengi kapakla birlikte akar: kaydırırken iki kapağın renginin arasındadır, başka şarkıya atlanınca
 * 450 ms'de geçer [M07]. Yalnız çizenler okur; oynatıcı her karede yeniden kurulmaz.
 */
@Composable
private fun rememberFlowingColor(cover: CoverPagerState, current: Color, colorOf: (Int) -> Color?): State<Color> {
    val animated = remember { Animatable(current, Color.VectorConverter(ColorSpaces.Srgb)) }
    val fallback by rememberUpdatedState(current)
    LaunchedEffect(cover) {
        snapshotFlow {
            val pager = cover.pager
            val position = (pager.currentPage + pager.currentPageOffsetFraction).coerceAtLeast(0f)
            val first = position.toInt()
            val from = colorOf(first) ?: fallback
            val color = if (position == first.toFloat()) from else lerp(from, colorOf(first + 1) ?: from, position - first)
            color to pager.isScrollInProgress
        }.collectLatest { (color, scrolling) ->
            if (scrolling || abs(cover.pager.currentPageOffsetFraction) > 0.001f) animated.snapTo(color) else animated.animateTo(color, Motion.colorFlow())
        }
    }
    return animated.asState()
}

@Composable
private fun SongTitle(song: PlayableSong, waiting: Boolean, index: Int) {
    // İleri gidince soldan çıkar, geri gelince sağdan.
    val order = remember { intArrayOf(index, 1) }
    if (order[0] != index) {
        order[1] = if (index > order[0]) 1 else -1
        order[0] = index
    }
    val direction = order[1]
    AnimatedContent(
        song,
        contentKey = { it.id },
        transitionSpec = {
            (fadeIn(Motion.defaultEffects()) + slideInHorizontally(Motion.defaultSpatial()) { direction * it / 6 }) togetherWith
                (fadeOut(Motion.fade()) + slideOutHorizontally(Motion.defaultSpatial()) { -direction * it / 6 })
        },
        label = "ad",
    ) { shown ->
        Column(Modifier.fillMaxWidth()) {
            Text(shown.title, style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                if (waiting) stringResource(R.string.tap_to_play) else shown.artist ?: stringResource(R.string.unknown_artist),
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White.copy(alpha = ReadableColor.SECONDARY_ALPHA),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun TopBar(listName: String, actions: PlayerActions, modifier: Modifier) {
    // Kapak açık renk de olabilir; düğmeler kendi koyu zemininde durur.
    val scrim = Color.Black.copy(alpha = 0.55f)
    Row(
        modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconAction(R.drawable.ic_collapse, stringResource(R.string.collapse_player), actions.collapse, Modifier.background(scrim, CircleShape))
        Text(
            listName,
            Modifier.weight(1f, fill = false).background(scrim, CircleShape).padding(horizontal = 12.dp, vertical = 6.dp),
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        IconAction(R.drawable.ic_queue, stringResource(R.string.queue), actions.openQueue, Modifier.background(scrim, CircleShape))
    }
}

@Composable
private fun MainControls(isPlaying: Boolean, background: State<Color>, haptics: Haptics, actions: PlayerActions) {
    fun withClick(action: () -> Unit): () -> Unit = { haptics.click(); action() }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconAction(R.drawable.ic_previous, stringResource(R.string.previous), withClick(actions.previous), size = 64.dp, iconSize = 34.dp)
        PlayButton(isPlaying, Color.White, background.value, 80.dp, withClick(actions.toggle))
        IconAction(R.drawable.ic_next, stringResource(R.string.next), withClick(actions.next), size = 64.dp, iconSize = 34.dp)
    }
}

@Composable
private fun SecondaryControls(song: PlayableSong, now: NowPlaying, haptics: Haptics, actions: PlayerActions) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        LikeButton(
            song.id, song.liked, Color.White.copy(alpha = if (song.liked) 1f else 0.65f),
            onClick = { haptics.confirm(); actions.like() },
        )
        ToggleIcon(
            R.drawable.ic_shuffle, stringResource(if (now.shuffle) R.string.shuffle_on else R.string.shuffle_off),
            now.shuffle, Color.White, actions.shuffle,
        )
        ToggleIcon(
            if (now.repeat == RepeatMode.ONE) R.drawable.ic_repeat_one else R.drawable.ic_repeat,
            stringResource(
                when (now.repeat) {
                    RepeatMode.OFF -> R.string.repeat_off
                    RepeatMode.ALL -> R.string.repeat_all
                    RepeatMode.ONE -> R.string.repeat_one
                },
            ),
            now.repeat != RepeatMode.OFF, Color.White, actions.repeat,
        )
        IconAction(R.drawable.ic_queue, stringResource(R.string.queue), actions.openQueue, tint = Color.White.copy(alpha = 0.65f))
    }
}

private class TopRounded(private val radius: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val corner = CornerRadius(radius)
        return Outline.Rounded(RoundRect(0f, 0f, size.width, size.height, corner, corner, CornerRadius.Zero, CornerRadius.Zero))
    }
}

/** Kapak şeridinin görünen penceresi: miniyken yalnız kare kapak, tam boyda bütün şerit. */
private class CoverWindow(private val inset: Float, private val bottom: Float, private val radius: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Rounded(RoundRect(inset, 0f, size.width - inset, bottom, CornerRadius(radius)))
}
