package com.eren.muzik.mix

import kotlin.math.log10
import kotlin.math.sqrt

/**
 * Şarkının akılda kalan yeri, saniye. [chorus] nakaratın başı; [from]-[to] nakarat setinde çalınan bölüm: nakarata getiren
 * birkaç saniye ve nakaratın kendisi. [head] bölümün başındaki, [tail] sonundaki vuruşlar.
 */
data class Hook(val chorus: Double, val from: Double, val to: Double, val head: BeatGrid? = null, val tail: BeatGrid? = null, /** Nakaratın şarkıdaki son yinelenişinin bittiği yer; yinelenmiyorsa null. */ val last: Double? = null)

/**
 * Nakaratı bulur. Pop şarkısında en çok yinelenen bölüm çoğu kez nakarattır: sesler (on iki nota) zaman içinde kendisiyle
 * karşılaştırılır, başka yerlerde aynısı en çok geçen parça aranır (Bartsch ve Wakefield 2005, Goto 2006). Eşit kalanlarda
 * daha yüksek ve girişi daha belirgin olan seçilir. Yinelemeyen şarkıda en dolu yer verilir.
 */
internal object HookFinder {
    /** Saniyede iki kare. */
    private const val RATE = 2
    private const val WINDOW = 20 * RATE
    private const val STEP = 2 * RATE

    /** Bundan az benzeyen iki yer aynı nakarat sayılmaz. */
    private const val SAME = 0.30

    /** Bölümün boyu ve nakarattan ne kadar önce başladığı, saniye. */
    const val LENGTH = 56.0
    const val LEAD = 8.0

    /** [notes] saniyede on kez on iki ezgi ve on iki bas sesi; [power] saniyede yüz kez güç. [from] ve [to] şarkının dolu bölümü. */
    fun chorus(notes: FloatArray, power: FloatArray, from: Double, to: Double): Double? = find(notes, power, from, to)?.first

