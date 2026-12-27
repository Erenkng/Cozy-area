package com.eren.muzik.ui.player

import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.Icon
import androidx.compose.foundation.background
import com.eren.muzik.ui.theme.BrandInk
import com.eren.muzik.ui.sound.label
import com.eren.muzik.ui.sound.SceneArt
import com.eren.muzik.player.SceneTuning
import kotlinx.coroutines.flow.Flow
import com.eren.muzik.ui.components.WaitingRing
import com.eren.muzik.ui.gesture.Haptics
import com.eren.muzik.player.QueueItem
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.EnterTransition
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import com.eren.muzik.ui.theme.ReadableColor
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eren.muzik.R
import com.eren.muzik.data.PlayableSong
import com.eren.muzik.player.NowPlaying
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.components.PlayPauseIcon
import com.eren.muzik.ui.motion.Motion

// Büyüyen kapak bu ölçülerden başlar; satırın yerleşimi de bunları kullanır.
val MiniHeight = 54.dp
val MiniCoverSize = 40.dp
/** Hapın ekran kenarına uzaklığı. */
val MiniMargin = 12.dp
/** Kapağın ekranın solundan uzaklığı; hapın yuvarlağıyla eş merkezli dursun diye üstten boşluğu kadar içeride. */
val MiniCoverLeft = MiniMargin + (MiniHeight - MiniCoverSize) / 2
val MiniCoverCorner = MiniCoverSize / 2

/**
 * Gezinmenin üstünde yüzen hap; camı [com.eren.muzik.ui.FloatingBars] çizer. Şarkının neresinde olduğu çalma düğmesinin
 * çevresindeki halkadan okunur. [arrivals] her arttığında kapak zıplar: sıraya bir şey eklendi. */
