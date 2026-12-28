package com.eren.muzik.player

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow

/** Kulak testinin sonucu. Telefonda durur; dışarı gitmez, yedeğe girmez. */
data class HearingProfile(
    val on: Boolean = false,
    /** Hesaplanan düzeltmenin ne kadarı uygulansın, 0-100. */
    val amount: Int = USUAL,
    /** [HearingTest.BANDS] sırasında, ilk duyulan seviye (desibel, 0 en yüksek); duyulmadıysa null. */
    val left: List<Double?> = emptyList(),
    val right: List<Double?> = emptyList(),
    /** Testin yapıldığı kulaklık; bilinmiyorsa boş. */
    val device: String = "",
    val day: Long = 0,
    /** Tekrar sorulan ses aynı çıktı, boşa basılmadı. */
    val steady: Boolean = true,
) {
    val tested: Boolean get() = left.size == HearingTest.BANDS.size && right.size == HearingTest.BANDS.size

    fun save(): String {
        fun list(all: List<Double?>) = all.joinToString(",") { it?.let { level -> "%.1f".format(java.util.Locale.ROOT, level) } ?: "-" }
        return "${if (on) 1 else 0};$amount;${list(left)};${list(right)};$day;${if (steady) 1 else 0};$device"
    }

    companion object {
        /** Cihaz kullanmaya alışık olmayanlar formülün verdiğinden biraz azını sever (NAL-NL2 düzeltmeleri, CAM2 denemeleri). */
        const val USUAL = 75

        fun restore(text: String?): HearingProfile {
            val parts = text?.split(';', limit = 7)?.takeIf { it.size == 7 } ?: return HearingProfile()
            fun list(part: String): List<Double?>? = part.split(',').map { one -> if (one == "-") null else one.toDoubleOrNull()?.takeIf(Double::isFinite) ?: return null }
            val left = list(parts[2]) ?: return HearingProfile()
            val right = list(parts[3]) ?: return HearingProfile()
            val found = HearingProfile(parts[0] == "1", parts[1].toIntOrNull()?.coerceIn(0, 100) ?: USUAL, left, right, parts[6], parts[4].toLongOrNull() ?: 0, parts[5] == "1")
            return if (found.tested) found else HearingProfile()
        }
    }
}

/** Testin sesleri ve sonucun ses ayarına çevrilmesi. Kaynaklar docs/mimari.md 0.46.0 bölümünde. */
object HearingTest {
    /** Odyometrinin frekansları. */
    val BANDS = listOf(250f, 500f, 1_000f, 2_000f, 4_000f, 6_000f, 8_000f)

    /** Önce 1000 Hz, sonra inceler; 1000 Hz yeniden sorulur, en son kalınlar. */
    val ORDER = listOf(2, 3, 4, 5, 6, 2, 1, 0)

    /** Sağlıklı genç kulağın kulaklıkta eşikleri, dB SPL (HDA 200 için ANSI S3.6-2010 / ISO 389-8). */
    internal val USUAL = listOf(18.0, 11.0, 5.5, 4.5, 9.5, 17.0, 17.5)

    /** NAL-R'nin frekans sabitleri. 1000 Hz'in +1'i alınmaz: iyi duyan kulakta hiçbir şey açılmasın. */
    private val SHAPE = listOf(-17.0, -8.0, 0.0, -1.0, -2.0, -2.0, -2.0)
    const val MOST_DB = 10f

    /** Testin adımı 5 dB'dir: bu kadarlık fark kayıp sayılmaz. */
    private const val STEP_DB = 5.0

    /** Duyulmayan ses için varsayılan kayıp. */
    const val UNHEARD_DB = 45.0

    /**
     * Her bantta sağlıklı kulağa göre kayıp, desibel; duyulmadıysa null. Telefonla kulaklığın gerçek ses düzeyi
     * bilinmediği için sıfır noktası kişinin kendi en iyi orta sesleridir (biyolojik ayar): genel bir kayıp ölçülemez,
     * sesler ve kulaklar arasındaki fark ölçülür.
     */
    fun losses(profile: HearingProfile): Pair<List<Double?>, List<Double?>> {
        fun over(all: List<Double?>) = all.mapIndexed { i, level -> level?.minus(USUAL[i]) }
        val left = over(profile.left)
        val right = over(profile.right)
        val middle = (left.subList(1, 4) + right.subList(1, 4)).filterNotNull().sorted()
        // Tek bir şanslı dokunuş sıfırı kaydırmasın: en iyi ikincisi.
        val base = if (middle.isEmpty()) 0.0 else middle[minOf(1, middle.lastIndex)]
        return left.map { it?.minus(base) } to right.map { it?.minus(base) }
    }

