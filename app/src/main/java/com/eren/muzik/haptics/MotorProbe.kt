package com.eren.muzik.haptics

import kotlin.math.abs
import kotlin.math.sqrt

/** İvme ölçerin bir okuması; [force] üç eksenin bileşkesi, m/s². */
data class Jolt(val atNs: Long, val force: Float)

/** Motora verilen deneme komutu. */
data class Tap(val atNs: Long, val amplitude: Int, val lengthMs: Int)

/** [lagMs] komuttan titremeye geçen süre. [floor] masada ölçülebilen en zayıf güç; el daha azını ya da çoğunu hissedebilir. */
data class MotorReading(val lagMs: Int, val floor: Int, val linear: Boolean)

/** Telefon kendi titreşimini ivme ölçeriyle dinler. İzin gerektirmez; masada durması gerekir. */
object MotorProbe {
    /** Denenen güçler, her biri [ROUNDS] kez. */
    val STEPS = listOf(255, 160, 100, 60, 30)
    const val ROUNDS = 3
    const val TAP_MS = 70
    const val GAP_MS = 420L

    /** Titreşim seçilemiyorsa (telefon oynuyor, algılayıcı yavaş) null. */
    fun read(jolts: List<Jolt>, taps: List<Tap>): MotorReading? {
        if (jolts.size < 60 || taps.isEmpty()) return null
        // Yerçekimi ve elin yavaş oynaması çıkarılır; geriye titreme kalır.
        val shake = FloatArray(jolts.size)
        var base = jolts.take(10).map { it.force }.average().toFloat()
        jolts.forEachIndexed { i, jolt ->
            base += 0.08f * (jolt.force - base)
            shake[i] = abs(jolt.force - base)
        }
        fun level(from: Long, to: Long): Float {
            var sum = 0.0
            var count = 0
            for (i in jolts.indices) if (jolts[i].atNs in from until to) {
                sum += shake[i] * shake[i]
                count++
            }
            return if (count < 3) -1f else sqrt(sum / count).toFloat()
        }
        // Komuttan önceki sessizlik: her denemenin kendi gürültüsü.
        val calm = taps.map { level(it.atNs - 160 * MS, it.atNs - 5 * MS) }.filter { it >= 0 }.sorted().ifEmpty { return null }.let { it[it.size / 2] }
        val quiet = calm.coerceAtLeast(0.004f)
        val felt = taps.groupBy { it.amplitude }.mapValues { (_, own) -> own.map { level(it.atNs + 10 * MS, it.atNs + (it.lengthMs + 60) * MS) }.sorted().let { it[it.size / 2] } }
        val strongest = felt[felt.keys.max()] ?: return null
        if (strongest < 4 * quiet) return null
        val lags = taps.filter { it.amplitude == felt.keys.max() }.mapNotNull { tap ->
            jolts.indices.firstOrNull { jolts[it].atNs > tap.atNs && shake[it] > maxOf(4 * quiet, strongest * 0.45f) }?.let { (jolts[it].atNs - tap.atNs) / MS }?.takeIf { it < 150 }
        }.sorted().ifEmpty { return null }
        val floor = felt.filter { it.value > 2.2f * quiet }.keys.min()
        // Güç yarıya inince titreme de belirgin azalıyorsa motorun gücü ayarlanabiliyordur.
        val linear = (felt[100] ?: strongest) < strongest * 0.8f
        return MotorReading(lags[lags.size / 2].toInt().coerceIn(0, 150), floor, linear)
    }

    private const val MS = 1_000_000L
}

/** "Hissediyor musun?" sorularıyla elin en az hissettiği gücü arar: her yanıtta aralık yarıya iner. */
data class FeelSearch(val low: Int = 1, val high: Int = 200, val asked: Int = 0) {
    val now: Int get() = (low + high) / 2
    val done: Boolean get() = asked >= 6 || high - low < 6

    fun answer(felt: Boolean): FeelSearch = if (felt) copy(high = now, asked = asked + 1) else copy(low = now, asked = asked + 1)

    /** Sınırın biraz üstü: tam sınırdaki titreşim bazen kaçar. */
    val floor: Int get() = (high * 1.12f).toInt().coerceIn(1, 200)
}
