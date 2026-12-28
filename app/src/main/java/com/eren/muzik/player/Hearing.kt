package com.eren.muzik.player

import kotlin.math.abs
import kotlin.math.pow

/** Kulak testinin sonucu. Telefonda durur; dışarı gitmez, yedeğe girmez. */
data class HearingProfile(
    val on: Boolean = false,
    /** Düzeltmenin ne kadarı uygulansın, 0-100. */
    val amount: Int = USUAL,
    /** [HearingTest.BANDS] sırasında, ilk duyulan seviye (desibel, 0 en yüksek); duyulmadıysa null. */
    val left: List<Double?> = emptyList(),
    val right: List<Double?> = emptyList(),
    /** Testin yapıldığı kulaklık; bilinmiyorsa boş. */
    val device: String = "",
    val day: Long = 0,
) {
    val tested: Boolean get() = left.size == HearingTest.BANDS.size && right.size == HearingTest.BANDS.size

    fun save(): String {
        fun list(all: List<Double?>) = all.joinToString(",") { it?.let { level -> "%.1f".format(java.util.Locale.ROOT, level) } ?: "-" }
        return "${if (on) 1 else 0};$amount;${list(left)};${list(right)};$day;$device"
    }

    companion object {
        const val USUAL = 70

        fun restore(text: String?): HearingProfile {
            val parts = text?.split(';', limit = 6)?.takeIf { it.size == 6 } ?: return HearingProfile()
            fun list(part: String): List<Double?>? = part.split(',').map { one -> if (one == "-") null else one.toDoubleOrNull()?.takeIf(Double::isFinite) ?: return null }
            val left = list(parts[2]) ?: return HearingProfile()
            val right = list(parts[3]) ?: return HearingProfile()
            val found = HearingProfile(parts[0] == "1", parts[1].toIntOrNull()?.coerceIn(0, 100) ?: USUAL, left, right, parts[5], parts[4].toLongOrNull() ?: 0)
            return if (found.tested) found else HearingProfile()
        }
    }
}

/** Testin kuralları ve sonucun ses ayarına çevrilmesi. */
object HearingTest {
    /** Eşitleyicinin bantlarından; 60 Hz kulaklığın oturuşuna ve odanın uğultusuna çok bağlı olduğu için yok. */
    val BANDS = listOf(150f, 400f, 1_000f, 2_400f, 5_000f, 9_000f, 14_000f)

    /** Kolay duyulandan başlanır. */
    val ORDER = listOf(2, 3, 4, 5, 6, 1, 0)

    /** Sağlıklı kulağın kulaklıkta ilk duyduğu seviyeler, dB (ISO 389-8'den ara değerle). Yalnız biçimi kullanılır. */
    private val USUAL = listOf(28.0, 13.0, 5.5, 3.5, 11.0, 18.5, 36.0)
    const val MOST_DB = 9f

    /** Bundan küçük fark ölçüm oynamasıdır. */
    private const val SURE_DB = 4.0

    /**
     * Bir kulağın her bantta ne kadar geç duyduğu, desibel; duyulmayan bantta null. İki kulak aynı ortalamaya göre
     * hesaplanır ki aralarındaki fark kalsın.
     */
    fun losses(profile: HearingProfile): Pair<List<Double?>, List<Double?>> {
        fun over(all: List<Double?>) = all.mapIndexed { i, level -> level?.minus(USUAL[i]) }
        val left = over(profile.left)
        val right = over(profile.right)
        // Kıyas noktası: iki kulağın orta seslerinin iyi yarısı.
        val middle = (left.subList(1, 4) + right.subList(1, 4)).filterNotNull().sorted()
        val base = if (middle.isEmpty()) 0.0 else middle[(middle.size - 1) / 3]
        return left.map { it?.minus(base) } to right.map { it?.minus(base) }
    }

    /** Eşitleyicinin sekiz bandı için kazançlar. */
    fun gains(profile: HearingProfile): Pair<List<Float>, List<Float>> {
        if (!profile.tested) return FLAT to FLAT
        val (left, right) = losses(profile)
        fun gain(all: List<Double?>): List<Float> = listOf(0f) + all.mapIndexed { i, loss ->
            // Hiç duyulmayan en ince ses yükseltilerek duyulmaz; ötekiler sınıra kadar yükselir.
            val late = loss ?: if (i == all.lastIndex) 0.0 else 40.0
            // Pes ses odanın uğultusunda kaybolur: ona yarı güvenilir.
            val trust = if (i == 0) 0.5 else 1.0
            if (late < SURE_DB) 0f else (late * trust * 0.6 * profile.amount / 100).toFloat().coerceIn(0f, MOST_DB)
        }
        return gain(left) to gain(right)
    }

