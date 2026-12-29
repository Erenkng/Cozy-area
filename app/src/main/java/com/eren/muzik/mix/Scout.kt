package com.eren.muzik.mix

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.sqrt

/** Şarkının geçiş için dinlenmiş bölümü; [start] bölümün şarkıdaki başı, saniye. */
internal class Heard(val shape: SongShape, private val ear: Ear, private val start: Double) {
    val from get() = start
    val to get() = start + ear.size / Ear.RATE.toDouble()

    /** Şarkının dolu yerlerindeki yükseklik. */
    val loud = ear.level.sorted()[(ear.size * 0.8).toInt()]
    fun voice(a: Double, b: Double) = ear.over(ear.voice, a - start, b - start)
    fun level(a: Double, b: Double) = ear.over(ear.level, a - start, b - start)
    fun drums(a: Double, b: Double) = ear.over(ear.beat, a - start, b - start)

    /** Ölçü başlarından hangilerinde yeni bölüm başlıyor? Ortalamaya göre kaç sapma öne çıktığı, 0 ile 2,5 arası. */
    fun turns(grid: BeatGrid): (Double) -> Double {
        val bar = 4 * grid.period
        val first = grid.first + ceil((from - grid.first) / bar) * bar
        val count = ((to - first) / bar).toInt().coerceAtLeast(1)
        val found = DoubleArray(count) { ear.turn(first + it * bar - start, 4 * bar) }
        val mean = found.average()
        val swing = sqrt(found.sumOf { (it - mean) * (it - mean) } / count) + 1e-9
        return { at -> found.getOrNull(((at - first) / bar + 0.5).toInt())?.let { ((it - mean) / swing).coerceIn(0.0, 2.5) } ?: 0.0 }
    }

    /**
     * Ölçü başlarından hangileri cümle başı? Müzik dörder ve sekizer ölçülük cümlelerle kurulur; bölümler onların başında
     * değişir. Yenilikler dörtlü ve sekizli dizilişlere katlanır, en güçlü diziliş cümlenin yeridir. 0-1; belirsizse sıfıra
     * yakındır. [opens] dolu bölümün başı: şarkılar cümle başında açılır, gelen şarkıda buna da bakılır.
     */
    fun phrases(grid: BeatGrid, opens: Double? = null): (Double) -> Double {
        val bar = 4 * grid.period
        val first = grid.first + ceil((from - grid.first) / bar) * bar
        val count = ((to - first) / bar).toInt()
        if (count < 8) return { 0.0 }
        val new = turns(grid)
        val marks = DoubleArray(count) { new(first + it * bar) }
        opens?.let { ((it - first) / bar + 0.5).toInt() }?.takeIf { it in 0 until count }?.let { marks[it] += 2.0 }
        fun folded(size: Int): DoubleArray {
            val sum = DoubleArray(size) { p -> (p until count step size).let { bars -> bars.sumOf { marks[it] } / bars.count() } }
            val mean = sum.average()
            val swing = sqrt(sum.sumOf { (it - mean) * (it - mean) } / size) + 0.15
            return DoubleArray(size) { ((sum[it] - mean) / swing).coerceIn(0.0, 2.0) / 2 }
        }
        val four = folded(4)
        val eight = folded(8)
        return { at -> val i = Math.round((at - first) / bar).toInt(); 0.55 * four[i.mod(4)] + 0.45 * eight[i.mod(8)] }
    }
}

/**
 * Geçişin yerini ve biçimini iki şarkıyı dinleyerek seçer. Olabilecek bütün yerler denenir, her birine bir bedel yazılır:
 * iki kişi aynı anda söylüyorsa, söz ortasında kesiliyorsa, bölüm başına denk gelmiyorsa, şarkının dolu yeri atılıyorsa,
 * gelen daha sönük kalıyorsa. En ucuzu yapılır. Aynı ikili hep aynı geçişi alır.
 */
internal object Scout {
    /** Gidenin sonundan ve gelenin başından en çok bu kadarı dinlenir, saniye. */
    const val TAIL = 48.0
    const val HEAD = 76.0

    /** Gelene, dolu bölümünün başından en çok bu kadar ileriden girilir. */
    private const val DEEPEST = 55.0

    /** Dolu yeri biten şarkının kapanışından en çok bu kadarı beklenir. */
    const val OUTRO = 24.0

