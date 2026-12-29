package com.eren.muzik.mix

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Geçişin yapılacağı bölümü dinler: saniyede on kez, biri söylüyor mu ([voice], 0-1), ne kadar yüksek ([level], desibel),
 * davul ne kadar baskın ([beat], 0-1) ve hangi sesler çalıyor ([tones]).
 */
internal class Ear(val voice: DoubleArray, val level: DoubleArray, val beat: DoubleArray, private val color: Array<DoubleArray>, private val tones: Array<DoubleArray>) {
    val size get() = voice.size

    private fun mean(of: Array<DoubleArray>, from: Double, to: Double): DoubleArray? {
        val a = (from * RATE).roundToInt()
        val b = (to * RATE).roundToInt()
        if (a < 0 || b > size || b - a < 2) return null
        return DoubleArray(of[0].size) { k -> (a until b).sumOf { of[it][k] } / (b - a) }
    }

    /** Saniyeler arasındaki ortalama. */
    fun over(of: DoubleArray, from: Double, to: Double): Double {
        val a = (from * RATE).roundToInt().coerceIn(0, size - 1)
        val b = (to * RATE).roundToInt().coerceIn(a + 1, size)
        return (a until b).sumOf { of[it] } / (b - a)
    }

    /** [at] saniyesinde yeni bir bölüm mü başlıyor? Önceki ve sonraki [span] saniyenin rengi ve sesleri ne kadar farklı. */
    fun turn(at: Double, span: Double): Double {
        fun apart(of: Array<DoubleArray>): Double {
            val a = mean(of, at - span, at) ?: return 0.0
            val b = mean(of, at, at + span) ?: return 0.0
            return sqrt(a.indices.sumOf { (a[it] - b[it]).pow(2) } / a.size)
        }
        return apart(color) + 6 * apart(tones)
    }

    companion object {
        const val RATE = 10
        private const val SIZE = 2_048
        private const val HOP = 480
        private const val POOL = Pcm.RATE / RATE / HOP
        const val BANDS = 32

        fun of(pcm: Pcm): Ear {
            val (mel, raw) = features(pcm)
            val sung = Singer.hears(pcm)
            val voice = DoubleArray(mel.size) { sung.getOrElse(it) { 0.0 } }
            // Tek tek hecelerin arası boşluk sayılmasın.
            val calm = DoubleArray(voice.size) { i -> (maxOf(0, i - 3)..minOf(voice.lastIndex, i + 3)).let { near -> near.sumOf { voice[it] } / near.count() } }
            return Ear(calm, DoubleArray(raw.size) { raw[it].level }, DoubleArray(raw.size) { raw[it].beat }, Array(mel.size) { i -> DoubleArray(BANDS) { mel[i][it] } }, Array(raw.size) { raw[it].tones })
        }

        internal class Moment(val level: Double, val beat: Double, val tones: DoubleArray)

        private val edges = IntArray(BANDS + 1) { (80 * (12_000.0 / 80).pow(it / BANDS.toDouble()) * SIZE / Pcm.RATE).roundToInt() }.also { for (i in 1..BANDS) if (it[i] <= it[i - 1]) it[i] = it[i - 1] + 1 }
        private val tone = IntArray(SIZE / 2) { k -> (k * Pcm.RATE.toDouble() / SIZE).let { hz -> if (hz in 200.0..2_000.0) ((12 * log2(hz / 440)).roundToInt() + 9).mod(12) else -1 } }

        /** Saniyede on satır: orta kanalın bant yükseklikleri, doğal logaritma. */
        internal fun features(pcm: Pcm): Pair<Array<DoubleArray>, Array<Moment>> {
            val count = pcm.frames / (HOP * POOL)
            val window = DoubleArray(SIZE) { 0.5 - 0.5 * cos(2 * PI * it / SIZE) }
            val fft = Fft(SIZE)
            val re = DoubleArray(SIZE)
            val im = DoubleArray(SIZE)
            var before = DoubleArray(BANDS)
            val moments = arrayOfNulls<Moment>(count)
            val rows = Array(count) { row ->
                val middle = DoubleArray(BANDS)
                val tones = DoubleArray(12)
                var power = 0.0
                var rise = 0.0
                var total = 0.0
                for (part in 0 until POOL) {
                    val from = (row * POOL + part) * HOP - SIZE / 2 + HOP / 2
                    for (i in 0 until SIZE) {
                        val at = from + i
                        val inside = at >= 0 && at < pcm.frames
                        val l = if (inside) pcm.samples[2 * at] / 32_768.0 else 0.0
                        val r = if (inside) pcm.samples[2 * at + 1] / 32_768.0 else 0.0
                        re[i] = (l + r) / 2 * window[i]
                        im[i] = (l - r) / 2 * window[i]
                        power += (l * l + r * r) * window[i]
                    }
                    fft.run(re, im)
                    val now = DoubleArray(BANDS)
                    for (band in 0 until BANDS) {
                        var a = 0.0
                        for (k in edges[band] until edges[band + 1]) {
                            val m = SIZE - k
                            val x = re[k] + re[m]
                            val y = im[k] - im[m]
                            a += (x * x + y * y) / 4
                            if (k < tone.size && tone[k] >= 0) tones[tone[k]] += sqrt(x * x + y * y)
                        }
                        middle[band] += a / (edges[band + 1] - edges[band])
                        now[band] = ln(1e-4 + a)
                        val up = now[band] - before[band]
                        if (up > 0) rise += up
                        total += kotlin.math.abs(up)
                    }
                    before = now
                }
                val all = tones.sum() + 1e-9
                moments[row] = Moment(10 * kotlin.math.log10(power / (POOL * SIZE) + 1e-10), rise / (total + 1e-9), DoubleArray(12) { tones[it] / all })
                DoubleArray(BANDS) { ln(middle[it] / POOL + 1e-5) }
            }
            return rows to Array(count) { moments[it]!! }
        }
    }
}

