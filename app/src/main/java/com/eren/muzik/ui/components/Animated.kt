package com.eren.muzik.ui.components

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
import androidx.compose.material3.CircularProgressIndicator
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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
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
        }
    }
}

// 24'lük ızgarada; her yarı dört köşe. Yarılar arada boşluk kalmasın diye 0,1 biner.
private val PLAY = listOf(
    listOf(7f to 4f, 13.6f to 8.06f, 13.6f to 15.94f, 7f to 20f),
    listOf(13.5f to 8f, 20f to 12f, 20f to 12f, 13.5f to 16f),
)
private val PAUSE = listOf(
    listOf(7f to 5f, 10.4f to 5f, 10.4f to 19f, 7f to 19f),
    listOf(13.6f to 5f, 17f to 5f, 17f to 19f, 13.6f to 19f),
)

/** Ana çal düğmesi: basılıyken daireden yumuşak kareye döner [M05]. */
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
        Box(contentAlignment = Alignment.Center) { 
            // Beklerken duraklat görünür: dokununca vazgeçilir.
            PlayPauseIcon(isPlaying || connecting, content, size * 0.45f)
            if (connecting) CircularProgressIndicator(Modifier.size(size * 0.86f), content, 3.dp)
        }
    }
}

/** Kalp büyüyüp dolar, çevresine sekiz nokta saçılır [M06]. Yalnız beğenince; açılışta ve geri alınca saçılmaz. */
@Composable
fun LikeButton(songId: Long, liked: Boolean, tint: Color, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val scale = remember { Animatable(1f) }
    val burst = remember { Animatable(1f) }
    var seen by remember { mutableStateOf(songId to liked) }
    LaunchedEffect(songId, liked) {
        val before = seen
        seen = songId to liked
        if (before.first != songId || before.second == liked || !liked || !Motion.enabled) return@LaunchedEffect
        burst.snapTo(0f)
        scale.animateTo(1.25f, Motion.fastSpatial())
        scale.animateTo(1f, Motion.fastSpatial())
    }
    LaunchedEffect(burst.value == 0f) { if (burst.value == 0f) burst.animateTo(1f, Motion.colorFlow()) }
    IconButton(onClick, modifier.size(48.dp)) {
        Box(contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(48.dp)) {
                val t = burst.value
                if (t >= 1f) return@Canvas
                repeat(8) { i ->
                    val angle = i * PI / 4
                    val distance = lerp(10.dp.toPx(), 23.dp.toPx(), t)
                    drawCircle(
                        tint.copy(alpha = 1f - t),
                        lerp(3.dp.toPx(), 1.dp.toPx(), t),
                        center + Offset(cos(angle).toFloat() * distance, sin(angle).toFloat() * distance),
                    )
                }
            }
            Icon(
                painterResource(if (liked) R.drawable.ic_heart_filled else R.drawable.ic_heart),
                stringResource(if (liked) R.string.unlike else R.string.like),
                Modifier.size(24.dp).graphicsLayer { scaleX = scale.value; scaleY = scale.value },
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
fun PlayingBars(isPlaying: Boolean, color: Color, modifier: Modifier = Modifier) {
    var time by remember { mutableFloatStateOf(0f) }
    val height by animateFloatAsState(if (isPlaying) 1f else 0f, Motion.wave(), label = "çubuk")
    LaunchedEffect(isPlaying) {
        if (!isPlaying || !Motion.enabled) return@LaunchedEffect
        val start = withFrameMillis { it } - (time * 1000).toLong()
        while (true) withFrameMillis { time = (it - start) / 1000f }
    }
    Box(modifier.background(Color.Black.copy(alpha = 0.5f)), contentAlignment = Alignment.Center) {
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
