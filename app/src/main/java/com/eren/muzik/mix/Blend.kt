package com.eren.muzik.mix

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Vuruş vuruşa karışım. İki şarkının hızı tonları değişmeden eşitlenir, sonra bir DJ'in elinde ne varsa o yapılır: önce
 * gelenin davulu ince ince girer, ezgisi arkasından gelir; bas tam ölçü başında, bir anda el değiştirir; giden önce davulunu,
 * sonra ezgisini bırakıp incelerek çıkar. Tonlar çatışıyorsa iki ezgi hiç üst üste binmez.
 */
internal object Blend {
    /** Gerilen parçaların iki yanında bırakılan pay, kare. */
    private const val PAD = 9_600

    fun render(plan: MixPlan, a: Pcm, b: Pcm, gainA: Double, gainB: Double): DoubleArray {
        val rate = Pcm.RATE.toDouble()
        val length = (plan.length * rate).roundToInt()
        val total = length + Mix.BLEND
        val from = (plan.from * rate).roundToInt().toLong()
        val join = (plan.join * rate).roundToInt().toLong()
        val stepA = plan.periodA * rate
        val stepB = plan.periodB * rate
        val spanA = (plan.beats * stepA).roundToInt()
        val spanB = (plan.beats * stepB).roundToInt()
        fun beat(n: Int) = plan.beatAt(n / rate)

        val going = cut(a, from - PAD, spanA + 2 * PAD, gainA)
        val coming = cut(b, join - spanB - PAD, spanB + 2 * PAD, gainB)
        val deckA = Stretch.run(Layers.of(going), total) { n -> if (n <= 0) PAD + n.toDouble() else PAD + (if (plan.style == MixStyle.LOOP) looped(plan, beat(n)) else beat(n)) * stepA }
        val deckB = Stretch.runBack(Layers.of(coming), total) { n -> if (n >= length) (PAD + spanB + n - length).toDouble() else PAD + spanB - (plan.beats - (if (n <= 0) n / stepA else beat(n))) * stepB }

        val swap = plan.swap
        val rest = plan.beats - swap
        val bassTuneA = Split(150.0)
        val bassHitsA = Split(150.0)
        val bassTuneB = Split(150.0)
        val bassHitsB = Split(150.0)
        val sideA = Split(180.0)
        val sideB = Split(180.0)
        val thin = Split(30.0)
        val open = Split(1_500.0)
        val hush = Split(260.0)
        val room = if (plan.style == MixStyle.WASH) Room() else null
        val swirl = if (plan.style == MixStyle.JET) Swirl() else null
        val sink = plan.style == MixStyle.SINK
        val soft = plan.style == MixStyle.SOFT
        val mash = plan.style == MixStyle.MASH
        val out = DoubleArray(total * 2)
        for (n in 0 until total) {
            val u = beat(n)
            fun ramp(start: Double, end: Double) = smooth((u - start) / (end - start))
            // Bas, vuruşun önündeki çeyrekte el değiştirir; ölçü başındaki ilk davul artık gelenindir.
            val low = ramp(swap - 0.3, swap + 0.02) * PI / 2
            val hitsIn = if (mash) ramp(swap - 1, swap + 0.02) else if (soft) ramp(swap * 0.25, swap * 0.9) else ramp(0.0, swap * 0.45)
            val hitsOut = ramp(swap - 0.25, swap + rest * 0.45)
            val tuneIn = if (mash) ramp(0.0, minOf(8.0, swap * 0.4)) else if (plan.clash) ramp(swap - 1, swap + 0.5) else ramp(swap * 0.35, swap + rest * 0.12)
            val tuneOut = if (mash) ramp(swap + rest * 0.35, plan.beats.toDouble()) else if (plan.clash) ramp(swap - 1.5, swap + 0.25) else ramp(swap * 0.85, swap + rest * 0.85)
            val gHitsA = cos(hitsOut * PI / 2)
            val gHitsB = sin(hitsIn * PI / 2)
            // Bir arada çalarken sahnedeki öne çıkar, öteki bir adım geride durur.
            val gTuneA = cos(tuneOut * PI / 2) * if (mash) 1 - 0.30 * ramp(4.0, swap * 0.6) - 0.15 * ramp(swap - 1, swap + 1) else 1.0
            val gTuneB = sin(tuneIn * PI / 2) * if (mash) 0.88 + 0.12 * ramp(swap - 2, swap) else 1.0
            // Gelen önce tizinden duyulur, bası alana dek aşağı doğru açılır; giden bası verince altından boşalır.
            val opened = if (mash) ramp(swap - 1, swap) else ramp(swap * 0.5, swap)
            if (n % 32 == 0) {
                open.tune(if (mash) 220.0 else 1_500 * 0.12.pow(ramp(0.0, swap)))
                thin.tune(if (sink) 16_000 * 0.025.pow(ramp(swap * 0.9, swap + rest * 0.7)) else 40 * 22.0.pow(ramp(swap, swap + rest * 0.9)))
            }
            val away = ramp(swap - 0.5, swap + 0.5)
            // Ezgi ölçü başında çekilecekse yankı ondan önce dolar; son hece salonda erir.
            val melt = if (room == null) 0.0 else if (plan.clash) ramp(swap - 2.5, swap - 0.5) else ramp(swap, swap + rest * 0.4)
            val left = 1 - ramp(swap + rest * 0.7, plan.beats.toDouble())
            val jet = if (swirl == null) 0.0 else ramp(swap * 0.3, swap)
            val lowA = cos(low)
            val lowB = sin(low)
            // Söyleyen ses ortadadır; geri çekilecek şarkının yalnız ortası, basın üstünde kısılır. Davul ve yanlar kalır.
            val time = n / rate
            val backA = plan.ride?.going(time) ?: 0.0
            val backB = if (n >= length) 0.0 else plan.ride?.coming(time) ?: 0.0
            fun middle(deck: Layers, split: Split, back: Double): Double {
                if (plan.ride == null) return 0.0
                val x = (deck.tune.left[n] + deck.tune.right[n]) / 2.0
                return (x - split.low(0, x)) * back
            }
            val goneA = middle(deckA, sideA, backA)
            val goneB = middle(deckB, sideB, backB)
            for (c in 0..1) {
                val ta = deckA.tune.channel(c)[n].toDouble() - goneA
                val ha = deckA.hits.channel(c)[n].toDouble()
                val tb = deckB.tune.channel(c)[n].toDouble() - goneB
                val hb = deckB.hits.channel(c)[n].toDouble()
                // Her katın bası ayrılır; pes davul ile bas gitar birlikte gider gelir, üstleri kendi eğrisinde.
                val lowTuneA = bassTuneA.low(c, ta)
                val lowHitsA = bassHitsA.low(c, ha)
                val lowTuneB = bassTuneB.low(c, tb)
                val lowHitsB = bassHitsB.low(c, hb)
                val deepA = lowTuneA + lowHitsA
                val deepB = lowTuneB + lowHitsB
                var x = (ta - lowTuneA) * gTuneA + (ha - lowHitsA) * gHitsA
                var y = (tb - lowTuneB) * gTuneB + (hb - lowHitsB) * gHitsB
                if (swirl != null) x = swirl.run(c, n, x, u / 8, jet)
                val airy = open.high(c, y)
                y = airy * (1 - opened) + y * opened
                var far = 0.0
                if (room != null) far = room.run(c, hush.high(c, x * melt)) * 0.8 * left
                val whole = x + deepA * lowA
                val under = thin.low(c, whole)
                val gone = if (sink) under else whole - under
                out[2 * n + c] = (whole * (1 - away) + gone * away) * (1 - 0.35 * melt) * left + far + y + deepB * lowB
                if (n >= length) out[2 * n + c] = tb + hb
            }
        }
        level(out, going, coming, length, plan, spanB)
        return out
    }

