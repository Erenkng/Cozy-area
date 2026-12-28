package com.eren.muzik.player

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.sqrt

/** Ses ayarı. [gains] her bandın desibeli, [Equalizer.BANDS] sırasında. */
data class SoundTuning(val on: Boolean = false, val gains: List<Float> = List(Equalizer.BANDS.size) { 0f }) {
    val flat: Boolean get() = !on || gains.all { abs(it) < 0.05f }

    fun save(): String = "${if (on) 1 else 0};" + gains.joinToString(",") { "%.1f".format(java.util.Locale.ROOT, it) }

    companion object {
        fun restore(text: String?): SoundTuning {
            val gains = text?.substringAfter(';')?.split(',')?.map { it.toFloatOrNull()?.takeIf(Float::isFinite) ?: return SoundTuning() } ?: return SoundTuning()
            if (gains.size != Equalizer.BANDS.size) return SoundTuning()
            return SoundTuning(text.startsWith("1;"), gains.map { it.coerceIn(-Equalizer.MOST_DB, Equalizer.MOST_DB) })
        }
    }
}

/** Hazır ayarlar; adları ekranda. */
enum class SoundPreset(vararg gains: Int) {
    FLAT(0, 0, 0, 0, 0, 0, 0, 0),
    BASS(6, 5, 3, 1, 0, 0, 0, 0),
    VOCAL(-2, -2, -1, 2, 4, 3, 1, 0),
    BRIGHT(0, 0, 0, 0, 1, 3, 4, 5),
    ROCK(4, 3, 1, -1, 0, 2, 3, 3),
    ELECTRONIC(5, 4, 1, 0, -1, 1, 3, 4),
    ACOUSTIC(2, 2, 1, 1, 2, 2, 2, 1),
    SMALL_SPEAKER(-6, -2, 3, 3, 2, 1, 0, 0);

    val gains: List<Float> = gains.map(Int::toFloat)
}

/**
 * Sekiz bantlı eşitleyici: iki uçta raf, arada tepe süzgeçleri. Android'in kendi ekolayzırı telefondan telefona
 * değiştiği ve bazılarında hiç olmadığı için hesap burada yapılır. Yükseltilen bant sesi taşırmasın diye bütün ses o
 * kadar kısılır. Düz ayarda örnekler hiç değişmeden geçer.
 */
object Equalizer {
    val BANDS = listOf(60f, 150f, 400f, 1_000f, 2_400f, 5_000f, 9_000f, 14_000f)
    const val MOST_DB = 12f
    private const val OCTAVES = 1.4

    class Filter internal constructor(val b0: Double, val b1: Double, val b2: Double, val a1: Double, val a2: Double) {
        /** Süzgecin [hz]'deki kazancı, desibel. */
        fun gainAt(hz: Double, rate: Int): Double {
            val w = 2 * PI * hz / rate
            val top = hypot(b0 + b1 * cos(w) + b2 * cos(2 * w), b1 * sin(w) + b2 * sin(2 * w))
            val bottom = hypot(1 + a1 * cos(w) + a2 * cos(2 * w), a1 * sin(w) + a2 * sin(2 * w))
            return 20 * log10(top / bottom)
        }
    }

    internal fun filters(gains: List<Float>, rate: Int): List<Filter> = gains.mapIndexedNotNull { i, db ->
        // Örnekleme hızının yarısına yaklaşan bant kurulamaz.
        // Raf köşesinde kazancın yarısını verir; köşe içeri alınır ki bandın kendisi tam kazancı alsın.
        val hz = if (i == 0) BANDS[i] * 1.9f else if (i == gains.lastIndex) BANDS[i] / 1.6f else BANDS[i]
        if (abs(db) < 0.05f || BANDS[i] > rate * 0.45f) return@mapIndexedNotNull null
        val a = 10.0.pow(db / 40.0)
        val w = 2 * PI * hz / rate
        val c = cos(w)
        val s = sin(w)
        if (i == 0 || i == gains.lastIndex) {
            val k = 2 * sqrt(a) * (s / 2 * sqrt(2.0))
            // Alçak ve yüksek raf birbirinin aynasıdır.
            val m = if (i == 0) 1 else -1
            val a0 = (a + 1) + m * (a - 1) * c + k
            Filter(
                a * ((a + 1) - m * (a - 1) * c + k) / a0, m * 2 * a * ((a - 1) - m * (a + 1) * c) / a0, a * ((a + 1) - m * (a - 1) * c - k) / a0,
                -m * 2 * ((a - 1) + m * (a + 1) * c) / a0, ((a + 1) + m * (a - 1) * c - k) / a0,
            )
        } else {
            val alpha = s * sinh(ln(2.0) / 2 * OCTAVES * w / s)
            val a0 = 1 + alpha / a
            Filter((1 + alpha * a) / a0, -2 * c / a0, (1 - alpha * a) / a0, -2 * c / a0, (1 - alpha / a) / a0)
        }
    }

