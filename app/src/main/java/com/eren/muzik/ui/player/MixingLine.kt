package com.eren.muzik.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.eren.muzik.R
import com.eren.muzik.data.PlayableSong
import com.eren.muzik.mix.Mixing
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.motion.flowFrame
import com.eren.muzik.ui.theme.Harmony
import com.eren.muzik.ui.theme.ReadableColor
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow

/** Ekranın karışımdan bildiği: [on] sürüyor, [part] ne kadarı geçti, gidenin ve gelenin rengi, gelenin adı. */
@Stable
internal class MixingLook {
    var on by mutableStateOf(false)
    var part by mutableFloatStateOf(0f)

    /** Bitince de son hali kalır ki hap sönerken değişmesin. */
    var from by mutableStateOf(Color.White)
    var to by mutableStateOf(Color.White)
    var next by mutableStateOf("")

    /** Gelen sıra öğesi. */
    var coming by mutableStateOf<Long?>(null)

    fun colors(giving: Color, coming: Color) {
        from = lit(giving.toArgb())
        to = lit(coming.toArgb())
    }

    /** Kapak, şarkı değişene kadar (yarıya dek) tamamen değişir; karışım yoksa -1. */
    val cover: Float get() = if (on) (part * 2).coerceAtMost(1f) else -1f
}

internal val LocalMixing = staticCompositionLocalOf { MixingLook() }

/** [itemId] çalan sıra öğesi, [liveMs] duyulan konum. */
@Composable
internal fun rememberMixingLook(mixing: Mixing?, itemId: Long?, isPlaying: Boolean, songOfItem: (Long) -> Flow<PlayableSong?>?, liveMs: () -> Long): MixingLook {
    val look = remember { MixingLook() }
    val live by rememberUpdatedState(liveMs)
    val item by rememberUpdatedState(itemId)
    LaunchedEffect(mixing) {
        if (mixing == null) return@LaunchedEffect
        songOfItem(mixing.from)?.collect { song -> look.from = lit(song?.coverColor) }
    }
    LaunchedEffect(mixing) {
        if (mixing == null) return@LaunchedEffect
        look.coming = mixing.to
        songOfItem(mixing.to)?.collect { song ->
            look.to = lit(song?.coverColor)
            look.next = song?.title.orEmpty()
        }
    }
    LaunchedEffect(mixing, isPlaying) {
        if (mixing == null) {
            look.on = false
            return@LaunchedEffect
        }
        var seen = -1L
        while (true) withFrameMillis { now ->
            // Şarkı değişirken konum bir an eskisinin kalır; yazı o arada kaybolmasın.
            val part = mixing.progress(item, live())
            if (part != null) {
                if (!look.on || part > look.part) look.part = part
                seen = now
            }
            look.on = part != null || seen >= 0 && now - seen < 350
        }.also { if (!look.on) delay(80) else if (!isPlaying) delay(200) }
    }
    return look
}

/** Şarkının kendi renginin ışık hali: parlak, ama koyu zeminde okunur. */
private fun lit(color: Int?): Color {
    val (hue, saturation, _) = Harmony.split(color ?: 0xFFFFC36B.toInt())
    return Color(ReadableColor.mix(Harmony.join(hue, saturation.coerceIn(0f, 0.85f), 1f), 0xFFFFFFFF.toInt(), 0.18))
}

/**
 * "Karıştırılıyor": süre çizgisinin altında, şarkının biçiminin yerinde duran hap. İçi gidenin renginden gelenin rengine
 * soldan sağa dolar, iki halka birbirinin içinden geçer.
 */
@Composable
internal fun MixingPill(look: MixingLook, modifier: Modifier = Modifier) {
    val said = if (look.next.isEmpty()) stringResource(R.string.mixing) else stringResource(R.string.mixing_said, look.next)
    var time by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) { if (Motion.enabled) while (true) flowFrame { time = it } }
    Row(
        modifier.clearAndSetSemantics {
            contentDescription = said
            liveRegion = LiveRegionMode.Polite
        }.drawBehind {
            // Çevresine vuran ışık, o anki renkte.
            val glow = lerp(look.from, look.to, look.part)
            val beat = 0.8f + 0.2f * sin(time / 420f)
            for (i in 6 downTo 1) {
                val out = 11.dp.toPx() * i / 6
                drawRoundRect(glow, Offset(-out, -out), Size(size.width + 2 * out, size.height + 2 * out), CornerRadius(size.height / 2 + out), alpha = 0.05f * beat)
            }
        }.clip(CircleShape).drawBehind {
            val from = Color(ReadableColor.vivid(look.from.toArgb()))
            val to = Color(ReadableColor.vivid(look.to.toArgb()))
            // Sınır yumuşaktır; başta tamamı gidenin, sonda tamamı gelenin renginde.
            val edge = look.part * 1.4f - 0.2f
            drawRect(Brush.horizontalGradient(listOf(to, from), startX = size.width * (edge - 0.2f), endX = size.width * (edge + 0.2f)))
            val sweep = (time % 3_200 / 3_200f * 1.8f - 0.4f) * size.width
            drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.16f), Color.Transparent), startX = sweep - size.height, endX = sweep + size.height))
            val line = 1.dp.toPx()
            drawRoundRect(Color.White.copy(alpha = 0.3f), Offset(line / 2, line / 2), Size(size.width - line, size.height - line), CornerRadius(size.height / 2), style = Stroke(line))
        }.padding(horizontal = 13.dp, vertical = 5.dp),
        Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
    ) {
        Canvas(Modifier.size(22.dp, 16.dp)) {
            // İki şarkı: yan yana başlar, ortada iç içe geçer.
            val apart = size.width * (0.17f + 0.07f * cos(time / 600f))
            val ring = size.height * 0.36f
            val line = 1.8.dp.toPx()
            drawCircle(Color.White.copy(alpha = 1f - 0.5f * look.part), ring, center.copy(x = center.x - apart), style = Stroke(line))
            drawCircle(Color.White.copy(alpha = 0.5f + 0.5f * look.part), ring, center.copy(x = center.x + apart), style = Stroke(line))
        }
        Text(stringResource(R.string.mixing), color = Color.White, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), maxLines = 1, softWrap = false)
    }
}

/** Mini oynatıcıda sanatçının yerinde: aynı renkler, düz bir geçişle. */
@Composable
internal fun MixingShort(look: MixingLook, style: TextStyle, modifier: Modifier = Modifier) {
    var time by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) { if (Motion.enabled) while (true) flowFrame { time = it } }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        stringResource(R.string.mixing),
        modifier.drawWithContent {
            val text = layout ?: return@drawWithContent
            val wide = text.size.width.toFloat()
            val sweep = ((time % 3_200) / 3_200f * 1.8f - 0.4f) * wide
            // Zemin zaten şarkının renginde; yazı beyaza yakın durur, renk ışıltısından gelir.
            val tint = lerp(look.from, look.to, look.part)
            drawText(text, lerp(tint, Color.White, 0.62f), shadow = Shadow(tint.copy(alpha = 0.8f), blurRadius = 8.dp.toPx()))
            drawText(text, Brush.horizontalGradient(0f to Color.Transparent, 0.5f to Color.White, 1f to Color.Transparent, startX = sweep - wide * 0.25f, endX = sweep + wide * 0.25f), shadow = Shadow.None)
        },
        style = style, maxLines = 1, softWrap = false, onTextLayout = { layout = it },
    )
}
