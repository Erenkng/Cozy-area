package com.eren.muzik.ui.onboarding

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.eren.muzik.data.SongListItem
import com.eren.muzik.ui.motion.Motion
import kotlin.math.abs
import kotlin.math.sin

private const val ROWS = 3
private const val BARS = 34
private const val STAY = 2.6f

/** Her satırın nakaratı, çubukların payı olarak. */
private val Doors = listOf(0.42f..0.68f, 0.24f..0.52f, 0.58f..0.84f)
private val Lit = Color(0xFF9BE8B0)

private fun soft(x: Float) = x.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
private fun bar(row: Int, i: Int): Float {
    val wave = abs(sin(i * 0.9f + row * 2.1f)) * 0.45f + abs(sin(i * 2.3f + row)) * 0.25f + 0.18f
    return if (i / BARS.toFloat() in Doors[row]) minOf(1f, wave + 0.35f) else wave * 0.7f
}

/** Üç şarkının dalgası: ses birinin nakaratından ötekinin nakaratına atlar, geçerken ikisi birden parlar. */
@Composable
internal fun HookShow(covers: List<SongListItem>, big: Boolean) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val time = clock((STAY * ROWS * 10).toInt())
    val tall = minOf(maxHeight * (if (big) 0.42f else 0.5f), 300.dp)

    /** Satırın ne kadar çaldığı, 0-1; son altıda birinde sıradaki de başlar. */
    fun playing(row: Int): Float {
        val at = if (Motion.enabled) time.value / STAY % ROWS else 0.5f
        val own = (at - row).let { if (it < -ROWS / 2f) it + ROWS else if (it > ROWS / 2f) it - ROWS else it }
        return soft((own + 0.16f) / 0.16f) * (1 - soft((own - 0.9f) / 0.16f))
    }
    fun along(row: Int): Float {
        val at = if (Motion.enabled) time.value / STAY % ROWS else 0.5f
        val own = (at - row).let { if (it < -ROWS / 2f) it + ROWS else if (it > ROWS / 2f) it - ROWS else it }
        return ((own + 0.16f) / 1.22f).coerceIn(0f, 1f)
    }
    Column(Modifier.offset(y = maxHeight * (if (big) 0.10f else 0.08f)).fillMaxWidth().height(tall).padding(horizontal = 28.dp), Arrangement.SpaceEvenly) {
        repeat(ROWS) { row ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                Box(Modifier.graphicsLayer { val on = playing(row); scaleX = 0.88f + 0.12f * on; scaleY = scaleX; alpha = 0.55f + 0.45f * on }) { Art(covers, row + 1, Modifier.size(62.dp), 14) }
                Canvas(Modifier.weight(1f).height(62.dp)) {
                    val on = playing(row)
                    val door = Doors[row]
                    val head = door.start + (door.endInclusive - door.start) * along(row)
                    val step = size.width / BARS
                    for (i in 0 until BARS) {
                        val part = (i + 0.5f) / BARS
                        val inside = part in door
                        val lit = if (inside && part <= head) on else 0f
                        val high = size.height * bar(row, i) * (if (inside) 0.86f + 0.14f * on else 0.8f)
                        drawRoundRect(lerp(Color.White.copy(alpha = if (inside) 0.42f else 0.16f), Lit, lit), Offset(i * step, (size.height - high) / 2), Size(step * 0.58f, high), CornerRadius(step * 0.29f))
                    }
                }
            }
        }
    }
}
