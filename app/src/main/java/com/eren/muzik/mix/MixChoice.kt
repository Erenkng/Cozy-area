package com.eren.muzik.mix

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Kullanıcının iki şarkı için elle kurduğu geçiş. [style] null ise geçiş yoktur, şarkılar art arda çalar. [length] üst üste
 * binenlerde vuruş, sade geçişte saniyedir; kesimlilerde kullanılmaz. Sahnenin el değiştirdiği an gidende [leave], gelende
 * [enter] saniyesidir.
 */
data class MixChoice(val style: MixStyle?, val length: Int, val leave: Double, val enter: Double)

/** Elle kurulan geçişin kuralları: nereye kaydırılabilir, hangi efekt bu iki şarkıya uyar, plana nasıl çevrilir. */
object MixHand {
    private const val TRUST = 0.6

    /** Elle seçince kendiliğinden yapılandan biraz daha uzak hızlara izin var: duyup karar veren kullanıcıdır. */
    private const val MOST_STRETCH = 0.12
    val BEATS = listOf(8, 16, 32)
    val SECONDS = listOf(4, 8, 12)

    private val OVER = setOf(MixStyle.BLEND, MixStyle.WASH, MixStyle.JET, MixStyle.SINK, MixStyle.LOOP, MixStyle.SOFT, MixStyle.MASH)

    private fun tail(a: SongShape) = a.tail?.takeIf { it.trust >= TRUST }

    /** Gelenin vuruşu, gidenin hızına en yakın katıyla: 70 ile 140 aynı yürür. */
    private fun head(a: SongShape, b: SongShape): BeatGrid? {
        val own = b.head?.takeIf { it.trust >= TRUST } ?: return null
        val with = tail(a) ?: return own
        return own.copy(period = listOf(own.period, own.period * 2, own.period / 2).minBy { abs(it / with.period - 1) })
    }

    fun overlaps(style: MixStyle) = style in OVER

    /** İki davul üst üste gidebilir mi? */
    fun together(a: SongShape, b: SongShape): Boolean {
        val one = tail(a) ?: return false
        val two = head(a, b) ?: return false
        return abs(two.period / one.period - 1) <= MOST_STRETCH
    }

    /** Bu iki şarkıya uyan efektler. */
    fun styles(a: SongShape, b: SongShape): List<MixStyle> = MixStyle.entries.filter { if (it in OVER) together(a, b) else it == MixStyle.FADE || tail(a) != null }

    fun lengths(style: MixStyle?): List<Int> = when {
        style == null || style.cuts -> emptyList()
        style == MixStyle.FADE -> SECONDS
        // Döngü, bir ölçüyü yinelemeye yetecek kadar uzun olmalı.
        style == MixStyle.LOOP -> BEATS.drop(1)
        // Bir arada çalmak için yer gerekir.
        style == MixStyle.MASH -> BEATS.takeLast(1)
        else -> BEATS
    }

    /** Dalganın bir adımı, saniye: ölçü biliniyorsa ölçü, değilse yarım saniye. */
    fun stepA(a: SongShape): Double = tail(a)?.let { it.period * 4 } ?: 0.5
    fun stepB(a: SongShape, b: SongShape): Double = head(a, b)?.let { it.period * 4 } ?: 0.5

    private fun snap(at: Double, first: Double, step: Double) = first + ((at - first) / step).roundToInt() * step

    /** El değiştirme anının gidende ve gelende ne kadar öncesi ve sonrası gerekir, saniye. */
    private fun reach(choice: MixChoice, a: SongShape, b: SongShape): Pair<Double, Double> = when {
        choice.style == null -> 0.0 to 0.0
        choice.style.cuts -> stepA(a) to 0.0
        choice.style == MixStyle.FADE -> choice.length / 2.0 to choice.length / 2.0
        else -> choice.length / 2 * (tail(a)?.period ?: 0.5) to choice.length / 2 * (head(a, b)?.period ?: 0.5)
    }

