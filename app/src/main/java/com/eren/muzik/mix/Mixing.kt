package com.eren.muzik.mix

/** Sıradaki geçişin hali; liste sayfasında yazar ki neden karışmadığı bilinsin. */
enum class MixStage { OFF, ROOM, BATTERY, DATA, FETCHING, PREPARING, READY, NONE }

/** [list] çalan çalma listesi; [atMs] hazırsa geçişin gidende başlayacağı yer. */
data class MixStatus(val list: Long? = null, val stage: MixStage = MixStage.OFF, val atMs: Long = 0, val plot: MixPlot? = null)

/** Çalınmaya hazır karışım; [from] ve [to] sıra öğelerinin kimliği. */
class ReadyMix(val from: String, val to: String, val mix: Mix, val plot: MixPlot? = null)

/** Geçişin ekranda yazan hali: biçimi, kaç ölçü sürdüğü (kesimde ve sade geçişte 0) ve iki şarkının hızı. */
data class MixPlot(val style: MixStyle, val bars: Int, val fromBpm: Int?, val toBpm: Int?) {
    companion object {
        fun of(plan: MixPlan) = MixPlot(plan.style, plan.beats / 4, plan.periodA.takeIf { it > 0 }?.let { Math.round(60 / it).toInt() }, plan.periodB.takeIf { it > 0 }?.let { Math.round(60 / it).toInt() })
    }
}

/**
 * Şu an süren karışım. Ses çıkışta birikip geç duyulduğu için ne kadarının geçtiği işlemciye değil, duyulan konuma
 * bakılarak bulunur. [from] ve [to] sıra öğeleri; [fromMs] gidende başladığı, [joinMs] gelende bittiği yer.
 */
data class Mixing(val from: Long, val to: Long, val fromMs: Long, val lengthMs: Long, val joinMs: Long) {
    /** Oynatıcının [rawMs] dediği konumdan duyulan yer. Giden, karışımın yarısında [aheadMs] ileri alınır ve orada biter. */
    fun heard(itemId: Long?, rawMs: Long, aheadMs: Long): Long = if (itemId != from || rawMs < fromMs) rawMs else (rawMs - aheadMs).coerceIn(fromMs, fromMs + lengthMs / 2)

    /** Karışımın neresindeyiz, 0-1. Dışındaysak ya da başka şarkı çalıyorsa null. */
    fun progress(itemId: Long?, positionMs: Long): Float? {
        val passed = when (itemId) {
            from -> positionMs - fromMs
            to -> lengthMs - (joinMs - positionMs)
            else -> return null
        }
        return if (passed in 0 until lengthMs) passed.toFloat() / lengthMs else null
    }
}
