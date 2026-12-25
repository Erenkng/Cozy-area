package com.eren.muzik.mix

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.log2
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Eşit aralıklı vuruşlar. Süreler saniye; [first] dörtlük ölçünün ilk vuruşlarından biri. */
data class BeatGrid(val first: Double, val period: Double, val trust: Double) {
    val bpm get() = 60 / period
}

/** Geçiş için bilinmesi gerekenler. Süreler saniye. [bodyStart]-[bodyEnd] arası şarkının dolu bölümü. */
data class SongShape(
    val start: Double, val end: Double, val bodyStart: Double, val bodyEnd: Double,
    /** Baştaki ve sondaki bir dakikanın vuruşları; bulunamadıysa null. */
    val head: BeatGrid?, val tail: BeatGrid?,
    /** 0-11 majör, 12-23 minör; belirsizse null. */
    val key: Int?,
)

/** İki tarafı da ikinin kuvveti olan hızlı Fourier dönüşümü; tabloları bir kez kurulur. */
internal class Fft(private val n: Int) {
    private val c = DoubleArray(n / 2) { cos(-2 * PI * it / n) }
    private val s = DoubleArray(n / 2) { sin(-2 * PI * it / n) }
    private val swap = IntArray(n).also { for (i in 1 until n) it[i] = it[i shr 1] shr 1 or if (i and 1 == 1) n shr 1 else 0 }

    fun run(re: DoubleArray, im: DoubleArray) {
        for (i in 0 until n) if (i < swap[i]) {
            val j = swap[i]
            re[i] = re[j].also { re[j] = re[i] }
            im[i] = im[j].also { im[j] = im[i] }
        }
        var half = 1
        while (half < n) {
            val step = n / (2 * half)
            var i = 0
            while (i < n) {
                for (k in 0 until half) {
                    val a = i + k
                    val b = a + half
                    val x = re[b] * c[k * step] - im[b] * s[k * step]
                    val y = re[b] * s[k * step] + im[b] * c[k * step]
                    re[b] = re[a] - x
                    im[b] = im[a] - y
                    re[a] += x
                    im[a] += y
                }
                i += 2 * half
            }
            half *= 2
        }
    }
}

/** Şarkı baştan sona akarken saniyede yüz kez tayfına bakar; sonunda [result] biçimi verir. */
class RhythmMeter(private val rate: Int) {
    private val hop = rate / FPS
    private val fft = Fft(SIZE)
    private val window = DoubleArray(SIZE) { 0.5 - 0.5 * cos(2 * PI * it / SIZE) }
    private val ring = DoubleArray(SIZE)
    private var at = 0
    private var waiting = hop
    private val re = DoubleArray(SIZE)
    private val im = DoubleArray(SIZE)

    /** Yarım oktavlık bantların sınırları, dilim olarak. */
    private val edges = generateSequence(40.0) { it * sqrt(2.0) }.takeWhile { it < minOf(16_000.0, rate * 0.48) }.map { (it * SIZE / rate).roundToInt() }.distinct().toList().toIntArray()
    private var before = DoubleArray(edges.size - 1)
    private val flux = Track()
    private val low = Track()
    private val power = Track()

    // Ton için dörtte bir hız ve üçte bir saniyelik pencere: pes seslerde yarım ses ancak böyle ayrılır.
    private val slow = Fft(LONG)
    private val slowRe = DoubleArray(LONG)
    private val slowIm = DoubleArray(LONG)
    private var slowAt = 0
    private var quarter = 0
    private var held = 0.0
    private val chroma = DoubleArray(12)
    private val pitch = IntArray(LONG / 2) { k -> (k * rate / 4.0 / LONG).let { hz -> if (hz in 110.0..1_800.0) ((12 * log2(hz / 440)).roundToInt() + 9).mod(12) else -1 } }

    private class Track {
        var values = FloatArray(16_384)
        var size = 0
        fun add(value: Double) {
            if (size == values.size) values = values.copyOf(size * 2)
            values[size++] = value.toFloat()
        }
        fun cut(from: Int, to: Int) = values.copyOfRange(from.coerceIn(0, size), to.coerceIn(0, size))
    }