    /**
     * NAL-R: açma(f) = 0,05 × (K500 + K1000 + K2000) + 0,31 × K(f) + sabit(f). Kaybın tamamı değil kabaca üçte biri
     * açılır; fazlası konuşmayı ve müziği rahatsız edici yapar.
     */
    fun prescribed(losses: List<Double?>): List<Double> {
        val heard = losses.map { (it ?: UNHEARD_DB).let { loss -> if (loss <= STEP_DB) 0.0 else loss } }
        val all = 0.05 * (heard[1] + heard[2] + heard[3])
        return heard.mapIndexed { i, loss -> (all + 0.31 * loss + SHAPE[i]).coerceAtLeast(0.0) }
    }

    /** Eşitleyicinin sekiz bandı için kazançlar. */
    fun gains(profile: HearingProfile): Pair<List<Float>, List<Float>> {
        if (!profile.tested) return FLAT to FLAT
        val (left, right) = losses(profile)
        fun gain(all: List<Double?>): List<Float> {
            val wanted = prescribed(all)
            return Equalizer.BANDS.map { hz ->
                // Ölçülen aralığın altı ve üstü için kanıt yok: 60 Hz'e dokunulmaz, 14 kHz yarım açılır.
                val db = if (hz < 100) 0.0 else between(wanted, hz) * if (hz > 10_000) 0.5 else 1.0
                (db * profile.amount / 100).toFloat().coerceIn(0f, MOST_DB)
            }
        }
        return gain(left) to gain(right)
    }

    /** Ölçülen bantların arası; frekans kulağın duyduğu gibi oranla. */
    private fun between(all: List<Double>, hz: Float): Double {
        if (hz <= BANDS.first()) return all.first()
        val next = BANDS.indexOfFirst { it >= hz }
        if (next < 0) return all.last()
        val part = ln(hz / BANDS[next - 1]) / ln(BANDS[next] / BANDS[next - 1])
        return all[next - 1] + (all[next] - all[next - 1]) * part
    }

    private val FLAT = List(Equalizer.BANDS.size) { 0f }
}

/**
 * Tek sesin eşiği, değiştirilmiş Hughson-Westlake yöntemiyle (ISO 8253-1, yükselen yöntem): önce ses tanıtılır; duyulunca
 * 10 dB inilir, duyulmayınca 5 dB çıkılır. Eşik, çıkarken üç denemenin ikisinde duyulan en düşük düzeydir. Tutmazsa beş
 * denemeye uzar, üçü aynı olmalıdır.
 */
class ThresholdSearch(start: Double) {
    private val rises = mutableListOf<Double>()
    private var known = false
    private var rising = false

    /** Şimdiki sesin seviyesi, desibel. */
    var level = start.coerceIn(QUIETEST, LOUDEST)
        private set
    var done = false
        private set

    /** Bitince: eşik, hiç duyulmadıysa null. */
    var result: Double? = null
        private set

    /** Cevaplar aynı düzeyde buluşmadıysa false; o zaman [result] ortancadır. */
    var agreed = true
        private set

    fun answer(heard: Boolean) {
        if (done) return
        if (heard) {
            known = true
            if (rising) {
                rises += level
                val same = rises.count { it == level }
                if (same >= 2 && rises.size <= 3 || same >= 3) return finish(level)
                if (rises.size >= 5) {
                    agreed = false
                    return finish(rises.sorted()[2])
                }
            }
            // En kısık ses bile duyuluyorsa daha aşağısı ölçülemez.
            if (level <= QUIETEST) return finish(level)
            rising = false
            // İlk çıkıştan sonra 5 dB inmek yeter: test kısalır, sonuç değişmez.
            level = (level - if (rises.isEmpty()) 10 else 5).coerceAtLeast(QUIETEST)
        } else {
            if (level >= LOUDEST) return finish(rises.minOrNull())
            rising = known
            level = (level + if (known) 5 else 10).coerceAtMost(LOUDEST)
        }
    }

    private fun finish(found: Double?) {
        result = found
        done = true
    }

