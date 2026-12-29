package com.eren.muzik.mix

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sqrt

/** İki kanallı ses, -1 ile 1 arası. */
internal class Sound(val left: FloatArray, val right: FloatArray) {
    constructor(size: Int) : this(FloatArray(size), FloatArray(size))

    val size get() = left.size
    fun channel(c: Int) = if (c == 0) left else right

    /** Yerinde ters çevirir; telefonda ikinci bir kopya tutulmasın. */
    fun flip() {
        left.reverse()
        right.reverse()
    }
}

/**
 * Şarkının iki katı: [hits] davul ve vuruşlar (tayfta dik çizgiler), [tune] ezgi, bas ve ses (yatay çizgiler). İkisinin
 * toplamı şarkının kendisidir. Tam bir ayrıştırma değildir; vurmalıyla ezgiyi ayrı ayrı işlemeye ve sırayla sokmaya yeter.
 */
internal class Layers(val tune: Sound, val hits: Sound) {
    fun flip() {
        tune.flip()
        hits.flip()
    }

    companion object {
        private const val SIZE = 2_048
        private const val HOP = 512

        /** Ortanca süzgecinin yarı boyu: toplam 17 kare (180 ms) ve 17 dilim (400 Hz). */
        private const val REACH = 8

        /** Dört kat üst üste binen Hann pencereleri toplanınca iki eder. */
        private const val GAIN = 0.5

        fun of(sound: Sound): Layers {
            val frames = sound.size / HOP + 5
            val half = SIZE / 2 + 1
            val window = DoubleArray(SIZE) { sqrt(0.5 - 0.5 * cos(2 * PI * it / SIZE)) }
            val fft = Fft(SIZE)
            // Yalnız süzgecin baktığı kareler bellekte durur; bütün şarkı parçasının tayfı telefona ağır gelir.
            val ring = 2 * REACH + 1
            val re = Array(ring) { FloatArray(SIZE) }
            val im = Array(ring) { FloatArray(SIZE) }
            val size = Array(ring) { FloatArray(half) }
            val a = DoubleArray(SIZE)
            val b = DoubleArray(SIZE)
            fun from(f: Int) = f * HOP - SIZE / 2 - HOP
            fun load(f: Int) {
                val slot = f % ring
                for (i in 0 until SIZE) {
                    val at = from(f) + i
                    val inside = at >= 0 && at < sound.size
                    a[i] = if (inside) sound.left[at] * window[i] else 0.0
                    b[i] = if (inside) sound.right[at] * window[i] else 0.0
                }
                // İki gerçek kanal tek dönüşümde: sol gerçek, sağ sanal kısım.
                fft.run(a, b)
                for (i in 0 until SIZE) {
                    re[slot][i] = a[i].toFloat()
                    im[slot][i] = b[i].toFloat()
                }
                for (k in 0 until half) {
                    val m = (SIZE - k) % SIZE
                    size[slot][k] = sqrt(a[k] * a[k] + b[k] * b[k] + a[m] * a[m] + b[m] * b[m]).toFloat()
                }
            }
            val hits = Sound(sound.size)
            val median = Median(REACH)
            val near = FloatArray(ring)
            val mask = DoubleArray(half)
            for (f in 0 until minOf(REACH, frames)) load(f)
            for (f in 0 until frames) {
                if (f + REACH < frames) load(f + REACH)
                val slot = f % ring
                val span = maxOf(0, f - REACH)..minOf(frames - 1, f + REACH)
                median.slide(half, { size[slot][it] }) { k, middle ->
                    // Aynı dilimin komşu karelerdeki ortancası: sürüyorsa ezgidir.
                    var count = 0
                    for (g in span) {
                        val x = size[g % ring][k]
                        var i = count++
                        while (i > 0 && near[i - 1] > x) {
                            near[i] = near[i - 1]
                            i--
                        }
                        near[i] = x
                    }
                    val h = near[count / 2].toDouble()
                    val p = middle.toDouble()
                    mask[k] = p * p / (h * h + p * p + 1e-12)
                }
                for (i in 0 until SIZE) {
                    val m = mask[if (i < half) i else SIZE - i]
                    a[i] = re[slot][i] * m
                    b[i] = -im[slot][i] * m
                }
                // Ters dönüşüm: eşleniğin dönüşümünün eşleniği.
                fft.run(a, b)
                for (i in 0 until SIZE) {
                    val at = from(f) + i
                    if (at < 0 || at >= sound.size) continue
                    hits.left[at] += (a[i] / SIZE * window[i] * GAIN).toFloat()
                    hits.right[at] -= (b[i] / SIZE * window[i] * GAIN).toFloat()
                }
            }
            return Layers(Sound(FloatArray(sound.size) { sound.left[it] - hits.left[it] }, FloatArray(sound.size) { sound.right[it] - hits.right[it] }), hits)
        }
    }
}

/** Kayan ortanca: pencere ([reach] önce, [reach] sonra) sıralı tutulur, her adımda biri çıkar biri girer. */
internal class Median(val reach: Int) {
    val sorted = FloatArray(2 * reach + 2)
    var count = 0

    /** İç içe yazılır (inline): yoksa her sayı bir nesneye sarılır, bir geçiş için bir gigabayta yakın çöp çıkardı. */
    inline fun slide(size: Int, value: (Int) -> Float, out: (Int, Float) -> Unit) {
        count = 0
        for (i in 0 until minOf(reach, size)) add(value(i))
        for (i in 0 until size) {
            if (i + reach < size) add(value(i + reach))
            if (i - reach - 1 >= 0) drop(value(i - reach - 1))
            out(i, sorted[count / 2])
        }
    }

    fun add(x: Float) {
        var i = count++
        while (i > 0 && sorted[i - 1] > x) {
            sorted[i] = sorted[i - 1]
            i--
        }
        sorted[i] = x
    }

    fun drop(x: Float) {
        var i = 0
        while (i < count - 1 && sorted[i] != x) i++
        count--
        while (i < count) {
            sorted[i] = sorted[i + 1]
            i++
        }
    }
}