    /**
     * Hızları uymayan şarkılar. İki ritim üst üste binince kulak tökezler; bu yüzden önce gidenin davulu çekilir, ezgiler
     * davulsuz bir köprüde yer değiştirir, gelenin davulu ondan sonra girer. Gidenin son sesi salonda söner.
     */
    fun bridge(plan: MixPlan, a: Pcm, b: Pcm, gainA: Double, gainB: Double): DoubleArray {
        val rate = Pcm.RATE.toDouble()
        val length = (plan.length * rate).roundToInt()
        val total = length + Mix.BLEND
        val going = cut(a, (plan.from * rate).roundToInt().toLong() - PAD, total + 2 * PAD, gainA)
        val coming = cut(b, (plan.join * rate).roundToInt().toLong() - length - PAD, total + 2 * PAD, gainB)
        val deckA = Layers.of(going)
        val deckB = Layers.of(coming)
        val bassTuneA = Split(150.0)
        val bassHitsA = Split(150.0)
        val bassTuneB = Split(150.0)
        val bassHitsB = Split(150.0)
        val hush = Split(260.0)
        val room = Room()
        val out = DoubleArray(total * 2)
        for (n in 0 until total) {
            val x = n / length.toDouble()
            fun ramp(start: Double, end: Double) = smooth((x - start) / (end - start)) * PI / 2
            val hitsA = cos(ramp(0.02, 0.42))
            val hitsB = sin(ramp(0.56, 0.86))
            // İki eğri birbirini tamamlar: toplam güç köprü boyunca aynıdır.
            val cross = if (plan.clash) ramp(0.42, 0.60) else ramp(0.18, 0.78)
            val tuneA = cos(cross)
            val tuneB = sin(cross)
            val low = ramp(0.42, 0.56)
            val lowA = cos(low)
            val lowB = sin(low)
            val melt = smooth((x - 0.18) / 0.25)
            val left = 1 - smooth((x - 0.75) / 0.25)
            for (c in 0..1) {
                val ta = deckA.tune.channel(c)[PAD + n].toDouble()
                val ha = deckA.hits.channel(c)[PAD + n].toDouble()
                val tb = deckB.tune.channel(c)[PAD + n].toDouble()
                val hb = deckB.hits.channel(c)[PAD + n].toDouble()
                val lowTuneA = bassTuneA.low(c, ta)
                val lowHitsA = bassHitsA.low(c, ha)
                val lowTuneB = bassTuneB.low(c, tb)
                val lowHitsB = bassHitsB.low(c, hb)
                val high = (ta - lowTuneA) * tuneA + (ha - lowHitsA) * hitsA
                val far = room.run(c, hush.high(c, high * melt)) * 0.28 * left
                // Salonun eklediği kadar kuru ses azalır.
                out[2 * n + c] = if (n >= length) tb + hb else high * (1 - 0.2 * melt) + lowTuneA * lowA + lowHitsA * hitsA + far + (tb - lowTuneB) * tuneB + (hb - lowHitsB) * hitsB + lowTuneB * lowB + lowHitsB * hitsB
            }
        }
        level(out, going, coming, length, plan)
        return out
    }

