package com.eren.muzik.ui.components

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Listelerin altında bırakacağı boşluk: mini oynatıcı ve gezinme içeriğin üstünde yüzer. */
val LocalBottomSpace = compositionLocalOf { 0.dp }

/** Bulanık içerik bu kadar küçük çizilir; gözle fark edilmez, ekran kartının işi 16'da bire iner. */
const val BLUR_SHRINK = 4

/** Geniş bulanıklık. İçerik [BLUR_SHRINK] kat küçük ölçülür, bulanıklaştırılır, sonra büyütülür. */
fun Modifier.lightBlur(radius: Dp): Modifier = layout { measurable, limits ->
    val small = measurable.measure(
        Constraints.fixed((limits.maxWidth + BLUR_SHRINK - 1) / BLUR_SHRINK, (limits.maxHeight + BLUR_SHRINK - 1) / BLUR_SHRINK),
    )
    layout(limits.maxWidth, limits.maxHeight) {
        small.placeWithLayer(0, 0) {
            scaleX = BLUR_SHRINK.toFloat()
            scaleY = BLUR_SHRINK.toFloat()
            transformOrigin = TransformOrigin(0f, 0f)
        }
    }
}.blur(radius / BLUR_SHRINK, BlurredEdgeTreatment.Rectangle)
