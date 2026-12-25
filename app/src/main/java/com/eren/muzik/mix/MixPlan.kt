package com.eren.muzik.mix

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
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
        /** Hepsi sırayla; [ANYWHERE] ölçü başı kesin değilken de güzel duranlar. */
        internal val CUTS = listOf(ROLL, RISE, GATE, REVERB, SPIN, ECHO, BRAKE)
        internal val ANYWHERE = listOf(REVERB, ECHO, SPIN, BRAKE)
        internal val BLENDS = listOf(WASH, LOOP, BLEND, SINK, JET)

        /** Bu kadar farklı sıra yeter: her küme eşit dolaşılır. */
        const val TURNS = 280
    }
}

/**
 * İki şarkının nasıl karışacağı; süreler saniye. Giden şarkıda [from]'dan başlar, [length] sürer. Gelen şarkı
 * [cue]'dan başlar, bitince [join] noktasındadır ve oradan kendi hızında sürer. [beats] sıfırsa iki şarkı da kendi
 * hızındadır: ya [fade] saniyelik sade geçiş ya da ortasında kesilen bir efekt ([MixStyle.cuts]).
 */
data class MixPlan(val from: Double, val cue: Double, val beats: Int, val periodA: Double, val periodB: Double, val fade: Double = FADE, val style: MixStyle = if (beats > 0) MixStyle.BLEND else MixStyle.FADE) {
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

        /** Vuruşlara bu ihtimalden az inanılıyorsa üst üste bindirilmez. Elle işaretli parçalarda bunun üstünde vuruşların %95'i doğruydu. */
        private const val TRUST = 0.8

        /** Ölçü başına bundan az inanılıyorsa uzun karışım yapılmaz. */
        private const val BAR = 0.8

        /** Bundan çok hız farkı kulağa batar. */
        private const val MOST_STRETCH = 0.08

        /** Şarkıların kesilebilecek en uzun sessiz başı ve sonu. */
        private const val MOST_CUT = 15.0

        /** Karıştırılamıyorsa null: şarkılar kısa ya da sonları uygun değil. [turn] aynı koşuldaki geçişlerin hep aynı efekti almamasını sağlar; aynı ikili hep aynı geçişi yapar. */
        fun of(a: SongShape, b: SongShape, turn: Int = 0): MixPlan? {
            if (a.end - a.start < 40 || b.end - b.start < 40) return null
            val blend = beats(a, b, turn)
            // Tonları çatışan iki şarkı uzun uzun üst üste binmesin; arada bir döngüyle geçilir.
            if (blend != null && (fits(a.key, b.key) || turn % 2 == 0)) return blend
            return cut(a, b, turn / 2) ?: blend ?: fade(a, b)
        }

        /** Gidenin bittiği yer: dolu bölümden sonra karışımın yarısı kadar daha sürer. */
        private fun last(a: SongShape, length: Double) = minOf(a.end, maxOf(a.bodyEnd + length / 2, a.end - MOST_CUT))

        /** Gelen, dolu bölümü karışımın sonuna doğru başlayacak yerden girer. */
        private fun entry(b: SongShape, length: Double) = (b.bodyStart - length * 0.75).coerceIn(b.start, b.start + MOST_CUT)

        private fun fade(a: SongShape, b: SongShape) = MixPlan(last(a, FADE) - FADE, entry(b, FADE), 0, 0.0, 0.0)

        /** Hızları uymuyor ama gidenin ölçüleri belli: ölçü başında bir efektle kesilir, gelen dolu yerinden girer. */
        private fun cut(a: SongShape, b: SongShape, turn: Int): MixPlan? {
            val tail = a.tail?.takeIf { it.trust >= TRUST } ?: return null
            // Dolu bölümü geç başlayan şarkı sessiz girişiyle patlayamaz.
            if (b.bodyStart - b.start > MOST_CUT) return null
            val head = b.head?.takeIf { it.trust >= TRUST && it.bar >= BAR }
            val barB = head?.let { 4 * it.period }
            val cue = if (head == null || barB == null) b.bodyStart else (head.first + floor((b.bodyStart + barB / 2 - head.first) / barB) * barB).coerceAtLeast(b.start)
            val barA = 4 * tail.period
            var cut = tail.first + floor((minOf(a.end, a.bodyEnd + 0.5) - tail.first) / barA) * barA
            // Gelenin başı oynatıcıdan geçerken yeri aranır; ona pay kalmalı.
            if (cue + (a.end - cut) < 1) cut -= barA
            if (cut < a.end - MOST_CUT || cut - barA < a.start + 20) return null
            // Döngü, yükseliş ve kesikler ancak ölçü başı kesinse güzel durur; ötekiler her yerde.
            val styles = if (tail.bar >= BAR) MixStyle.CUTS else MixStyle.ANYWHERE
            return MixPlan(cut - barA, cue, 0, tail.period, 0.0, fade = 2 * barA, style = styles[turn.mod(styles.size)])
        }

        private fun beats(a: SongShape, b: SongShape, turn: Int): MixPlan? {
            val tail = a.tail?.takeIf { it.trust >= TRUST } ?: return null
            val head = b.head?.takeIf { it.trust >= TRUST } ?: return null
            // 75 ile 150 aynı nabızdır: gelen iki kat hızlı ya da yavaş sayılabilir.
            val period = listOf(head.period, head.period * 2, head.period / 2).minBy { abs(it / tail.period - 1) }
            if (abs(period / tail.period - 1) > MOST_STRETCH) return null
            // Tonlar çatışıyorsa üst üste kaldıkları süre kısalır.
            val mean = (tail.period + period) / 2
            var count = if (fits(a.key, b.key)) 32 else 16
            if (count * mean > (if (count == 32) 17 else 9)) count /= 2
            if (count * mean < 3.5) count *= 2
            val sure = tail.bar >= BAR && head.bar >= BAR
            if (!sure) count = minOf(count, 16)
            val length = count * mean
            val barA = 4 * tail.period
            val from = tail.first + floor((last(a, length) - length - tail.first) / barA) * barA
            if (from < a.start + 20) return null
            val barB = 4 * period
            // Ölçü başının hemen öncesine düşen giriş bir ölçü beklemesin.
            val cue = head.first + ceil((entry(b, length) - 0.1 - head.first) / barB) * barB
            if (cue < 0 || cue + count * period > b.end - 20) return null
            return MixPlan(from, cue, count, tail.period, period, style = if (sure) MixStyle.BLENDS[turn.mod(MixStyle.BLENDS.size)] else MixStyle.SOFT)
        }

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
