package com.eren.muzik.mix

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Hızı değiştirir, tonu değiştirmez. Ezgi evre korunarak ("phase vocoder", tepelere kilitli), davul kısa parçalarla
 * işlenir: ilki notaları pürüzsüz, ikincisi vuruşları keskin tutar. Hız bire eşitken çıkan ses girenin tıpatıp aynısıdır;
 * karışımın başı ve sonu bu sayede canlı şarkıya dikişsiz bağlanır.
 */
internal object Stretch {
    private const val SIZE = 4_096
    private const val HOP = 1_024
    private const val SHORT = 512
    private const val ATTACK_HOP = 256

    /** Yüksekliğin bir anda kaç kat (doğal logaritma) artması vuruş sayılır. */
    private const val RISE = 1.1

    /** Bu dilimin altındaki (150 Hz) bas, vuruşta da kendi evresinde sürer. */
    private const val SOFT = 12
    private val hann = DoubleArray(SIZE) { 0.5 - 0.5 * cos(2 * PI * it / SIZE) }

    /** [size] karelik ses üretir; [place] çıkan karenin [layers] içindeki yeri. Kendi hızında başlayan şarkı için. */
    fun run(layers: Layers, size: Int, place: (Int) -> Double) = Layers(tune(layers.tune, size, place), hits(layers.hits, size, place))

    /** Sonu kendi hızında biten şarkı: işlem sondan başa yürür ki evre sonda tutsun. */
    fun runBack(layers: Layers, size: Int, place: (Int) -> Double): Layers {
        val whole = layers.tune.size
        layers.flip()
        val back = run(layers, size) { whole - 1 - place(size - 1 - it) }
        layers.flip()
        return back.also { it.flip() }
    }

    private fun tune(sound: Sound, size: Int, place: (Int) -> Double): Sound {
        val out = Sound(size)
        val half = SIZE / 2
        val fft = Fft(SIZE)
        val re = DoubleArray(SIZE)
        val im = DoubleArray(SIZE)
        val beforeRe = DoubleArray(SIZE)
        val beforeIm = DoubleArray(SIZE)
        val level = DoubleArray(half + 1)
        val said = DoubleArray(half + 1)
        val turn = DoubleArray(half + 1)
        val peak = IntArray(half + 1)
        val attacks = attacks(sound)
        var first = true
        // Dört kat binen Hann karesi bir buçuk eder.
        val gain = 1 / 1.5 / SIZE

        fun load(middle: Int, a: DoubleArray, b: DoubleArray) {
            for (i in 0 until SIZE) {
                val k = middle - half + i
                val inside = k >= 0 && k < sound.size
                a[i] = if (inside) sound.left[k] * hann[i] else 0.0
                b[i] = if (inside) sound.right[k] * hann[i] else 0.0
            }
            fft.run(a, b)
        }

        /** Orta kanalın (sol + sağ) evresi: iki gerçek kanal tek dönüşümdeydi, çift ve tek yanından ayrılır. */
        fun phase(a: DoubleArray, b: DoubleArray, k: Int): Double {
            val m = (SIZE - k) % SIZE
            return atan2(b[k] - b[m] - a[k] + a[m], a[k] + a[m] + b[k] + b[m])
        }

        var middle = -HOP
        while (middle < size + half) {
            val at = place(middle).roundToInt()
            load(at, re, im)
            if (!first) {
                load(at - HOP, beforeRe, beforeIm)
                for (k in 0..half) {
                    val m = (SIZE - k) % SIZE
                    level[k] = re[k] * re[k] + im[k] * im[k] + re[m] * re[m] + im[m] * im[m]
                }
                peaks(level, peak)
                // Vuruşun tam ortasına gelen karede evre şarkının kendisine döner: vuruş yayılmaz, olduğu gibi çıkar.
                val struck = attacks[((at + HOP / 4) / ATTACK_HOP).coerceIn(0, attacks.lastIndex)]
                if (struck) said.indices.forEach { k -> if (k > SOFT) said[k] = phase(beforeRe, beforeIm, k) }
                for (k in 0..half) if (peak[k] == k) turn[k] = said[k] - phase(beforeRe, beforeIm, k)
                // Tepenin eteğindeki dilimler onunla birlikte döner; ses "kovadan gelir" gibi olmaz.
                for (k in 0..half) if (peak[k] != k) turn[k] = turn[peak[k]]
            }
            first = false
            for (k in 0..half) said[k] = phase(re, im, k) + turn[k]
            // Aynı dönüş iki kanala da uygulanır: sesin sağı solu yerinde kalır.
            for (k in 0..half) {
                val m = (SIZE - k) % SIZE
                val lx = (re[k] + re[m]) / 2
                val ly = (im[k] - im[m]) / 2
                val rx = (im[k] + im[m]) / 2
                val ry = (re[m] - re[k]) / 2
                val c = cos(turn[k])
                val s = sin(turn[k])
                val ax = lx * c - ly * s
                val ay = lx * s + ly * c
                val bx = rx * c - ry * s
                val by = rx * s + ry * c
                re[k] = ax - by
                im[k] = ay + bx
                if (m != k) {
                    re[m] = ax + by
                    im[m] = -ay + bx
                }
            }
            for (i in 0 until SIZE) im[i] = -im[i]
            fft.run(re, im)
            for (i in 0 until SIZE) {
                val k = middle - half + i
                if (k < 0 || k >= size) continue
                out.left[k] += (re[i] * gain * hann[i]).toFloat()
                out.right[k] -= (im[i] * gain * hann[i]).toFloat()
            }
            middle += HOP
        }
        return out
    }

