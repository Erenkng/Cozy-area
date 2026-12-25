package com.eren.muzik.ui.components

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import com.eren.muzik.ui.theme.Brand

/** Göbeğin yarıçapı, plağın yarıçapına göre. Ölçüler ic_launcher_foreground ve ic_splash ile aynı. */
const val RECORD_HUB = 0.3f
private const val GROOVE = 0.096f
private val GROOVES = floatArrayOf(0.68f, 0.46f)

/**
 * Logonun plağı: tek parça krem daire, olukları yalnız sağ yarıda, bu yüzden döndüğü görünür. Oluk ve göbek [ground]
 * renginde. [alpha] yalnız kremi soldurur; altındaki zemin de [ground] ise bütünü solar.
 * [hub] 0 olunca göbekten arkası görünür. [paint] kremin üstüne, olukların altına sürülür.
 */
fun DrawScope.drawRecord(center: Offset, radius: Float, ground: Color, turn: Float = 0f, alpha: Float = 1f, hub: Float = 1f, paint: Brush? = null) {
    val hole = radius * RECORD_HUB
    drawCircle(Brand, (radius + hole) / 2, center, alpha, Stroke(radius - hole))
    if (paint != null) drawCircle(paint, (radius + hole) / 2, center, alpha, Stroke(radius - hole))
    rotate(turn, center) {
        GROOVES.forEach { at ->
            val r = radius * at
            drawArc(ground, -90f, 180f, false, center - Offset(r, r), Size(r * 2, r * 2), style = Stroke(radius * GROOVE))
        }
    }
    if (hub > 0f) drawCircle(ground, hole + 1f, center, hub)
}