    /** [choice]'un yapılabilir hali: uymayan efekt ve uzunluk değişir, yerler ölçü başına ve okunan bölümün içine çekilir. */
    fun fit(choice: MixChoice, a: SongShape, b: SongShape): MixChoice {
        val style = choice.style?.let { wanted -> if (wanted in styles(a, b)) wanted else MixStyle.FADE }
        val lengths = lengths(style)
        val sized = choice.copy(style = style, length = if (choice.length in lengths || lengths.isEmpty()) choice.length else lengths[lengths.size / 2])
        val (partA, partB) = reach(sized, a, b)
        fun place(at: Double, low: Double, high: Double, grid: BeatGrid?): Double {
            val top = maxOf(high, low)
            if (grid == null || style == MixStyle.FADE) return ((at * 10).roundToInt() / 10.0).coerceIn(low, top)
            val bar = grid.period * 4
            var snapped = snap(at, grid.first, bar)
            while (snapped > top) snapped -= bar
            while (snapped < low) snapped += bar
            return if (snapped <= top) snapped else low
        }
        val leave = place(sized.leave, maxOf(a.bodyEnd - Scout.TAIL, a.start) + partA + 0.1, minOf(a.end, a.bodyEnd + Scout.OUTRO) - if (style?.cuts == true) 0.2 else partA, tail(a))
        val enter = place(sized.enter, maxOf(b.start - 0.3, 0.0) + partB, minOf(b.end - 20, b.bodyStart + Scout.HEAD - 2) - if (style?.cuts == true) stepA(a) else partB, head(a, b))
        return sized.copy(leave = leave, enter = enter)
    }

    fun plan(choice: MixChoice, a: SongShape, b: SongShape): MixPlan? {
        val (style, length, leave, enter) = fit(choice, a, b)
        if (style == null) return null
        val clash = !MixPlan.fits(a.key, b.key)
        if (style == MixStyle.FADE) return MixPlan(leave - length / 2.0, enter - length / 2.0, 0, 0.0, 0.0, fade = length.toDouble(), clash = clash)
        val going = tail(a) ?: return null
        if (style.cuts) return MixPlan(leave - 4 * going.period, enter, 0, going.period, 0.0, fade = 8 * going.period, style = style)
        val coming = head(a, b) ?: return null
        return MixPlan(leave - length / 2 * going.period, enter - length / 2 * coming.period, length, going.period, coming.period, style = style, clash = clash)
    }

    /** Kendiliğinden bulunan planın elle düzenlenebilir hali. */
    fun of(plan: MixPlan): MixChoice = when {
        plan.beats > 0 -> MixChoice(plan.style, plan.beats, plan.from + plan.swap * plan.periodA, plan.cue + plan.swap * plan.periodB)
        plan.style.cuts -> MixChoice(plan.style, 16, plan.from + plan.fade / 2, plan.cue)
        else -> MixChoice(MixStyle.FADE, SECONDS.minBy { abs(it - plan.fade) }, plan.from + plan.fade / 2, plan.cue + plan.fade / 2)
    }

    /** Karşılaşınca ne kadar kolay karışırlar? */
    fun match(a: MixSong, b: MixSong): MixMatch {
        if (a.bpm == null || b.bpm == null) return MixMatch.UNKNOWN
        val tempo = MixSorter.stretch(a.bpm, b.bpm) <= 0.10
        return if (tempo && MixPlan.fits(a.key, b.key)) MixMatch.GOOD else if (tempo) MixMatch.TEMPO else MixMatch.FAR
    }
}

/** GOOD: hız ve ton uyuyor. TEMPO: yalnız hız. FAR: hızlar uzak, kesimli geçiş yapılır. */
enum class MixMatch { GOOD, TEMPO, FAR, UNKNOWN }