    private const val TRUST = 0.8
    private const val BAR = 0.8

    /** Ton artık kaymadığı için hız farkı öncekinden biraz çok olabilir. */
    private const val MOST_STRETCH = 0.10

    /** Bundan pahalı karışım yerine kesimli geçiş ya da sade geçiş yapılır. */
    private const val TOO_MUCH = 1.0

    private class Choice(val plan: MixPlan, val cost: Double)

    /** İki şarkının davulu karışım boyunca bundan çok kayıyorsa (saniye) üst üste binmezler. */
    private const val WANDER = 0.024

    /** Yeri seçer, davulları ses üstünde oturtur. */
    fun plan(a: Heard, b: Heard, soundA: Pcm, soundB: Pcm, turn: Int, hands: Hands = Hands()): MixPlan? = chosen(a, b, soundA, soundB, turn, hands)?.let { if (hands.pro && !hands.mixing.ride) it else it.copy(ride = Ride.of(it, a, b)) }

    private fun chosen(a: Heard, b: Heard, soundA: Pcm, soundB: Pcm, turn: Int, hands: Hands): MixPlan? {
        if (hands.mash) mash(a, b)?.let { plan -> if (Align.drift(plan, soundA, soundB) <= WANDER) return Align.of(plan, soundA, soundB) }
        val plan = plan(a, b, turn, together = true, hands) ?: return null
        if (plan.beats > 0 && Align.drift(plan, soundA, soundB) > WANDER) return plan(a, b, turn, together = false, hands)
        return Align.of(plan, soundA, soundB)
    }

    internal fun plan(a: Heard, b: Heard, turn: Int, together: Boolean, hands: Hands = Hands()): MixPlan? {
        if (a.shape.end - a.shape.start < 40 || b.shape.end - b.shape.start < 40) return null
        val blend = if (together && hands.blends) blend(a, b, turn, hands) else null
        val quick = hands.pro && hands.mixing.length == DjMixing.Length.SHORT
        val cut = if (hands.cuts && (hands.lifts || quick || blend == null || blend.cost >= TOO_MUCH)) cut(a, b, turn, hands) else null
        // Enerji yükselecekse patlatarak girmek, üst üste binmenin yerini alabilir.
        if (blend != null && blend.cost < TOO_MUCH && (cut == null || !hands.lifts && !quick || cut.cost > blend.cost)) return blend.plan
        val others = listOfNotNull(cut, fade(a, b), blend)
        return others.minByOrNull { it.cost }?.plan
    }

    /** Ne kadarının duyulmadan geçileceği. */
    private fun lost(a: Heard, leaves: Double, b: Heard, enters: Double) =
        // Uzun bir kapanışın sonunu beklemek de boşluktur.
        skipped(a.shape.bodyEnd - leaves, 0.022) + 0.03 * (leaves - a.shape.bodyEnd - 3).coerceAtLeast(0.0) + entered(enters - b.shape.start)

    /** Gelenin geçilen başı. Uyan yer ileride ise kırk beşinci saniyeden de girilir; ucuz ama bedava değil, eşit yerlerden öndeki seçilir. */
    private fun entered(seconds: Double) = 0.006 * seconds.coerceAtLeast(0.0) + 0.006 * (seconds - 30).coerceAtLeast(0.0)

    /** On iki saniyeye kadarı dikkat çekmez; fazlası şarkıdan çalmaktır. */
    private fun skipped(seconds: Double, each: Double) = each * seconds.coerceAtLeast(0.0) + 0.035 * (seconds - 12).coerceAtLeast(0.0)

