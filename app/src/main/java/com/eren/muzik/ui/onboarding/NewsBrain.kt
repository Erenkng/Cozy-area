package com.eren.muzik.ui.onboarding

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.eren.muzik.R
import com.eren.muzik.data.SongListItem
import com.eren.muzik.ui.motion.Motion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private fun ease(x: Float) = x.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

/** Ortada çalan şarkı, çevresinde geçmişin: her seferinde başka bir bağ yanar ve DJ nedenini söyler. */
@Composable
internal fun BrainShow(covers: List<SongListItem>, big: Boolean) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val time = clock(12)
    val reasons = stringArrayResource(R.array.news_brain_reasons)
    val wide = minOf(maxWidth * 0.78f, maxHeight * (if (big) 0.40f else 0.52f))
    val top = maxHeight * (if (big) 0.08f else 0.05f)
    val middle = 104.dp
    val small = 56.dp
    fun now() = if (Motion.enabled) time.value / 12f * reasons.size else 0.5f
    fun lit(i: Int): Float { val at = now(); val turn = at.toInt() % reasons.size; val part = at % 1f; return if (i == turn) ease(part / 0.16f) * (1 - ease((part - 0.86f) / 0.14f)) else 0f }
    // Dıştaki altı şarkı yavaşça döner; üçü sırayla bağlanır.
    fun angle(i: Int) = (i / 6f * 2 * PI - PI / 2 + (if (Motion.enabled) sin(time.value / 12f * 2 * PI) * 0.10 else 0.0)).toFloat()
    val reach = wide / 2 - small / 2
    Box(Modifier.offset((maxWidth - wide) / 2, top).size(wide)) {
        Canvas(Modifier.fillMaxSize()) {
            for (i in 0 until 6) {
                val from = Offset(center.x + cos(angle(i)) * reach.toPx(), center.y + sin(angle(i)) * reach.toPx())
                drawLine(Color.White.copy(alpha = 0.12f), from, center, 1.5.dp.toPx())
                val on = if (i % 2 == 0) lit(i / 2) else 0f
                if (on <= 0f) continue
                drawLine(Color(0xFFFFD58A).copy(alpha = on), from, Offset(from.x + (center.x - from.x) * on, from.y + (center.y - from.y) * on), 4.dp.toPx(), StrokeCap.Round)
                drawCircle(Color(0xFFFFD58A).copy(alpha = 0.28f * on), small.toPx() * 0.72f, from)
                drawCircle(Color(0xFFFFD58A).copy(alpha = 0.20f * on), middle.toPx() * 0.72f, center)
            }
        }
        for (i in 0 until 6) Art(covers, i + 1, Modifier.align(Alignment.Center).graphicsLayer {
            translationX = cos(angle(i)) * reach.toPx()
            translationY = sin(angle(i)) * reach.toPx()
            val on = if (i % 2 == 0) lit(i / 2) else 0f
            scaleX = 1f + 0.14f * on
            scaleY = scaleX
            alpha = 0.6f + 0.4f * on
        }.size(small), 14)
        Art(covers, 0, Modifier.align(Alignment.Center).size(middle), 22)
    }
    reasons.forEachIndexed { i, reason ->
        Box(Modifier.offset(y = top + wide + 14.dp).fillMaxWidth().padding(horizontal = 28.dp).graphicsLayer { alpha = lit(i); translationY = (1 - lit(i)) * 10.dp.toPx() }, Alignment.Center) {
            Text(reason, Modifier.background(Color.Black.copy(alpha = 0.26f), CircleShape).padding(18.dp, 10.dp), Color.White, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
        }
    }
}
