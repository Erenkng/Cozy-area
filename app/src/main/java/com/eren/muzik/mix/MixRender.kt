package com.eren.muzik.mix

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

/** Şarkının bir parçası: 48 kHz, iki kanal iç içe. [start] ilk karenin şarkıdaki yeri. */
class Pcm(val samples: ShortArray, val start: Long) {
    val frames get() = samples.size / 2
    val end get() = start + frames

    companion object {
        const val RATE = 48_000
    }
}

/**
 * Hazır karışım. [sound] gidenin [from] karesinden başlar, [length] kare sürer; sonundaki [BLEND] kare gelenin
 * devamıdır ve canlı sese yumuşak bağlanmak içindir. [markA] ve [markB] iki şarkının bağlanma yerinden hemen önceki
 * örnekleridir: oynatıcıdaki sesle karşılaştırılıp yer örneği örneğine bulunur.
 */
class Mix(val sound: ShortArray, val from: Long, val length: Int, val join: Long, val markA: ShortArray, val markB: ShortArray) {
    companion object {
        const val BLEND = 720

        /** İşaretin boyu ve bağlanma yerinden ne kadar önce başladığı, kare. */
        const val MARK = 4_096
        const val MARK_LEAD = 12_000
    }
}

object MixRender {
    private const val TAPS = 16
    private const val PHASES = 256
    private const val BASS_HZ = 180.0
    private const val CEILING = 0.97

    /** Pencereli sinc: örneklerin arasındaki değer. */
    private val table = Array(PHASES + 1) { phase ->
        val part = phase / PHASES.toDouble()
        DoubleArray(TAPS) { tap ->
            val x = tap - (TAPS / 2 - 1) - part
            val w = 0.5 + 0.5 * cos(PI * x / (TAPS / 2))
            if (abs(x) >= TAPS / 2) 0.0 else if (abs(x) < 1e-9) 1.0 else sin(PI * x) / (PI * x) * w
        }.let { taps -> taps.sum().let { sum -> DoubleArray(TAPS) { i -> taps[i] / sum } } }
    }

    private class Deck(private val pcm: Pcm, private val gain: Double) {
        private val low = DoubleArray(4)
        val out = DoubleArray(2)
        val bass = DoubleArray(2)

        /** Şarkının [at] karesindeki (kesirli) değer ve onun bas kısmı. */
        fun read(at: Double) {
            val place = at - pcm.start
            val whole = floor(place).toInt()
            val taps = table[((place - whole) * PHASES).roundToInt()]
            for (channel in 0..1) {
                var sum = 0.0
                for (tap in 0 until TAPS) {
                    val i = whole + tap - (TAPS / 2 - 1)
                    if (i in 0 until pcm.frames) sum += pcm.samples[2 * i + channel] * taps[tap]
                }
                val x = sum / 32_768 * gain
                out[channel] = x
                val y = B0 * x + low[2 * channel]
                low[2 * channel] = B1 * x - A1 * y + low[2 * channel + 1]
                low[2 * channel + 1] = B2 * x - A2 * y
                bass[channel] = y
            }
        }

        private companion object {
            val k = tan(PI * BASS_HZ / Pcm.RATE)
            val a0 = 1 + k * 1.41421356 + k * k
            val B0 = k * k / a0
            val B1 = 2 * B0
            val B2 = B0
            val A1 = 2 * (k * k - 1) / a0
            val A2 = (1 - k * 1.41421356 + k * k) / a0
        }
    }

    /** Kesimi yürüyen süzgeç; ne kadar hızlı oynatılırsa oynatılsın kararlıdır. */
    private class Sweep {
        private val state = DoubleArray(4)
        private var g = 0.0
        private var hz = -1.0
        fun tune(to: Double) {
            if (abs(to - hz) < hz * 0.002) return
            hz = to
            g = tan(PI * to / Pcm.RATE)
        }

        /** Kesimin altı; üstü [x]'ten çıkarılarak değil [high] ile alınır. */
        var high = 0.0
        fun low(channel: Int, x: Double): Double {
            val i = 2 * channel
            val a1 = 1 / (1 + g * (g + 1.41421356))
            val v3 = x - state[i + 1]
            val v1 = a1 * state[i] + g * a1 * v3
            val v2 = state[i + 1] + g * a1 * state[i] + g * g * a1 * v3
            state[i] = 2 * v1 - state[i]
            state[i + 1] = 2 * v2 - state[i + 1]
            high = x - 1.41421356 * v1 - v2
            return v2
        }
    }

