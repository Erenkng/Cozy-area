package com.eren.muzik.ui.onboarding

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.eren.muzik.ui.components.RECORD_HUB
import com.eren.muzik.ui.components.drawRecord
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.motion.lerp
import com.eren.muzik.ui.motion.segment
import kotlin.math.hypot
import kotlin.math.pow

/** Açılış ekranındaki plağın çapı; res/drawable/ic_splash ile aynı ki geçiş görünmesin. */
private val LOGO_SIZE = 104.dp

/**
 * Açılışın ikinci yarısı. İlk yarıyı, dönerek gelen plağı, telefonun kendisi çizer (ic_splash); uygulama o sırada
 * arkada kurulur ve [released] olana dek ekranda sistemin görüntüsü durur. Burada plağın deliğinden içeri girilir: delik
 * büyür, hazır ekran içinden görünür. Hiçbir şey yeniden kurulmaz. Sistem animasyonları kapalıysa hiç gösterilmez.
 */
@Composable
fun Intro(released: Boolean, content: @Composable () -> Unit) {
    // Ekran yeniden kurulunca bir daha oynamaz.
    var done by rememberSaveable { mutableStateOf(!Motion.enabled) }
    val exit = remember { Animatable(if (done) 1f else 0f) }
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                val scale = lerp(0.9f, 1f, exit.value)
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
        exit.animateTo(1f, tween(780, easing = CubicBezierEasing(0.45f, 0f, 0.15f, 1f)))
        onDone()
    }
    val background = MaterialTheme.colorScheme.background
    val curtain = remember { Path() }
    Canvas(
        Modifier
            .fillMaxSize()
            // Açılış sürerken alttaki düğmelere yanlışlıkla basılmasın.
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } },
    ) {
        val start = LOGO_SIZE.toPx() / 2
        // Delik ekranın köşesini geçene dek. Üstel büyür ki yaklaşma hızı gözle hep aynı olsun.
        val most = hypot(size.width, size.height) / 2 / (start * RECORD_HUB) * 1.05f
        val radius = start * most.pow(exit.value)
        // Krem yüzey ekranı kaplamadan söner; karanlıkta parlama olmaz.
        val record = 1f - segment(exit.value, 0.06f, 0.42f)
        curtain.rewind()
        // rewind doldurma kuralını da sıfırlar.
        curtain.fillType = PathFillType.EvenOdd
        curtain.addRect(Rect(0f, 0f, size.width, size.height))
        curtain.addOval(Rect(center, radius * RECORD_HUB))
        drawPath(curtain, background)
        if (record > 0f) drawRecord(center, radius, background, exit.value * 60f, record, hub = 1f - segment(exit.value, 0.1f, 0.35f))
    }
}
