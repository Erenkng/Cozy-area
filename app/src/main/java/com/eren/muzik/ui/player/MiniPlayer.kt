package com.eren.muzik.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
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
import androidx.compose.material3.CircularProgressIndicator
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
val MiniHeight = 64.dp
val MiniCoverSize = 46.dp
/** Hapın ekran kenarına uzaklığı. */
val MiniMargin = 12.dp
/** Kapağın ekranın solundan uzaklığı; hapın yuvarlağıyla eş merkezli dursun diye üstten boşluğu kadar içeride. */
val MiniCoverLeft = MiniMargin + (MiniHeight - MiniCoverSize) / 2
val MiniCoverCorner = MiniCoverSize / 2

/**
 * Gezinmenin üstünde yüzen hap. İçinde kapağın renkleri alttan yükselir; şarkının neresinde olduğu çalma düğmesinin
 * çevresindeki halkadan okunur. [arrivals] her arttığında kapak zıplar: sıraya bir şey eklendi. */
@Composable
fun MiniPlayer(
    song: PlayableSong,
    now: NowPlaying,
    positionMs: () -> Long,
    coverHidden: () -> Boolean,
    arrivals: Int,
    mesh: List<State<Color>>,
    clock: State<Float>,
    onOpen: () -> Unit,
    onToggle: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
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
                .shadow(14.dp, CircleShape)
                .clip(CircleShape)
                .background(Color(0xFF232328))
                .risingMesh(mesh, clock)
                .border(1.dp, Color.White.copy(alpha = 0.10f), CircleShape)
                .clickable(onClickLabel = stringResource(R.string.open_player), onClick = onOpen)
                .heightIn(min = MiniHeight)
                .padding(start = MiniCoverLeft - MiniMargin, end = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Cover(
                song.coverKey,
                song.coverColor,
                Modifier.size(MiniCoverSize).graphicsLayer {
                    // Büyüme başlayınca yerini uçan kapağa bırakır.
                    alpha = if (coverHidden()) 0f else 1f
                    scaleX = bump.value
                    scaleY = bump.value
                },
                shape = RoundedCornerShape(MiniCoverCorner),
            )
            AnimatedContent(
                song,
                Modifier.weight(1f).padding(start = 4.dp),
                contentKey = { it.id },
                transitionSpec = {
                    (fadeIn(Motion.defaultEffects()) + slideInVertically(Motion.defaultSpatial()) { it / 2 }) togetherWith
                        fadeOut(Motion.fade())
                },
                label = "mini ad",
            ) { shown ->
                Column {
                    Text(shown.title, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        songLine(now, shown),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = ReadableColor.SECONDARY_ALPHA),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            val label = stringResource(if (now.isPlaying || now.connecting) R.string.pause else R.string.play)
            IconButton(onToggle, Modifier.size(48.dp).semantics { contentDescription = label }) {
                Box(
                    Modifier.size(40.dp).drawBehind {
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
                    PlayPauseIcon(now.isPlaying || now.connecting, Color.White, 20.dp)
                    if (now.connecting) CircularProgressIndicator(Modifier.size(40.dp), Color.White, 2.5.dp)
                }
            }
            IconAction(R.drawable.ic_next, stringResource(R.string.next), onNext)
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
