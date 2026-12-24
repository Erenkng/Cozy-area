package com.eren.muzik.ui.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.eren.muzik.R
import com.eren.muzik.ui.gesture.rememberHaptics
import com.eren.muzik.ui.motion.Motion
import kotlin.math.PI
import kotlin.math.sin

/**
 * İnce ilerleme çizgisi; çalarken geçen kısım dalgalanır, durunca düzleşir [M08].
 * Sürüklerken yalnız gösterge oynar; sarma parmak kalkınca yapılır.
 */
@Composable
fun ProgressLine(
    positionMs: () -> Long,
    durationMs: Long,
    isPlaying: Boolean,
    color: Color,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    middle: @Composable () -> Unit = {},
) {
    var dragged by remember { mutableStateOf<Float?>(null) }
    val duration by rememberUpdatedState(durationMs.coerceAtLeast(1))
    val seek by rememberUpdatedState(onSeek)
    val position by rememberUpdatedState(positionMs)
    val haptics = rememberHaptics()
    // Çizim her karede değil, yalnız bu değerler değişince tazelenir.
    val fraction = remember { { dragged ?: (position().toFloat() / duration).coerceIn(0f, 1f) } }
    val seconds by remember { derivedStateOf { (fraction() * duration).toLong() / 1000 } }

    val waving = isPlaying && dragged == null && Motion.enabled
    val amplitude by animateFloatAsState(if (waving) 1f else 0f, Motion.wave(), label = "dalga")
    val thumb by animateFloatAsState(if (dragged != null) 12f else 8f, Motion.fastSpatial(), label = "tutamak")
    var phase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(waving) {
        if (!waving) return@LaunchedEffect
        val start = withFrameMillis { it } - (phase * PHASE_MS).toLong()
        while (true) withFrameMillis { phase = ((it - start) % PHASE_MS) / PHASE_MS.toFloat() }
    }
    val path = remember { Path() }

    val label = stringResource(R.string.seek)
    val time = formatTime(seconds * 1000)
    Column(modifier) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(48.dp)
                .semantics {
                    contentDescription = label
                    stateDescription = time
                    // TalkBack ses tuşlarıyla 10 saniyelik adımlar [G09].
                    progressBarRangeInfo =
                        ProgressBarRangeInfo(seconds * 1000f / duration, 0f..1f, (duration / 10_000).toInt().coerceAtLeast(1))
                    setProgress { seek((it * duration).toLong()); true }
                }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        fun at(x: Float) = (x / size.width).coerceIn(0f, 1f)
                        dragged = at(down.position.x)
                        val finished = horizontalDrag(down.id) { change ->
                            val before = dragged
                            val now = at(change.position.x)
                            // Titreşim yalnız iki uçta [H09].
                            if (now != before && (now == 0f || now == 1f)) haptics.edge()
                            dragged = now
                            change.consume()
                        }
                        if (finished) dragged?.let { seek((it * duration).toLong()) }
                        dragged = null
                    }
                },
        ) {
            val y = size.height / 2
            val x = size.width * fraction()
            val line = 4.dp.toPx()
            drawLine(color.copy(alpha = 0.3f), Offset(x, y), Offset(size.width, y), line, StrokeCap.Round)
            if (amplitude < 0.01f) {
                drawLine(color, Offset(0f, y), Offset(x, y), line, StrokeCap.Round)
            } else {
                val length = 36.dp.toPx()
                val height = 3.dp.toPx() * amplitude
                path.rewind()
                var px = 0f
                while (px <= x) {
                    // Tutamağa yaklaşırken dalga söner ki çizgi tutamağın ortasına bağlansın.
                    val calm = ((x - px) / length).coerceIn(0f, 1f)
                    val py = y + sin((px / length - phase) * 2 * PI).toFloat() * height * calm
                    if (px == 0f) path.moveTo(px, py) else path.lineTo(px, py)
                    px += 3f
                }
                drawPath(path, color, style = Stroke(line, cap = StrokeCap.Round))
            }
            drawCircle(color, thumb.dp.toPx(), Offset(x, y))
        }
        // Eş genişlikte rakam: sayaç titremez.
        val digits = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
        // Sağda kalan süre; ortadaki bilgi iki yanın genişliğinden etkilenmez.
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text(time, Modifier.align(Alignment.CenterStart), style = digits)
            middle()
            Text("-" + formatTime((durationMs / 1000 - seconds).coerceAtLeast(0) * 1000), Modifier.align(Alignment.CenterEnd), style = digits)
        }
    }
}

private const val PHASE_MS = 1_400L

fun formatTime(ms: Long): String {
    val seconds = ms / 1000
    val hours = seconds / 3600
    val rest = "%d:%02d".format(seconds / 60 % 60, seconds % 60)
    return if (hours == 0L) rest else "$hours:${rest.padStart(5, '0')}"
}
