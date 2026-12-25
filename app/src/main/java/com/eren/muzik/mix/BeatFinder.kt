package com.eren.muzik.mix

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.log2
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Şarkının bir bölümündeki vuruşlar ve ölçü başı. Dört adım: ses yükselişlerinin kendini tekrar ettiği tempo bulunur;
 * yeri, kısa bir pencerede yeniden aranır; vuruşlar o pencereden iki yana tek tek izlenir; "bir"in hangisi olduğuna
 * davul, bas notası, akor ve tını değişimine bakan ağırlıklarla karar verilir. Ağırlıklar elle işaretlenmiş 500
 * parçada (GTZAN-Rhythm) bulundu; ayrı tutulan parçalarda ölçüldü.
 *
 * [bands] kare başına [wide] bant yüksekliği (saniyede 100 kare). [notes] bütün şarkının ses adları: kare başına 12
 * ezgi, 12 bas; saniyede 10. [start] bölümün şarkıdaki ilk karesi.
 */
internal class BeatFinder(private val bands: FloatArray, private val wide: Int, private val notes: FloatArray, private val noted: Int, private val start: Int) {
    private val n = bands.size / wide

    private fun rise(from: Int, to: Int) = FloatArray(n) { i ->
        var sum = 0f
        for (b in from until minOf(to, wide)) sum += (bands[i * wide + b] - if (i == 0) 0f else bands[(i - 1) * wide + b]).coerceAtLeast(0f)
        sum
    }

    /** [a] ve [z]: yerin arandığı pencere. Süreler bölümün başından, kare. Bulunamazsa null. */
    fun find(a: Int, z: Int): BeatGrid? {
        if (n < 1_500 || z - a < 800) return null
        val env = prepare(rise(0, wide))
        val spread = deviation(env)
        if (spread < 1e-6) return null
        val acf = DoubleArray(MOST * 4 + 4)
        for (lag in 0 until acf.size) {
            var sum = 0.0
            for (i in lag until n) sum += env[i].toDouble() * env[i - lag]
            acf[lag] = sum / (n - lag)
        }
        val rough = tempo(env, acf) ?: return null
        val (phase, period) = settle(env, rough, a, z)
        val trust = trust(env, acf, spread, phase, period, a, z)
        val beats = track(env, phase, period, a)
        val (shift, sure) = bar(beats, period)
        // Ölçü başı pencerenin içindeki vuruşlardan biri olarak söylenir.
        val at = beats.indices.filter { it % 4 == shift }.minByOrNull { abs(beats[it] - a) } ?: return null
        val near = phase + ((beats[at] - phase) / period).roundToInt() * period
        val first = (start + near) / FPS
        return BeatGrid(if (first < 0) first + 4 * period / FPS else first, period / FPS, trust, sure)
    }

    private fun wish(period: Double) = exp(-0.5 * (log2(period / 50) / 0.8).let { it * it })

    private fun tempo(env: FloatArray, acf: DoubleArray): Double? {
        fun comb(lag: Int) = (acf[lag] + 0.6 * acf[2 * lag] + 0.4 * maxOf(acf[4 * lag - 1], acf[4 * lag], acf[4 * lag + 1])) * wish(lag.toDouble())
        val peaks = (LEAST + 1 until MOST).filter { comb(it) >= comb(it - 1) && comb(it) >= comb(it + 1) }.sortedByDescending(::comb).take(4)
        var best: Double? = null
        var bestScore = 0.0
        for (lag in peaks) {
            var period = lag - 1.2
            val step = 0.5 / (n / lag)
            while (period <= lag + 1.2) {
                var phase = 0.0
                while (phase < period) {
                    val score = sample(env, phase, period, 0, n) * wish(period)
                    if (score > bestScore) {
                        bestScore = score
                        best = period
                    }
                    phase += 1.0
                }
                period += step
            }
        }
        return best
    }