/** Sıralamak ve satırda göstermek için bilinenler. [key] 0-11 majör, 12-23 minör. */
data class MixSong(val id: Long, val bpm: Double?, val key: Int?)

/** Uzun listeyi ([MixOrder] kısa DJ sırası içindir), komşular birbirine en iyi karışacak biçimde dizer. İlk şarkı yerinde kalır. */
object MixSorter {
    /** Hız farkı; yarısı ya da iki katı aynı sayılır. */
    fun stretch(a: Double, b: Double): Double = listOf(b, b * 2, b / 2).minOf { abs(it / a - 1) }

    private fun cost(a: MixSong, b: MixSong): Double {
        val tempo = stretch(a.bpm!!, b.bpm!!)
        val key = if (a.key == null || b.key == null) 0.5 else if (MixPlan.fits(a.key, b.key)) 0.0 else 1.0
        // Yüzde ona kadar üst üste biner; sonrası büyük ceza.
        return tempo * 10 + (if (tempo > 0.10) 1.5 else 0.0) + key
    }

    fun arrange(songs: List<MixSong>): List<Long> {
        val known = songs.filter { it.bpm != null }
        if (known.size < 3) return songs.map { it.id }
        val left = known.drop(1).toMutableList()
        val path = mutableListOf(known.first())
        while (left.isNotEmpty()) path += left.minBy { cost(path.last(), it) }.also(left::remove)
        // Aç gözlü dizilişin sonunda kalanlar kötüdür; parçaları ters çevirerek düzeltilir.
        var better = true
        var rounds = 0
        while (better && rounds++ < 6) {
            better = false
            for (i in 1 until path.size - 1) for (j in i + 1 until path.size) {
                val before = cost(path[i - 1], path[i]) + if (j + 1 < path.size) cost(path[j], path[j + 1]) else 0.0
                val after = cost(path[i - 1], path[j]) + if (j + 1 < path.size) cost(path[i], path[j + 1]) else 0.0
                if (after < before - 1e-9) {
                    path.subList(i, j + 1).reverse()
                    better = true
                }
            }
        }
        // Ölçülmemiş şarkılar kendi sırasıyla sonda.
        return path.map { it.id } + songs.filter { it.bpm == null }.map { it.id }
    }

    /** Dizilişin toplam bedeli; testte karşılaştırmak için. */
    internal fun total(songs: List<MixSong>) = songs.zipWithNext().sumOf { (a, b) -> cost(a, b) }
}

/** Tonun kısa adı: "C", "F#", "Am". */
fun keyName(key: Int): String = NOTES[key % 12] + if (key >= 12) "m" else ""

private val NOTES = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

/** Sesin çizilecek hali: saniyede [RATE] nokta, her biri 0-1. [low] basın payı. [start] ilk noktanın şarkıdaki saniyesi. */
class Wave(val start: Double, val high: FloatArray, val low: FloatArray) {
    val end get() = start + high.size / RATE.toDouble()

    companion object {
        const val RATE = 100
        private const val HOP = Pcm.RATE / RATE

        fun of(pcm: Pcm): Wave {
            val count = ceil(pcm.frames / HOP.toDouble()).toInt()
            val high = FloatArray(count)
            val low = FloatArray(count)
            var body = 0f
            val soft = 0.024f
            for (n in 0 until pcm.frames) {
                val x = (pcm.samples[2 * n] + pcm.samples[2 * n + 1]) / 65_536f
                body += soft * (x - body)
                val i = n / HOP
                if (abs(x) > high[i]) high[i] = abs(x)
                if (abs(body) > low[i]) low[i] = abs(body)
            }
            // Sessiz kayıt da boyuna uzansın.
            val top = high.max().coerceAtLeast(0.05f)
            for (i in high.indices) {
                high[i] /= top
                low[i] = (low[i] / top).coerceAtMost(high[i])
            }
            return Wave(pcm.start / Pcm.RATE.toDouble(), high, low)
        }
    }
}