    private fun blend(a: Heard, b: Heard, turn: Int, hands: Hands): Choice? {
        val tail = a.shape.tail?.takeIf { it.trust >= TRUST } ?: return null
        val head = b.shape.head?.takeIf { it.trust >= TRUST } ?: return null
        val period = listOf(head.period, head.period * 2, head.period / 2).minBy { abs(it / tail.period - 1) }
        if (abs(period / tail.period - 1) > MOST_STRETCH) return null
        val sure = tail.bar >= BAR && head.bar >= BAR
        val harmony = MixPlan.fits(a.shape.key, b.shape.key)
        val turnsA = a.turns(tail)
        val turnsB = b.turns(head.copy(period = period))
        val phraseA = a.phrases(tail)
        val phraseB = b.phrases(head.copy(period = period), b.shape.bodyStart)
        // Profesyonellerin tempo ayarı çoğunlukla yüzde beşin altındadır (Kim ve ötekiler 2020); üstü olur ama istenmez.
        val strained = 0.20 * ((abs(period / tail.period - 1) - 0.05) / 0.05).coerceIn(0.0, 1.0)
        val barA = 4 * tail.period
        val barB = 4 * period
        val mean = (tail.period + period) / 2
        var best: Choice? = null
        val taste = if (hands.pro) hands.mixing.length else DjMixing.Length.AUTO
        for (count in listOf(64, 32, 16, 8)) {
            val length = count * mean
            if (length < 3.5 || length > (if (count == 64) LONGEST else if (taste == DjMixing.Length.LONG) 26.0 else 19.0) || !sure && count > 16) continue
            // On altı ölçülük geçiş enerjiyi değiştirmez: yükselişte yapılmaz.
            if (count == 64 && (hands.lifts && taste != DjMixing.Length.LONG || !harmony)) continue
            if (taste == DjMixing.Length.SHORT && count > 16) continue
            val sized = when (taste) {
                DjMixing.Length.AUTO -> when (count) { 64 -> if (hands.pro) -0.04 else 0.04; 32 -> 0.0; 16 -> 0.10; else -> 0.32 }
                DjMixing.Length.SHORT -> if (count == 8) 0.0 else 0.10
                DjMixing.Length.LONG -> when (count) { 64 -> -0.20; 32 -> 0.0; 16 -> 0.30; else -> 0.60 }
            }
            var from = tail.first + ceil((maxOf(a.from + 0.2, a.shape.start + 20) - tail.first) / barA) * barA
            while (from + count * tail.period <= minOf(a.shape.end, a.to) + 0.05) {
                val middle = from + count / 2 * tail.period
                val end = from + count * tail.period
                // Beşte birlik parçalarda sesler: her karışım için bir kez.
                val singsA = DoubleArray(PARTS) { a.voice(from + (end - from) * it / PARTS, from + (end - from) * (it + 1) / PARTS) }
                val looped = if (count >= 16) a.voice(middle - barA, middle) else 1.0
                val quiet = (a.loud - 9 - a.level(from, middle)).coerceAtLeast(0.0)
                val baseA = 0.05 * quiet - 0.17 * turnsA(middle) - 0.05 * turnsA(from) - 0.16 * phraseA(middle) + strained + sized
                var cue = head.first + ceil((maxOf(b.from, b.shape.start - 0.05, 0.0) - head.first) / barB) * barB
                while (cue + count * period <= minOf(b.to - 1, b.shape.end - 20, b.shape.bodyStart + DEEPEST)) {
                    val swapB = cue + count / 2 * period
                    val join = cue + count * period
                    val singsB = DoubleArray(PARTS) { b.voice(cue + (join - cue) * it / PARTS, cue + (join - cue) * (it + 1) / PARTS) }
                    // Bas gelene geçtikten sonra sahne onundur: orada susarsa boşluk duyulur.
                    val gap = (PARTS / 2 until PARTS).maxOf { b.loud - 9 - b.level(cue + (join - cue) * it / PARTS, cue + (join - cue) * (it + 1) / PARTS) }.coerceIn(0.0, 20.0)
                    val hollow = 0.05 * gap + 0.07 * (b.shape.bodyStart - swapB).coerceIn(0.0, 12.0) + 0.02 * (abs(a.level(middle - 4, middle) - b.level(join, join + 4)) - 5).coerceIn(0.0, 12.0)
                    val baseB = hollow - 0.17 * turnsB(swapB) - 0.05 * turnsB(join) - 0.16 * phraseB(swapB) + lost(a, middle, b, cue) + 0.25 * (singsB[0] + singsB[1]) / 2
                    for (variant in 0..2) {
                        val loop = variant == 2
                        if (loop && (count < 16 || !sure || looped > 0.35 || hands.pro && MixStyle.LOOP in hands.mixing.off)) continue
                        val clash = variant == 1
                        if (!harmony && !clash) continue
                        // Ezgilerin duyulma payı; [Blend]'deki eğrilerin kabası.
                        var both = 0.0
                        for (i in 0 until PARTS) {
                            val x = (i + 0.5) / PARTS
                            val hearA = if (clash) (if (x < 0.46) 1.0 else 0.0) else (1 - (x - 0.42) / 0.5).coerceIn(0.0, 1.0)
                            val hearB = if (clash) (if (x > 0.5) 1.0 else 0.0) else ((x - 0.18) / 0.34).coerceIn(0.0, 1.0)
                            both += (if (loop && x > 0.5) looped else singsA[i]) * hearA * singsB[i] * hearB
                        }
                        val leaving = if (loop) looped * 0.2 else if (clash) singsA[PARTS / 2] * 0.35 else (singsA[PARTS - 3] + singsA[PARTS - 2]) / 2 * 0.3
                        // Söze yer açıldığı için ([Ride]) çakışma eskisi kadar rahatsız etmez, ama yine istenmez.
                        val cost = baseA + baseB + 1.9 * both / PARTS * 2 + leaving + (if (clash) 0.16 else 0.0) + (if (loop) 0.10 else 0.0)
                        if (best == null || cost < best.cost) {
                            val style = when {
                                loop -> MixStyle.LOOP
                                // Söyleyen biri bırakılıyorsa sesi yankıyla erir.
                                !sure && singsA[if (clash) PARTS / 2 - 1 else PARTS - 3] <= 0.55 -> MixStyle.SOFT
                                hands.pro -> hands.pick(blends(singsA[if (clash) PARTS / 2 - 1 else PARTS - 3], hands))
                                singsA[if (clash) PARTS / 2 - 1 else PARTS - 3] > 0.55 -> MixStyle.WASH
                                turn % 5 == 0 -> MixStyle.SINK
                                turn % 17 == 0 -> MixStyle.JET
                                else -> MixStyle.BLEND
                            }
                            best = Choice(MixPlan(from, cue, count, tail.period, period, style = style, swap = count / 2.0, clash = clash), cost)
                        }
                    }
                    cue += barB
                }
                from += barA
            }
        }
        return best
    }