    /** Kaba aralığın yüzde üç çevresinde, yalnız pencerenin içinde. */
    private fun settle(env: FloatArray, rough: Double, a: Int, z: Int): Pair<Double, Double> {
        var best = a.toDouble() to rough
        var bestScore = -9.0
        for (i in -12..12) {
            val period = rough * (1 + i * 0.0025)
            var phase = a.toDouble()
            while (phase < a + period) {
                val score = sample(env, phase, period, a, z)
                if (score > bestScore) {
                    bestScore = score
                    best = phase to period
                }
                phase += 1.0
            }
        }
        // Yer ve aralık onda bir kareye dek inceltilir; ikisi birlikte, çünkü biri ötekini kaydırır.
        val (phase, period) = best
        for (i in -4..4) for (j in -10..10) {
            val fine = period * (1 + i * 0.0005)
            val at = phase + j / 10.0
            val score = sample(env, at, fine, a, z)
            if (score > bestScore) {
                bestScore = score
                best = at to fine
            }
        }
        return best
    }

    private fun trust(env: FloatArray, acf: DoubleArray, spread: Double, phase: Double, period: Double, a: Int, z: Int): Double {
        fun part(track: FloatArray, shift: Double) = sample(track, phase + shift * period, period, a, z) / (deviation(track) + 1e-6)
        val low = prepare(rise(0, 3))
        val high = prepare(rise(10, wide))
        val middle = (a + z) / 2
        fun drift(from: Int, to: Int) = (-16..16).map { it / 2.0 }.maxBy { sample(env, phase + it, period, from, to) }
        val apart = abs(drift(a, middle) - drift(middle, z)).coerceAtMost(8.0) / 8
        var hits = 0
        var count = 0
        var t = phase + kotlin.math.ceil((a - phase) / period) * period
        while (t < z - 4) {
            val i = t.toInt()
            if ((maxOf(0, i - 3)..minOf(n - 1, i + 3)).maxOf { env[it] } / spread > 0.8) hits++
            count++
            t += period
        }
        fun repeat(lag: Double, around: Int) = lag.roundToInt().let { l -> (l - around..l + around).maxOf { acf[it.coerceIn(0, acf.lastIndex)] } } / acf[0]
        val seen = doubleArrayOf(
            sample(env, phase, period, a, z) / spread, sample(env, phase + period / 2, period, a, z) / spread, part(low, 0.0), part(low, 0.5), part(high, 0.0), apart, hits / count.coerceAtLeast(1).toDouble(),
            repeat(period, 1), repeat(4 * period, 2), maxOf(sample(env, phase + period / 3, period, a, z), sample(env, phase + 2 * period / 3, period, a, z)) / spread, log2(period / 50), abs(log2(period / 50)),
        )
        return 1 / (1 + exp(-(seen.indices.sumOf { seen[it] * SURE[it] } + SURE.last())))
    }

    /** Vuruşların yeri tek tek: pencereden iki yana, her adımda en yakın yükselişe hafifçe uyarak. */
    private fun track(env: FloatArray, phase: Double, period: Double, a: Int): DoubleArray {
        val middle = phase + floor((a + 800 - phase) / period) * period
        fun walk(way: Int): List<Double> {
            val out = ArrayList<Double>()
            var t = middle
            var step = period
            while (true) {
                val guess = t + way * step
                if (guess < 2 || guess > n - 3) return out
                val reach = maxOf(2.0, period * 0.09).toInt()
                var best = 0.0
                var shift = 0
                for (x in -reach..reach) {
                    val i = (guess + x).toInt().coerceIn(0, n - 2)
                    val part = guess + x - i
                    val value = (env[i] * (1 - part) + env[i + 1] * part) * exp(-0.5 * (x / (reach * 0.6)).let { it * it })
                    if (value > best) {
                        best = value
                        shift = x
                    }
                }
                t = guess + 0.35 * shift
                step = (step + way * 0.05 * shift).coerceIn(period * 0.94, period * 1.06)
                out += t
            }
        }
        return (walk(-1).reversed() + middle + walk(1)).toDoubleArray()
    }

