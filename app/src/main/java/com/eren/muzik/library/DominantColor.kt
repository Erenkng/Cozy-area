package com.eren.muzik.library

/** Kapağın baskın rengi: çok yer tutan ve canlı olan renk kazanır, gri ve siyah ancak başka renk yoksa. */
object DominantColor {
    private class Bucket {
        var count = 0
        var red = 0L
        var green = 0L
        var blue = 0L
    }

    /** [pixels] ARGB. Yarı saydam pikseller sayılmaz; hiç piksel kalmazsa null. */
    fun of(pixels: IntArray): Int? {
        val buckets = HashMap<Int, Bucket>()
        for (pixel in pixels) {
            if (pixel ushr 24 < 128) continue
            val r = pixel shr 16 and 0xFF
            val g = pixel shr 8 and 0xFF
            val b = pixel and 0xFF
            // Kanal başına 8 basamak: yakın tonlar aynı kovaya düşsün.
            val bucket = buckets.getOrPut((r shr 5 shl 6) or (g shr 5 shl 3) or (b shr 5)) { Bucket() }
            bucket.count++
            bucket.red += r
            bucket.green += g
            bucket.blue += b
        }
        val best = buckets.values.maxByOrNull { it.count * (0.1 + it.vividness()) } ?: return null
        fun mean(sum: Long) = (sum / best.count).toInt()
        return (0xFF shl 24) or (mean(best.red) shl 16) or (mean(best.green) shl 8) or mean(best.blue)
    }

    /** 0 gri, 1 en canlı. */
    private fun Bucket.vividness(): Double {
        val high = maxOf(red, green, blue)
        val low = minOf(red, green, blue)
        return (high - low).toDouble() / count / 255
    }
}
