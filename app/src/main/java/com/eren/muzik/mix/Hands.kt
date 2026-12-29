package com.eren.muzik.mix

/**
 * DJ'in o geçişten beklediği. [flow] enerji ne kadar değişecek: artı yükseliyor, eksi iniyor, sıfır aynı kalıyor. [recent] son
 * geçişlerin biçimi, en yenisi sonda: usta aynı numarayı üst üste yapmaz. [pro] yalnız DJ çalarken; listelerin geçişi ikiliye
 * bağlı kalır ki saklanan liste hep aynı duyulsun.
 */
data class Hands(val pro: Boolean = false, val flow: Double = 0.0, val recent: List<MixStyle> = emptyList(), val mash: Boolean = false, /** Kullanıcının seçtikleri. */ val mixing: DjMixing = DjMixing()) {
    val lifts get() = pro && flow > LIFT
    val calms get() = pro && flow < -LIFT

    /** İki şarkıyı üst üste bindirebilir mi, birini kesebilir mi? Kullanıcı bütün o tür efektleri kapattıysa hayır. */
    val blends get() = !pro || OVER.any { it !in mixing.off }
    val cuts get() = !pro || CUTS.any { it !in mixing.off }

    /**
     * [some] içinden son iki geçişte duyulmamış ilk biçim; hepsi duyulduysa en eskisi. Kapatılan efekt yapılmaz: uygun
     * olanların hepsi kapalıysa aynı türden açık olan yapılır.
     */
    fun pick(some: List<MixStyle>): MixStyle {
        val wanted = some.filter { it !in mixing.off }.ifEmpty { (if (some.first() in OVER) OVER else CUTS).filter { it !in mixing.off } }.ifEmpty { some }
        return choose(wanted)
    }

    private fun choose(wanted: List<MixStyle>): MixStyle = wanted.firstOrNull { it !in recent.takeLast(2) } ?: wanted.minBy { recent.lastIndexOf(it) }

    companion object {
        /** Bundan az değişen enerji aynı sayılır; [com.eren.muzik.dj.DjFeel.energy] ölçüsünde. */
        const val LIFT = 0.45
        private val OVER = listOf(MixStyle.BLEND, MixStyle.WASH, MixStyle.SINK, MixStyle.JET)
        private val CUTS = DjMixing.EFFECTS.filter { it.cuts }
    }
}

/**
 * İki şarkı üst üsteyken söze yer açma: saniyede on kez, hangi şarkının ortadaki sesi ne kadar geri çekilsin (0-1). Usta DJ
 * iki kişiyi aynı anda söyletmez; bas el değiştirene dek söz gidenin, ondan sonra gelenindir.
 */
class Ride(val going: FloatArray, val coming: FloatArray) {
    companion object {
        const val RATE = 10

        /** Geri çekilen ses en çok bu kadar azalır: 14 desibel. Bütün bütün silmek boşluk duyurur. */
        const val MOST = 0.80f

        internal fun of(plan: MixPlan, a: Heard, b: Heard): Ride? {
            if (plan.beats == 0) return null
            val count = (plan.length * RATE).toInt() + 2
            val going = FloatArray(count)
            val coming = FloatArray(count)
            val ends = plan.beats - 2.0
            for (i in 0 until count) {
                val t = i / RATE.toDouble()
                val beat = plan.beatAt(t).coerceAtMost(plan.beats.toDouble())
                val x = plan.from + beat * plan.periodA
                val y = plan.cue + beat * plan.periodB
                // Yarım saniye önceden çekilir: ilk hece de yer bulsun.
                val both = minOf(a.voice(x, x + 0.6), b.voice(y, y + 0.6)).let { ((it - 0.30) / 0.30).coerceIn(0.0, 1.0) }
                val mine = ((beat - plan.swap + 1) / 2).coerceIn(0.0, 1.0)
                going[i] = (MOST * both * mine).toFloat()
                // Sonunda gelen tam kendisidir; canlı sese bağlanırken iz kalmasın.
                coming[i] = (MOST * both * (1 - mine) * ((ends - beat) / 2).coerceIn(0.0, 1.0)).toFloat()
            }
            if (going.max() < 0.05f && coming.max() < 0.05f) return null
            return Ride(calm(going), calm(coming))
        }

        /** Yarım saniyelik yumuşatma: çekilme duyulmasın. */
        private fun calm(of: FloatArray) = FloatArray(of.size) { i -> var sum = 0f; for (d in -3..3) sum += of[(i + d).coerceIn(0, of.lastIndex)]; sum / 7 }.also { it[it.lastIndex] = 0f }
    }

    fun going(t: Double) = at(going, t)
    fun coming(t: Double) = at(coming, t)
    private fun at(of: FloatArray, t: Double): Double {
        val place = (t * RATE).coerceIn(0.0, of.lastIndex.toDouble())
        val i = place.toInt().coerceAtMost(of.size - 2).coerceAtLeast(0)
        return of[i] + (of[i + 1] - of[i]) * (place - i)
    }
}

/** Şarkının sonuna dek beklenmeden bırakılabileceği yer: son nakaratın bitişi. Az bir şey kazandırmayacaksa ya da çok erkense null. */
fun SongShape.leaves(): Double? = hook?.last?.takeIf { it > EARLIEST * bodyEnd && it > 100 && bodyEnd - it > WORTH }

private const val EARLIEST = 0.62
private const val WORTH = 20.0

/** Şarkı [at] saniyesinde, nakaratın ardından bırakılacakmış gibi: geçiş onun çevresinde aranır. Vuruşlar [beatsIn] ile oradan okunur. */
internal fun SongShape.leaving(at: Double): SongShape = copy(bodyEnd = minOf(at + 6, bodyEnd), end = minOf(at + 6 + Scout.OUTRO, end), tail = null)

/** Bu parçanın sonundaki vuruşlar, şarkının kendi saniyesiyle; bulunamazsa null. Şarkının ortasında ölçülmüş ızgara yoktur. */
internal fun beatsIn(pcm: Pcm): BeatGrid? {
    val meter = RhythmMeter(Pcm.RATE)
    for (n in 0 until pcm.frames) meter.add((pcm.samples[2 * n] + pcm.samples[2 * n + 1]) / 65_536.0)
    val shape = meter.result() ?: return null
    return (shape.tail ?: shape.head)?.let { it.copy(first = it.first + pcm.start / Pcm.RATE.toDouble()) }
}