    /** Nakaratın başı ve son yinelenişinin sonu (yinelenmiyorsa null). */
    fun find(notes: FloatArray, power: FloatArray, from: Double, to: Double): Pair<Double, Double?>? {
        val first = (from * RATE).toInt()
        val count = (to * RATE).toInt() - first
        if (count < 3 * WINDOW || count > 15 * 60 * RATE) return null
        val step = 10 / RATE
        // Her karenin sesleri; ortak olan çıkarılır ki yalnız ezginin gidişi karşılaştırılsın.
        val rows = Array(count) { i ->
            val at = (first + i) * step
            DoubleArray(24) { k -> (0 until step).sumOf { d -> notes.getOrElse(((at + d) * 24) + k) { 0f }.toDouble() }.let(::sqrt) * if (k < 12) 1.0 else 0.6 }
        }
        val mean = DoubleArray(24) { k -> rows.sumOf { it[k] } / count }
        for (row in rows) {
            for (k in row.indices) row[k] -= mean[k]
            val size = sqrt(row.sumOf { it * it }) + 1e-9
            for (k in row.indices) row[k] /= size
        }
        val steps = 100 / RATE
        val loud = DoubleArray(count) { i -> 10 * log10((0 until steps).sumOf { power.getOrElse((first + i) * steps + it) { 0f }.toDouble() } / steps + 1e-12) }
        val sums = DoubleArray(count + 1).also { for (i in 0 until count) it[i + 1] = it[i] + loud[i] }
        fun level(a: Int, b: Int) = (sums[b.coerceIn(0, count)] - sums[a.coerceIn(0, count)]) / (b.coerceIn(0, count) - a.coerceIn(0, count)).coerceAtLeast(1)
        val whole = level(0, count)

        // alike[t] içinde, t'den başlayan pencerenin başka yerlerdeki en iyi üç benzeri; benzerler birbirinden ayrı yerlerdedir.
        val starts = count - WINDOW
        val best = Array(starts + 1) { DoubleArray(3) }
        val where = Array(starts + 1) { IntArray(3) { -10_000 } }
        fun note(t: Int, other: Int, value: Double) {
            val values = best[t]
            val places = where[t]
            val near = places.indices.firstOrNull { kotlin.math.abs(places[it] - other) < WINDOW / 2 }
            val slot = near ?: values.indices.minBy { values[it] }
            if (value > values[slot]) {
                values[slot] = value
                places[slot] = other
            }
        }
        for (lag in WINDOW until count - WINDOW) {
            var run = 0.0
            for (t in 0 until count - lag) {
                run += dot(rows[t], rows[t + lag])
                if (t >= WINDOW) run -= dot(rows[t - WINDOW], rows[t - WINDOW + lag])
                val start = t - WINDOW + 1
                if (start < 0 || start + lag > starts) continue
                val value = (run / WINDOW).coerceAtLeast(0.0)
                note(start, start + lag, value)
                note(start + lag, start, value)
            }
        }
        val scored = (0..starts).map { t ->
            val again = best[t].sorted()
            val rise = (level(t, t + 4 * RATE) - level(t - 4 * RATE, t)).coerceIn(-3.0, 6.0)
            // İki kez yinelenen, bir kez yinelenenden iyidir; en iyi eşleşme en çok sayılır.
            val repeats = 0.55 * again[2] + 0.30 * again[1] + 0.15 * again[0]
            t to 1.6 * repeats + 0.055 * (level(t, t + WINDOW) - whole).coerceIn(-8.0, 6.0) + 0.03 * rise - (if (t < count * 0.08) 0.10 else 0.0)
        }
        val (at, _) = scored.maxBy { it.second }
        // Yinelenen bölümün içinde nakaratın kapısı: çevrede sesin en çok yükseldiği an.
        val door = (at - 4 * RATE..at + 4 * RATE).filter { it in 0..starts }.maxBy { t -> scored[t].second + 0.05 * (level(t, t + 4 * RATE) - level(t - 4 * RATE, t)).coerceIn(-3.0, 8.0) }
        // Aynı ezgi en son nerede? Orada nakarat bitene dek yürünür: profesyonel DJ şarkıyı çoğu kez bundan sonra bırakır.
        fun alike(u: Int): Double { var sum = 0.0; for (i in 0 until WINDOW) sum += dot(rows[at + i], rows[u + i]); return sum / WINDOW }
        val near = (0..starts).filter { kotlin.math.abs(it - at) >= WINDOW }.map { it to alike(it) }
        val most = near.maxOfOrNull { it.second } ?: 0.0
        var end: Double? = null
        if (most > SAME) {
            val again = maxOf(at, near.filter { it.second > 0.72 * most }.maxOf { it.first })
            var stop = again + WINDOW
            // Yirmi saniyeden uzun nakarat: iki yineleniş birlikte sürdükçe sürüyordur.
            val other = if (again == at) near.maxBy { it.second }.first else at
            while (stop + STEP <= count && other + stop - again + STEP <= count && stop - again < 2 * WINDOW) {
                val on = (0 until STEP).sumOf { dot(rows[stop + it], rows[other + stop - again + it]) } / STEP
                if (on < 0.6 * most) break
                stop += STEP
            }
            end = (first + stop) / RATE.toDouble()
        }
        return (first + door) / RATE.toDouble() to end
    }

    /** Çalınacak bölüm, dolu bölümün içinde. */
    fun around(chorus: Double, from: Double, to: Double): Pair<Double, Double> {
        val start = (chorus - LEAD).coerceIn(from, maxOf(from, to - LENGTH))
        return start to minOf(start + LENGTH, to)
    }

    private fun dot(a: DoubleArray, b: DoubleArray): Double {
        var sum = 0.0
        for (i in a.indices) sum += a[i] * b[i]
        return sum
    }
}

/** Şarkı yalnız [Hook] bölümünden ibaretmiş gibi: geçiş onun sonunda aranır, gelene başından girilir. */
fun SongShape.onlyHook(): SongShape {
    val hook = hook ?: return this
    return copy(start = hook.from, end = minOf(hook.to + 6, end), bodyStart = minOf(hook.chorus, hook.from + HookFinder.LEAD), bodyEnd = hook.to, head = hook.head, tail = hook.tail)
}
