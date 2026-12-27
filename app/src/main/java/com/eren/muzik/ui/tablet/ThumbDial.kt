package com.eren.muzik.ui.tablet

import com.eren.muzik.ui.components.WinterItem
import com.eren.muzik.ui.components.LocalSnow
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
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
import com.eren.muzik.ui.player.formatTime
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/** Kadranın kenarı; köşeye yaslanır. */
internal val DialSize = 262.dp

/**
 * Tableti iki elle tutarken başparmağın köşede çizdiği yaya oturan kadran. Ortası çal düğmesi, çevresinde sürüklenen
 * ilerleme yayı, dışında beş düğme; hepsi aynı köşeden ölçülür, parmak yer değiştirmeden döner. [left] solak düzeni:
 * aynısı sol köşede. İlerleme iki yanda da soldan sağa artar.
 */
@Composable
internal fun ThumbDial(
    positionMs: () -> Long,
    durationMs: Long,
    left: Boolean,
    onSeek: (Long) -> Unit,
    play: @Composable () -> Unit,
    around: List<@Composable () -> Unit>,
) {
    var dragged by remember { mutableStateOf<Float?>(null) }
    val duration by rememberUpdatedState(durationMs.coerceAtLeast(1))
    val seek by rememberUpdatedState(onSeek)
    val position by rememberUpdatedState(positionMs)
    val haptics = rememberHaptics()
    val fraction = { dragged ?: (position().toFloat() / duration).coerceIn(0f, 1f) }
    val thick by animateFloatAsState(if (dragged != null) 14f else 8f, Motion.fastSpatial(), label = "yay")
    val label = stringResource(R.string.seek)
    val cane = LocalSnow.current?.shows(WinterItem.CANE) == true
    Box(Modifier.size(DialSize)) {
        Box(
            Modifier.size(DialSize)
                .semantics {
                    contentDescription = label
                    val now = fraction()
                    stateDescription = formatTime((now * duration).toLong())
                    progressBarRangeInfo = ProgressBarRangeInfo(now, 0f..1f, (duration / 10_000).toInt().coerceAtLeast(1))
                    setProgress { seek((it * duration).toLong()); true }
                }
                .pointerInput(left) {
                    val radius = PROGRESS.dp.toPx()
                    val reach = 26.dp.toPx()
                    fun at(point: Offset): Float {
                        val across = if (left) point.x else size.width - point.x
                        val angle = atan2(size.height - point.y, across) * 180f / PI.toFloat()
                        val along = ((angle - FROM) / (TO - FROM)).coerceIn(0f, 1f)
                        return if (left) 1f - along else along
                    }
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val away = hypot(if (left) down.position.x else size.width - down.position.x, size.height - down.position.y)
                        // Yalnız yayın üstünden başlayan parmak sarar; arası boş kalır.
                        if (kotlin.math.abs(away - radius) > reach) return@awaitEachGesture
                        down.consume()
                        dragged = at(down.position)
                        val finished = drag(down.id) { change ->
                            val before = dragged
                            val now = at(change.position)
                            if (now != before && (now == 0f || now == 1f)) haptics.edge()
                            dragged = now
                            change.consume()
                        }
                        if (finished) dragged?.let { seek((it * duration).toLong()) }
                        dragged = null
                    }
                }
                .drawBehind {
                    val radius = PROGRESS.dp.toPx()
                    val corner = Offset(if (left) 0f else size.width, size.height)
                    val box = Size(radius * 2, radius * 2)
                    val start = corner - Offset(radius, radius)
                    // Sağ köşede alttan sola, oradan yukarı; solda yukarıdan sağa ve aşağı: göze hep soldan sağa.
                    val begin = if (left) -TO else 180f + FROM
                    val sweep = TO - FROM
                    val stroke = Stroke(thick.dp.toPx(), cap = StrokeCap.Round)
                    drawArc(Color.White.copy(alpha = 0.24f), begin, sweep, false, start, box, style = stroke)
                    drawArc(if (cane) CANE_RED else Color.White, begin, sweep * fraction(), false, start, box, style = stroke)
                    if (cane) drawArc(Color.White, begin, sweep * fraction(), false, start, box, style = Stroke(thick.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(7.dp.toPx(), 8.dp.toPx()))))
                    val angle = (begin + sweep * fraction()) * PI.toFloat() / 180f
                    drawCircle(Color.White, (thick / 2 + 5f).dp.toPx(), corner + Offset(cos(angle), sin(angle)) * radius)
                },
        )
        Layout({ play(); around.forEach { it() } }, Modifier.size(DialSize)) { measurables, limits ->
            val items = measurables.map { it.measure(limits.copy(minWidth = 0, minHeight = 0)) }
            layout(limits.maxWidth, limits.maxHeight) {
                items.forEachIndexed { i, item ->
                    val radius = (if (i == 0) PLAY else OUTER).dp.toPx()
                    val degrees = if (i == 0) 45f else FIRST + (90f - 2 * FIRST) * (i - 1) / (items.size - 2).coerceAtLeast(1)
                    // Soldan sağa okunsun diye solak düzende sıra çevrilir.
                    val angle = (if (left && i > 0) 90f - degrees else degrees) * PI.toFloat() / 180f
                    val across = radius * cos(angle)
                    val x = if (left) across else limits.maxWidth - across
                    item.place((x - item.width / 2f).roundToInt(), (limits.maxHeight - radius * sin(angle) - item.height / 2f).roundToInt())
                }
            }
        }
    }
}

/** Köşeden uzaklıklar (dp) ve yayın açıları. */
private val CANE_RED = Color(0xFFE2334A)
private const val PLAY = 97
private const val PROGRESS = 166
private const val OUTER = 224
private const val FROM = 6f
private const val TO = 84f
/** Uçtaki düğmeler panelin iki kenarına, çal düğmesiyle aynı uzaklıkta durur. */
private const val FIRST = 12f
