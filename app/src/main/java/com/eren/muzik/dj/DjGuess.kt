package com.eren.muzik.dj

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln

/** Bir şarkı için bilinenler, tahminin girdileri. Sıra [DjGuess.PRIOR] ile aynıdır; kaydedilen ağırlıklar bu sıraya göredir. */
class DjSigns(
    val love: Double = 0.0, val artist: Double = 0.0, val chosen: Double = 0.0, val worn: Double = 0.0,
    val time: Double = 0.0, val place: Double = 0.0, val period: Double = 0.0, val tonight: Double = 0.0,
    val follows: Double = 0.0, val near: Double = 0.0, val kin: Double = 0.0, val unknown: Double = 0.0,
) {
    val row get() = doubleArrayOf(1.0, love, artist, chosen, worn, time, place, period, tonight, follows, near, kin, unknown)
}

/**
 * DJ'in tahmini: "bu şarkıyı bitirecek mi?" Her şarkı bitince tahmin gerçekle karşılaştırılır, hangi bilginin ne kadar
 * işe yaradığı yeniden ölçülür. Öğrendiği ağırlıklar baştakilerden kötü tahmin etmeye başlarsa baştakilere döner: DJ
 * öğrendikçe kötüleşemez.
 */
data class DjGuess(
    private val weights: List<Double> = PRIOR,
    /** Son tahminler: öğrenilenle, baştakiyle ve gerçekte ne olduğu; eskiden yeniye. */
    private val bets: List<Bet> = emptyList(),
) {
    data class Bet(val said: Double, val plain: Double, val truth: Double)

    /** Baştaki ağırlıklarla ne derdi? */
    private fun plain(signs: DjSigns) = chance(PRIOR, signs)

    /** Öğrenilen, ancak kendini kanıtladığı kadar dinlenir. */
    fun of(signs: DjSigns): Double = if (trusted) chance(weights, signs) else plain(signs)

    private val trusted: Boolean get() = bets.size < PROOF || loss { it.said } <= loss { it.plain } + 1e-9

    private fun loss(of: (Bet) -> Double) = bets.takeLast(WINDOW).let { rows -> rows.sumOf { bet -> of(bet).coerceIn(0.02, 0.98).let { -(bet.truth * ln(it) + (1 - bet.truth) * ln(1 - it)) } } / rows.size }

    /** [value] dinlemeden anlaşılan, -1 ile 1 ([DjPlay.value]). */
    fun learn(signs: DjSigns, value: Double): DjGuess {
        val truth = ((value + 1) / 2).coerceIn(0.0, 1.0)
        val row = signs.row
        val off = truth - chance(weights, signs)
        val next = weights.mapIndexed { i, weight -> weight + RATE * (off * row[i] - KEEP * (weight - PRIOR[i])) }
        return DjGuess(next, (bets + Bet(chance(weights, signs), plain(signs), truth)).takeLast(MOST))
    }

    /** Son tahminlerin kaçı tuttu; ortada kalanlar sayılmaz. */
    val score: Pair<Int, Int>? get() {
        val clear = bets.takeLast(WINDOW).filter { abs(it.truth - 0.5) > 0.1 }
        if (clear.size < PROOF) return null
        return clear.count { bet -> ((if (trusted) bet.said else bet.plain) >= 0.5) == (bet.truth >= 0.5) } to clear.size
    }

    /** İlk yarıdan ikinciye tahminin ne kadar düzeldiği; artı iyidir. */
    val better: Double? get() {
        if (bets.size < 2 * PROOF) return null
        fun miss(rows: List<Bet>) = rows.sumOf { abs(it.said - it.truth) } / rows.size
        return miss(bets.take(bets.size / 2)) - miss(bets.drop(bets.size / 2))
    }

    fun save(): String = weights.joinToString(",") { "%.4f".format(java.util.Locale.ROOT, it) } + ";" + bets.joinToString(",") { "${(it.said * 100).toInt()}:${(it.plain * 100).toInt()}:${(it.truth * 100).toInt()}" }

    companion object {
        /** Sabit, şarkıya sevgi, sanatçı, beğeni ve listeler, bıkkınlık, saat, aygıt, dönem, bu gece, önceki şarkıdan sonra, öncekine benzerlik, sevilenlere benzerlik, hiç dinlenmemiş. */
        val PRIOR = listOf(0.35, 1.3, 0.9, 0.8, -0.9, 0.6, 0.5, 0.4, 1.4, 0.8, 0.3, 0.9, -0.35)
        private const val RATE = 0.06

        /** Baştaki ağırlıklara çeken güç: az veriyle uçlara gitmesin. */
        private const val KEEP = 0.02
        private const val PROOF = 20
        private const val WINDOW = 60
        private const val MOST = 160

        private fun chance(weights: List<Double>, signs: DjSigns): Double {
            val row = signs.row
            return 1 / (1 + exp(-weights.indices.sumOf { weights[it] * row[it] }))
        }

        /** Bozuk ya da başka sürümden kayıt boş sayılır. */
        fun restore(text: String?): DjGuess {
            val parts = text?.split(';')?.takeIf { it.size == 2 } ?: return DjGuess()
            val weights = parts[0].split(',').mapNotNull { it.toDoubleOrNull()?.takeIf { value -> value in -20.0..20.0 } }.takeIf { it.size == PRIOR.size } ?: return DjGuess()
            val bets = parts[1].split(',').mapNotNull { bet -> bet.split(':').mapNotNull(String::toIntOrNull).takeIf { row -> row.size == 3 && row.all { it in 0..100 } }?.let { (a, b, c) -> Bet(a / 100.0, b / 100.0, c / 100.0) } }
            return DjGuess(weights, bets.takeLast(MOST))
        }
    }
}
