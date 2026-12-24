package com.eren.muzik.ui.onboarding

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.eren.muzik.ui.components.LOGO_ASPECT
import com.eren.muzik.ui.components.LogoBars
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.motion.lerp
import com.eren.muzik.ui.motion.segment
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Açılış ekranındaki logonun eni; res/drawable/ic_splash ile aynı ki geçiş görünmesin. */
internal val LOGO_WIDTH = 104.dp

/**
 * Açılış: logo ses çubukları gibi oynar, renkler arkada açılır; uygulama bu sırada altta yüklenir. [ready] olunca
 * çubuklar M'ye oturur, öne doğru büyüyüp kaybolur ve uygulama belirir. Yükleme uzasa da en çok 2,5 saniye.
 * Sistem animasyonları kapalıysa hiç gösterilmez.
 */
@Composable
fun Intro(ready: Boolean, content: @Composable () -> Unit) {
    // Ekran yeniden kurulunca bir daha oynamaz.
    var done by rememberSaveable { mutableStateOf(!Motion.enabled) }
    val exit = remember { Animatable(if (done) 1f else 0f) }
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                val scale = lerp(0.94f, 1f, exit.value)
                scaleX = scale
                scaleY = scale
                alpha = segment(exit.value, 0.15f, 0.8f)
            },
        ) { content() }
        if (!done) Curtain(ready, exit) { done = true }
    }
}

@Composable
private fun Curtain(ready: Boolean, exit: Animatable<Float, *>, onDone: () -> Unit) {
    val isReady by rememberUpdatedState(ready)
    val dance = remember { Animatable(0f) }
    val bloom = remember { Animatable(0f) }
    var time by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val clock = launch {
            val start = withFrameMillis { it }
            while (true) withFrameMillis { time = (it - start) / 1000f }
        }
        launch { bloom.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
        dance.animateTo(1f, tween(280))
        delay(420)
        withTimeoutOrNull(1_600) { snapshotFlow { isReady }.first { it } }
        dance.animateTo(0f, Motion.defaultSpatial())
        exit.animateTo(1f, tween(420, easing = FastOutSlowInEasing))
        clock.cancel()
        onDone()
    }
    val background = MaterialTheme.colorScheme.background
    Box(
        Modifier
            .fillMaxSize()
            // Açılış sürerken alttaki düğmelere yanlışlıkla basılmasın.
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } }
            .graphicsLayer { alpha = 1f - segment(exit.value, 0.2f, 0.9f) }
            .drawBehind {
                drawRect(background)
                drawLogoGlow(bloom.value)
            },
        contentAlignment = Alignment.Center,
    ) {
        LogoBars(
            Color.White,
            Modifier.size(LOGO_WIDTH, LOGO_WIDTH / LOGO_ASPECT).graphicsLayer {
                val scale = 1f + exit.value * exit.value * 5f
                scaleX = scale
                scaleY = scale
                alpha = 1f - segment(exit.value, 0.1f, 0.7f)
            },
            dance = { dance.value.coerceIn(0f, 1f) },
            time = { time },
        )
    }
}

/** Logonun renkleri: camgöbeği, mavi ve pembe, köşelerden açılır. */
internal fun DrawScope.drawLogoGlow(amount: Float) {
    if (amount <= 0f) return
    fun glow(x: Float, y: Float, radius: Float, color: Color, alpha: Float) = drawRect(
        Brush.radialGradient(
            listOf(color.copy(alpha = alpha * amount), color.copy(alpha = 0f)),
            Offset(size.width * x, size.height * y),
            size.maxDimension * radius * lerp(0.6f, 1f, amount),
        ),
    )
    glow(0.1f, 0.95f, 0.55f, Color(0xFF12A5C2), 0.45f)
    glow(0.05f, 0.1f, 0.6f, Color(0xFF3A4FE0), 0.6f)
    glow(1f, 0.02f, 0.5f, Color(0xFFE0608F), 0.55f)
}
