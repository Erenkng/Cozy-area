package com.eren.muzik.ui.player

import kotlinx.coroutines.delay
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.eren.muzik.R
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.motion.lerp
import com.eren.muzik.ui.motion.segment
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.sin

/** Kapağa çift dokunup ileri geri atlama. Ardından aynı yana her dokunuş bir atlama daha ekler; ekranda toplamı yazar. */
@Stable
internal class SkipTaps(private val scope: CoroutineScope, private val moves: () -> Boolean = { Motion.enabled }) {
    var side by mutableIntStateOf(1)
        private set
    var total by mutableIntStateOf(0)
        private set
    var at by mutableStateOf(Offset.Zero)
        private set

    /** Dalganın açılması, okların akması ve bütünün görünürlüğü. */
    val wave = Animatable(1f)
    val arrows = Animatable(1f)
    val shown = Animatable(0f)
    private val stay = Animatable(0f)
    private var closing: Job? = null
    private var lastAt = 0L
    private var lastSide = 0

    /** Atlanacaksa -1 ya da 1, tek dokunuşsa 0. */
    fun tap(place: Offset, right: Boolean, timeMs: Long, step: Int): Int {
        val now = if (right) 1 else -1
        val gap = timeMs - lastAt
        val going = total > 0 && side == now && gap < STAY_MS
        lastAt = timeMs
        val skips = now == lastSide && (going || gap < DOUBLE_MS)
        lastSide = now
        if (!skips) return 0
        total = if (going) total + step else step
        side = now
        at = place
        closing?.cancel()
        closing = scope.launch {
            launch { shown.animateTo(1f, tween(if (moves()) 110 else 0)) }
            if (moves()) {
                launch { wave.snapTo(0f); wave.animateTo(1f, tween(620, easing = FastOutSlowInEasing)) }
                launch { arrows.snapTo(0f); arrows.animateTo(1f, tween(760, easing = LinearEasing)) }
            }
            // Kareyle sayılır: ekran ağırlaşsa da yazı okunacak kadar durur. Sistem animasyonları kapalıyken kare sayılmaz.
            stay.snapTo(0f)
            if (moves()) stay.animateTo(1f, tween(STAY_MS.toInt(), easing = LinearEasing)) else delay(STAY_MS)
            shown.animateTo(0f, tween(if (moves()) 260 else 0))
        }
        return now
    }

    private companion object {
        const val DOUBLE_MS = 320L
        const val STAY_MS = 720L
    }
}

@Composable
internal fun rememberSkipTaps(): SkipTaps {
    val scope = rememberCoroutineScope()
    return remember { SkipTaps(scope) }
}

/** Dokunuşu almaz, yalnız sayar: kapağı kaydırma ve oynatıcıyı çekme sürer. [seconds] 0 ise kapalı. [onSkip] atlanacak saniye, geriye eksi. */
@Composable
internal fun Modifier.skipTaps(taps: SkipTaps, seconds: Int, onSkip: (Int) -> Unit): Modifier {
    val skip by rememberUpdatedState(onSkip)
    val step by rememberUpdatedState(seconds)
    if (seconds <= 0) return this
    return pointerInput(taps) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            val up = waitForUpOrCancellation() ?: return@awaitEachGesture
            val way = taps.tap(up.position, up.position.x > size.width / 2, up.uptimeMillis, step)
            if (way != 0) skip(way * step)
        }
    }
}

/** Atlanan yanda kavisli bir ışık, dokunulan yerden açılan dalga, art arda akan üç ok ve toplam süre. */
@Composable
internal fun SkipShow(taps: SkipTaps, modifier: Modifier = Modifier) = BoxWithConstraints(modifier.fillMaxSize().graphicsLayer { alpha = taps.shown.value }) {
    // Boştayken hiçbir şey çizilmez.
    if (taps.total == 0) return@BoxWithConstraints
    val right = taps.side > 0
    // Kapak nasıl eriyorsa parıltı da altta öyle söner; keskin bir kenarda bitmez.
    val melt = remember { Brush.verticalGradient(0.6f to Color.Black, 1f to Color.Transparent) }
    Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent { drawContent(); drawRect(melt, blendMode = BlendMode.DstIn) }) {
        if (taps.shown.value <= 0f) return@Canvas
        // Kenardan içeri doğru şişen yay; yarının ortasında en geniş.
        val belly = size.width * 0.44f * lerp(0.86f, 1f, FastOutSlowInEasing.transform(taps.shown.value))
        val arc = Path().apply {
            val wide = belly * 2
            val tall = size.height * 1.5f
            val x = if (right) size.width - belly else belly - wide
            addOval(Rect(Offset(x, (size.height - tall) / 2), androidx.compose.ui.geometry.Size(wide, tall)))
        }
        clipPath(arc) {
            val edge = if (right) size.width else 0f
            drawRect(Brush.horizontalGradient(listOf(Color.White.copy(alpha = 0.26f), Color.White.copy(alpha = 0.06f)), startX = edge, endX = if (right) edge - belly else belly))
            val reach = lerp(0f, size.width * 0.75f, taps.wave.value)
            if (taps.wave.value < 1f) drawCircle(Color.White, reach, taps.at, alpha = 0.22f * (1f - taps.wave.value))
        }
    }
    Column(
        Modifier.align(if (right) Alignment.CenterEnd else Alignment.CenterStart).width(maxWidth * 0.38f),
        Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally,
    ) {
        Canvas(Modifier.size(58.dp, 24.dp)) {
            val way = if (right) 1f else -1f
            val stroke = Stroke(3.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            repeat(3) { i ->
                // Oklar gidilen yöne doğru sırayla yanar ve hafifçe ileri kayar.
                val t = segment(taps.arrows.value, i * 0.16f, i * 0.16f + 0.52f)
                val lit = if (taps.arrows.value >= 1f) 0.9f else 0.28f + 0.72f * sin(t * Math.PI.toFloat())
                val step = (i - 1) * 17.dp.toPx() * way + 5.dp.toPx() * way * sin(t * Math.PI.toFloat())
                translate(center.x + step, center.y) {
                    val arm = 7.dp.toPx()
                    drawPath(Path().apply { moveTo(-arm * 0.5f * way, -arm); lineTo(arm * 0.5f * way, 0f); lineTo(-arm * 0.5f * way, arm) }, Color.White, alpha = lit, style = stroke)
                }
            }
        }
        AnimatedContent(
            taps.total, label = "atlama",
            transitionSpec = { (slideInVertically(Motion.fastSpatial()) { it / 2 } + fadeIn(Motion.fade())) togetherWith (slideOutVertically(Motion.fastSpatial()) { -it / 2 } + fadeOut(Motion.fade())) },
        ) { seconds ->
            Text(
                stringResource(if (right) R.string.seek_forward else R.string.seek_back, seconds), color = Color.White, maxLines = 1,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, shadow = Shadow(Color.Black.copy(alpha = 0.4f), blurRadius = 16f)),
            )
        }
    }
}
