package com.eren.muzik.dj

import kotlin.math.abs
import kotlin.math.exp

/**
 * Kurulan set: DJ'in gidişi baştan bellidir. [minutes] null ise sonu yoktur. [curve] setin başından sonuna aranan
 * hareketlilik, 0 (en sakin) ile 1 (en hareketli) arası eşit aralıklı noktalar.
 */
data class DjSet(val kind: Kind, val minutes: Int? = null, val curve: List<Float> = emptyList(), /** Varılacak şarkı. */ val goal: Long? = null, /** Koşuda dakikadaki adım. */ val pace: Int? = null) {
    enum class Kind { CURVE, TIMED, JOURNEY, SLEEP, RUN, HOOKS }

    /** [part] setin neresi, 0-1; oradaki hareketlilik [DjFeel.energy] ölçüsünde. Çizgi yoksa null. */
    fun energy(part: Double): Double? {
        if (curve.isEmpty()) return null
        val at = part.coerceIn(0.0, 1.0) * (curve.size - 1)
        val i = at.toInt().coerceAtMost(curve.size - 1)
        val next = curve[(i + 1).coerceAtMost(curve.size - 1)]
        return ((curve[i] + (next - curve[i]) * (at - i)) * 2 - 1) * TOP
    }

    companion object {
        /** Çizginin ucundaki hareketlilik; kitaplığın en hareketli onda biri bu dolaydadır. */
        const val TOP = 1.3
        const val POINTS = 9

        /** Nakarat setinde bir şarkının duyulduğu süre; geçişler üst üste biner. */
        const val HOOK_MS = 48_000L

        /** Uykuya: baştan sakin, sonda en sakin. */
        fun sleep(minutes: Int) = DjSet(Kind.SLEEP, minutes, List(POINTS) { 0.42f * (1 - it / (POINTS - 1f)) })

        /** Koşu adımına şarkının hızı ne kadar uyuyor, 0-1. İki adımda bir vuruş da uyar. */
        fun stride(bpm: Double?, pace: Int): Double {
            if (bpm == null || pace <= 0) return 0.0
            val off = listOf(1.0, 2.0, 0.5).minOf { abs(bpm * it / pace - 1) }
            return exp(-(off / 0.035).let { it * it })
        }
    }
}

/** Yolun bir durağı: aranan hareketlilik ve varılacak yere ne kadar yaklaşılmış olmalı, 0-1. [close] bu şarkı setin kapanışı. */
class DjStop(val energy: Double? = null, val closer: Double = 0.0, val close: Boolean = false)