/**
 * "Burada biri söylüyor mu?" İnsan sesi notada düz durmaz: titrer, kayar, hecelenir. Uzun pencereyle bakınca davul gibi
 * dağılır, kısa pencereyle ezgi gibi görünür; çalgılar ikisinde de aynıdır. Dört bantta bu ikisinin payı ölçülür, küçük bir
 * doğrusal karar bunları ihtimale çevirir. Elli altı şarkıda, sesi müzikten ayıran bir modelin etiketleriyle ayarlandı;
 * hiç duymadığı şarkılarda ayırt etme gücü (AUC) 0.82.
 */
internal object Singer {
    private const val RATE = 24_000
    private const val BANDS = 4
    private val EDGES = doubleArrayOf(180.0, 500.0, 1_100.0, 2_200.0, 4_500.0)

    /** Bakılan komşuluk: bir saniye önce ve sonra. */
    private const val AROUND = 10

    /** Saniyede on kez, 0-1. */
    fun hears(pcm: Pcm): DoubleArray {
        val rows = look(pcm)
        return DoubleArray(rows.size) { at ->
            var sum = WEIGHTS.last()
            for (k in 0 until WEIGHTS.size - 1) {
                var x = 0.0
                for (d in -AROUND..AROUND) x += rows[(at + d).coerceIn(0, rows.lastIndex)][k]
                sum += ((x / (2 * AROUND + 1) - MEAN[k]) / SWING[k]).coerceIn(-3.0, 3.0) * WEIGHTS[k]
            }
            1 / (1 + exp(-sum))
        }
    }

    /** Her bantta: kısa pencerede ezgi payı, uzun pencerede dağınıklık payı, ikisinin çarpımı; sonda orta bantların ağırlığı. */
    internal fun look(pcm: Pcm): Array<DoubleArray> {
        val mono = FloatArray(pcm.frames / 2) { i -> (pcm.samples[4 * i] + pcm.samples[4 * i + 1] + pcm.samples[4 * i + 2] + pcm.samples[4 * i + 3]) / 131_072f }
        val count = mono.size / (RATE / Ear.RATE)
        val near = share(mono, 1_024, 480, 5, 4, count)
        val far = share(mono, 8_192, 1_200, 4, 16, count)
        return Array(count) { t ->
            val row = DoubleArray(3 * BANDS + 1)
            for (b in 0 until BANDS) {
                row[3 * b] = near.second[b][t]
                row[3 * b + 1] = 1 - far.second[b][t]
                row[3 * b + 2] = row[3 * b] * row[3 * b + 1]
            }
            row[3 * BANDS] = ln((near.first[1][t] + near.first[2][t]) / ((0 until BANDS).sumOf { near.first[it][t] } + 1e-7) + 1e-3)
            row
        }
    }

