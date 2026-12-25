package com.eren.muzik.player

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.tan

/** Şarkının ölçülen ses yüksekliği. [lufs] kulağa göre ortalama, [peakDb] en yüksek örnek. */
data class Loudness(val lufs: Double, val peakDb: Double) {
    companion object {
        /** Ölçülemeyen ya da sessiz dosya: bir daha denenmez, sesi değiştirilmez. */
        const val UNKNOWN = -70.0

        /** Hiç ölçüm yokken varsayılan: günümüz kayıtlarının alışılmış yüksekliği. */
        const val USUAL = -9.5
    }
}

/** Bütün şarkıların getirileceği yükseklik. */
enum class LevelTarget(val lufs: Double?) { OFF(null), QUIET(-19.0), NORMAL(-14.0), LOUD(-11.0) }

/** Hangi şarkı ne kadar yükselir ya da alçalır; desibel. */
object Leveling {
    private const val HEADROOM_DB = 1.0
    private const val MOST_DB = 12.0

    /** Yükseltirken en yüksek örnek -1 dB'yi geçmez; alçaltmada sınır yoktur. */
    fun gain(sound: Loudness, target: LevelTarget): Double {
        val wanted = (target.lufs ?: return 0.0) - sound.lufs
        if (sound.lufs <= Loudness.UNKNOWN) return 0.0
        return if (wanted <= 0) wanted else minOf(wanted, MOST_DB, (-HEADROOM_DB - sound.peakDb).coerceAtLeast(0.0))
    }

    /** Albüm sırayla çalınırken bütün şarkılar aynı kazancı alır; aralarındaki fark sanatçının istediği gibi kalır. */
    fun album(songs: List<Pair<Loudness, Long>>): Loudness? {
        val known = songs.filter { it.first.lufs > Loudness.UNKNOWN && it.second > 0 }.ifEmpty { return null }
        val power = known.sumOf { (sound, ms) -> 10.0.pow(sound.lufs / 10) * ms } / known.sumOf { it.second }
        return Loudness(10 * log10(power), known.maxOf { it.first.peakDb })
    }

    /** Ölçülmemiş şarkı için: kitaplığın ortancası. Böylece ölçülenlerin arasında bağırmaz. */
    fun usual(measured: List<Double>): Loudness {
        val known = measured.filter { it > Loudness.UNKNOWN }.sorted()
        // Tepesi bilinmediği için yükseltilmez.
        return Loudness(if (known.isEmpty()) Loudness.USUAL else known[known.size / 2], 0.0)
    }
}

/**
 * ITU-R BS.1770: ses kulağın duyarlığına göre süzülür, 400 milisaniyelik bloklara bölünür; sessiz bloklar
 * (-70'in ve ortalamanın 10 altı) sayılmadan ortalaması alınır.
 */
class LoudnessMeter(private val rate: Int, private val channels: Int) {
    private val shelf = shelf(rate)
    private val pass = highPass(rate)
    private val memory = DoubleArray(channels * 4)

    /** Onda bir saniyelik parçaların gücü; blok dört parçadır, yüzde 75 örtüşür. */
    private var parts = DoubleArray(4_096)
    private var count = 0
    private val partSize = rate / 10
    private var sum = 0.0
    private var filled = 0
    private var peak = 0.0

    val seconds: Double get() = count / 10.0

    /** Örnekler -1 ile 1 arası, kanallar iç içe. */
    inline fun add(frames: Int, sample: (Int) -> Double) {
        var at = 0
        for (frame in 0 until frames) {
            for (channel in 0 until channelCount) one(channel, sample(at++))
            next()
        }
    }

    @PublishedApi internal val channelCount get() = channels

    @PublishedApi
    internal fun one(channel: Int, x: Double) {
        val size = abs(x)
        if (size > peak) peak = size
        // Altı kanallıda bas kanalı sayılmaz, arka kanallar 1,5 dB ağır gelir.
        if (channels >= 6 && channel == 3) return
        val i = channel * 4
        val y = shelf.b0 * x + memory[i]
        memory[i] = shelf.b1 * x - shelf.a1 * y + memory[i + 1]
        memory[i + 1] = shelf.b2 * x - shelf.a2 * y
        val z = pass.b0 * y + memory[i + 2]
        memory[i + 2] = pass.b1 * y - pass.a1 * z + memory[i + 3]
        memory[i + 3] = pass.b2 * y - pass.a2 * z
        sum += z * z * if (channels >= 6 && channel >= 4) 1.41 else 1.0
    }

    @PublishedApi
    internal fun next() {
        if (++filled < partSize) return
        if (count == parts.size) parts = parts.copyOf(count * 2)
        parts[count++] = sum / partSize
        sum = 0.0
        filled = 0
    }

    fun result(): Loudness {
        fun lufs(power: Double) = -0.691 + 10 * log10(power + 1e-20)
        val blocks = DoubleArray((count - 3).coerceAtLeast(0)) { (parts[it] + parts[it + 1] + parts[it + 2] + parts[it + 3]) / 4 }
        fun mean(above: Double): Double? {
            var total = 0.0
            var kept = 0
            for (power in blocks) if (lufs(power) > above) {
                total += power
                kept++
            }
            return if (kept == 0) null else total / kept
        }
        val first = mean(-70.0) ?: return Loudness(Loudness.UNKNOWN, 0.0)
        val last = mean(maxOf(-70.0, lufs(first) - 10)) ?: first
        return Loudness(lufs(last), 20 * log10(peak + 1e-9))
    }

    private companion object {
        // Süzgeçler standartta 48 kHz için verilir; buradaki karşılıkları her hızda aynı eğriyi kurar.
        fun shelf(rate: Int): Equalizer.Filter {
            val k = tan(PI * 1681.974450955533 / rate)
            val q = 0.7071752369554196
            val high = 10.0.pow(3.999843853973347 / 20)
            val band = high.pow(0.4996667741545416)
            val a0 = 1 + k / q + k * k
            return Equalizer.Filter((high + band * k / q + k * k) / a0, 2 * (k * k - high) / a0, (high - band * k / q + k * k) / a0, 2 * (k * k - 1) / a0, (1 - k / q + k * k) / a0)
        }

        fun highPass(rate: Int): Equalizer.Filter {
            val k = tan(PI * 38.13547087602444 / rate)
            val q = 0.5003270373238773
            val a0 = 1 + k / q + k * k
            return Equalizer.Filter(1.0, -2.0, 1.0, 2 * (k * k - 1) / a0, (1 - k / q + k * k) / a0)
        }
    }
}