    /** Kaçıncı vuruş "bir" (0-3) ve ihtimali. */
    private fun bar(beats: DoubleArray, period: Double): Pair<Int, Double> {
        val count = beats.size
        val rows = ArrayList<DoubleArray>()
        for ((from, to) in GROUPS) {
            val raw = rise(from, to)
            fun soft(i: Int) = raw.getOrElse(i) { 0f } + 0.5f * (raw.getOrElse(i - 1) { 0f } + raw.getOrElse(i + 1) { 0f }) + 0.25f * (raw.getOrElse(i - 2) { 0f } + raw.getOrElse(i + 2) { 0f })
            rows += DoubleArray(count) { k -> (maxOf(0, beats[k].toInt() - 3)..minOf(n - 1, beats[k].toInt() + 4)).maxOf(::soft).toDouble() }
        }
        fun height(at: Int, from: Int, to: Int): Double {
            var sum = 0.0
            for (b in from until to) sum += bands[at * wide + b]
            return sum / (to - from)
        }
        fun level(t0: Int, t1: Int, from: Int, to: Int) = (t0.coerceIn(0, n - 1)..t1.coerceIn(t0.coerceIn(0, n - 1), n - 1)).let { span -> span.sumOf { height(it, from, to) } / (span.last - span.first + 1) }
        rows += DoubleArray(count) { k -> level(beats[k].toInt(), beats[k].toInt() + 30, 0, 3) }
        rows += DoubleArray(count) { k -> level(beats[k].toInt(), beats[k].toInt() + 30, 3, wide) }
        fun change(from: Int, w: Int) = DoubleArray(count) { k ->
            val t = beats[k]
            1 - dot(notesOf(t - w * period, t - 0.05 * period, from), notesOf(t + 0.08 * period, t + w * period, from))
        }
        for (from in intArrayOf(0, 12)) for (w in intArrayOf(1, 2)) rows += change(from, w)
        for (from in intArrayOf(0, 12)) rows += change(from, 4)
        for (w in intArrayOf(1, 2)) rows += DoubleArray(count) { k -> 1 - dot(tint(beats[k] - w * period, beats[k] - 2), tint(beats[k] + 2, beats[k] + w * period)) }
        rows += DoubleArray(count) { k -> level(beats[k].toInt(), (beats[k] + period * 0.9).toInt(), 0, 3) - level((beats[k] - period * 0.5).toInt(), beats[k].toInt(), 0, 3) }
        // Her özellik kendi ortalamasına göre; sonra dört sıranın her birinde toplanır.
        val means = Array(4) { DoubleArray(rows.size) }
        rows.forEachIndexed { f, row ->
            val mean = row.average()
            val wideness = sqrt(row.sumOf { (it - mean) * (it - mean) } / count) + 1e-6
            for (j in 0 until 4) {
                var sum = 0.0
                var many = 0
                for (k in j until count step 4) {
                    sum += ((row[k] - mean) / wideness).coerceIn(-2.5, 2.5)
                    many++
                }
                means[j][f] = sum / many.coerceAtLeast(1)
            }
        }
        val scores = DoubleArray(4) { j -> (0 until 3).sumOf { ahead -> BAR[ahead].indices.sumOf { f -> BAR[ahead][f] * means[(j + ahead) % 4][f] } } }
        val best = scores.indices.maxBy { scores[it] }
        return best to 1 / scores.sumOf { exp(it - scores[best]) }
    }

    /** [t0]-[t1] arasındaki seslerin ortalaması, uzunluğu bir. Süreler bölümün başından, kare. */
    private fun notesOf(t0: Double, t1: Double, from: Int): DoubleArray {
        val i0 = (((start + t0) / FPS - NOTE_LAG) * 10 + 0.5).toInt().coerceIn(0, maxOf(0, noted - 1))
        val i1 = (((start + t1) / FPS - NOTE_LAG) * 10 + 0.5).toInt().coerceIn(i0 + 1, maxOf(i0 + 1, noted))
        return unit(DoubleArray(12) { note -> (i0 until minOf(i1, noted)).sumOf { sqrt(notes[it * 24 + from + note].toDouble()) } })
    }

