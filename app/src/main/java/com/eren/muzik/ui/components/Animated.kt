package com.eren.muzik.ui.components

import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.eren.muzik.R
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.motion.lerp
import kotlin.math.abs
import kotlin.math.sin

/** Basınca hafifçe içeri çöker, bırakınca yaylanır. */
@Composable
fun Modifier.pressScale(source: InteractionSource, pressed: Float = 0.96f): Modifier {
    val isPressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (isPressed) pressed else 1f, Motion.fastSpatial(), label = "basma")
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/** Üçgen iki parçaya ayrılıp iki çubuğa dönüşür [M04]. */
@Composable
fun PlayPauseIcon(isPlaying: Boolean, color: Color, size: Dp, modifier: Modifier = Modifier) {
    val amount by animateFloatAsState(if (isPlaying) 1f else 0f, Motion.iconMorph(), label = "çal")
    val path = remember { Path() }
    Canvas(modifier.size(size)) {
        val unit = this.size.width / 24f
        PLAY.forEachIndexed { half, points ->
            path.rewind()
            points.forEachIndexed { i, (x, y) ->
                val (toX, toY) = PAUSE[half][i]
                val px = lerp(x, toX, amount) * unit
                val py = lerp(y, toY, amount) * unit
                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            path.close()
            drawPath(path, color)
            drawPath(path, color, style = Stroke(ROUND * unit, join = StrokeJoin.Round))
        }
    }
}

// 24'lük ızgarada; her yarı dört köşe. Köşeleri [ROUND] kalınlığındaki kenar çizgisi yuvarlar. Yarılar arada boşluk kalmasın diye biner.
private val PLAY = listOf(
    listOf(8f to 5.4f, 13.4f to 8.7f, 13.4f to 15.3f, 8f to 18.6f),
    listOf(13.3f to 8.64f, 18.8f to 12f, 18.8f to 12f, 13.3f to 15.36f),
)
private val PAUSE = listOf(
    listOf(7.6f to 5.8f, 9.3f to 5.8f, 9.3f to 18.2f, 7.6f to 18.2f),
    listOf(14.7f to 5.8f, 16.4f to 5.8f, 16.4f to 18.2f, 14.7f to 18.2f),
)
private const val ROUND = 2.6f

/** Ana çal düğmesi: basılıyken daireden yumuşak kareye döner [M05]. [container] saydamsa cam: yandaki simgelerle bir durur. */
@Composable
fun PlayButton(
    isPlaying: Boolean,
    container: Color,
    content: Color,
    size: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    connecting: Boolean = false,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val corner by animateFloatAsState(if (pressed) 30f else 50f, Motion.fastSpatial(), label = "köşe")
    val label = stringResource(if (isPlaying || connecting) R.string.pause else R.string.play)
    Surface(
        onClick = onClick,
        modifier = modifier.size(size).pressScale(source, 0.93f).semantics { contentDescription = label },
        shape = RoundedCornerShape(corner.coerceIn(0f, 50f).toInt()),
        color = container,
        interactionSource = source,
    ) {
        val glass = container == Color.Transparent
        Box(if (glass) Modifier.glassy { corner } else Modifier, Alignment.Center) {
            // Beklerken duraklat görünür: dokununca vazgeçilir.
            PlayPauseIcon(isPlaying || connecting, content, size * if (glass) 0.58f else 0.48f)
            if (connecting) WaitingRing(Modifier.size(size * 0.86f), content, 3.dp)
        }
    }
}

/** Üstten ışık alan cam: ortası aydınlık, kenarında ince parıltı. */
private fun Modifier.glassy(corner: () -> Float) = drawBehind {
    val round = CornerRadius(size.minDimension * corner().coerceIn(0f, 50f) / 100f)
    val line = 1.2.dp.toPx()
    drawRoundRect(Brush.verticalGradient(0f to Color.White.copy(alpha = 0.30f), 1f to Color.White.copy(alpha = 0.12f)), cornerRadius = round)
    drawRoundRect(Brush.radialGradient(0f to Color.White.copy(alpha = 0.22f), 1f to Color.Transparent, center = Offset(size.width / 2, 0f), radius = size.width * 0.7f), cornerRadius = round)
    drawRoundRect(
        Brush.verticalGradient(0f to Color.White.copy(alpha = 0.65f), 0.5f to Color.White.copy(alpha = 0.12f), 1f to Color.White.copy(alpha = 0.28f)),
        Offset(line / 2, line / 2), Size(size.width - line, size.height - line), round, style = Stroke(line),
    )
}

/** Beğenince kalbin içi alttan dolar, geri alınca boşalır; başka hareket yok. */
@Composable
fun LikeButton(songId: Long, liked: Boolean, tint: Color, onClick: () -> Unit, modifier: Modifier = Modifier) {
    // Şarkı değişince dolmaz, doğrudan doğru haliyle gelir.
    val filled = remember(songId) { Animatable(if (liked) 1f else 0f) }
    LaunchedEffect(songId, liked) { filled.animateTo(if (liked) 1f else 0f, Motion.iconMorph()) }
    IconButton(onClick, modifier.size(48.dp)) {
        Box {
            Icon(painterResource(R.drawable.ic_heart), stringResource(if (liked) R.string.unlike else R.string.like), Modifier.size(24.dp), tint = tint)
            Icon(
                painterResource(R.drawable.ic_heart_filled), null,
                Modifier.size(24.dp).drawWithContent { clipRect(top = size.height * (1f - filled.value)) { this@drawWithContent.drawContent() } },
                tint = tint,
            )
        }
    }
}

/** Açılıp kapanan simge: renk akar, değişince küçük bir zıplama yapar. */
@Composable
fun ToggleIcon(icon: Int, description: String, on: Boolean, color: Color, onClick: () -> Unit) {
    val tint by animateColorAsState(color.copy(alpha = if (on) 1f else 0.65f), Motion.defaultEffects(), label = "renk")
    val scale = remember { Animatable(1f) }
    var last by remember { mutableStateOf(icon to on) }
    LaunchedEffect(icon, on) {
        if (last == icon to on) return@LaunchedEffect
        last = icon to on
        scale.snapTo(0.8f)
        scale.animateTo(1f, Motion.fastSpatial())
    }
    IconAction(icon, description, onClick, Modifier.graphicsLayer { scaleX = scale.value; scaleY = scale.value }, tint = tint)
}

/** Çalan satırın kapağında oynayan üç çubuk; duraklatınca yarı boyda durur. */
@Composable
fun PlayingBars(isPlaying: Boolean, color: Color, modifier: Modifier = Modifier, /** Kapağın üstünde karartır; düz satırda saydam. */ ground: Color = Color.Black.copy(alpha = 0.5f)) {
    var time by remember { mutableFloatStateOf(0f) }
    val height by animateFloatAsState(if (isPlaying) 1f else 0f, Motion.wave(), label = "çubuk")
    LaunchedEffect(isPlaying) {
        if (!isPlaying || !Motion.enabled) return@LaunchedEffect
        val start = withFrameMillis { it } - (time * 1000).toLong()
        while (true) withFrameMillis { time = (it - start) / 1000f }
    }
    Box(modifier.background(ground), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(20.dp)) {
            val width = size.width / 5
            repeat(3) { i ->
                val wave = abs(sin(time * (3.1f + i * 0.9f) + i * 1.3f))
                val bar = size.height * lerp(0.35f, 0.25f + 0.75f * wave, height)
                drawRoundRect(color, Offset(i * 2 * width, size.height - bar), Size(width, bar), CornerRadius(width / 2))
            }
        }
    }
}

/** Çift dokununca beliren "10 sn" halkası. */
@Composable
fun SeekHint(amount: () -> Float, text: @Composable () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(88.dp)
            .graphicsLayer {
                val t = amount()
                alpha = if (t <= 0f || t >= 1f) 0f else minOf(t * 6, (1 - t) * 2.5f, 1f)
                val s = lerp(0.8f, 1.08f, t)
                scaleX = s
                scaleY = s
            }
            .background(Color.Black.copy(alpha = 0.55f), CircleShape),
        contentAlignment = Alignment.Center,
    ) { text() }
}