    private fun cut(pcm: Pcm, from: Long, size: Int, gain: Double): Sound {
        val k = 10.0.pow(gain / 20) / 32_768
        val base = (from - pcm.start).toInt()
        fun one(c: Int) = FloatArray(size) { i -> (base + i).let { if (it in 0 until pcm.frames) (pcm.samples[2 * it + c] * k).toFloat() else 0f } }
        return Sound(one(0), one(1))
    }

    /** Ortasından sonra gidenin son dört vuruşu yinelenir. */
    private fun looped(plan: MixPlan, beat: Double) = if (beat < plan.swap) beat else plan.swap - 4 + (beat - plan.swap).mod(4.0)

    /**
     * Karışım boyunca yükseklik gidenden gelene düzgünce geçsin: iki şarkı üst üste binince ses kabarmaz, biri çekilince
     * çukur olmaz. Başta ve sonda düzeltme yoktur, ses şarkının kendisidir.
     */
    private fun level(out: DoubleArray, going: Sound, coming: Sound, length: Int, plan: MixPlan, /** Gelenin bağlanma yeri, parçasının başından. */ ends: Int = length) {
        val step = Pcm.RATE / 20
        val count = length / step
        if (count < 40) return
        val a = loud(count) { going.at(PAD + it * step, step) }
        val b = loud(count) { coming.at(PAD + ends - (count - it) * step, step) }
        val before = median(a.take(40))
        val after = median(b.takeLast(40))
        val now = loud(count) { i -> (0 until step).sumOf { k -> val n = i * step + k; out[2 * n].pow(2) + out[2 * n + 1].pow(2) } / step }
        val wanted = DoubleArray(count) { i ->
            val x = i / (count - 1.0)
            val target = before + (after - before) * smooth(if (plan.beats == 0) x else plan.beatAt(x * plan.length) / plan.beats)
            // Davulsuz köprü kendiliğinden alçalır; orada daha çok yükseltilir.
            ((target - now[i]) * (if (plan.beats == 0) 0.95 else 0.8)).coerceIn(-6.0, if (plan.beats == 0) 5.0 else 2.5) * smooth(minOf(i, count - 1 - i) / 25.0)
        }
        // Vuruşlarla birlikte pompalamasın: bir buçuk saniyede yürür.
        val calm = DoubleArray(count) { i -> (-15..15).sumOf { d -> wanted[(i + d).coerceIn(0, count - 1)] * WIN[d + 15] } * smooth(minOf(i, count - 1 - i) / 12.0) }
        for (n in 0 until count * step - step) {
            val i = n / step
            val part = (n % step) / step.toDouble()
            val g = 10.0.pow((calm[i] * (1 - part) + calm[i + 1] * part) / 20)
            out[2 * n] *= g
            out[2 * n + 1] *= g
        }
    }

