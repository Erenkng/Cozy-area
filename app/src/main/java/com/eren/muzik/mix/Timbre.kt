package com.eren.muzik.mix

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * Şarkının sesinin rengi, birkaç sayıyla: tayfın biçimi (pes mi parlak mı, içi dolu mu), bunun ne kadar oynadığı ve
 * vuruşların sertliği. Ölçerken zaten hesaplanan bantlardan çıkar, dosya ikinci kez çözülmez. Tek başına anlamı yoktur;
 * iki şarkıyı karşılaştırmaya yarar.
 */
internal object Timbre {
    /** Yarım oktav arayla ortası bilinen bantlar: örnekleme hızı değişse de aynı yer karşılaştırılır. */
    private val CENTERS = generateSequence(120.0) { it * sqrt(2.0) }.takeWhile { it < 11_500 }.toList()
    private const val SHAPES = 6
    private const val STEP = 5

    /** [bands] saniyede yüz kare, her karede [wide] bandın yüksekliği. [center] bandın ortası, hertz. */
    fun of(bands: FloatArray, wide: Int, from: Int, to: Int, center: (Int) -> Double): List<Float>? {
        val places = CENTERS.map { hz -> (0 until wide).minBy { abs(ln(center(it) / hz)) } }
        // Üst bantları olmayan düşük hızlı dosyada yer yinelenir; karşılaştırılamaz.
        if (places.toSet().size < CENTERS.size || to - from < 1_000) return null
        val frames = (from until to step STEP).toList()
        val sum = DoubleArray(SHAPES)
        val square = DoubleArray(SHAPES)
        val loud = DoubleArray(frames.size)
        var rise = 0.0
        var hits = 0.0
        var bass = 0.0
        frames.forEachIndexed { n, frame ->
            val row = DoubleArray(places.size) { bands[frame * wide + places[it]].toDouble() }
            val mean = row.average()
            loud[n] = mean
            bass += (row[0] + row[1] + row[2]) / 3 - mean
            for (k in 0 until SHAPES) {
                var x = 0.0
                for (i in row.indices) x += (row[i] - mean) * cos(PI * (k + 1) * (i + 0.5) / row.size)
                x /= row.size
                sum[k] += x
                square[k] += x * x
            }
            if (frame > 0) {
                var up = 0.0
                for (i in places) up += (bands[frame * wide + i] - bands[(frame - 1) * wide + i]).coerceAtLeast(0f)
                up /= places.size
                rise += up
                hits += up * up
            }
        }
        val count = frames.size.toDouble()
        val sorted = loud.sorted()
        val shape = List(SHAPES) { sum[it] / count }
        val moves = List(SHAPES) { sqrt((square[it] / count - (sum[it] / count).let { m -> m * m }).coerceAtLeast(0.0)) }
        val swing = sorted[(count * 0.9).toInt()] - sorted[(count * 0.1).toInt()]
        return (shape + moves + listOf(rise / count, sqrt(hits / count), bass / count, swing)).map { it.toFloat() }
    }
}
