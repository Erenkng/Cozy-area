package com.eren.muzik.ui.theme

import kotlin.math.pow

/** Kapaktan gelen rengi, üstünde beyaz yazı okunacak kadar koyultur (mimari bölüm 8, Q23). */
object ReadableColor {
    /** İkincil yazı beyazın bu kadarıyla yazılır; o da okunmalı. */
    const val SECONDARY_ALPHA = 0.8f
    private const val MIN_CONTRAST = 4.5
    private const val WHITE = 0xFFFFFFFF.toInt()

    fun background(color: Int): Int {
        var keep = 1.0
        while (keep > 0) {
            val candidate = mix(BLACK, color, keep)
            if (contrast(mix(candidate, WHITE, SECONDARY_ALPHA.toDouble()), candidate) >= MIN_CONTRAST) return candidate
            keep -= 0.04
        }
        return BLACK
    }

    /**
     * Sözlerin zemini: kapağın kendi rengi. Yalnız büyük beyaz yazı okunmayacak kadar açıksa koyulur; koyulurken
     * canlanır ki turuncu kahverengiye dönmesin, sarı da kehribara kayar, yoksa haki görünür.
     */
    fun behindLyrics(color: Int, contrast: Double = LYRICS_CONTRAST): Int {
        var (hue, saturation, value) = Harmony.split(color)
        var result = color
        while (contrast(WHITE, result) < contrast && value > 0.02f) {
            saturation = (saturation * 1.05f).coerceAtMost(maxOf(saturation, 0.96f))
            value -= 0.015f
            if (hue in 36f..72f) hue = (hue - 1.2f).coerceAtLeast(36f)
            result = Harmony.join(hue, saturation, value)
        }
        return result
    }

    /** Küçük yazının da okunduğu canlı zemin: ışık ve kartlar. */
    fun vivid(color: Int): Int = behindLyrics(color, 5.2)

    /** Büyük ve kalın yazı için 3 yeter. */
    private const val LYRICS_CONTRAST = 3.2

    /**
     * Oynatıcının zemini: rengin çok koyu hali. Üstüne bulanık kapak en çok [AMBIENT_ALPHA] ile konur; bembeyaz
     * kapakta bile yazı okunur (ReadableColorTest).
     */
    fun ambient(color: Int): Int = mix(background(color), BLACK, 0.6)

    const val AMBIENT_ALPHA = 0.22f

    /** [color]'ın [ground] üstünde yazı olarak okunacak kadar açılmış hali. */
    fun accent(color: Int, ground: Int): Int {
        var result = color
        var step = 0
        while (contrast(result, ground) < 6.5 && step++ < 24) result = mix(result, WHITE, 0.1)
        return result
    }

    fun contrast(a: Int, b: Int): Double {
        val first = luminance(a)
        val second = luminance(b)
        return (maxOf(first, second) + 0.05) / (minOf(first, second) + 0.05)
    }

    fun mix(from: Int, to: Int, amount: Double): Int {
        fun channel(shift: Int): Int {
            val a = from shr shift and 0xFF
            val b = to shr shift and 0xFF
            return (a + (b - a) * amount).toInt().coerceIn(0, 255) shl shift
        }
        return (0xFF shl 24) or channel(16) or channel(8) or channel(0)
    }

    private fun luminance(color: Int): Double {
        fun channel(shift: Int): Double {
            val value = (color shr shift and 0xFF) / 255.0
            return if (value <= 0.03928) value / 12.92 else ((value + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }

    private const val BLACK = 0xFF000000.toInt()
}
