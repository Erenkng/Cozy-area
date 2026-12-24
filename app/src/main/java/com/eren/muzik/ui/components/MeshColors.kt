package com.eren.muzik.ui.components

import com.eren.muzik.ui.theme.ReadableColor
import kotlin.math.max
import kotlin.math.min

/** Kapağın dört köşesinden birer renk. */
object MeshColors {
    /** Hepsi, üstünde beyaz yazı okunacak koyulukta. */
    fun of(pixels: IntArray, width: Int, height: Int): List<Int> = vivid(pixels, width, height).map(ReadableColor::background)

    /** Kapaktaki canlılığında. */
    fun vivid(pixels: IntArray, width: Int, height: Int): List<Int> = List(4) { corner ->
        val left = if (corner % 2 == 0) 0 else width / 2
        val top = if (corner < 2) 0 else height / 2
        var red = 0.0
        var green = 0.0
        var blue = 0.0
        var total = 0.0
        for (y in top until top + height / 2) for (x in left until left + width / 2) {
            val color = pixels[y * width + x]
            val r = color shr 16 and 0xFF
            val g = color shr 8 and 0xFF
            val b = color and 0xFF
            val high = max(r, max(g, b))
            // Canlı renkler ağır basar; düz ortalama çamur rengi verir.
            val vivid = if (high == 0) 0.0 else (high - min(r, min(g, b))).toDouble() / high * high / 255
            val weight = 0.02 + vivid * vivid
            red += r * weight
            green += g * weight
            blue += b * weight
            total += weight
        }
        fun channel(sum: Double) = (sum / total).toInt().coerceIn(0, 255)
        (0xFF shl 24) or (channel(red) shl 16) or (channel(green) shl 8) or channel(blue)
    }
}