    /** Bantların gücü ve o gücün ne kadarının ezgi (yatay çizgi) olduğu. */
    private fun share(mono: FloatArray, size: Int, hop: Int, along: Int, across: Int, count: Int): Pair<Array<DoubleArray>, Array<DoubleArray>> {
        val fft = Fft(size)
        val window = DoubleArray(size) { 0.5 - 0.5 * cos(2 * PI * it / size) }
        val frames = mono.size / hop + 1
        val edges = IntArray(BANDS + 1) { kotlin.math.ceil(EDGES[it] * size / RATE).toInt() }
        val top = edges.last() + across + 1
        val level = Array(frames) { FloatArray(top) }
        val bandOf = IntArray(top) { k -> (0 until BANDS).firstOrNull { k >= edges[it] && k < edges[it + 1] } ?: -1 }
        val re = DoubleArray(size)
        val im = DoubleArray(size)
        // İki kare tek dönüşümde: biri gerçek, öteki sanal kısım.
        for (f in 0 until frames step 2) {
            for (i in 0 until size) {
                re[i] = mono.getOrElse(f * hop - size / 2 + i) { 0f } * window[i]
                im[i] = mono.getOrElse((f + 1) * hop - size / 2 + i) { 0f } * window[i]
            }
            fft.run(re, im)
            for (k in 0 until top) {
                val m = (size - k) % size
                // Kare, çarpmayla: genel üs alma telefonda onlarca kat yavaştır.
                val ax = re[k] + re[m]
                val ay = im[k] - im[m]
                level[f][k] = (sqrt(ax * ax + ay * ay) / 2).toFloat()
                if (f + 1 < frames) {
                    val bx = im[k] + im[m]
                    val by = re[m] - re[k]
                    level[f + 1][k] = (sqrt(bx * bx + by * by) / 2).toFloat()
                }
            }
        }
        val steady = Array(frames) { FloatArray(top) }
        val middle = Median(along)
        for (k in 0 until top) middle.slide(frames, { level[it][k] }) { f, x -> steady[f][k] = x }
        val whole = Array(BANDS) { DoubleArray(frames) }
        val tune = Array(BANDS) { DoubleArray(frames) }
        val wide = Median(across)
        for (f in 0 until frames) {
            wide.slide(top, { level[f][it] }) { k, p ->
                val band = bandOf[k]
                if (band < 0) return@slide
                val h = steady[f][k].toDouble()
                val power = level[f][k].toDouble().let { it * it }
                whole[band][f] += power
                tune[band][f] += power * h * h / (h * h + p * p + 1e-9)
            }
        }
        // 70 milisaniyelik yumuşatma, sonra saniyede on değere.
        val reach = 12
        val soft = DoubleArray(2 * reach + 1) { exp(-0.5 * ((it - reach) * hop / RATE.toDouble() / 0.07).pow(2)) }
        val sum = soft.sum()
        fun calm(of: DoubleArray, t: Int): Double {
            val at = (t + 0.5) / Ear.RATE * RATE / hop
            val from = at.toInt()
            val part = at - from
            fun one(f: Int) = (0..2 * reach).sumOf { of.getOrElse(f + it - reach) { 0.0 } * soft[it] } / sum
            return one(from) * (1 - part) + one(from + 1) * part
        }
        val power = Array(BANDS) { b -> DoubleArray(count) { calm(whole[b], it) } }
        return power to Array(BANDS) { b -> DoubleArray(count) { calm(tune[b], it) / (power[b][it] + 1e-7) } }
    }

    private val MEAN = doubleArrayOf(0.604, 0.2214, 0.1097, 0.6556, 0.2354, 0.1261, 0.591, 0.3055, 0.1456, 0.4916, 0.3833, 0.1516, -1.161)
    private val SWING = doubleArrayOf(0.1395, 0.1284, 0.04815, 0.1677, 0.1314, 0.05434, 0.1906, 0.144, 0.05141, 0.2035, 0.1407, 0.04798, 0.7016)
    private val WEIGHTS = doubleArrayOf(0.3042, -0.01907, 0.307, 0.2634, 0.1664, 0.3961, -0.02992, 0.2204, 0.4252, 0.08844, 0.0156, 0.2219, 0.179, -0.1057)
}
