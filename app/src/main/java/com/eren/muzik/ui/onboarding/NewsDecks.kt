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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.eren.muzik.R
import com.eren.muzik.data.SongListItem
import com.eren.muzik.ui.motion.Motion
import kotlin.math.abs
import kotlin.math.sin

private val Going = Color(0xFFFF8FA3)
private val Coming = Color(0xFF8FD3FF)
private const val ROUND = 9f
private const val BARS = 56

private fun soft(x: Float) = x.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
private fun wave(row: Int, i: Int) = abs(sin(i * 0.83f + row * 1.7f)) * 0.5f + abs(sin(i * 2.1f + row)) * 0.28f + 0.16f

/**
 * İki plak, iki dalga: giden son nakaratının ardından bırakılır, gelen tam cümle başında girer. Dalganın üst yarısı söz ve ezgi,
 * alt yarısı bastır; bas ortadaki çizgide el değiştirir. Altında o an ne yapıldığı yazar.
 */
@Composable
internal fun DecksShow(covers: List<SongListItem>, big: Boolean) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val steps = stringArrayResource(R.array.news_decks_steps)
    val time = clock((ROUND * 4).toInt())
    val side = 28.dp
    val art = 60.dp
    val top = maxHeight * (if (big) 0.12f else 0.09f)
    val tall = minOf(maxHeight * 0.13f, 92.dp)
    val gap = 26.dp
    fun at() = if (Motion.enabled) time.value % ROUND / ROUND else 0.55f

    /** Geçişin neresi: 0 yalnız giden, 1 yalnız gelen. */
    fun go() = soft((at() - 0.24f) / 0.5f)
    fun shown() = soft(at() / 0.06f) * (1 - soft((at() - 0.94f) / 0.06f))
    val wide = maxWidth - side * 2 - art - 14.dp
    for (row in 0..1) {
        val y = top + (tall + gap) * row
        Box(Modifier.offset(side, y + (tall - art) / 2).graphicsLayer { alpha = shown() * (if (row == 0) 1f - 0.65f * go() else 0.35f + 0.65f * go()) }) { Art(covers, row + 1, Modifier.size(art), 14) }
        Canvas(Modifier.offset(side + art + 14.dp, y).size(wide, tall).graphicsLayer { alpha = shown() }) {
            val step = size.width / 34
            val middle = size.height / 2
            val passed = at() * 22f
            // Gelen, gidenin ortasında başlar; ikisi aynı hızda akar.
            val starts = if (row == 0) -6 else 12
            val color = if (row == 0) Going else Coming
            for (i in 0 until BARS) {
                val x = (i + starts - passed) * step
                if (x < 0 || x > size.width) continue
                val ends = if (row == 0) 1 - soft((i - 30) / 8f) else soft(i / 6f)
                val high = middle * wave(row, i) * ends
                val here = x < size.width * 0.5f
                // Bas yalnız birinde: orta çizgiyi geçince gelenindir.
                val bass = if (row == 0) 1 - soft((go() - 0.45f) / 0.1f) else soft((go() - 0.45f) / 0.1f)
                val air = if (row == 0) 1 - 0.75f * soft((go() - 0.5f) / 0.4f) else 0.25f + 0.75f * soft((go() - 0.1f) / 0.4f)
                drawRoundRect(lerp(Color.White.copy(alpha = 0.22f), color, if (here) 0.9f * air else 0.35f * air), Offset(x, middle - high), Size(step * 0.55f, high), CornerRadius(step * 0.27f))
                drawRoundRect(color.copy(alpha = 0.16f + 0.7f * bass), Offset(x, middle + 2.dp.toPx()), Size(step * 0.55f, high * 0.7f), CornerRadius(step * 0.27f))
                // Sekiz ölçülük cümlenin başı.
                if (i % 8 == 0) drawLine(Color.White.copy(alpha = 0.34f), Offset(x - step * 0.22f, 0f), Offset(x - step * 0.22f, size.height), 1.5.dp.toPx())
            }
        }
    }
    val high = tall * 2 + gap
    Canvas(Modifier.offset(side + art + 14.dp, top - 8.dp).size(wide, high + 16.dp).graphicsLayer { alpha = shown() }) { drawLine(Color.White, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), 2.5.dp.toPx()) }
    // Geçiş kolu: gidenin rengi gelene kayar.
    Canvas(Modifier.offset(side, top + high + 22.dp).size(maxWidth - side * 2, 28.dp).graphicsLayer { alpha = shown() }) {
        val y = size.height / 2
        drawLine(Color.White.copy(alpha = 0.22f), Offset(0f, y), Offset(size.width, y), 4.dp.toPx(), androidx.compose.ui.graphics.StrokeCap.Round)
        val knob = Size(18.dp.toPx(), size.height)
        drawRoundRect(lerp(Going, Coming, go()), Offset((size.width - knob.width) * go(), 0f), knob, CornerRadius(7.dp.toPx()))
    }
    steps.forEachIndexed { i, said ->
        fun on(): Float { val place = at() * steps.size; val part = place - i; return if (part in 0f..1f) soft(part / 0.18f) * (1 - soft((part - 0.84f) / 0.16f)) else 0f }
        Box(Modifier.offset(y = top + high + 62.dp).fillMaxWidth().padding(horizontal = 28.dp).graphicsLayer { alpha = on() }, Alignment.Center) {
            Text(said, Modifier.background(Color.Black.copy(alpha = 0.26f), CircleShape).padding(18.dp, 10.dp), Color.White, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
        }
    }
}
