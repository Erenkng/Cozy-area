package com.eren.muzik.ui.components

import android.graphics.BitmapFactory
import java.io.File

/**
 * Kapakta gerçekten görünen baskın renkler. Köşe ortalaması karşıt renkleri birbirine katıp çamur yapar (mavi ile
 * turuncu kahverengi olur); burada yakın tonlar kümelenir, kümeler birbirine karışmaz.
 */
object CoverPalette {
    private const val NEAR = 60
    private const val APART = 80
    private const val MIN_SHARE = 0.04f

    private class Group(var red: Long, var green: Long, var blue: Long, var count: Int) {
        val color get() = (0xFF shl 24) or ((red / count).toInt() shl 16) or ((green / count).toInt() shl 8) or (blue / count).toInt()

        /** Kapladığı alan ve canlılığı; büyük gri zemin küçük ama canlı rengi ezmesin. */
        val score: Float
            get() {
                val high = maxOf(red, green, blue).toFloat() / count
                val low = minOf(red, green, blue).toFloat() / count
                return count * (0.35f + (high - low) / 255f)
            }
    }

    fun read(file: File): List<Int>? {
        val bitmap = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = 4 }) ?: return null
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        return of(pixels)
    }

    /** Dört renk; en baskını ilk ve son. Kapakta az renk varsa yinelenir. */
    fun of(pixels: IntArray): List<Int> {
        val cells = HashMap<Int, Group>()
        pixels.forEach { color ->
            val r = color shr 16 and 0xFF
            val g = color shr 8 and 0xFF
            val b = color and 0xFF
            val cell = cells.getOrPut((r shr 4 shl 8) or (g shr 4 shl 4) or (b shr 4)) { Group(0, 0, 0, 0) }
            cell.red += r
            cell.green += g
            cell.blue += b
            cell.count++
        }
        val groups = mutableListOf<Group>()
        cells.values.sortedByDescending { it.count }.forEach { cell ->
            val home = groups.firstOrNull { apart(it.color, cell.color) < NEAR }
            if (home == null) groups += cell
            else {
                home.red += cell.red
                home.green += cell.green
                home.blue += cell.blue
                home.count += cell.count
            }
        }
        val picked = mutableListOf<Int>()
        groups.sortedByDescending { it.score }.forEach { group ->
            if (picked.size < 3 && (picked.isEmpty() || group.count >= pixels.size * MIN_SHARE) && picked.all { apart(it, group.color) >= APART }) picked += group.color
        }
        val first = picked[0]
        return listOf(first, picked.getOrElse(1) { first }, picked.getOrElse(2) { first }, first)
    }

    private fun apart(a: Int, b: Int): Int {
        fun gap(shift: Int) = (a shr shift and 0xFF) - (b shr shift and 0xFF)
        return kotlin.math.sqrt((gap(16) * gap(16) + gap(8) * gap(8) + gap(0) * gap(0)).toFloat()).toInt()
    }
}
