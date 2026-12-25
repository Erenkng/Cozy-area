package com.eren.muzik.mix

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan
import kotlin.random.Random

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
        val room = if (plan.style in HALL) Room() else null
        val clean = Sweep().also { it.tune(260.0) }
        val swirl = if (plan.style == MixStyle.JET) Swirl() else null
        // Rüzgârın iki yanı; aynı ikili hep aynı sesi versin diye zar da aynıdır.
        val floor = Sweep()
        val top = Sweep()
        val dice = Random(1)
        var loud = 0.0
        val cut = length / 2
        // Bas süzgeci otursun diye biraz önceden başlanır; o kısım yazılmaz.
        for (n in -WARM until total) {
            val t = n / rate
            val beat = if (n < 0) 0.0 else plan.beatAt(t)
            val x = if (plan.beats == 0) t / plan.fade else beat / plan.beats
            val placeA = if (plan.style.cuts && n >= 0) from + played(plan, n, cut, rate) else if (plan.beats == 0 || n < 0) from + n.toDouble() else from + (if (plan.style == MixStyle.LOOP) looped(plan, beat) else beat) * plan.periodA * rate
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
                val style = plan.style
                // Kesime kadar ve kesimden sonra kaç vuruş.
                val beats = (n - cut) / rate / plan.periodA
                val build = smooth(x * 2)
                thin.tune(30 * EMPTY.getValue(style).pow(build))
                val send = when (style) {
                    MixStyle.ECHO -> if (beats in -1.0..<0.0) 1.0 else 0.0
                    MixStyle.ROLL -> if (beats in -0.5..<0.0) 0.5 else 0.0
                    else -> 0.0
                }
                // Salona giden pay; ilk vuruşta sıfırdır ki başlangıç şarkının kendisi olsun.
                val hall = if (n >= cut) 0.0 else when (style) {
                    MixStyle.REVERB -> 0.7 * build
                    MixStyle.RISE -> 0.5 * build
                    MixStyle.GATE -> 0.3 * smooth(beats + 3)
                    MixStyle.SPIN -> 0.35 * smooth((beats + 1.5) * 2)
                    else -> 0.0
                }
                val shape = when (style) {
                    // Duran plağın son sesi kesilmeden söner.
                    MixStyle.BRAKE -> 1 - smooth((beats + 0.45) / 0.45)
                    MixStyle.SPIN -> (1 - 0.35 * smooth((beats + 1.5) * 4)) * (1 - smooth((beats + 0.6) / 0.6))
                    MixStyle.ROLL -> seam(plan, n, cut, rate)
                    MixStyle.GATE -> gate(beats, plan.periodA)
                    MixStyle.REVERB -> 1 - 0.45 * build
                    else -> 1.0
                }
                val dry = (1 - smooth((n - cut + EDGE / 2) / EDGE)) * shape
                val drop = smooth((n - cut + EDGE) / EDGE)
                val left = 1 - smooth((x - 0.5) * 2)
                val tail = if (n < cut) 0.0 else 0.85 * left
                loud += (abs(going.out[0]) + abs(going.out[1]) - loud) * 0.0002
                val wind = if (style == MixStyle.RISE) smooth((beats + 4) / 4).pow(2) * loud * 1.1 * (1 - smooth((n - cut + EDGE) / EDGE)) else 0.0
                if (wind > 0) {
                    floor.tune(250 * 16.0.pow(build))
                    top.tune(900 * 16.0.pow(build))
                }
                for (c in 0..1) {
                    thin.low(c, going.out[c])
                    val wet = smooth(x * 5)
                    val a = going.out[c] * (1 - wet) + thin.high * wet
                    val i = (2 * n + c) % line.size
                    val back = line[i]
                    line[i] = a * send + back * 0.62
                    var air = 0.0
                    if (wind > 0) {
                        floor.low(c, dice.nextDouble(-1.0, 1.0))
                        air = top.low(c, floor.high) * wind
                    }
                    var far = 0.0
                    if (room != null) {
                        // Salona bas girmez; gelenin bası temiz kalır.
                        clean.low(c, (a * shape * hall + air * 0.5))
                        far = room.run(c, clean.high) * left
                    }
                    sound[2 * n + c] = if (n >= length) coming.out[c] else a * dry + air + back * tail + far + coming.out[c] * drop
                }
                continue
            }
            // Giden, ikinci yarıda incelerek uzaklaşır; gelen, başta perdenin arkasından gelir gibi boğuk açılır.
            val sink = plan.style == MixStyle.SINK
            val away = if (sink) smooth((x - 0.2) / 0.1) else smooth((x - 0.45) / 0.15)
            // Ölçü başı kesin değilken gelen, davulu duyulmadan süzgeç arkasında bekler.
            val near = if (plan.style == MixStyle.SOFT) smooth((x - 0.5) / 0.2) else smooth((x - 0.25) / 0.2)
            // Suya batan gidenin üstü kapanır, ötekilerin altı boşalır.
            thin.tune(if (sink) 16_000 * 0.02.pow(smooth((x - 0.25) / 0.45)) else 30 * 30.0.pow(smooth((x - 0.45) / 0.55)))
            val link = if (plan.style == MixStyle.LOOP && beat > plan.beats / 2 - 2) smooth((beat.mod(4.0).let { minOf(it, 4 - it) } * plan.periodA) / 0.003) else 1.0
            if (plan.style == MixStyle.SOFT) open.tune(320 * 40.0.pow(((x - 0.3) / 0.4).coerceIn(0.0, 1.0))) else open.tune(500 * 30.0.pow((x / 0.45).coerceIn(0.0, 1.0)))
            val jet = if (swirl == null) 0.0 else smooth((x - 0.12) / 0.25)
            val melt = if (room == null) 0.0 else smooth((x - 0.5) / 0.2)
            val left = 1 - smooth((x - 0.8) / 0.2)
            for (c in 0..1) {
                val tune = going.out[c] - going.bass[c]
                val a = ((swirl?.run(c, n, tune, beat / 8, jet) ?: tune) * highA + going.bass[c] * lowA) * link
                val b = if (n >= length) coming.out[c] else (coming.out[c] - coming.bass[c]) * highB + coming.bass[c] * lowB
                val under = thin.low(c, a)
                val gone = if (sink) under else thin.high
                val dull = open.low(c, b)
                var far = 0.0
                if (room != null) {
                    clean.low(c, a * melt)
                    far = room.run(c, clean.high) * 0.9 * left
                }
                sound[2 * n + c] = if (n >= length) b else (a * (1 - away) + gone * away) * (1 - 0.4 * melt) + far + dull * (1 - near) + b * near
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
            // Bir buçuk vuruş kala plak elle tutulup geriye çekilir: hız birden eksiye iner, sonra yavaşlar.
            MixStyle.SPIN -> {
                val t = (n - (cut - 1.5 * beat)) / (1.5 * beat)
                if (t < 0) n.toDouble() else cut - 1.5 * beat + 1.5 * beat * (if (t < GRAB) t - t * t * (1 + BACK) / (2 * GRAB) else GRAB * (1 - BACK) / 2 - BACK * (t - GRAB) + BACK * 0.6 * (t - GRAB).pow(2) / (2 * (1 - GRAB)))
            }
            else -> n.toDouble()
        }
    }

    /** Yarısından sonra gidenin son dört vuruşu yinelenir. */
    private fun looped(plan: MixPlan, beat: Double) = (plan.beats / 2).let { half -> if (beat < half) beat else half - 4 + (beat - half).mod(4.0) }

    /** Kesik kesik: ilk vuruş bütün, sonraki iki vuruş yarımşar, son vuruş çeyrek vuruşluk parçalarla. */
    private fun gate(beats: Double, period: Double): Double {
        if (beats < -3 || beats >= 0) return 1.0
        val piece = if (beats < -1) 0.5 else 0.25
        val at = beats.mod(piece)
        val soft = 0.006 / period
        return 1 - 0.95 * smooth((at - piece * 0.55) / soft) * (1 - smooth((at - piece + soft) / soft))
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

    /** Kesime doğru gidenin altı ne kadar boşalır: 30 hertz bunun katına çıkar. */
    private val EMPTY = mapOf(MixStyle.ECHO to 14.0, MixStyle.ROLL to 34.0, MixStyle.BRAKE to 1.0, MixStyle.REVERB to 10.0, MixStyle.RISE to 26.0, MixStyle.GATE to 8.0, MixStyle.SPIN to 3.0)
    private val HALL = setOf(MixStyle.WASH, MixStyle.REVERB, MixStyle.RISE, MixStyle.GATE, MixStyle.SPIN)

    /** Geri sarmada elin plağı tuttuğu süre (parçanın payı) ve geriye akış hızı. */
    private const val GRAB = 0.12
    private const val BACK = 1.8
    private const val REACH = 240
    private const val WARM = 4_800

    /** Yankılı geçişte kesimin yumuşaklığı, kare: 6 milisaniye. */
    private const val EDGE = 288.0
}