@Composable
fun MiniPlayer(
    song: PlayableSong,
    now: NowPlaying,
    positionMs: () -> Long,
    coverHidden: () -> Boolean,
    arrivals: Int,
    onOpen: () -> Unit,
    onToggle: () -> Unit,
    onNext: () -> Unit,
    /** Ses efekti; açıksa düğmede kendi resmi durur. */
    scene: SceneTuning,
    onScene: () -> Unit,
    /** Kaydırınca gelecek önceki ve sonraki; yoksa ya da kaydırma kapalıysa null. */
    before: QueueItem?,
    after: QueueItem?,
    songOf: (Long) -> Flow<PlayableSong?>,
    /** Sıradaki öğenin kimliği. */
    onSwipe: (Long) -> Unit,
    haptics: Haptics,
    modifier: Modifier = Modifier,
) {
    val swipe = remember { MiniSwipe(haptics) }
    LaunchedEffect(song.id) { swipe.arrived() }
    val nextLabel = stringResource(R.string.next)
    val previousLabel = stringResource(R.string.previous)
    val bump = remember { Animatable(1f) }
    LaunchedEffect(arrivals) {
        if (arrivals == 0) return@LaunchedEffect
        bump.snapTo(1.18f)
        bump.animateTo(1f, Motion.fastSpatial())
    }
    CompositionLocalProvider(LocalContentColor provides Color.White) {
        Row(
            modifier
                .padding(horizontal = MiniMargin)
                .fillMaxWidth()
                .clip(CircleShape)
                .clickable(onClickLabel = stringResource(R.string.open_player), onClick = onOpen)
                .heightIn(min = MiniHeight)
                .padding(end = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.weight(1f).swipesSong(swipe, song.id, before, after, onSwipe).semantics {
                    customActions = listOfNotNull(
                        after?.let { CustomAccessibilityAction(nextLabel) { onSwipe(it.id); true } }, before?.let { CustomAccessibilityAction(previousLabel) { onSwipe(it.id); true } },
                    )
                }.sideFade { swipe.shift(song.id) != 0f },
            ) {
                MiniSong(
                    song, songLine(now, song), Modifier.graphicsLayer { translationX = swipe.shift(song.id) }, plain = { swipe.swiped },
                    coverLook = {
                        // Büyüme başlayınca yerini uçan kapağa bırakır.
                        alpha = if (coverHidden()) 0f else 1f
                        scaleX = bump.value
                        scaleY = bump.value
                    },
                    mixing = LocalMixing.current,
                )
                // Komşular kenarda bekler, parmakla birlikte girer.
                val (left, right) = swipe.held ?: (before to after)
                listOf(-1 to left, 1 to right).forEach { (side, item) ->
                    val neighbour = item?.let { remember(it.songId) { songOf(it.songId) }.collectAsStateWithLifecycle(null).value } ?: return@forEach
                    MiniSong(
                        neighbour, neighbour.artist ?: stringResource(R.string.unknown_artist),
                        Modifier.matchParentSize().graphicsLayer {
                            translationX = swipe.shift(song.id) + side * size.width
                            alpha = if (swipe.shift(song.id) * side < 0f) 1f else 0f
                        }.clearAndSetSemantics {},
                    )
                }
            }
            val effect = stringResource(R.string.scene_title)
            val sounds = scene.heard.map { stringResource(it.first.label) }.joinToString(" + ").ifEmpty { stringResource(R.string.scene_off) }
            IconButton(onScene, Modifier.size(44.dp).semantics { contentDescription = effect; stateDescription = sounds }) {
                if (scene.on) Box(Modifier.size(32.dp).background(Color.White, CircleShape), Alignment.Center) {
                    // İki efekt çapraz durur.
                    val heard = scene.heard
                    if (heard.size == 1) SceneArt(heard[0].first, BrandInk, Modifier.size(20.dp))
                    else {
                        SceneArt(heard[0].first, BrandInk, Modifier.align(Alignment.TopStart).padding(start = 4.dp, top = 5.dp).size(13.dp))
                        SceneArt(heard[1].first, BrandInk, Modifier.align(Alignment.BottomEnd).padding(end = 4.dp, bottom = 5.dp).size(13.dp))
                    }
                }
                else Icon(painterResource(R.drawable.ic_effect), null, Modifier.size(22.dp), Color.White.copy(alpha = 0.85f))
            }
            val label = stringResource(if (now.isPlaying || now.connecting) R.string.pause else R.string.play)
            IconButton(onToggle, Modifier.size(46.dp).semantics { contentDescription = label }) {
                Box(
                    Modifier.size(36.dp).drawBehind {
                        if (now.connecting) return@drawBehind
                        val line = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round)
                        val inset = Offset(line.width / 2, line.width / 2)
                        val ring = Size(size.width - line.width, size.height - line.width)
                        val played = (positionMs().toFloat() / song.durationMs.coerceAtLeast(1)).coerceIn(0f, 1f)
                        drawArc(Color.White.copy(alpha = 0.22f), 0f, 360f, false, inset, ring, style = line)
                        if (played > 0f) drawArc(Color.White, -90f, 360f * played, false, inset, ring, style = line)
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    PlayPauseIcon(now.isPlaying || now.connecting, Color.White, 18.dp)
                    if (now.connecting) WaitingRing(Modifier.size(36.dp), Color.White, 2.5.dp)
                }
            }
            IconAction(R.drawable.ic_next, stringResource(R.string.next), onNext)
        }
    }
}

/** Kapak, ad ve sanatçı. [plain]: kaydırarak gelindi, ad zaten yerinde; yeniden belirmez. */
@Composable
private fun MiniSong(song: PlayableSong, line: String, modifier: Modifier, plain: () -> Boolean = { true }, coverLook: GraphicsLayerScope.() -> Unit = {}, mixing: MixingLook? = null) = Row(
    modifier.fillMaxWidth().padding(start = MiniCoverLeft - MiniMargin), Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    Cover(song.coverKey, song.coverColor, Modifier.size(MiniCoverSize).graphicsLayer(coverLook), shape = RoundedCornerShape(MiniCoverCorner), name = song.title)
    AnimatedContent(
        song to line,
        Modifier.weight(1f),
        contentKey = { it.first.id },
        transitionSpec = {
            if (plain()) EnterTransition.None togetherWith ExitTransition.None
            else (fadeIn(Motion.defaultEffects()) + slideInVertically(Motion.defaultSpatial()) { it / 2 }) togetherWith fadeOut(Motion.fade())
        },
        label = "mini ad",
    ) { (shown, under) ->
        Column {
            Text(shown.title, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (mixing?.on == true) MixingShort(mixing, MaterialTheme.typography.bodySmall)
            else Text(under, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = ReadableColor.SECONDARY_ALPHA), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Adın altındaki satır: sanatçı, ya da neden beklediği. */
@Composable
internal fun songLine(now: NowPlaying, song: PlayableSong): String = when {
    now.waitingForTap -> stringResource(R.string.tap_to_play)
    now.connecting -> stringResource(R.string.connecting)
    else -> song.artist ?: stringResource(R.string.unknown_artist)
}
