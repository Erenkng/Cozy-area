package com.eren.muzik.ui.tablet

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.motion.lerp
import com.eren.muzik.ui.motion.segment
import kotlin.math.PI
import kotlin.math.sin

/**
 * Katlanabilir açılıp kapanırken düzenler arasındaki geçiş, 0'dan 1'e. Açılınca ekran kitap gibi açılır: sayfa bir yana
 * kayar, oynatıcı kıvrımdan dönerek gelir. Kapanınca sayfa kıvrımdan geri döner. Yalnız çizerken okunur, hiçbir şey
 * yeniden ölçülmez.
 */
internal class Unfold(start: Float) {
    val amount = Animatable(start)

    /** Kıvrımın öteki yanından dönerek gelen sayfa. [edge]: kıvrım sayfanın hangi kenarında. */
    fun turning(edge: Edge): Modifier = Modifier.graphicsLayer {
        val t = amount.value
        if (t >= 1f) return@graphicsLayer
        cameraDistance = 16f * density
        alpha = segment(t, 0.05f, 0.35f)
        val angle = 84f * (1f - segment(t, 0.05f, 1f))
        when (edge) {
            Edge.LEFT -> { transformOrigin = TransformOrigin(0f, 0.5f); rotationY = angle }
            Edge.RIGHT -> { transformOrigin = TransformOrigin(1f, 0.5f); rotationY = -angle }
            Edge.TOP -> { transformOrigin = TransformOrigin(0.5f, 0f); rotationX = -angle }
        }
    }.drawWithContent {
        drawContent()
        // Işığa dönük olmayan sayfa karanlıktır; açıldıkça aydınlanır.
        val shade = 0.55f * (1f - segment(amount.value, 0.05f, 1f))
        if (shade > 0f) drawRect(Color.Black.copy(alpha = shade), blendMode = BlendMode.SrcAtop)
    }

    /** Kalan sayfa: telefonda bütün ekrandı, ortadan kendi yerine kayar. [side]: gelen sayfa hangi yanda (-1 sol, 1 sağ, 0 altta). */
    fun settling(side: Int): Modifier = Modifier.graphicsLayer {
        val t = amount.value
        if (t >= 1f) return@graphicsLayer
        val left = 1f - segment(t, 0f, 0.85f)
        alpha = segment(t, 0f, 0.2f)
        translationX = side * size.width * 0.22f * left
        lerp(1f, 1.05f, left).let { scaleX = it; scaleY = it }
    }

    /** Sekmeler en son, kendi kenarlarından oturur. */
    fun landing(): Modifier = Modifier.graphicsLayer {
        val t = segment(amount.value, 0.45f, 1f)
        if (t >= 1f) return@graphicsLayer
        alpha = t
        translationY = (1f - t) * 28.dp.toPx()
    }

    /** Kapanınca: tek sayfa kıvrımdan geri döner. */
    fun closing(): Modifier = Modifier.graphicsLayer {
        val t = amount.value
        if (t >= 1f) return@graphicsLayer
        cameraDistance = 16f * density
        alpha = segment(t, 0f, 0.3f)
        transformOrigin = TransformOrigin(1f, 0.5f)
        rotationY = -32f * (1f - t)
        lerp(0.94f, 1f, t).let { scaleX = it; scaleY = it }
    }

    /** Kıvrımdan geçen ışık, kapağın renginde. */
    fun light(color: Color, tall: Boolean): Modifier = Modifier.drawWithContent {
        drawContent()
        val t = amount.value
        if (t <= 0f || t >= 1f) return@drawWithContent
        val strength = sin(PI * segment(t, 0f, 0.8f)).toFloat()
        if (strength <= 0f) return@drawWithContent
        val reach = (24.dp.toPx() + (if (tall) size.width else size.height) * 0.16f * t)
        val colors = listOf(Color.Transparent, color.copy(alpha = 0.55f * strength), Color.White.copy(alpha = 0.7f * strength), color.copy(alpha = 0.55f * strength), Color.Transparent)
        if (tall) {
            val at = size.width / 2
            drawRect(Brush.horizontalGradient(colors, at - reach, at + reach), Offset(at - reach, 0f), Size(reach * 2, size.height), blendMode = BlendMode.Plus)
        } else {
            val at = size.height / 2
            drawRect(Brush.verticalGradient(colors, at - reach, at + reach), Offset(0f, at - reach), Size(size.width, reach * 2), blendMode = BlendMode.Plus)
        }
    }

    enum class Edge { LEFT, RIGHT, TOP }
}

/** Düzen değiştiğinde baştan başlayan geçiş; ilk açılışta ve sistem animasyonları kapalıyken yoktur. */
@Composable
internal fun rememberUnfold(shape: TabletShape?): Unfold {
    val before = remember { arrayOf(shape) }
    // İlk karede sıfırda olmalı: sonradan alınsaydı yeni düzen bir an hazır görünür, sonra animasyon başlardı.
    val unfold = remember(shape) { Unfold(if (before[0] != shape && Motion.enabled) 0f else 1f).also { before[0] = shape } }
    LaunchedEffect(unfold) { if (unfold.amount.value < 1f) unfold.amount.animateTo(1f, tween(760, easing = CubicBezierEasing(0.2f, 0.7f, 0.15f, 1f))) }
    return unfold
}
