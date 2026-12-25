package com.eren.muzik.library

import kotlin.math.abs

/** Resmin çevresi tek renk, ortası dolu mu? YouTube'un şarkı resimlerinde albüm kapağı böyle küçük durur. */
object CoverFrame {
    private const val RING = 0.09f
    private const val TOLERANCE = 14

    fun isFramed(pixels: IntArray, width: Int, height: Int): Boolean {
        val ring = (minOf(width, height) * RING).toInt()
        if (ring < 2) return false
        val first = pixels[0]
        fun same(color: Int) = listOf(16, 8, 0).all { abs((color shr it and 0xFF) - (first shr it and 0xFF)) <= TOLERANCE }
        var different = 0
        var total = 0
        for (y in 0 until height step 2) for (x in 0 until width step 2) {
            if (x >= ring && x < width - ring && y >= ring && y < height - ring) continue
            total++
            if (!same(pixels[y * width + x])) different++
        }
        if (different > total / 50) return false
        // Bütün resim aynı renkse çerçeve değil, sade kapaktır.
        return (0 until width).any { !same(pixels[height / 2 * width + it]) }
    }
}