    /**
     * İki şarkı uzun süre bir arada. Yalnız gerçekten uyuyorlarsa: vuruşlar ve ölçü başları kesin, hızlar çok yakın, tonlar
     * komşu ve biri söylerken öteki susuyor. Böyle bir yer yoksa null; zorlanan karışım iki şarkıyı da bozar.
     */
    internal fun mash(a: Heard, b: Heard): MixPlan? {
        val tail = a.shape.tail?.takeIf { it.trust >= TRUST && it.bar >= BAR } ?: return null
        val head = b.shape.head?.takeIf { it.trust >= TRUST && it.bar >= BAR } ?: return null
        val period = listOf(head.period, head.period * 2, head.period / 2).minBy { abs(it / tail.period - 1) }
        if (abs(period / tail.period - 1) > MASH_STRETCH || a.shape.key == null || b.shape.key == null || !MixPlan.fits(a.shape.key, b.shape.key)) return null
        val turnsA = a.turns(tail)
        val turnsB = b.turns(head.copy(period = period))
        val barA = 4 * tail.period
        val barB = 4 * period
        var best: Pair<MixPlan, Double>? = null
        for ((count, swap) in listOf(48 to 32, 32 to 20)) {
            if (count * (tail.period + period) / 2 > MASH_LONGEST) continue
            var from = tail.first + ceil((maxOf(a.from + 0.2, a.shape.start + 20) - tail.first) / barA) * barA
            while (from + count * tail.period <= minOf(a.shape.end, a.to) + 0.05) {
                val bars = count / 4
                val singsA = DoubleArray(bars) { a.voice(from + it * barA, from + (it + 1) * barA) }
                val middle = from + swap * tail.period
                val weak = (0 until bars).maxOf { a.loud - 9 - a.level(from + it * barA, from + (it + 1) * barA) }.coerceIn(0.0, 20.0)
                var cue = head.first + ceil((maxOf(b.from, b.shape.start - 0.05, 0.0) - head.first) / barB) * barB
                while (cue + count * period <= minOf(b.to - 1, b.shape.end - 20, b.shape.bodyStart + DEEPEST)) {
                    var both = 0.0
                    var one = 0.0
                    for (i in 0 until bars) {
                        val x = singsA[i]
                        val y = b.voice(cue + i * barB, cue + (i + 1) * barB)
                        both += minOf(x, y) / bars
                        one += abs(x - y) / bars
                    }
                    if (both <= MASH_BOTH && one >= MASH_ONE) {
                        val swapB = cue + swap * period
                        val cost = 3 * both - 0.8 * one + 0.05 * weak - 0.17 * (turnsA(middle) + turnsB(swapB)) + lost(a, middle, b, cue) + 0.05 * (b.loud - 9 - b.level(swapB, swapB + 8)).coerceAtLeast(0.0) + (if (count == 48) 0.0 else 0.1)
                        if (best == null || cost < best.second) best = MixPlan(from, cue, count, tail.period, period, style = MixStyle.MASH, swap = swap.toDouble()) to cost
                    }
                    cue += barB
                }
                from += barA
            }
        }
        return best?.takeIf { it.second < MASH_WORTH }?.first
    }

