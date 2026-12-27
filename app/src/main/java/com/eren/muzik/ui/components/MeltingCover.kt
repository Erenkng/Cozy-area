package com.eren.muzik.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage

/** Kapağın üstünde ve altında, zemine karışan bulanık payların yüksekliği. */
val MeltTop = 64.dp
val MeltHeight = 44.dp

/**
 * Kapak ile zemin arasında çizgi yok: net kapak üst ve alt kenarına doğru saydamlaşır, arkasından bulanık
 * kopyası çıkar. Kopya üstte ekranın tepesine kadar uzanır, altta zemine karışır. Yazı bu bölgenin altındadır.
 *
 * [narrow] kapak ekrandan dar: yan kenarları da erir. [melt] 0 iken sade, keskin kenarlı kapaktır (mini oynatıcı), 1 iken tamamen erir.
 */
@Composable
fun MeltingCover(coverKey: String?, color: Int?, side: Dp, melt: () -> Float, modifier: Modifier = Modifier, narrow: Boolean = false, /** Kapağı yoksa hazır kapak bundan çıkar. */ name: String? = null, onReady: () -> Unit = {}) {
    Box(modifier.fillMaxWidth().height(MeltTop + side + MeltHeight), contentAlignment = Alignment.TopCenter) {
        if (coverKey != null) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = melt()
                        compositingStrategy = CompositingStrategy.Offscreen
                    }
                    .drawWithContent {
                        drawContent()
                        drawRect(fadeEdges(top = 0f, bottom = 0.42f, strength = 1f), blendMode = BlendMode.DstIn)
                    }
                    .clipToBounds()
                    .lightBlur(40.dp),
            ) {
                // Kapağın kendisi, üstünde ve altında ayna görüntüsü: kenarda renkler birebir sürer, hayalet şekil çıkmaz.
                for (copy in -1..1) {
                    AsyncImage(
                        // Bulanıklaşacağı için küçük resim yeter.
                        model = LocalCovers.current.small(coverKey),
                        contentDescription = null,
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier
                            .fillMaxWidth()
                            .requiredHeight(side / BLUR_SHRINK)
                            .graphicsLayer {
                                translationY = ((MeltTop + side * copy) / BLUR_SHRINK).toPx()
                                scaleY = if (copy == 0) 1f else -1f
                            },
                    )
                }
            }
        }
        Cover(
            coverKey,
            color,
            Modifier
                .padding(top = MeltTop)
                .size(side)
                // Silme işlemi yalnız kapağı etkilesin, arkasındakini değil.
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    drawRect(fadeEdges(top = 0.16f, bottom = 0.36f, strength = melt()), blendMode = BlendMode.DstIn)
                    if (narrow) {
                        val gone = Color.Black.copy(alpha = 1 - melt())
                        drawRect(Brush.horizontalGradient(0f to gone, 0.18f to Color.Black, 0.82f to Color.Black, 1f to gone), blendMode = BlendMode.DstIn)
                    }
                },
            large = true,
            shape = RectangleShape,
            onReady = onReady,
            name = name,
        )
    }
}

/**
 * Üstten [top], alttan [bottom] payını siler. Geçiş yumuşak başlayıp yumuşak biter; düz geçişte başladığı yer
 * çizgi gibi görünür.
 */
internal fun fadeEdges(top: Float, bottom: Float, strength: Float): Brush {
    fun kept(t: Float) = Color.Black.copy(alpha = 1 - (1 - t * t * (3 - 2 * t)) * strength)
    val rising = if (top == 0f) listOf(0f to Color.Black) else List(STEPS + 1) { step -> (step.toFloat() / STEPS).let { top * it to kept(it) } }
    val falling = List(STEPS + 1) { step -> (step.toFloat() / STEPS).let { 1 - bottom + bottom * it to kept(1 - it) } }
    return Brush.verticalGradient(*(rising + falling).toTypedArray())
}

private const val STEPS = 12