    companion object {
        const val QUIETEST = -100.0

        /** Yarım sesteki telefonda bile rahatsız etmeyecek en yüksek seviye. */
        const val LOUDEST = -15.0
        const val FIRST = -60.0
    }
}

/** Testin bütünü: önce sol, sonra sağ kulak. */
class HearingRun {
    private class Ear(val levels: Array<Double?> = arrayOfNulls(HearingTest.BANDS.size), var drift: Double = 0.0)

    private val left = Ear()
    private val right = Ear()
    private val each = HearingTest.ORDER.size
    private var unsure = 0
    private var asked = 0
    private var wrong = 0
    var turn = 0
        private set
    var search = ThresholdSearch(ThresholdSearch.FIRST)
        private set
    val total = each * 2
    val done: Boolean get() = turn >= total
    val rightEar: Boolean get() = turn >= each
    val band: Int get() = HearingTest.ORDER[turn.coerceAtMost(total - 1) % each]
    val hz: Float get() = HearingTest.BANDS[band]
    private val ear get() = if (rightEar) right else left

    fun answer(heard: Boolean) {
        if (done) return
        asked++
        search.answer(heard)
        if (!search.done) return
        if (!search.agreed) unsure++
        val before = ear.levels[band]
        val found = search.result
        // 1000 Hz'in ikinci sorulması: iyi olanı kalır, fark güvenin ölçüsüdür.
        if (turn % each == AGAIN) {
            ear.drift = if (before != null && found != null) abs(before - found) else if (before == found) 0.0 else 99.0
            if (before != null && (found == null || before < found)) return next()
        }
        ear.levels[band] = found
        next()
    }

    /** Ses yokken dokunuldu. */
    fun falseTap() { wrong++ }

    private fun next() {
        turn++
        if (done) return
        // Komşu sesin kaybına göre beklenen eşiğin biraz üstünden: neyi dinleyeceği belli olsun.
        val near = HearingTest.BANDS.indices.filter { ear.levels[it] != null }.minByOrNull { abs(it - band) }
        val late = if (near != null) ear.levels[near]!! - HearingTest.USUAL[near] else left.levels[2]?.minus(HearingTest.USUAL[2])
        search = ThresholdSearch(if (late == null) ThresholdSearch.FIRST else late + HearingTest.USUAL[band] + 15)
    }

    /** Yeniden sorulan ses 5 dB içinde aynı çıktı, boşa basış az, sesler çoğunlukla karara bağlandı. */
    val steady: Boolean get() = left.drift <= 5 && right.drift <= 5 && wrong <= maxOf(3, asked / 5) && unsure <= 2

    fun profile(device: String, day: Long) = HearingProfile(steady, HearingProfile.USUAL, left.levels.toList(), right.levels.toList(), device, day, steady)

    private companion object {
        /** [HearingTest.ORDER] içinde 1000 Hz'in ikinci yeri. */
        const val AGAIN = 5
    }
}

/** İki kulağa ayrı eşitleyici. */
class HearingFlow(private val rate: Int, private val channels: Int) {
    private var applied: HearingProfile? = null
    private var cut = 0.0
    private val ears = Array(2) { EqualizerFlow(rate, 1) { cut } }
    private var tunings = arrayOf(SoundTuning(), SoundTuning())
    private val limiter = PeakLimiter(rate)

    /** Sınırlayıcı sesi birkaç milisaniye geciktirir; açılıp kapanırken geçiş erir, çıtlamaz. */
    private var part = 0.0
    private var works = false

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
        works = !idle || cut != 0.0
        return !works && part == 0.0
    }

    fun pass(frame: DoubleArray) {
        val l = ears[0].one(0, frame[0]) / FULL
        ears[0].endFrame()
        val r = if (channels > 1) ears[1].one(0, frame[1]) / FULL else l
        if (channels > 1) ears[1].endFrame()
        limiter.pass(l, r)
        part = if (works) (part + step).coerceAtMost(1.0) else (part - step).coerceAtLeast(0.0)
        frame[0] = (l + (limiter.outLeft - l) * part).coerceIn(-1.0, 1.0) * FULL
        if (channels > 1) frame[1] = (r + (limiter.outRight - r) * part).coerceIn(-1.0, 1.0) * FULL
    }

    private val step = 1.0 / (rate * 0.05)

    private companion object { const val FULL = 32_768.0 }
}

/** Test sesinin desibeli genliğe. */
fun amplitude(db: Double): Double = 10.0.pow(db / 20)
