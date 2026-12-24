package com.eren.muzik.ui.onboarding

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.background
import kotlin.math.PI
import kotlin.math.sin
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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

/** Açılış ekranındaki logonun eni; res/drawable/ic_splash ile aynı ki geçiş görünmesin. */
internal val LOGO_WIDTH = 104.dp

/**
 * Açılışın ikinci yarısı. İlk yarıyı, oynayan çubukları, telefonun kendisi çizer (ic_splash); uygulama o sırada arkada
 * kurulur ve [released] olana dek ekranda sistemin görüntüsü durur. Burada logo büyüyüp erirken arkasından ışık
 * açılır ve hazır ekran öne gelir. Yalnız katmanların boyu ve saydamlığı değişir; hiçbir şey yeniden kurulmaz.
 * Sistem animasyonları kapalıysa hiç gösterilmez.
 */
@Composable
fun Intro(released: Boolean, content: @Composable () -> Unit) {
    // Ekran yeniden kurulunca bir daha oynamaz.
    var done by rememberSaveable { mutableStateOf(!Motion.enabled) }
    val exit = remember { Animatable(if (done) 1f else 0f) }
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                val scale = lerp(0.93f, 1f, exit.value)
                scaleX = scale
                scaleY = scale
            },
        ) { content() }
        if (!done) Curtain(released, exit) { done = true }
    }
}

@Composable
private fun Curtain(released: Boolean, exit: Animatable<Float, *>, onDone: () -> Unit) {
    LaunchedEffect(released) {
        if (!released) return@LaunchedEffect
        // Hazır ekranın ilk kareleri çizilsin, animasyon ondan sonra başlasın.
        repeat(3) { withFrameMillis {} }
        exit.animateTo(1f, tween(760, easing = CubicBezierEasing(0.3f, 0f, 0.1f, 1f)))
        onDone()
    }
    val background = MaterialTheme.colorScheme.background
    Box(
        Modifier
            .fillMaxSize()
            // Açılış sürerken alttaki düğmelere yanlışlıkla basılmasın.
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - segment(exit.value, 0.12f, 0.8f) }.background(background))
        // Bir kez çizilen küçük ışık; büyürken yeniden çizilmez.
        Box(
            Modifier.size(200.dp).graphicsLayer {
                val t = exit.value
                val scale = lerp(0.2f, 7f, t)
                scaleX = scale
                scaleY = scale
                alpha = sin(t * PI).toFloat() * 0.75f
            }.background(Brush.radialGradient(listOf(Color(0xFF6F7BFF), Color(0x99B65BD0), Color(0x4412A5C2), Color.Transparent))),
        )
        LogoBars(
            Color.White,
            Modifier.size(LOGO_WIDTH, LOGO_WIDTH / LOGO_ASPECT).graphicsLayer {
                val scale = 1f + exit.value * 0.9f
                scaleX = scale
                scaleY = scale
                alpha = 1f - segment(exit.value, 0.08f, 0.5f)
            },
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