    private fun smooth(x: Double) = x.coerceIn(0.0, 1.0).let { it * it * (3 - 2 * it) }

    /** [gainA] ve [gainB] eşit sesin kazançları, desibel. Parçalar karışımı ve öncesindeki yarım saniyeyi kapsamalı. */
    fun render(plan: MixPlan, a: Pcm, b: Pcm, gainA: Double, gainB: Double): Mix {
        val rate = Pcm.RATE.toDouble()
        val length = (plan.length * rate).roundToInt()
        val from = (plan.from * rate).roundToInt().toLong()
        val join = (plan.join * rate).roundToInt().toLong()
        val going = Deck(a, 10.0.pow(gainA / 20))
        val coming = Deck(b, 10.0.pow(gainB / 20))
        val total = length + Mix.BLEND
        val sound = DoubleArray(total * 2)
        val thin = Sweep()
        val open = Sweep()
        // Yankı: gidenin son vuruşu yarım vuruş arayla söner.
        val line = if (plan.style.cuts) DoubleArray(2 * (plan.periodA / 2 * rate).roundToInt()) else null
        val cut = length / 2
        // Bas süzgeci otursun diye biraz önceden başlanır; o kısım yazılmaz.
        for (n in -WARM until total) {
            val t = n / rate
            val beat = if (n < 0) 0.0 else plan.beatAt(t)
            val x = if (plan.beats == 0) t / plan.fade else beat / plan.beats
            val placeA = if (plan.style.cuts && n >= 0) from + played(plan, n, cut, rate) else if (plan.beats == 0 || n < 0) from + n.toDouble() else from + beat * plan.periodA * rate
            // Sonu tam [join]'e denk gelir: gelen, kendi hızında, örneği örneğine canlı sese bağlanır.
            val placeB = if (n >= length) (join + (n - length)).toDouble() else if (plan.beats == 0) join - length + n.toDouble() else if (n < 0) join - plan.beats * plan.periodB * rate + n else join - (plan.beats - beat) * plan.periodB * rate
            going.read(placeA)
            coming.read(placeB)
            if (n < 0) continue
            val fade = smooth(if (plan.beats == 0) x else (x - 0.08) / 0.84) * PI / 2
            val highA = cos(fade)
            val highB = sin(fade)
            // Bas bir vuruşta el değiştirir: iki bas üst üste binince ses bulanır.
            val swap = if (plan.beats == 0) smooth((x - 0.35) / 0.3) * PI / 2 else smooth((beat - (plan.beats / 2 - 0.5))) * PI / 2
            val lowA = cos(swap)
            val lowB = sin(swap)
            if (line != null) {
                // Kesime doğru gidenin altı boşalır, kesimde susar; gelen aynı örnekte bütün gücüyle girer.
                val roll = plan.style == MixStyle.ROLL
                val brake = plan.style == MixStyle.BRAKE
                thin.tune(30 * (if (roll) 34.0 else if (brake) 1.0 else 14.0).pow(smooth(x * 2)))
                // Döngüde yalnız son çeyrekler, duran plakta hiçbir şey yankılanmaz.
                val send = if (brake) 0.0 else if (n in cut - (plan.periodA * (if (roll) 0.5 else 1.0) * rate).toInt() until cut) (if (roll) 0.5 else 1.0) else 0.0
                // Duran plağın son sesi kesilmeden söner.
                val dry = (1 - smooth((n - cut + EDGE / 2) / EDGE)) * (if (brake) 1 - smooth(((n - cut) / rate / plan.periodA + 0.45) / 0.45) else if (roll) seam(plan, n, cut, rate) else 1.0)
                val drop = smooth((n - cut + EDGE) / EDGE)
                val tail = if (n < cut) 0.0 else 0.85 * (1 - smooth((x - 0.5) * 2))
                for (c in 0..1) {
                    thin.low(c, going.out[c])
                    val wet = smooth(x * 5)
                    val a = going.out[c] * (1 - wet) + thin.high * wet
                    val i = (2 * n + c) % line.size
                    val back = line[i]
                    line[i] = a * send + back * 0.62
                    sound[2 * n + c] = if (n >= length) coming.out[c] else a * dry + back * tail + coming.out[c] * drop
                }
                continue
            }
            // Giden, ikinci yarıda incelerek uzaklaşır; gelen, başta perdenin arkasından gelir gibi boğuk açılır.
            val away = smooth((x - 0.45) / 0.15)
            // Ölçü başı kesin değilken gelen, davulu duyulmadan süzgeç arkasında bekler.
            val near = if (plan.style == MixStyle.SOFT) smooth((x - 0.5) / 0.2) else smooth((x - 0.25) / 0.2)
            thin.tune(30 * 30.0.pow(smooth((x - 0.45) / 0.55)))
            if (plan.style == MixStyle.SOFT) open.tune(320 * 40.0.pow(((x - 0.3) / 0.4).coerceIn(0.0, 1.0))) else open.tune(500 * 30.0.pow((x / 0.45).coerceIn(0.0, 1.0)))
            for (c in 0..1) {
                val a = (going.out[c] - going.bass[c]) * highA + going.bass[c] * lowA
                val b = if (n >= length) coming.out[c] else (coming.out[c] - coming.bass[c]) * highB + coming.bass[c] * lowB
                thin.low(c, a)
                val dull = open.low(c, b)
                sound[2 * n + c] = if (n >= length) b else a * (1 - away) + thin.high * away + dull * (1 - near) + b * near
            }
        }
        limit(sound)
        return Mix(ShortArray(total * 2) { (sound[it] * 32_768).roundToInt().coerceIn(-32_768, 32_767).toShort() }, from, length, join, mark(a, from), mark(b, join))
    }

