package com.eren.muzik.together

/**
 * İki telefonun saatleri ayrıdır; karşıdakinin saatini bu telefonunkinden bulur. Soru gidip cevap gelene dek geçen
 * sürenin ortasında cevap verildiği varsayılır. En çabuk dönen sorunun yanılması en azdır, ona güvenilir.
 */
class ClockMatch {
    private class Probe(val tripUs: Long, val offsetUs: Long)

    private val probes = ArrayDeque<Probe>()

    val ready: Boolean get() = probes.size >= LEAST

    fun add(sentUs: Long, theirsUs: Long, gotUs: Long) {
        if (gotUs < sentUs) return
        probes.addLast(Probe(gotUs - sentUs, theirsUs - (sentUs + gotUs) / 2))
        // Saatler çok yavaş da olsa birbirinden kayar; eskiler atılır.
        if (probes.size > KEPT) probes.removeFirst()
    }

    /** Karşıdaki saatin [nowUs] anındaki değeri. */
    fun theirs(nowUs: Long): Long = nowUs + (probes.minByOrNull { it.tripUs }?.offsetUs ?: 0)

    private companion object {
        const val LEAST = 4
        const val KEPT = 24
    }
}