    /** Üst üste binmenin biçimleri, en uygunundan: söz sürüyorsa yankı, iniyorsa eriyen, yoksa temiz. */
    private fun blends(sings: Double, hands: Hands): List<MixStyle> = when {
        sings > 0.55 -> listOf(MixStyle.WASH, MixStyle.BLEND, MixStyle.SINK)
        hands.calms -> listOf(MixStyle.SINK, MixStyle.WASH, MixStyle.BLEND)
        else -> listOf(MixStyle.BLEND, MixStyle.SINK, MixStyle.JET, MixStyle.WASH)
    }

    /** On altı ölçülük geçişin en uzunu, saniye. */
    private const val LONGEST = 33.0
    private const val MASH_STRETCH = 0.05
    private const val MASH_LONGEST = 27.0
    private const val MASH_BOTH = 0.20
    private const val MASH_ONE = 0.35
    private const val MASH_WORTH = 0.45
    private const val PARTS = 8

    /** Hızları uymuyor ya da üst üste binince karışacaklar: gidenin ölçü başında kesilir, gelen dolu yerinden girer. */
    private fun cut(a: Heard, b: Heard, turn: Int, hands: Hands): Choice? {
        val tail = a.shape.tail?.takeIf { it.trust >= TRUST } ?: return null
        val head = b.shape.head?.takeIf { it.trust >= TRUST && it.bar >= BAR }
        val barA = 4 * tail.period
        val turnsA = a.turns(tail)
        val phraseA = a.phrases(tail)
        val leaves = generateSequence(tail.first + ceil((maxOf(a.from + barA, a.shape.start + 20 + barA) - tail.first) / barA) * barA) { it + barA }
            .takeWhile { it <= minOf(a.shape.end - 0.3, a.shape.bodyEnd + 1) }
            .map { at ->
                // Söz bitmiş olsun: kesimden hemen önce söylenen, hemen sonra da söyleniyorsa sözün ortasıdır.
                val midway = minOf(a.voice(at - 1.2, at), a.voice(at, at + 1.2))
                at to skipped(a.shape.bodyEnd - at, 0.022) + 0.9 * midway - 0.17 * turnsA(at) - 0.16 * phraseA(at) + 0.04 * (a.loud - 9 - a.level(at - 4, at)).coerceAtLeast(0.0)
            }.minByOrNull { it.second } ?: return null
        val last = minOf(b.to - 2 * barA, b.shape.bodyStart + DEEPEST, b.shape.end - 20)
        val enters = if (head == null) listOf(b.shape.bodyStart to 0.12 + entered(b.shape.bodyStart - b.shape.start)) else {
            val barB = 4 * head.period
            val turnsB = b.turns(head)
            val phraseB = b.phrases(head, b.shape.bodyStart)
            generateSequence(head.first + ceil((maxOf(b.from, 0.0) - head.first) / barB) * barB) { it + barB }.takeWhile { it <= last }.map { at ->
                // Gelen tam gücüyle girmeli; söz ortasından girmesin.
                val weak = (b.loud - 6 - b.level(at, at + 4)).coerceAtLeast(0.0)
                val midway = minOf(b.voice(at - 1.2, at), b.voice(at, at + 1.2))
                at to entered(at - b.shape.start) + 0.06 * weak + 0.7 * midway - 0.17 * turnsB(at) - 0.16 * phraseB(at)
            }.toList()
        }
        val (cut, costA) = leaves
        val (cue, costB) = enters.minByOrNull { it.second } ?: return null
        val sure = tail.bar >= BAR
        val sings = a.voice(cut - barA, cut) > 0.5
        val wild = sure && a.drums(cut - barA, cut) > 0.5 && b.level(cue, cue + 4) > b.loud - 4 && a.level(cut - 4, cut) > a.loud - 4
        // Gösterişli efektler ancak ikisi de coşkuluyken ve arada bir; her geçişte duyulunca oyuncak olur.
        val style = when {
            hands.pro -> hands.pick(cuts(sings, wild, hands))
            wild && !sings && turn % 9 == 0 -> MixStyle.ROLL
            wild && !sings && turn % 4 == 0 -> MixStyle.RISE
            wild && turn % 23 == 0 -> MixStyle.GATE
            wild && turn % 31 == 0 -> MixStyle.SPIN
            !sings && turn % 37 == 0 -> MixStyle.BRAKE
            sings || turn % 2 == 0 -> MixStyle.ECHO
            else -> MixStyle.REVERB
        }
        return Choice(MixPlan(cut - barA, cue, 0, tail.period, 0.0, fade = 2 * barA, style = style), 0.45 - (if (hands.lifts && wild) 0.30 else 0.0) - (if (hands.pro && hands.mixing.length == DjMixing.Length.SHORT) 0.25 else 0.0) + costA + costB)
    }