    /** Bütün süzgeçlerin [hz]'deki toplam kazancı; ekrandaki eğri. */
    fun response(gains: List<Float>, hz: Float, rate: Int = 48_000): Float = filters(gains, rate).sumOf { it.gainAt(hz.toDouble(), rate) }.toFloat()

    /** En çok yükselen yerin kazancı; ses bu kadar kısılır. */
    internal fun peak(filters: List<Filter>, rate: Int): Double {
        var most = 0.0
        var hz = 20.0
        while (hz < rate * 0.49) {
            most = maxOf(most, filters.sumOf { it.gainAt(hz, rate) })
            hz *= 1.12
        }
        return most
    }
}

/**
 * Eşitleyicinin çalan sese uygulanması; telefonda ve bilgisayarda aynı. Yeni ayara geçiş 50 milisaniyeye yayılır,
 * çıtlamaz: o sürede eski süzgeçler de hesaplanır.
 */
class EqualizerFlow(
    private val rate: Int, private val channels: Int,
    /** Sesin ne kadar kısılacağı, desibel; verilmezse en çok yükselen bant kadar. */
    private val cutDb: ((List<Equalizer.Filter>) -> Double)? = null,
) {
    private var applied: SoundTuning? = null
    private var filters = emptyList<Equalizer.Filter>()
    private var volume = 1.0

    /** Süzgeç başına kanal başına iki değer. */
    private var memory = DoubleArray(0)
    private var oldFilters = emptyList<Equalizer.Filter>()
    private var oldVolume = 1.0
    private var oldMemory = DoubleArray(0)
    private var fade = 1.0
    private val step = 1.0 / (rate * 0.05)

    /** Ses hiç değişmeyecekse true; örnekler olduğu gibi geçirilebilir. */
    fun idle(wanted: SoundTuning): Boolean {
        if (wanted != applied) adopt(wanted, soft = applied != null)
        return filters.isEmpty() && oldFilters.isEmpty()
    }

    fun one(channel: Int, sample: Double): Double {
        val value = run(filters, memory, channel, sample) * volume
        return if (fade < 1) value * fade + run(oldFilters, oldMemory, channel, sample) * oldVolume * (1 - fade) else value
    }

    /** Bir karenin bütün kanalları bitince. */
    fun endFrame() {
        if (fade >= 1) return
        fade += step
        if (fade >= 1) {
            fade = 1.0
            oldFilters = emptyList()
        }
    }

    private fun adopt(next: SoundTuning, soft: Boolean) {
        applied = next
        if (soft) {
            oldFilters = filters
            oldMemory = memory
            oldVolume = volume
            fade = 0.0
        }
        filters = if (next.flat) emptyList() else Equalizer.filters(next.gains, rate)
        volume = 10.0.pow(-(cutDb?.invoke(filters) ?: Equalizer.peak(filters, rate)) / 20)
        memory = DoubleArray(filters.size * channels * 2)
        // İki yan da düz ise geçiş de yoktur.
        if (filters.isEmpty() && oldFilters.isEmpty() && volume == oldVolume) fade = 1.0
    }

    private fun run(filters: List<Equalizer.Filter>, memory: DoubleArray, channel: Int, input: Double): Double {
        var x = input
        for (i in filters.indices) {
            val f = filters[i]
            val at = (i * channels + channel) * 2
            val y = f.b0 * x + memory[at]
            memory[at] = f.b1 * x - f.a1 * y + memory[at + 1]
            memory[at + 1] = f.b2 * x - f.a2 * y
            x = y
        }
        return x
    }
}
