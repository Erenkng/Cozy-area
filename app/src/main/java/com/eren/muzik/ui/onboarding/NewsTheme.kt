package com.eren.muzik.ui.onboarding

import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.derivedStateOf
import com.eren.muzik.ui.theme.lerp
import com.eren.muzik.ui.theme.coverScheme
import androidx.compose.material3.ColorScheme
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.eren.muzik.R
import com.eren.muzik.data.SongListItem
import com.eren.muzik.ui.components.flatArt
import com.eren.muzik.ui.motion.Motion
import kotlin.math.PI
import kotlin.math.sin

/** Renk takımı değişince yenisine akar. */
@Composable
private fun flowing(to: ColorScheme): ColorScheme {
    val go = remember { Animatable(1f) }
    val pair = remember { arrayOf(to, to) }
    if (pair[1] !== to) { pair[0] = lerp(pair[0], pair[1], go.value); pair[1] = to }
    LaunchedEffect(to) { if (pair[0] !== to) { go.snapTo(0f); go.animateTo(1f, tween(if (Motion.enabled) 700 else 1)) } }
    return lerp(pair[0], to, go.value)
}

/** Düz görünüşün parçaları çalan kapağın renginde: biçim değiştiren kapaklar, dalgalanan çizgi, sırayla basılan düğmeler. */
@Composable
internal fun ThemeShow(covers: List<SongListItem>, big: Boolean) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val context = LocalContext.current
    val time = clock(12)
    // Dört saniyede bir başka kapak: renklerin hepsi ondan çıkar.
    val schemes = remember(context, covers) { covers.mapNotNull { it.coverColor }.distinct().take(3).map(::coverScheme).ifEmpty { listOf(dynamicDarkColorScheme(context)) } }
    val turn by remember(schemes) { derivedStateOf { if (Motion.enabled) (time.value / 4f).toInt() % schemes.size else 0 } }
    val song = covers.distinctBy { it.coverColor }.filter { it.coverColor != null }.getOrNull(turn)
    val paint = flowing(schemes[turn])
    val top = maxHeight * (if (big) 0.10f else 0.07f)
    val wide = minOf(maxWidth - 56.dp, maxHeight * (if (big) 0.42f else 0.56f))

    /** Düğmenin ne kadar basılı olduğu, 0-1: saniyede bir sıradakine geçer. */
    fun press(i: Int): Float {
        if (!Motion.enabled) return if (i == 1) 0.4f else 0f
        val at = time.value % 3f
        return if (at.toInt() == i) sin((at % 1f) * PI).toFloat().coerceAtLeast(0f) else 0f
    }
    Column(Modifier.offset((maxWidth - wide) / 2, top).width(wide).clip(RoundedCornerShape(32.dp)).background(paint.surface).padding(16.dp), Arrangement.spacedBy(16.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
            Box(Modifier.weight(1f).aspectRatio(1f)) { Art(song?.let(::listOf) ?: covers, 0, Modifier.fillMaxSize(), 24) }
            Box(Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(24.dp)).flatArt(paint, 0, alive = true))
        }
        Canvas(Modifier.fillMaxWidth().height(24.dp)) {
            val line = 5.dp.toPx()
            val y = size.height / 2
            val x = size.width * (if (Motion.enabled) 0.25f + time.value / 12f * 0.5f else 0.5f)
            val path = Path()
            var at = line
            while (at < x - 8.dp.toPx()) {
                val up = y + 4.dp.toPx() * sin((at / 34.dp.toPx() - time.value * 0.6f) * 2 * PI).toFloat()
                if (path.isEmpty) path.moveTo(at, up) else path.lineTo(at, up)
                at += 2.dp.toPx()
            }
            drawPath(path, paint.primary, style = Stroke(line, cap = StrokeCap.Round))
            drawLine(paint.primary, Offset(x, 1.dp.toPx()), Offset(x, size.height - 1.dp.toPx()), line, StrokeCap.Round)
            drawLine(paint.secondaryContainer, Offset(x + 8.dp.toPx(), y), Offset(size.width - line, y), line, StrokeCap.Round)
        }
        Row(Modifier.fillMaxWidth().height(64.dp), Arrangement.spacedBy(8.dp)) {
            listOf(R.drawable.ic_previous, R.drawable.ic_pause, R.drawable.ic_next).forEachIndexed { i, icon ->
                val on = press(i)
                val main = i == 1
                Box(
                    Modifier.weight((if (main) 1.4f else 1f) * (1 + 0.22f * on)).fillMaxHeight().background(if (main) paint.primary else paint.secondaryContainer, RoundedCornerShape((24 - 10 * on).dp)), Alignment.Center,
                ) { Icon(painterResource(icon), null, Modifier.size(28.dp), if (main) paint.onPrimary else paint.onSecondaryContainer) }
            }
        }
        // Kapaktan çıkan renkler.
        Row(Modifier.align(Alignment.CenterHorizontally), Arrangement.spacedBy(10.dp)) {
            listOf<Color>(paint.primary, paint.primaryContainer, paint.secondary, paint.secondaryContainer, paint.tertiary, paint.tertiaryContainer).forEach { Box(Modifier.size(22.dp).background(it, CircleShape)) }
        }
    }
}
