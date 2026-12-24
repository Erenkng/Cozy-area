package com.eren.muzik.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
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

/** Kapağın altında, zemine karışan bulanık payın yüksekliği. */
val MeltHeight = 44.dp

/**
 * Kapak ile zemin arasında çizgi yok: net kapak aşağı doğru saydamlaşır, altından bulanık kopyası çıkar,
 * o da [background] rengine karışır. Yazı bu bölgenin altında, düz zeminde durur; okunurluk değişmez.
 */
@Composable
fun MeltingCover(coverKey: String?, color: Int?, side: Dp, background: Color, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(side + MeltHeight), contentAlignment = Alignment.TopCenter) {
        if (coverKey != null) {
            AsyncImage(
                // Bulanıklaşacağı için küçük resim yeter.
                model = LocalCovers.current.small(coverKey),
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(side + MeltHeight)
                    .drawWithContent {
                        drawContent()
                        drawRect(fade(Color.Transparent, background, from = 0.55f))
                    }
                    .blur(48.dp, BlurredEdgeTreatment.Rectangle),
            )
        }
        Cover(
            coverKey,
            color,
            Modifier
                .size(side)
                // Silme işlemi yalnız kapağı etkilesin, arkasındakini değil.
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    drawRect(fade(Color.Black, Color.Transparent, from = 0.58f), blendMode = BlendMode.DstIn)
                },
            large = true,
            shape = RectangleShape,
        )
    }
}

/** Yumuşak başlayıp yumuşak biten geçiş; düz geçişte başlangıç yeri çizgi gibi görünür. */
private fun fade(start: Color, end: Color, from: Float): Brush {
    val stops = Array(STEPS + 1) { step ->
        val t = step.toFloat() / STEPS
        val eased = t * t * (3 - 2 * t)
        (from + (1 - from) * t) to blend(start, end, eased)
    }
    return Brush.verticalGradient(*stops)
}

/** Saydam uç, öteki rengin saydam halidir; siyaha kaymaz. */
private fun blend(start: Color, end: Color, amount: Float): Color = when {
    start == Color.Transparent -> end.copy(alpha = amount)
    end == Color.Transparent -> start.copy(alpha = 1 - amount)
    else -> androidx.compose.ui.graphics.lerp(start, end, amount)
}

private const val STEPS = 12