    private val WIN = DoubleArray(31) { exp(-((it - 15) / 7.0).pow(2)) }.let { w -> w.sum().let { s -> DoubleArray(31) { w[it] / s } } }

    private fun Sound.at(from: Int, size: Int) = (from until from + size).sumOf { if (it in 0 until this.size) (left[it] * left[it] + right[it] * right[it]).toDouble() else 0.0 } / size

    /** Yirmide bir saniyelik güçlerin iki yanıyla yumuşatılmış desibeli. */
    private fun loud(count: Int, power: (Int) -> Double): List<Double> {
        val raw = DoubleArray(count, power)
        return List(count) { i -> 10 * log10((-6..6).sumOf { raw[(i + it).coerceIn(0, count - 1)] } / 13 + 1e-7) }
    }

    private fun median(of: List<Double>) = of.sorted()[of.size / 2]

    private fun smooth(x: Double) = x.coerceIn(0.0, 1.0).let { it * it * (3 - 2 * it) }

    /** Sesi kesimin altına ve üstüne böler; ikisinin toplamı girenin kendisidir. */
    private class Split(hz: Double) {
        private val state = DoubleArray(4)
        private var g = kotlin.math.tan(PI * hz / Pcm.RATE)
        fun tune(hz: Double) { g = kotlin.math.tan(PI * hz.coerceAtMost(20_000.0) / Pcm.RATE) }
        fun low(channel: Int, x: Double): Double {
            val i = 2 * channel
            val a1 = 1 / (1 + g * (g + 1.41421356))
            val v3 = x - state[i + 1]
            val v1 = a1 * state[i] + g * a1 * v3
            val v2 = state[i + 1] + g * a1 * state[i] + g * g * a1 * v3
            state[i] = 2 * v1 - state[i]
            state[i + 1] = 2 * v2 - state[i + 1]
            return v2
        }
        fun high(channel: Int, x: Double) = x - low(channel, x)
    }
}
