package com.eren.muzik.ui.player

import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.material3.ColorScheme
import com.eren.muzik.ui.motion.flowFrame
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import com.eren.muzik.ui.theme.Skin
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import com.eren.muzik.ui.gesture.AxisLock
import com.eren.muzik.ui.gesture.Axis
import com.eren.muzik.ui.components.WinterItem
import com.eren.muzik.ui.components.LocalSnow
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.layout
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
import com.eren.muzik.ui.gesture.rememberHaptics
import com.eren.muzik.ui.motion.Motion

/**
 * İnce, düz ilerleme çizgisi (dalgalısını Eren istemedi).
 * Sürüklerken yalnız gösterge oynar; sarma parmak kalkınca yapılır.
 */
@Composable
fun ProgressLine(
    positionMs: () -> Long,
    durationMs: Long,
    color: Color,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    /** Çalıyor: düz görünüşte çizginin çalınan kısmı dalgalanır. */
    waves: Boolean = false,
    middle: @Composable () -> Unit = {},
) {
    var dragged by remember { mutableStateOf<Float?>(null) }
    val flat = Skin.paint
    val swell by animateFloatAsState(if (waves && dragged == null && Motion.enabled) 1f else 0f, Motion.defaultEffects(), label = "dalga")
    val flow = remember { mutableFloatStateOf(0f) }
    if (flat != null) LaunchedEffect(waves) { while (waves && Motion.enabled) flowFrame { flow.floatValue = it % 1_600 / 1_600f } }
    val duration by rememberUpdatedState(durationMs.coerceAtLeast(1))
    val seek by rememberUpdatedState(onSeek)
    val position by rememberUpdatedState(positionMs)
    val haptics = rememberHaptics()
    // Çizim her karede değil, yalnız bu değerler değişince tazelenir.
    val fraction = remember { { dragged ?: (position().toFloat() / duration).coerceIn(0f, 1f) } }
    val seconds by remember { derivedStateOf { (fraction() * duration).toLong() / 1000 } }

    val thumb by animateFloatAsState(if (dragged != null) 12f else 8f, Motion.fastSpatial(), label = "tutamak")

    // Yılbaşında çalınan kısım şeker bastonu gibi çizgilidir.
    val cane = LocalSnow.current?.shows(WinterItem.CANE) == true
    val stick = remember { Path() }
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
                        val lock = AxisLock(viewConfiguration.touchSlop)
                        var finished = false
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (change.isConsumed) break
                            if (change.changedToUpIgnoreConsumed()) {
                                change.consume()
                                finished = true
                                break
                            }
                            // Çizginin üstünden aşağı çekilen oynatıcı kapanır; şarkı sarılmaz.
                            val axis = lock.add(change.positionChange().x, change.positionChange().y)
                            if (axis == Axis.VERTICAL) break
                            val before = dragged
                            val now = at(change.position.x)
                            // Titreşim yalnız iki uçta [H09].
                            if (now != before && (now == 0f || now == 1f)) haptics.edge()
                            dragged = now
                            if (axis == Axis.HORIZONTAL) change.consume()
                        }
                        if (finished) dragged?.let { seek((it * duration).toLong()) }
                        dragged = null
                    }
                },
        ) {
            val y = size.height / 2
            val x = size.width * fraction()
            val line = 4.dp.toPx()
            if (flat != null) return@Canvas wavy(flat, x, y, swell, flow.floatValue, dragged != null)
            drawLine(color.copy(alpha = 0.3f), Offset(x, y), Offset(size.width, y), line, StrokeCap.Round)
            if (cane && x > line) {
                val half = 3.2.dp.toPx()
                stick.rewind()
                stick.addRoundRect(RoundRect(-half, y - half, x, y + half, CornerRadius(half)))
                clipPath(stick) {
                    drawRect(Color.White, Offset(-half, y - half), Size(x + half, 2 * half))
                    val step = 13.dp.toPx()
                    var at = -step
                    while (at < x + step) { drawLine(Color(0xFFE0304A), Offset(at, y + 2 * half), Offset(at + 4 * half, y - 2 * half), step * 0.42f); at += step }
                }
            } else drawLine(color, Offset(0f, y), Offset(x, y), line, StrokeCap.Round)
            drawCircle(color, thumb.dp.toPx(), Offset(x, y))
        }
        // Eş genişlikte rakam: sayaç titremez.
        val digits = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
        // Sağda kalan süre; ortadaki bilgi iki yanın genişliğinden etkilenmez.
        // Ortadaki hap dokunma payıyla 48 dp'dir ama 26 görünür; görünmeyen pay çizgiyi ve düğmeleri uzaklaştırmasın.
        Box(
            Modifier.fillMaxWidth().layout { content, limits ->
                val placed = content.measure(limits)
                val spare = minOf(10.dp.roundToPx(), placed.height / 4)
                layout(placed.width, placed.height - 2 * spare) { placed.place(0, -spare) }
            },
            contentAlignment = Alignment.Center,
        ) {
            Text(time, Modifier.align(Alignment.CenterStart), style = digits)
            middle()
            val look = LocalTimeLook.current
            Text(
                if (look.total) formatTime(durationMs) else "-" + formatTime((durationMs / 1000 - seconds).coerceAtLeast(0) * 1000),
                Modifier.align(Alignment.CenterEnd).clip(CircleShape).clickable(onClickLabel = stringResource(R.string.time_switch), role = Role.Button, onClick = look.onSwitch), style = digits,
            )
        }
    }
}

/** Oynatıcının sağındaki süre: kalan mı, tamamı mı? Dokununca değişir. */
class TimeLook(val total: Boolean, val onSwitch: () -> Unit)

val LocalTimeLook = staticCompositionLocalOf { TimeLook(false) {} }

fun formatTime(ms: Long): String {
    val seconds = ms / 1000
    val hours = seconds / 3600
    val rest = "%d:%02d".format(seconds / 60 % 60, seconds % 60)
    return if (hours == 0L) rest else "$hours:${rest.padStart(5, '0')}"
}

/** Expressive ilerleme: çalınan kısım [swell] kadar dalgalı, tutamak dik bir çubuk, kalan kısım aradan sonra düz ve ucunda nokta. */
private fun DrawScope.wavy(paint: ColorScheme, x: Float, y: Float, swell: Float, flow: Float, held: Boolean) {
    val line = 5.dp.toPx()
    val gap = 7.dp.toPx()
    val long = 34.dp.toPx()
    val high = 3.6.dp.toPx() * swell
    val end = x - gap
    if (end > line) {
        val path = Path()
        var at = line / 2
        fun up(px: Float) = y + high * kotlin.math.sin((px / long - flow) * 2 * Math.PI.toFloat())
        path.moveTo(at, up(at))
        while (at < end) { at = minOf(at + 2.dp.toPx(), end); path.lineTo(at, up(at)) }
        drawPath(path, paint.primary, style = Stroke(line, cap = StrokeCap.Round))
    }
    if (x + gap < size.width - line) {
        drawLine(paint.secondaryContainer, Offset(x + gap, y), Offset(size.width - line / 2, y), line, StrokeCap.Round)
        drawCircle(paint.primary, line / 2.6f, Offset(size.width - line / 2, y))
    }
    val thumb = if (held) 3.dp.toPx() else 5.dp.toPx()
    drawLine(paint.primary, Offset(x, y - 15.dp.toPx()), Offset(x, y + 15.dp.toPx()), thumb, StrokeCap.Round)
}