    private val FLAT = List(Equalizer.BANDS.size) { 0f }
}

/**
 * Tek sesin eşiği: sessizlikten başlar, her vuruşta yükselir, duyunca dokunulur. İkinci turda daha yakından ve daha küçük
 * adımla sorulur; iki tur tutmazsa üçüncüsü yapılır.
 */
class ThresholdSearch {
    private val heard = mutableListOf<Double>()
    private var step = 4.0

    /** Şimdiki vuruşun seviyesi, desibel. */
    var level = START
        private set
    var done = false
        private set

    /** Bitince: ilk duyulan seviye, duyulmadıysa null. */
    val result: Double? get() = if (heard.isEmpty()) null else heard.takeLast(2).average()

    /** Vuruş çaldı, dokunulmadı. Artık yükselemiyorsa tur biter. */
    fun silent() {
        if (done) return
        if (level + step > LOUDEST) done = true else level += step
    }

    /** [before] dokunuş yeni vuruşun başına denk geldi: duyulan bir öncekiydi. */
    fun hears(before: Boolean = false) {
        if (done) return
        heard += if (before) (level - step).coerceAtLeast(START) else level
        val settled = heard.size >= 2 && abs(heard[heard.size - 1] - heard[heard.size - 2]) <= 6
        if (settled || heard.size >= 3) {
            done = true
            return
        }
        step = 2.0
        level = (heard.last() - 12).coerceAtLeast(START)
    }

    /** Ses daha başlamadan dokunuldu: tur baştan. */
    fun early() {
        level = if (heard.isEmpty()) START else (heard.last() - 12).coerceAtLeast(START)
    }

    companion object {
        const val START = -92.0

        /** Yarım sesteki telefonda bile rahatsız etmeyecek en yüksek seviye. */
        const val LOUDEST = -14.0
    }
}

/** Testin bütünü: önce sol, sonra sağ kulak. */
class HearingRun {
    private val left = arrayOfNulls<Double>(HearingTest.BANDS.size)
    private val right = arrayOfNulls<Double>(HearingTest.BANDS.size)
    var turn = 0
        private set
    var search = ThresholdSearch()
        private set
    val total = HearingTest.BANDS.size * 2
    val done: Boolean get() = turn >= total
    val rightEar: Boolean get() = turn >= HearingTest.BANDS.size
    val band: Int get() = HearingTest.ORDER[turn.coerceAtMost(total - 1) % HearingTest.BANDS.size]
    val hz: Float get() = HearingTest.BANDS[band]

    /** Biten sesten ötekine geçer. */
    fun settle() {
        if (done || !search.done) return
        store(search.result)
    }

    /** "Duymuyorum". */
    fun skip() {
        if (!done) store(null)
    }

    private fun store(level: Double?) {
        (if (rightEar) right else left)[band] = level
        turn++
        search = ThresholdSearch()
    }

    fun profile(device: String, day: Long) = HearingProfile(true, HearingProfile.USUAL, left.toList(), right.toList(), device, day)
}

/** İki kulağa ayrı eşitleyici. */
class HearingFlow(private val rate: Int, private val channels: Int) {
    private var applied: HearingProfile? = null
    private var cut = 0.0
    private val ears = Array(2) { EqualizerFlow(rate, 1) { cut } }
    private var tunings = arrayOf(SoundTuning(), SoundTuning())

    fun idle(wanted: HearingProfile): Boolean {
        if (wanted != applied) {
            applied = wanted
            val (left, right) = if (wanted.on) HearingTest.gains(wanted) else HearingTest.gains(HearingProfile())
            // Tek kanallı seste iki kulağın ortası.
            val both = if (channels > 1) listOf(left, right) else listOf(left.zip(right) { a, b -> (a + b) / 2 })
            // İki kulak aynı kadar kısılır; yarısı sınırlayıcıya kalır ki açınca ses belirgin düşmesin.
            cut = both.maxOf { Equalizer.peak(Equalizer.filters(it, rate), rate) } * 0.5
            both.forEachIndexed { i, gains -> tunings[i] = SoundTuning(gains.any { it != 0f }, gains) }
        }
        var idle = true
        for (i in 0 until channels) if (!ears[i].idle(tunings[i])) idle = false
        return idle && cut == 0.0
    }

    fun pass(frame: DoubleArray) {
        for (i in 0 until channels) {
            frame[i] = limit(ears[i].one(0, frame[i]) / FULL) * FULL
            ears[i].endFrame()
        }
    }

    private companion object { const val FULL = 32_768.0 }
}

/** Test sesinin desibeli genliğe. */
fun amplitude(db: Double): Double = 10.0.pow(db / 20)