    /** Kesimin biçimleri: yükselişte önce tırmanan, inişte önce sönen; söz varken sözü yutan. */
    private fun cuts(sings: Boolean, wild: Boolean, hands: Hands): List<MixStyle> = when {
        sings -> listOf(MixStyle.ECHO, MixStyle.REVERB, MixStyle.GATE.takeIf { wild } ?: MixStyle.ECHO).distinct()
        hands.lifts && wild -> listOf(MixStyle.RISE, MixStyle.ROLL, MixStyle.GATE, MixStyle.ECHO)
        hands.calms -> listOf(MixStyle.REVERB, MixStyle.ECHO, MixStyle.BRAKE)
        wild -> listOf(MixStyle.ECHO, MixStyle.ROLL, MixStyle.REVERB, MixStyle.RISE, MixStyle.SPIN)
        else -> listOf(MixStyle.ECHO, MixStyle.REVERB)
    }

    /** Vuruşu belirsiz şarkılar: söz üst üste binmeyen yerde, birinin sönüşü ötekinin girişini örter. */
    private fun fade(a: Heard, b: Heard): Choice? {
        var best: Choice? = null
        for (length in listOf(9.0, 7.0, 5.0)) {
            var from = maxOf(a.from + 0.2, a.shape.start + 20, a.shape.bodyEnd - 26)
            while (from + length <= minOf(a.shape.end, a.to)) {
                val leaving = a.voice(from + length * 0.5, from + length)
                val costA = 0.03 * (a.shape.bodyEnd - from - length * 0.5).coerceAtLeast(0.0) + 0.03 * (from - a.shape.bodyEnd - 4).coerceAtLeast(0.0) + 0.05 * (a.loud - 16 - a.level(from, from + length / 2)).coerceAtLeast(0.0) + 0.3 * leaving
                var cue = maxOf(b.from, b.shape.start, 0.0)
                val stop = minOf(b.shape.bodyStart + 6, b.to - length - 1, b.shape.end - 20 - length)
                while (cue <= stop) {
                    var both = 0.0
                    for (i in 1..3) both += a.voice(from + length * i / 5, from + length * (i + 1) / 5) * b.voice(cue + length * i / 5, cue + length * (i + 1) / 5) / 3
                    val cost = 0.60 + costA + 0.03 * (cue - b.shape.start) + 0.05 * (b.shape.bodyStart - cue - length).coerceIn(0.0, 10.0) + 1.6 * both + (if (length < 6) 0.12 else 0.0)
                    if (best == null || cost < best.cost) best = Choice(MixPlan(from, cue, 0, 0.0, 0.0, fade = length, clash = !MixPlan.fits(a.shape.key, b.shape.key) || both > 0.3), cost)
                    cue += 0.5
                }
                from += 0.5
            }
        }
        return best
    }
}