    /** Seste ani yükselişlerin olduğu yerler; [ATTACK_HOP] karelik adımlarla. */
    private fun attacks(sound: Sound): BooleanArray {
        val steps = sound.size / ATTACK_HOP + 1
        val loud = DoubleArray(steps)
        var beforeL = 0.0
        var beforeR = 0.0
        for (n in 0 until sound.size) {
            // Fark almak pesleri kısar: vuruşu asıl belli eden tizlerdir.
            val l = sound.left[n] - 0.9 * beforeL
            val r = sound.right[n] - 0.9 * beforeR
            beforeL = sound.left[n].toDouble()
            beforeR = sound.right[n].toDouble()
            loud[n / ATTACK_HOP] += l * l + r * r
        }
        val rise = DoubleArray(steps) { i -> kotlin.math.ln((loud[i] + 1e-6) / ((1..4).sumOf { loud.getOrElse(i - it) { 0.0 } } / 4 + 1e-6)) }
        val struck = BooleanArray(steps) { i -> rise[i] > RISE && (-3..3).all { rise.getOrElse(i + it) { 0.0 } <= rise[i] } }
        // Vuruşa bir kare payı kalana dek geçen bütün kareler ona denk düşer.
        return BooleanArray(steps) { i -> (-1..HOP / ATTACK_HOP - 2).any { struck.getOrElse(i + it) { false } } }
    }

    /** Her dilimin bağlı olduğu tepe. */
    private fun peaks(level: DoubleArray, peak: IntArray) {
        var last = -1
        for (k in level.indices) {
            var top = true
            for (d in 1..2) if (k - d >= 0 && level[k - d] > level[k] || k + d < level.size && level[k + d] >= level[k]) top = false
            if (!top) continue
            if (last < 0) for (i in 0..k) peak[i] = k else {
                // İki tepe arasındaki en alçak yer sınırdır.
                var valley = last
                for (i in last..k) if (level[i] < level[valley]) valley = i
                for (i in last..valley) peak[i] = last
                for (i in valley + 1..k) peak[i] = k
            }
            last = k
        }
        for (i in maxOf(last, 0) until level.size) peak[i] = maxOf(last, 0)
    }

    private fun hits(sound: Sound, size: Int, place: (Int) -> Double): Sound {
        val out = Sound(size)
        var middle = 0
        while (middle < size + SHORT) {
            val at = place(middle).roundToInt()
            for (i in -SHORT / 2 until SHORT / 2) {
                val k = middle + i
                val from = at + i
                if (k < 0 || k >= size || from < 0 || from >= sound.size) continue
                val w = 0.5 + 0.5 * cos(2 * PI * i / SHORT)
                out.left[k] += (sound.left[from] * w).toFloat()
                out.right[k] += (sound.right[from] * w).toFloat()
            }
            middle += SHORT / 2
        }
        return out
    }
}
