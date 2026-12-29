package com.eren.muzik.ui.onboarding

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.eren.muzik.R
import com.eren.muzik.data.SongListItem
import com.eren.muzik.ui.motion.Motion

private fun ease(x: Float) = x.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

/** Üç kaynak, bir şarkı: YouTube'un yolu kesilir, ses Audius'tan akmayı sürdürür. */
@Composable
internal fun FreeShow(covers: List<SongListItem>, big: Boolean) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val time = clock(9)
    val top = maxHeight * (if (big) 0.16f else 0.12f)
    val side = minOf(maxWidth * 0.36f, maxHeight * 0.24f)
    val songTop = top + maxHeight * (if (big) 0.24f else 0.40f)
    val names = listOf(R.string.youtube, R.string.audius, R.string.jamendo)
    val tones = listOf(Color(0xFFFF7B7B), Color(0xFFC79BFF), Color(0xFF7BE0A4))
    // 3. saniyede YouTube susar, bir saniye sonra Audius devralır; 8'de başa döner.
    fun stopped() = if (!Motion.enabled) 1f else ease((time.value - 3f) / 0.4f) * (1 - ease((time.value - 8.2f) / 0.6f))
    fun other() = if (!Motion.enabled) 1f else ease((time.value - 3.5f) / 0.7f) * (1 - ease((time.value - 8.2f) / 0.6f))
    fun lit(i: Int) = when (i) { 0 -> 1 - stopped(); 1 -> other(); else -> 0f }
    fun x(i: Int) = maxWidth * (0.19f + 0.31f * i)
    Canvas(Modifier.fillMaxSize()) {
        val end = Offset(size.width / 2, songTop.toPx() + 4.dp.toPx())
        for (i in 0..2) {
            val from = Offset(x(i).toPx(), top.toPx() + 34.dp.toPx())
            val way = Path().apply { moveTo(from.x, from.y); cubicTo(from.x, from.y + (end.y - from.y) * 0.55f, end.x, end.y - (end.y - from.y) * 0.55f, end.x, end.y) }
            drawPath(way, Color.White.copy(alpha = 0.13f), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
            val level = lit(i)
            if (level <= 0.01f) continue
            drawPath(way, tones[i].copy(alpha = 0.55f * level), style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
            val measure = PathMeasure().apply { setPath(way, false) }
            for (n in 0 until 5) {
                val at = ((time.value * 0.45f + n / 5f) % 1f)
                drawCircle(tones[i].copy(alpha = level), 4.dp.toPx(), measure.getPosition(measure.length * at))
            }
        }
        // Şarkı hiç durmaz: çizgisi hep ilerler.
        val left = size.width / 2 - side.toPx() / 2
        val y = songTop.toPx() + side.toPx() + 20.dp.toPx()
        drawLine(Color.White.copy(alpha = 0.2f), Offset(left, y), Offset(left + side.toPx(), y), 4.dp.toPx(), StrokeCap.Round)
        val part = if (Motion.enabled) time.value / 9f else 0.6f
        drawLine(Color.White, Offset(left, y), Offset(left + side.toPx() * part.coerceIn(0.01f, 1f), y), 4.dp.toPx(), StrokeCap.Round)
    }
    names.forEachIndexed { i, name ->
        Box(Modifier.offset(x(i) - 52.dp, top).width(104.dp), Alignment.Center) {
            Box(Modifier.graphicsLayer { alpha = 0.45f + 0.55f * lit(i); scaleX = 0.94f + 0.06f * lit(i); scaleY = scaleX }.background(tones[i].copy(alpha = 0.24f), CircleShape).padding(14.dp, 7.dp)) {
                Text(stringResource(name), color = Color.White, style = MaterialTheme.typography.labelLarge, maxLines = 1)
            }
        }
    }
    Art(covers, 0, Modifier.offset((maxWidth - side) / 2, songTop).size(side), 16)
}
