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

/**
 * Eşit aralıklı vuruşlar. Süreler saniye; [first] dörtlük ölçünün ilk vuruşlarından biri. [trust] vuruşların, [bar]
 * ölçü başının doğru olma ihtimali (0-1); ikisi de elle işaretlenmiş 500 parçayla ayarlandı.
 */
data class BeatGrid(val first: Double, val period: Double, val trust: Double, val bar: Double = 1.0) {
    val bpm get() = 60 / period
}

/** Geçiş için bilinmesi gerekenler. Süreler saniye. [bodyStart]-[bodyEnd] arası şarkının dolu bölümü. */
data class SongShape(
    val start: Double, val end: Double, val bodyStart: Double, val bodyEnd: Double,
    /** Baştaki ve sondaki bir dakikanın vuruşları; bulunamadıysa null. */
    val head: BeatGrid?, val tail: BeatGrid?,
    /** 0-11 majör, 12-23 minör; belirsizse null. */
    val key: Int?,
    /** Sesin tınısı ([Timbre]); çıkarılamadıysa null. */
    val sound: List<Float>? = null,
    /** Nakaratı ve çevresi; bulunamadıysa null. */
    val hook: Hook? = null,
)

/** İki tarafı da ikinin kuvveti olan hızlı Fourier dönüşümü; tabloları bir kez kurulur. */
internal class Fft(private val n: Int) {
    /** Her basamağın çarpanları art arda durur; böylece bellekte zıplanmaz. [half]'inci basamağınki [half]'den başlar. */
    private val c = DoubleArray(n)
    private val s = DoubleArray(n)

    init {
        var half = 1
        while (half < n) {
            val step = n / (2 * half)
            for (k in 0 until half) {
                c[half + k] = cos(-2 * PI * (k * step) / n)
                s[half + k] = sin(-2 * PI * (k * step) / n)
            }
            half *= 2
        }
    }

    private val swap = IntArray(n).also { for (i in 1 until n) it[i] = it[i shr 1] shr 1 or if (i and 1 == 1) n shr 1 else 0 }

