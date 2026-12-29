package com.eren.muzik.ui.onboarding

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.eren.muzik.R
import com.eren.muzik.data.SongListItem
import com.eren.muzik.ui.dj.drawCurve
import com.eren.muzik.ui.motion.Motion

private val Shapes = listOf(
    listOf(0.30f, 0.46f, 0.68f, 0.90f, 0.86f, 0.60f, 0.34f),
    listOf(0.62f, 0.55f, 0.46f, 0.36f, 0.27f, 0.18f, 0.10f),
    listOf(0.20f, 0.30f, 0.44f, 0.58f, 0.72f, 0.86f, 0.96f),
)
private const val TURN = 5f

private fun soft(x: Float) = x.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

/** Çizgi soldan sağa çizilir, şarkılar üstünde yerini alır; sonra başka bir setin çizgisi gelir. */
@Composable
internal fun SetShow(covers: List<SongListItem>, big: Boolean) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val asks = stringArrayResource(R.array.news_set_asks)
    val time = clock((TURN * Shapes.size).toInt())
    val top = maxHeight * (if (big) 0.12f else 0.09f)
    val tall = minOf(maxHeight * (if (big) 0.30f else 0.36f), 300.dp)
    val side = 28.dp
    val wide = maxWidth - side * 2
    val small = 46.dp
    fun turn() = if (Motion.enabled) (time.value / TURN).toInt() % Shapes.size else 0
    fun part() = if (Motion.enabled) time.value / TURN % 1f else 0.7f
    fun shown() = soft(part() / 0.08f) * (1 - soft((part() - 0.92f) / 0.08f))
    fun drawn() = soft(part() / 0.55f)
    Canvas(Modifier.offset(side, top).size(wide, tall).graphicsLayer { alpha = shown() }) {
        val row = Shapes[turn()]
        val x = size.width * drawn()
        clipRect(right = x) { drawCurve(row) }
        // Çizen parmağın ucu.
        if (drawn() < 1f) {
            val place = drawn() * (row.size - 1)
            val i = place.toInt().coerceAtMost(row.size - 2)
            val y = size.height * (0.92f - 0.84f * (row[i] + (row[i + 1] - row[i]) * soft(place - i)))
            drawCircle(Color.White.copy(alpha = 0.22f), 20.dp.toPx(), Offset(x, y))
            drawCircle(Color.White, 7.dp.toPx(), Offset(x, y))
        }
    }
    for (i in 1..5) Art(covers, i, Modifier.graphicsLayer {
        val level = Shapes[turn()][i]
        val on = soft((drawn() - i / 6f) / 0.10f + 0.4f)
        translationX = side.toPx() + wide.toPx() * i / 6 - small.toPx() / 2
        translationY = top.toPx() + tall.toPx() * (0.92f - 0.84f * level) - small.toPx() / 2 - (1 - on) * 18.dp.toPx()
        scaleX = 0.6f + 0.4f * on
        scaleY = scaleX
        alpha = on * shown()
    }.size(small), 12)
    asks.forEachIndexed { i, ask ->
        Box(Modifier.offset(y = top + tall + 14.dp).fillMaxWidth().height(48.dp).padding(horizontal = 28.dp).graphicsLayer { alpha = if (turn() == i) shown() else 0f }, Alignment.Center) {
            Text(ask, Modifier.background(Color.Black.copy(alpha = 0.26f), CircleShape).padding(18.dp, 10.dp), Color.White, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
        }
    }
}