    /** Tek kanala indirilmiş örnek, -1 ile 1 arası. */
    fun add(x: Double) {
        held += x
        if (++quarter == 4) {
            slowRe[slowAt] = held * (0.5 - 0.5 * cos(2 * PI * slowAt / LONG))
            held = 0.0
            quarter = 0
            if (++slowAt == LONG) tones()
        }
        ring[at] = x
        at = (at + 1) % SIZE
        if (--waiting > 0) return
        waiting = hop
        frame()
    }

    private fun frame() {
        var sum = 0.0
        for (i in 0 until SIZE) {
            val x = ring[(at + i) % SIZE]
            re[i] = x * window[i]
            im[i] = 0.0
        }
        // Son 10 milisaniyenin gücü: pencerenin tamamı değil, yeni gelen.
        for (i in SIZE - hop until SIZE) ring[(at + i) % SIZE].let { sum += it * it }
        power.add(sum / hop)
        fft.run(re, im)
        var rise = 0.0
        var bass = 0.0
        val now = DoubleArray(edges.size - 1)
        for (band in now.indices) {
            var energy = 0.0
            for (k in edges[band] until maxOf(edges[band + 1], edges[band] + 1)) energy += re[k] * re[k] + im[k] * im[k]
            now[band] = ln(1 + 30 * sqrt(energy) / SIZE * 64)
            val up = (now[band] - before[band]).coerceAtLeast(0.0)
            rise += up
            if (edges[band] * rate / SIZE < 160) bass += up
        }
        before = now
        flux.add(rise)
        low.add(bass)
    }

    private fun tones() {
        slowAt = 0
        slowIm.fill(0.0)
        slow.run(slowRe, slowIm)
        for (k in 1 until LONG / 2) if (pitch[k] >= 0) chroma[pitch[k]] += sqrt(slowRe[k] * slowRe[k] + slowIm[k] * slowIm[k])
    }

    fun result(): SongShape? {
        val seconds = power.size / FPS.toDouble()
        if (seconds < 30) return null
        // Yarım saniyelik ve üç saniyelik ortalama yükseklik.
        val sums = DoubleArray(power.size + 1)
        for (i in 0 until power.size) sums[i + 1] = sums[i] + power.values[i]
        fun db(from: Int, to: Int) = 10 * log10((sums[to.coerceIn(0, power.size)] - sums[from.coerceIn(0, power.size)]) / (to.coerceAtMost(power.size) - from.coerceAtLeast(0)).coerceAtLeast(1) + 1e-12)
        val whole = db(0, power.size)
        val start = (0 until power.size step 5).firstOrNull { db(it, it + 10) > whole - 35 } ?: return null
        val end = (power.size downTo 10 step 5).first { db(it - 10, it) > whole - 35 }
        // İki saniyelik pencere dolu bölümü bulur, kısa pencere onun tam yerini.
        val bodyStart = (start until end step 10).firstOrNull { db(it, it + 200) > whole - 6 }?.let { near -> (near..near + 200 step 5).firstOrNull { db(it, it + 40) > whole - 6 } } ?: start
        val bodyEnd = (end downTo start + 200 step 10).firstOrNull { db(it - 200, it) > whole - 6 }?.let { near -> (near downTo near - 200 step 5).firstOrNull { db(it - 40, it) > whole - 6 } } ?: end
        fun grid(from: Int, to: Int) = grid(flux.cut(from, to), low.cut(from, to))?.let { found ->
            val first = found.first + from / FPS.toDouble()
            // İlk vuruş negatif kalmasın; ölçü başı korunur.
            found.copy(first = if (first < 0) first + 4 * found.period else first)
        }
        return SongShape(
            start / 100.0, end / 100.0, bodyStart / 100.0, bodyEnd / 100.0,
            grid(start, minOf(start + SPAN, end)), grid(maxOf(bodyEnd - SPAN, 0), bodyEnd), key(chroma),
        )
    }

