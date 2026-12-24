package com.eren.muzik.ui.theme

import kotlin.math.abs

/**
 * Kapaklardan gelen renkleri tek bir aileye toplar. Dört ayrı kapağın mavisi, turuncusu ve pembesi aynı geçişe girince
 * çorba olur; en baskın renk kalır, ona uzak düşenler [REACH] dereceye kadar yaklaştırılır ve biraz soldurulur.
 */
object Harmony {
    private const val REACH = 38f
    private const val GRAY = 0.14f

    fun of(colors: List<Int>): List<Int> {
        val parts = colors.map(::split)
        val base = parts.maxBy { it[1] * it[2] }
        // Siyah beyaz kapak renksiz kalır.
        if (base[1] < GRAY) return colors
        return parts.map { (hue, saturation, value) ->
            if (saturation < GRAY) return@map join(hue, saturation, value)
            val away = ((hue - base[0] + 540f) % 360f) - 180f
            if (abs(away) <= REACH) return@map join(hue, saturation.coerceAtMost(0.82f), value)
            join((base[0] + (if (away > 0) REACH else -REACH) + 360f) % 360f, (saturation * 0.72f).coerceAtMost(0.7f), value)
        }
    }

    /** Ton (0-360), doygunluk, parlaklık. */
    internal fun split(color: Int): FloatArray {
        val r = (color shr 16 and 0xFF) / 255f
        val g = (color shr 8 and 0xFF) / 255f
        val b = (color and 0xFF) / 255f
        val high = maxOf(r, g, b)
        val range = high - minOf(r, g, b)
        val hue = when {
            range == 0f -> 0f
            high == r -> 60f * (((g - b) / range + 6f) % 6f)
            high == g -> 60f * ((b - r) / range + 2f)
            else -> 60f * ((r - g) / range + 4f)
        }
        return floatArrayOf(hue, if (high == 0f) 0f else range / high, high)
    }

    internal fun join(hue: Float, saturation: Float, value: Float): Int {
        val chroma = value * saturation
        val x = chroma * (1 - abs((hue / 60f) % 2 - 1))
        val (r, g, b) = when ((hue / 60f).toInt()) {
            0 -> Triple(chroma, x, 0f)
            1 -> Triple(x, chroma, 0f)
            2 -> Triple(0f, chroma, x)
            3 -> Triple(0f, x, chroma)
            4 -> Triple(x, 0f, chroma)
            else -> Triple(chroma, 0f, x)
        }
        fun channel(part: Float) = ((part + value - chroma) * 255 + 0.5f).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (channel(r) shl 16) or (channel(g) shl 8) or channel(b)
    }
}