    /**
     * Kesimli geçişte gidenin [n]'inci karede okunan yeri, [MixPlan.from]'dan. Döngü: ilk vuruş olduğu gibi, ikinci onun
     * yinelenmesi, üçüncü ilk yarının iki kez, dördüncü ilk çeyreğin dört kez çalınması. Plak: son iki vuruşta hız sıfıra iner.
     */
    private fun played(plan: MixPlan, n: Int, cut: Int, rate: Double): Double {
        val beat = plan.periodA * rate
        if (n >= cut) return n.toDouble()
        return when (plan.style) {
            MixStyle.ROLL -> {
                val b = n / beat
                when {
                    b < 1 -> n.toDouble()
                    b < 2 -> (b - 1) * beat
                    b < 3 -> (b - 2).mod(0.5) * beat
                    else -> (b - 3).mod(0.25) * beat
                }
            }
            MixStyle.BRAKE -> {
                val start = cut - 2 * beat
                if (n < start) n.toDouble() else ((n - start) / (2 * beat)).let { t -> start + 2 * beat * (t - t.pow(2.4) / 2.4) }
            }
            else -> n.toDouble()
        }
    }

    /** Döngünün ek yerleri üç milisaniyede kısılıp açılır; çıtlamaz. */
    private fun seam(plan: MixPlan, n: Int, cut: Int, rate: Double): Double {
        val b = n / (plan.periodA * rate)
        if (b < 0.9 || n >= cut) return 1.0
        val piece = if (b < 2) 1.0 else if (b < 3) 0.5 else 0.25
        val away = minOf(b.mod(piece), piece - b.mod(piece)) * plan.periodA
        return smooth(away / 0.003)
    }

    private fun mark(pcm: Pcm, at: Long) = ((at - Mix.MARK_LEAD - pcm.start) * 2).toInt().let { i -> ShortArray(Mix.MARK * 2) { pcm.samples.getOrElse(i + it) { 0 } } }

    /** Tepeler taşmasın: taşan yerin çevresi beş milisaniyede yumuşakça kısılır. */
    private fun limit(sound: DoubleArray) {
        val frames = sound.size / 2
        val gain = DoubleArray(frames) { 1.0 }
        var any = false
        for (n in 0 until frames) {
            val peak = maxOf(abs(sound[2 * n]), abs(sound[2 * n + 1]))
            if (peak <= CEILING) continue
            any = true
            for (i in maxOf(0, n - REACH)..minOf(frames - 1, n + REACH)) {
                val wanted = 1 - (1 - CEILING / peak) * (0.5 + 0.5 * cos(PI * (i - n) / (REACH + 1)))
                if (wanted < gain[i]) gain[i] = wanted
            }
        }
        if (any) for (i in sound.indices) sound[i] *= gain[i / 2]
    }

    private const val REACH = 240
    private const val WARM = 4_800

    /** Yankılı geçişte kesimin yumuşaklığı, kare: 6 milisaniye. */
    private const val EDGE = 288.0
}