    private fun tint(t0: Double, t1: Double): DoubleArray {
        val i0 = t0.toInt().coerceIn(0, n - 2)
        val i1 = (t1.coerceIn(1.0, n.toDouble()).toInt() + 1).coerceIn(i0 + 1, n)
        return unit(DoubleArray(wide) { b -> (i0 until i1).sumOf { bands[it * wide + b].toDouble() } })
    }

    private fun unit(x: DoubleArray): DoubleArray {
        val mean = x.average()
        for (i in x.indices) x[i] -= mean
        val size = sqrt(x.sumOf { it * it }) + 1e-6
        for (i in x.indices) x[i] /= size
        return x
    }

    private fun dot(a: DoubleArray, b: DoubleArray) = a.indices.sumOf { a[it] * b[it] }

    companion object {
        private const val FPS = 100.0
        private const val LEAST = 33
        private const val MOST = 86

        /** Ses adları penceresinin ortası başından bu kadar sonra, saniye. */
        private const val NOTE_LAG = 0.17

        /** Bas davul, trampetin gövdesi, orta, trampetin hışırtısı, zil. */
        private val GROUPS = listOf(0 to 3, 4 to 7, 7 to 11, 11 to 15, 15 to 16)
        private val SURE = doubleArrayOf(0.081, -0.454, 0.227, 0.02, 0.708, 0.195, 5.684, -1.912, 5.664, -1.011, -0.085, -0.482, -5.848)
        private val BAR = arrayOf(
            doubleArrayOf(0.684, -0.335, -0.46, -0.436, -0.298, 0.702, 0.249, 0.407, 0.717, 0.482, 0.326, 0.356, 0.094, 0.477, 0.506, -0.029),
            doubleArrayOf(-0.153, -0.103, -0.202, -0.094, 0.176, -0.29, 0.381, -0.804, -0.359, -0.321, -0.374, -0.02, -0.113, 0.149, -0.194, 0.381),
            doubleArrayOf(0.21, -0.283, -0.215, -0.309, -0.386, 0.1, -0.408, 0.078, -0.449, 0.181, -0.211, -0.418, 0.091, -0.162, -0.351, 0.313),
        )

        private fun deviation(track: FloatArray) = sqrt(track.sumOf { (it * it).toDouble() } / track.size)

        /** Çevresinin ortalamasından yüksek kısmı kalır, sonra hafifçe yumuşatılır ki on milisaniyelik kaymalar bağışlansın. */
        private fun prepare(raw: FloatArray): FloatArray {
            val n = raw.size
            val sums = DoubleArray(n + 1)
            for (i in 0 until n) sums[i + 1] = sums[i] + raw[i]
            val sharp = FloatArray(n) { i ->
                val from = maxOf(0, i - 40)
                val to = minOf(n, i + 40)
                (raw[i] - (sums[to] - sums[from]) / (to - from)).coerceAtLeast(0.0).toFloat()
            }
            val soft = FloatArray(n) { i -> 0.4f * sharp[i] + 0.24f * (sharp.getOrElse(i - 1) { 0f } + sharp.getOrElse(i + 1) { 0f }) + 0.06f * (sharp.getOrElse(i - 2) { 0f } + sharp.getOrElse(i + 2) { 0f }) }
            // Tek tük çok güçlü vuruşlar ızgarayı kendine çekmesin.
            val limit = 4 * sqrt(soft.sumOf { (it * it).toDouble() } / n).toFloat()
            val mean = soft.sumOf { minOf(it, limit).toDouble() }.toFloat() / n
            return FloatArray(n) { minOf(soft[it], limit) - mean }
        }

        private fun sample(env: FloatArray, phase: Double, period: Double, from: Int, to: Int): Double {
            var sum = 0.0
            var count = 0
            var t = phase
            if (t < from) t += kotlin.math.ceil((from - t) / period) * period
            while (t < to - 1) {
                val i = t.toInt()
                if (i >= 0 && i < env.size - 1) {
                    val part = t - i
                    sum += env[i] * (1 - part) + env[i + 1] * part
                    count++
                }
                t += period
            }
            return if (count == 0) 0.0 else sum / count
        }
    }
}
