package com.eren.muzik.mix

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * İki davul aynı ana mı düşüyor? Vuruşların yeri her şarkıda ayrı bulunur; biri davulun önünü, öteki tepesini tutmuş
 * olabilir. Burada iki şarkının sesindeki yükselişler tek vuruşluk bir pencereye katlanıp birbirine oturtulur.
 */
internal object Align {
    /** Bir vuruş bu kadar parçaya bölünür. */
    private const val PARTS = 96

    /** Bundan çok kayma ölçüm hatasıdır, düzeltilmez: vuruşun sekizde biri. */
    private const val MOST = PARTS / 8

    /** İki dağılımın benzerliği bundan azsa (1 aynı) düzeltilmez. */
    private const val LIKE = 0.45

    /**
     * Şarkının davulu ızgarasında duruyor mu? Karışımın ilk ve ikinci yarısındaki kaymalar arasındaki fark, saniye. İnsan
     * çalan şarkıda tempo oynar; fark büyükse iki davul baştan sona birlikte gidemez. Davul yoksa sıfır.
     */
    fun drift(plan: MixPlan, a: Pcm, b: Pcm): Double {
        if (plan.beats < 8) return 0.0
        fun own(pcm: Pcm, from: Double, period: Double): Double {
            val half = plan.beats / 2
            val one = folded(pcm, from, period, half) ?: return 0.0
            val two = folded(pcm, from + half * period, period, half) ?: return 0.0
            return (-PARTS / 6..PARTS / 6).maxBy { shift -> (0 until PARTS).sumOf { one[it] * two[(it + shift).mod(PARTS)] } } * period / PARTS
        }
        return maxOf(abs(own(a, plan.from, plan.periodA)), abs(own(b, plan.cue, plan.periodB)))
    }

    /** [plan]'ın girişi, davullar üst üste gelecek kadar kaydırılmış hali; yükselişler belirsizse kendisi. */
    fun of(plan: MixPlan, a: Pcm, b: Pcm): MixPlan {
        if (plan.beats == 0) return plan
        val going = folded(a, plan.from, plan.periodA, plan.beats) ?: return plan
        val coming = folded(b, plan.cue, plan.periodB, plan.beats) ?: return plan
        val scores = DoubleArray(2 * MOST + 1) { shift -> (0 until PARTS).sumOf { going[it] * coming[(it + shift - MOST).mod(PARTS)] } }
        val best = scores.indices.maxBy { scores[it] }
        if (best == 0 || best == scores.lastIndex || scores[best] < LIKE) return plan
        // Tepenin kesirli yeri, komşularından.
        val left = scores[best - 1]
        val right = scores[best + 1]
        val bend = left - 2 * scores[best] + right
        val part = if (abs(bend) < 1e-9) 0.0 else (0.5 * (left - right) / bend).coerceIn(-0.5, 0.5)
        val late = (best - MOST + part) / PARTS * plan.periodB
        return if (plan.cue + late < 0) plan else plan.copy(cue = plan.cue + late)
    }

    /** Yükselişlerin vuruş içindeki dağılımı; ortalaması sıfır, boyu bir. */
    private fun folded(pcm: Pcm, from: Double, period: Double, beats: Int): DoubleArray? {
        val sum = DoubleArray(PARTS)
        val step = period * Pcm.RATE / PARTS
        val base = from * Pcm.RATE - pcm.start
        fun mono(n: Int) = (pcm.samples[2 * n] + pcm.samples[2 * n + 1]) / 65_536.0
        fun loud(i: Int): Double {
            val start = (base + i * step).roundToInt()
            var high = 0.0
            var all = 0.0
            for (n in start until start + (step * 2).toInt()) {
                if (n < 1 || n >= pcm.frames) continue
                val now = mono(n)
                val change = now - mono(n - 1)
                high += change * change
                all += now * now
            }
            return ln(1e-3 + high * 8) + ln(1e-2 + all)
        }
        val recent = ArrayDeque(listOf(loud(-3), loud(-2), loud(-1)))
        for (i in 0 until beats * PARTS) {
            val now = loud(i)
            val rise = now - recent.removeFirst()
            recent.addLast(now)
            if (rise > 0.3) sum[(i - 1).mod(PARTS)] += minOf(rise, 4.0)
        }
        val mean = sum.average()
        // Yükseliş yok denecek kadar az: davulsuz bölüm.
        if (sqrt(sum.sumOf { (it - mean) * (it - mean) }) < 0.4 * beats) return null
        // Komşu parçalar bir arada: insan çalan davulun birkaç milisaniyelik oynaması sayılmasın.
        val soft = DoubleArray(PARTS) { i -> (-3..3).sumOf { (sum[(i + it).mod(PARTS)] - mean) * (4 - abs(it)) } }
        val whole = sqrt(soft.sumOf { it * it }) + 1e-9
        return DoubleArray(PARTS) { soft[it] / whole }
    }
}
