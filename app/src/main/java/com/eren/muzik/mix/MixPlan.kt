package com.eren.muzik.mix

import kotlin.math.abs
import kotlin.math.sqrt

/** Geçişin efekti. */
enum class MixStyle {
    /** İki şarkı vuruş vuruşa üst üste: baslar el değiştirir, giden incelir, gelen boğuktan açılır. */
    BLEND,

    /** Üst üste; giden sonunda büyük bir salonda çalıyormuş gibi yankıya karışıp erir. */
    WASH,

    /** Üst üste; giden uzaklaşırken jet sesi gibi süpürülür. */
    JET,

    /** Üst üste; giden suyun altına batar gibi boğuklaşıp kaybolur. */
    SINK,

    /** Üst üste; gidenin son ölçüsü döngüye girip gelenin altında köprü olur. */
    LOOP,

    /** İki şarkı uzun süre birlikte: gelenin ezgisi gidenin davulu üstünde söyler, sonra davul gelene geçer, gidenin ezgisi kalır. */
    MASH,

    /** Üst üste ama kısa ve hafif: gelenin davulu son ana dek arkada kalır. Ölçü başlarından biri kesin değilken. */
    SOFT,

    /** Sade geçiş; iki şarkı da kendi hızında. */
    FADE,

    /** Giden ölçü başında susup yankılanır, gelen tam o anda bütün gücüyle girer. */
    ECHO,

    /** Gidenin son ölçüsü gittikçe kısalan döngüye girer (bir, yarım, çeyrek vuruş), gelen döngü boşalınca patlar. */
    ROLL,

    /** Plak elle durdurulmuş gibi: giden iki vuruşta pesleşerek durur, gelen sessizliğin ardından girer. */
    BRAKE,

    /** Giden son ölçüsünde gittikçe büyüyen bir salona girer, kesilince salonun sesi gelenin altında söner. */
    REVERB,

    /** Gidenin altı boşalırken rüzgâr gibi bir ses yükselir, tepede gelen patlar. */
    RISE,

    /** Giden vuruşa uyarak kesik kesik duyulur, kesikler sıklaşır. */
    GATE,

    /** Plak geri sarılır: giden son vuruşta hızla geriye akar. */
    SPIN;

    /** Giden bir yerde kesilir, gelen aynı örnekte girer. */
    val cuts get() = this in CUTS

    companion object {
        private val CUTS = setOf(ROLL, RISE, GATE, REVERB, SPIN, ECHO, BRAKE)

        /** Bu kadar farklı sıra yeter: her küme eşit dolaşılır. */
        const val TURNS = 280
    }
}

/**
 * İki şarkının nasıl karışacağı; süreler saniye. Giden şarkıda [from]'dan başlar, [length] sürer. Gelen şarkı
 * [cue]'dan başlar, bitince [join] noktasındadır ve oradan kendi hızında sürer. [beats] sıfırsa iki şarkı da kendi
 * hızındadır: ya [fade] saniyelik sade geçiş ya da ortasında kesilen bir efekt ([MixStyle.cuts]).
 */
data class MixPlan(val from: Double, val cue: Double, val beats: Int, val periodA: Double, val periodB: Double, val fade: Double = FADE, val style: MixStyle = if (beats > 0) MixStyle.BLEND else MixStyle.FADE,
    /** Basın el değiştirdiği vuruş; bir ölçü başıdır. */
    val swap: Double = beats / 2.0,
    /** Tonlar çatışıyor ya da ikisinde de söyleyen var: ezgiler üst üste binmez, ölçü başında yer değiştirir. */
    val clash: Boolean = false,
    /** Söze yer açma; gerekmiyorsa null. */
    val ride: Ride? = null,
) {
    val length: Double get() = if (beats == 0) fade else beats * (periodA + periodB) / 2
    val join: Double get() = if (beats == 0) cue + (if (style.cuts) fade / 2 else fade) else cue + beats * periodB

    /**
     * Karışımın [t]'nci saniyesinde kaçıncı vuruştayız? Aralık giden şarkınınkinden gelenin aralığına düzgünce geçer: başta
     * giden, sonda gelen kendi hızındadır; hızı değişen hep o an kısık olandır.
     */
    fun beatAt(t: Double): Double {
        if (beats == 0) return t / fade
        if (t >= length) return beats + (t - length) / periodB
        val slope = (periodB - periodA) / beats
        return if (abs(slope) < 1e-9) t / periodA else (-periodA + sqrt(periodA * periodA + 2 * slope * t)) / slope
    }

    companion object {
        /** Sade geçişin süresi. */
        const val FADE = 8.0

        /** Aynı ton, göreli minör ya da beşli çemberinde komşu. */
        internal fun fits(a: Int?, b: Int?): Boolean {
            if (a == null || b == null) return true
            // Minör, göreli majörüyle aynı yerdedir; çemberde her adım yedi yarım ses.
            fun place(key: Int) = ((if (key >= 12) key - 12 + 3 else key) * 7).mod(12)
            val apart = (place(a) - place(b)).mod(12)
            return minOf(apart, 12 - apart) <= 1
        }
    }
}
