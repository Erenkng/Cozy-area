package com.eren.muzik.mix

import kotlin.math.PI
import kotlin.math.cos

/**
 * Salon yankısı (reverb): sekiz sönen tarak ve dört yayıcı süzgeç, Schroeder ile Moorer'ın düzeni. İki kanalın boyları
 * biraz farklıdır, ses bu yüzden geniş duyulur. Çıktının yüksekliği girenle aşağı yukarı aynıdır.
 */
internal class Room {
    private class Comb(size: Int) {
        private val line = DoubleArray(size)
        private var at = 0
        private var dull = 0.0
        fun run(x: Double): Double {
            val back = line[at]
            // Gerçek odada tizler önce söner.
            dull = back * (1 - DAMP) + dull * DAMP
            line[at] = x + dull * HOLD
            at = (at + 1) % line.size
            return back
        }
    }

    private class Spread(size: Int) {
        private val line = DoubleArray(size)
        private var at = 0
        fun run(x: Double): Double {
            val back = line[at]
            line[at] = x + back * 0.5
            at = (at + 1) % line.size
            return back - x
        }
    }

    private val combs = List(2) { c -> COMBS.map { Comb(it + c * WIDE) } }
    private val spreads = List(2) { c -> SPREADS.map { Spread(it + c * WIDE) } }

    fun run(channel: Int, x: Double): Double {
        var sum = 0.0
        for (comb in combs[channel]) sum += comb.run(x * LEVEL)
        for (spread in spreads[channel]) sum = spread.run(sum)
        return sum
    }

    private companion object {
        /** Boylar birbirinin katı değil; yoksa yankı tek bir nota gibi çınlar. */
        val COMBS = intArrayOf(1215, 1293, 1390, 1476, 1548, 1623, 1695, 1760)
        val SPREADS = intArrayOf(605, 480, 371, 245)
        const val WIDE = 25
        const val HOLD = 0.88
        const val DAMP = 0.25
        const val LEVEL = 0.16
    }
}

/** Jet sesi (flanger): sesin birkaç milisaniye gecikmiş eşi üstüne biner, gecikme yavaşça gidip gelir. */
internal class Swirl {
    private val line = DoubleArray(2 * SIZE)

    /** [turn] gidiş gelişin neresinde (0-1), [depth] efektin payı. Payı sıfırken ses olduğu gibi çıkar. */
    fun run(channel: Int, n: Int, x: Double, turn: Double, depth: Double): Double {
        val delay = 14 + 230 * (0.5 - 0.5 * cos(2 * PI * turn))
        val whole = delay.toInt()
        val part = delay - whole
        fun back(d: Int) = line[2 * ((n - d).mod(SIZE)) + channel]
        val old = back(whole) * (1 - part) + back(whole + 1) * part
        line[2 * n.mod(SIZE) + channel] = x + old * 0.55 * depth
        return (x + old * 0.9 * depth) / (1 + 0.45 * depth)
    }

    private companion object {
        const val SIZE = 512
    }
}
