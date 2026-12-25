package com.eren.muzik.mix

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.sqrt

/**
 * İki şarkının nasıl karışacağı; süreler saniye. Giden şarkıda [from]'dan başlar, [length] sürer. Gelen şarkı
 * [cue]'dan başlar, bitince [join] noktasındadır ve oradan kendi hızında sürer. [beats] sıfırsa vuruşsuz, sade geçiştir.
 */
data class MixPlan(val from: Double, val cue: Double, val beats: Int, val periodA: Double, val periodB: Double) {
    val length: Double get() = if (beats == 0) FADE else beats * (periodA + periodB) / 2
    val join: Double get() = if (beats == 0) cue + FADE else cue + beats * periodB

    /**
     * Karışımın [t]'nci saniyesinde kaçıncı vuruştayız? Aralık giden şarkınınkinden gelenin aralığına düzgünce geçer: başta
     * giden, sonda gelen kendi hızındadır; hızı değişen hep o an kısık olandır.
     */
    fun beatAt(t: Double): Double {
        if (beats == 0) return t / FADE
        if (t >= length) return beats + (t - length) / periodB
        val slope = (periodB - periodA) / beats
        return if (abs(slope) < 1e-9) t / periodA else (-periodA + sqrt(periodA * periodA + 2 * slope * t)) / slope
    }

    companion object {
        /** Sade geçişin süresi. */
        const val FADE = 5.0

        /** 112 gerçek parçada bağımsız bir yöntemle uyum bunun altında belirgin düşüyor; altında sade geçiş yapılır. */
        private const val TRUST = 1.3

        /** Bundan çok hız farkı kulağa batar. */
        private const val MOST_STRETCH = 0.08

        /** Şarkıların kesilebilecek en uzun sessiz başı ve sonu. */
        private const val MOST_CUT = 15.0

        /** Karıştırılamıyorsa null: şarkılar kısa ya da sonları uygun değil. */
        fun of(a: SongShape, b: SongShape): MixPlan? {
            if (a.end - a.start < 40 || b.end - b.start < 40) return null
            return beats(a, b) ?: fade(a, b)
        }

        /** Gidenin bittiği yer: dolu bölümden sonra karışımın yarısı kadar daha sürer. */
        private fun last(a: SongShape, length: Double) = minOf(a.end, maxOf(a.bodyEnd + length / 2, a.end - MOST_CUT))

        /** Gelen, dolu bölümü karışımın sonuna doğru başlayacak yerden girer. */
        private fun entry(b: SongShape, length: Double) = (b.bodyStart - length * 0.75).coerceIn(b.start, b.start + MOST_CUT)

        private fun fade(a: SongShape, b: SongShape) = MixPlan(last(a, FADE) - FADE, entry(b, FADE), 0, 0.0, 0.0)

        private fun beats(a: SongShape, b: SongShape): MixPlan? {
            val tail = a.tail?.takeIf { it.trust >= TRUST } ?: return null
            val head = b.head?.takeIf { it.trust >= TRUST } ?: return null
            // 75 ile 150 aynı nabızdır: gelen iki kat hızlı ya da yavaş sayılabilir.
            val period = listOf(head.period, head.period * 2, head.period / 2).minBy { abs(it / tail.period - 1) }
            if (abs(period / tail.period - 1) > MOST_STRETCH) return null
            // Tonlar çatışıyorsa üst üste kaldıkları süre kısalır.
            var count = if (fits(a.key, b.key)) 16 else 8
            val mean = (tail.period + period) / 2
            if (count * mean > 13) count /= 2
            if (count * mean < 3.5) count *= 2
            val length = count * mean
            val barA = 4 * tail.period
            val from = tail.first + floor((last(a, length) - length - tail.first) / barA) * barA
            if (from < a.start + 20) return null
            val barB = 4 * period
            // Ölçü başının hemen öncesine düşen giriş bir ölçü beklemesin.
            val cue = head.first + ceil((entry(b, length) - 0.1 - head.first) / barB) * barB
            if (cue < 0 || cue + count * period > b.end - 20) return null
            return MixPlan(from, cue, count, tail.period, period)
        }

        /** Aynı ton, göreli minör ya da beşli çemberinde komşu. */
        internal fun fits(a: Int?, b: Int?): Boolean {
            if (a == null || b == null) return true
            // Minör, göreli majörüyle aynı yerdedir; çemberde her adım yedi yarım ses.
            fun place(key: Int) = ((if (key >= 12) key - 12 + 3 else key) * 7).mod(12)
            val apart = (place(a) - place(b)).mod(12)
            return minOf(apart, 12 - apart) <= 1
        }
    }
}
