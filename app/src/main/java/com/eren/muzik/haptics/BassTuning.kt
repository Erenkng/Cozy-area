package com.eren.muzik.haptics

import kotlin.math.pow
import kotlin.math.roundToInt

/** Sesin çıktığı yer; her birinin gecikmesi başkadır. */
enum class Outlet { PHONE, WIRED, BLUETOOTH }

/** Hangi vuruşlar titresin; [least] vuruşun en az gücü. */
enum class BassTaste(val least: Float) { STRONG(0.45f), USUAL(0.25f), ALL(0.12f) }

/**
 * Basın titreşime çevrilmesi. [power] kullanıcının seçtiği güç, yüzde. [floor] elin hissettiği en zayıf titreşim (1-255),
 * [lagMs] motorun komuttan sonra ne kadar geç titrediği; ikisi de telefonda ölçülür. [shifts] kulakla yapılan ince ayar:
 * artı titreşimi geciktirir.
 */
data class BassTuning(
    val on: Boolean = false, val power: Int = 70, val floor: Int = 60, val lagMs: Int = 25, val taste: BassTaste = BassTaste.USUAL, val shifts: Map<Outlet, Int> = emptyMap(),
    /** Ayar adımları bir kez bitirildi mi? */
    val tuned: Boolean = false,
) {
    fun shift(outlet: Outlet): Int = shifts[outlet] ?: 0
    fun shifted(outlet: Outlet, ms: Int): BassTuning = copy(shifts = shifts + (outlet to ms.coerceIn(-MOST_SHIFT, MOST_SHIFT)))

    /** [strength] (0-1) gücündeki vuruşun titreşimi; duyulmayacak kadar zayıfsa null. */
    fun pulse(strength: Float): BassPulse? {
        if (strength < taste.least || power <= 0) return null
        val lift = ((strength - taste.least) / (1 - taste.least)).coerceIn(0f, 1f).pow(0.7f)
        val top = floor + (255 - floor) * power / 100f
        val peak = (floor + (top - floor) * (0.35f + 0.65f * lift)).roundToInt().coerceIn(1, 255)
        val length = (26 + 40 * lift).roundToInt()
        // Davul gibi: sert vurur, çabuk söner.
        return BassPulse(longArrayOf(length * 45L / 100, length * 30L / 100, length * 25L / 100), intArrayOf(peak, (peak * 0.62f).roundToInt().coerceAtLeast(1), (peak * 0.3f).roundToInt().coerceAtLeast(1)))
    }

    fun save(): String = listOf(on, power, floor, lagMs, taste.name, tuned, Outlet.entries.joinToString(",") { shift(it).toString() }).joinToString("|")

    companion object {
        const val MOST_SHIFT = 300

        fun restore(text: String?): BassTuning {
            val p = text?.split('|')?.takeIf { it.size == 7 } ?: return BassTuning()
            val shifts = p[6].split(',').mapNotNull(String::toIntOrNull).takeIf { it.size == Outlet.entries.size } ?: return BassTuning()
            return BassTuning(
                p[0] == "true", p[1].toIntOrNull()?.coerceIn(0, 100) ?: return BassTuning(), p[2].toIntOrNull()?.coerceIn(1, 200) ?: return BassTuning(), p[3].toIntOrNull()?.coerceIn(0, 150) ?: return BassTuning(),
                BassTaste.entries.find { it.name == p[4] } ?: BassTaste.USUAL, Outlet.entries.zip(shifts.map { it.coerceIn(-MOST_SHIFT, MOST_SHIFT) }).filter { it.second != 0 }.toMap(), p[5] == "true",
            )
        }
    }
}

/** Titreşimin parçaları: süreler (ms) ve güçler (1-255). */
class BassPulse(val timings: LongArray, val amplitudes: IntArray) {
    val lengthMs: Long get() = timings.sum()
}
