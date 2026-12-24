package com.eren.muzik.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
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

/** İnce ilerleme çizgisi. Sürüklerken yalnız gösterge oynar; sarma parmak kalkınca yapılır. */
@Composable
fun ProgressLine(positionMs: Long, durationMs: Long, color: Color, onSeek: (Long) -> Unit, modifier: Modifier = Modifier) {
    var dragged by remember { mutableStateOf<Float?>(null) }
    val duration by rememberUpdatedState(durationMs.coerceAtLeast(1))
    val seek by rememberUpdatedState(onSeek)
    val fraction = dragged ?: (positionMs.toFloat() / duration).coerceIn(0f, 1f)
    val shown = (fraction * duration).toLong()
    val label = stringResource(R.string.seek)
    val time = formatTime(shown)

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
                        ProgressBarRangeInfo(fraction, 0f..1f, (duration / 10_000).toInt().coerceAtLeast(1))
                    setProgress { seek((it * duration).toLong()); true }
                }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        fun at(x: Float) = (x / size.width).coerceIn(0f, 1f)
                        dragged = at(down.position.x)
                        val finished = horizontalDrag(down.id) { change ->
                            dragged = at(change.position.x)
                            change.consume()
                        }
                        if (finished) dragged?.let { seek((it * duration).toLong()) }
                        dragged = null
                    }
                },
        ) {
            val y = size.height / 2
            val x = size.width * fraction
            val line = 4.dp.toPx()
            drawLine(color.copy(alpha = 0.3f), Offset(0f, y), Offset(size.width, y), line, StrokeCap.Round)
            drawLine(color, Offset(0f, y), Offset(x, y), line, StrokeCap.Round)
            drawCircle(color, 8.dp.toPx(), Offset(x, y))
        }
        // Eş genişlikte rakam: sayaç titremez.
        val digits = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
        Row {
            Text(time, style = digits)
            Spacer(Modifier.weight(1f))
            Text(formatTime(durationMs), style = digits)
        }
    }
}

fun formatTime(ms: Long): String {
    val seconds = ms / 1000
    val hours = seconds / 3600
    val rest = "%d:%02d".format(seconds / 60 % 60, seconds % 60)
    return if (hours == 0L) rest else "$hours:${rest.padStart(5, '0')}"
}
