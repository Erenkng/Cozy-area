package com.eren.muzik.ui.components

import com.eren.muzik.core.TextKey
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin

/**
 * Hazır kapak: üst üste dört katman, her birinden [MANY] çeşit. Ad neyse kapak odur: aynı ad her yerde, her açılışta aynı
 * kapağı alır. Kapalı katman [OFF]. [hue] 0-1 renk çemberindeki yer, [scheme] renklerin birbirine uzaklığı.
 */
data class CoverRecipe(
    val ground: Int, val line: Int, val element: Int, val speck: Int, val hue: Float, val scheme: Int, val light: Float,
    /** Yalnız düzenleyicide değişir: çizginin ve parçacığın gücü, öğenin boyu; 0-1. */
    val lineForce: Float = 1f, val speckForce: Float = 1f, val elementSize: Float = 0.5f,
) {
    /** Koyu zemin, ana renk, eşi, ışık. */
    val colors: List<Int> by lazy(LazyThreadSafetyMode.NONE) { palette(hue, scheme, light) }

    /** Öğesi seçilmiş [kind] olsun; çeşidi adın verdiği gibi kalır. */
    fun shaped(kind: Int): CoverRecipe = copy(element = element / ELEMENTS * ELEMENTS + kind)

    fun save(): String = listOf(ground, line, element, speck, hue, scheme, light, lineForce, speckForce, elementSize).joinToString("_")

    companion object {
        const val MANY = 250
        const val OFF = -1

        /** Bir katmanın kaç ailesi var; kalanı aynı ailenin başka ölçüleri. */
        const val FAMILIES = 10
        const val ELEMENTS = 25
        const val HEART = 4

        fun of(name: String): CoverRecipe {
            val dice = Dice(TextKey.norm(name))
            return CoverRecipe(dice.next(MANY), dice.next(MANY), dice.next(MANY), dice.next(MANY), dice.next(1_000) / 1_000f, dice.next(SCHEMES.size), dice.next(1_000) / 1_000f)
        }

        fun restore(text: String): CoverRecipe? {
            val p = text.split('_').takeIf { it.size == 10 } ?: return null
            fun part(i: Int) = p[i].toIntOrNull()?.takeIf { it in OFF until MANY }
            fun unit(i: Int) = p[i].toFloatOrNull()?.takeIf { it in 0f..1f }
            return CoverRecipe(part(0) ?: return null, part(1) ?: return null, part(2) ?: return null, part(3) ?: return null, unit(4) ?: return null, p[5].toIntOrNull()?.takeIf { it in SCHEMES.indices } ?: return null, unit(6) ?: return null, unit(7) ?: return null, unit(8) ?: return null, unit(9) ?: return null)
        }

        /**
         * [index] numaralı parçanın sekiz ölçüsü, 0-1. Rastgele çekilseydi bazı parçalar birbirine benzerdi; bu dizi her
         * yeni parçayı öncekilerin boş bıraktığı yere koyar.
         */
        fun measures(index: Int, families: Int): FloatArray = FloatArray(8) { j ->
            val at = 0.5 + (index / families + 1) * STEPS[j] + index % families * 0.37 + j * 0.11
            (at - floor(at)).toFloat()
        }

        private val STEPS: DoubleArray = run {
            var g = 1.0
            repeat(50) { g = (1 + g).pow(1.0 / 9) }
            DoubleArray(8) { (1 / g.pow(it + 1.0)) % 1 }
        }

        /** Ana renkten eşine ve ışığa, derece. */
        private val SCHEMES = listOf(24 to 16, -30 to -18, 52 to 20, -55 to -22, 84 to 14, -88 to -16, 10 to 40, -12 to -44)

        private fun palette(hue: Float, scheme: Int, light: Float): List<Int> {
            val (away, further) = SCHEMES[scheme]
            // Koyu sarı ile zeytin yeşili çamur gibi durur; en yakın temiz renge kayar.
            val h = (hue * 360.0).let { if (it > 60 && it < 130) if (it < 95) 48.0 else 146.0 else it }
            val pair = (h + away + 360).mod(360.0).let { if (it > 95 && it < 132) if (it < 113) 92.0 else 134.0 else it }
            val dark = if (h > 25 && h < 96) h - 26 else if (away > 0) h - 10 else h + 10
            return listOf(tone(0.23 + 0.05 * light, 0.085, dark), tone(0.52 + 0.06 * light, 0.20, h), tone(0.70 + 0.05 * light, 0.18, pair), tone(0.91, 0.085, pair + further))
        }

        /** Gözün eşit aralıklı gördüğü uzaydan ekran rengi. Ekranın gösteremediği doygunluk azaltılır, ton kaymaz. */
        private fun tone(light: Double, strength: Double, degrees: Double): Int {
            val angle = Math.toRadians(degrees)
            var c = strength
            while (true) {
                val a = c * cos(angle)
                val b = c * sin(angle)
                val l = (light + 0.3963 * a + 0.2158 * b).pow(3)
                val m = (light - 0.1056 * a - 0.0639 * b).pow(3)
                val s = (light - 0.0894 * a - 1.2915 * b).pow(3)
                val rgb = listOf(4.0767 * l - 3.3077 * m + 0.2310 * s, -1.2685 * l + 2.6098 * m - 0.3413 * s, -0.0042 * l - 0.7034 * m + 1.7076 * s)
                if (c <= 0.0 || rgb.all { it > -1e-4 && it < 1.0001 }) {
                    return rgb.fold(0xFF) { sum, one ->
                        val v = one.coerceIn(0.0, 1.0)
                        (sum shl 8) or ((if (v < 0.0031308) 12.92 * v else 1.055 * v.pow(1 / 2.4) - 0.055) * 255 + 0.5).toInt().coerceIn(0, 255)
                    }
                }
                c -= 0.004
            }
        }
    }

    /** Addan çıkan sayılar; aynı adla aynı sıra. */
    private class Dice(text: String) {
        private var state = text.fold(-3750763034362895579L) { hash, char -> (hash xor char.code.toLong()) * 1099511628211L }

        fun next(below: Int): Int {
            state += -7046029254386353131L
            var z = state
            z = (z xor (z ushr 30)) * -4658895280553007687L
            z = (z xor (z ushr 27)) * -7723592293110705685L
            return abs((z xor (z ushr 31)) % below).toInt()
        }
    }
}