    fun run(re: DoubleArray, im: DoubleArray) {
        for (i in 0 until n) if (i < swap[i]) {
            val j = swap[i]
            re[i] = re[j].also { re[j] = re[i] }
            im[i] = im[j].also { im[j] = im[i] }
        }
        // İlk basamakta çarpan birdir; çarpmadan geçilir.
        var first = 0
        while (first < n) {
            val x = re[first + 1]
            val y = im[first + 1]
            re[first + 1] = re[first] - x
            im[first + 1] = im[first] - y
            re[first] += x
            im[first] += y
            first += 2
        }
        var half = 2
        while (half < n) {
            var i = 0
            while (i < n) {
                for (k in 0 until half) {
                    val a = i + k
                    val b = a + half
                    val p = c[half + k]
                    val q = s[half + k]
                    val x = re[b] * p - im[b] * q
                    val y = re[b] * q + im[b] * p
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
    private val power = Track()

    // Ton için dörtte bir hız ve üçte bir saniyelik pencere: pes seslerde yarım ses ancak böyle ayrılır.
    private val slow = Fft(LONG)
    private val slowRe = DoubleArray(LONG)
    private val slowIm = DoubleArray(LONG)
    private val slowRing = DoubleArray(LONG)
    private val slowWindow = DoubleArray(LONG) { 0.5 - 0.5 * cos(2 * PI * it / LONG) }
    private var slowAt = 0
    private val slowHop = rate / 4 / NOTES
    private var slowWaiting = LONG
    private var quarter = 0
    private var held = 0.0

    /** Bütün şarkının sesleri: on iki ezgi, on iki bas. Gürültülü yerler ötekileri bastırmasın diye karekökleri toplanır. */
    private val chroma = DoubleArray(24)
    private val pitch = IntArray(LONG / 2) { k -> (k * rate / 4.0 / LONG).let { hz -> if (hz in 110.0..1_800.0) ((12 * log2(hz / 440)).roundToInt() + 9).mod(12) else -1 } }
    private val deep = IntArray(LONG / 2) { k -> (k * rate / 4.0 / LONG).let { hz -> if (hz in 38.0..200.0) ((12 * log2(hz / 440)).roundToInt() + 9).mod(12) else -1 } }

    /** Saniyede yüz kez bütün bantların yüksekliği; saniyede on kez on iki ses ve on iki bas sesi. */
    private val bands = Track()
    private val notes = Track()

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
            slowRing[slowAt] = held
            slowAt = (slowAt + 1) % LONG
            held = 0.0
            quarter = 0
            if (--slowWaiting == 0) tones()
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
        val now = DoubleArray(edges.size - 1)
        for (band in now.indices) {
            var energy = 0.0
            for (k in edges[band] until maxOf(edges[band + 1], edges[band] + 1)) energy += re[k] * re[k] + im[k] * im[k]
            now[band] = ln(1 + 30 * sqrt(energy) / SIZE * 64)
        }
        now.forEach(bands::add)
    }

    private fun tones() {
        slowWaiting = slowHop
        for (i in 0 until LONG) {
            slowRe[i] = slowRing[(slowAt + i) % LONG] * slowWindow[i]
            slowIm[i] = 0.0
        }
        slow.run(slowRe, slowIm)
        val now = DoubleArray(24)
        for (k in 1 until LONG / 2) {
            if (pitch[k] < 0 && deep[k] < 0) continue
            val size = sqrt(slowRe[k] * slowRe[k] + slowIm[k] * slowIm[k])
            if (pitch[k] >= 0) now[pitch[k]] += size
            if (deep[k] >= 0) now[12 + deep[k]] += size
        }
        for (i in now.indices) chroma[i] += sqrt(now[i])
        now.forEach(notes::add)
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
        val wide = edges.size - 1
        // Tempo ve ölçü bölümün tamamından, vuruşların yeri karışımın geçeceği yerden okunur: canlı çalan grubun temposu oynar.
        fun grid(from: Int, to: Int, near: IntRange) = BeatFinder(bands.cut(from * wide, to * wide), wide, notes.values, notes.size / 24, from).find(near.first - from, near.last - from)
        val headTo = minOf(start + SPAN, end)
        val tailFrom = maxOf(bodyEnd - SPAN, 0)
        val hook = HookFinder.find(notes.cut(0, notes.size), power.cut(0, power.size), bodyStart / 100.0, bodyEnd / 100.0)?.let { (chorus, last) ->
            val (from, to) = HookFinder.around(chorus, bodyStart / 100.0, bodyEnd / 100.0)
            val a = (from * 100).toInt()
            val b = (to * 100).toInt()
            Hook(chorus, from, to, grid(a, minOf(a + SPAN, b), a..minOf(a + NEAR, b)), grid(maxOf(b - SPAN, a), b, maxOf(b - NEAR, a)..b), last)
        }
        return SongShape(
            start / 100.0, end / 100.0, bodyStart / 100.0, bodyEnd / 100.0,
            grid(start, headTo, (bodyStart - NEAR / 3).coerceIn(start, maxOf(start, headTo - NEAR)).let { it..minOf(it + NEAR, headTo) }), grid(tailFrom, bodyEnd, maxOf(bodyEnd - NEAR, tailFrom)..bodyEnd), key(chroma),
            Timbre.of(bands.values, wide, bodyStart, bodyEnd) { band -> (edges[band] + edges[band + 1]) / 2.0 * rate / SIZE }, hook,
        )
    }

    companion object {
        private const val SIZE = 2_048
        private const val LONG = 4_096
        private const val FPS = 100

        /** Seslerin saniyede kaç kez yazıldığı. */
        private const val NOTES = 10

        /** Vuruşların arandığı bölüm: 50 saniye. */
        private const val SPAN = 5_000

        /** Yerin arandığı kısa bölüm: 16 saniye, en uzun karışım kadar. */
        private const val NEAR = 1_600

        /**
         * Dans müziğinden çıkarılmış ton profilleri (Faraldo): hangi seslerin ne kadar geçtiği hangi tona benziyor?
         * Uzmanların işaretlediği 93 parçada emin olduğunda bulduğu ton %81 uyumluydu; önceki profillerle %69.
         */
        private val MAJOR = doubleArrayOf(1.0, 0.0, 0.42, 0.0, 0.53, 0.37, 0.0, 0.77, 0.0, 0.38, 0.21, 0.30)
        private val MINOR = doubleArrayOf(1.0, 0.0, 0.36, 0.39, 0.0, 0.38, 0.0, 0.74, 0.27, 0.0, 0.42, 0.23)

        /** Basın payı: kök sesi çoğu kez o söyler. */
        private const val DEEP = 0.3

        internal fun key(heard: DoubleArray): Int? {
            val tune = (0 until 12).sumOf { heard[it] } + 1e-9
            val bass = (12 until 24).sumOf { heard[it] } + 1e-9
            val chroma = DoubleArray(12) { heard[it] / tune + DEEP * heard[12 + it] / bass }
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