    companion object {
        private const val SIZE = 2_048
        private const val LONG = 4_096
        private const val FPS = 100

        /** Vuruşların arandığı bölüm: 50 saniye. */
        private const val SPAN = 5_000

        /**
         * Sabit tempolu ızgara. Önce ses yükselişlerinin kendini tekrar ettiği aralıklar bulunur, sonra her aday
         * için aralık ve yer ince ince denenir; ızgaraya en çok yükseliş düşen kazanır.
         */
        internal fun grid(flux: FloatArray, low: FloatArray): BeatGrid? {
            val n = flux.size
            if (n < 1_500) return null
            val env = prepare(flux)
            val bass = prepare(low)
            val spread = sqrt(env.sumOf { (it * it).toDouble() } / n)
            if (spread < 1e-6) return null
            val acf = DoubleArray(MOST * 4 + 2)
            for (lag in LEAST until acf.size) for (i in lag until n) acf[lag] += env[i].toDouble() * env[i - lag] / (n - lag)
            fun wish(period: Double) = exp(-0.5 * (log2(period / 50) / 0.8).let { it * it })
            fun comb(lag: Int) = (acf[lag] + 0.6 * acf[2 * lag] + 0.4 * maxOf(acf[4 * lag - 1], acf[4 * lag], acf[4 * lag + 1])) * wish(lag.toDouble())
            val peaks = (LEAST + 1 until MOST).filter { comb(it) >= comb(it - 1) && comb(it) >= comb(it + 1) }.sortedByDescending(::comb).take(4)
            var best: BeatGrid? = null
            var bestScore = 0.0
            for (lag in peaks) {
                var period = lag - 1.2
                val step = 0.25 / (n / lag)
                while (period <= lag + 1.2) {
                    var phase = 0.0
                    while (phase < period) {
                        val score = sample(env, phase, period) * wish(period)
                        if (score > bestScore) {
                            bestScore = score
                            best = BeatGrid(phase, period, 0.0)
                        }
                        phase += 1.0
                    }
                    period += step
                }
            }
            val found = best ?: return null
            // Yer onda bir kareye dek inceltilir.
            val phase = (-10..10).map { found.first + it / 10.0 }.maxBy { sample(env, it, found.period) }
            // İki yarı aynı yeri göstermeli; tempo kayıyorsa ızgara güvenilmezdir.
            fun drift(from: Int, to: Int): Double = (-12..12).map { it / 2.0 }.maxBy { shift -> sample(env, phase + shift, found.period, from, to) }
            val apart = abs(drift(0, n / 2) - drift(n / 2, n))
            val trust = if (apart > 3) 0.0 else sample(env, phase, found.period) / spread
            // Ölçü başı: bas vuruşlarının en çok düştüğü dörtte bir.
            val bar = (0 until 4).maxBy { sample(bass, phase + it * found.period, 4 * found.period) }
            return BeatGrid((phase + bar * found.period) / FPS, found.period / FPS, trust)
        }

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

        private fun sample(env: FloatArray, phase: Double, period: Double, from: Int = 0, to: Int = env.size): Double {
            var sum = 0.0
            var count = 0
            var t = phase
            if (t < from) t += kotlin.math.ceil((from - t) / period) * period
            while (t < to - 1) {
                val i = t.toInt()
                if (i >= 0) {
                    val part = t - i
                    sum += env[i] * (1 - part) + env[i + 1] * part
                    count++
                }
                t += period
            }
            return if (count == 0) 0.0 else sum / count
        }

        private const val LEAST = 33
        private const val MOST = 86

        /** Krumhansl'ın ton profilleri: hangi seslerin ne kadar geçtiği hangi tona benziyor? */
        private val MAJOR = doubleArrayOf(6.35, 2.23, 3.48, 2.33, 4.38, 4.09, 2.52, 5.19, 2.39, 3.66, 2.29, 2.88)
        private val MINOR = doubleArrayOf(6.33, 2.68, 3.52, 5.38, 2.60, 3.53, 2.54, 4.75, 3.98, 2.69, 3.34, 3.17)

        internal fun key(chroma: DoubleArray): Int? {
            fun match(profile: DoubleArray, root: Int): Double {
                val a = chroma.average()
                val b = profile.average()
                var top = 0.0
                var x = 0.0
                var y = 0.0
                for (i in 0 until 12) {
                    val p = chroma[(i + root) % 12] - a
                    val q = profile[i] - b
                    top += p * q
                    x += p * p
                    y += q * q
                }
                return top / sqrt(x * y + 1e-12)
            }
            val scores = (0 until 24).map { if (it < 12) match(MAJOR, it) else match(MINOR, it - 12) }
            val best = scores.indices.maxBy { scores[it] }
            return best.takeIf { scores[it] > 0.5 }
        }
    }
}
