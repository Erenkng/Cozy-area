package com.eren.muzik.mix

import kotlin.math.abs
import kotlin.math.log2

/** DJ'in seçtiği şarkıları birbirine en iyi karışacak sıraya dizer; hangi şarkıların çalacağı değişmez. */
object MixOrder {
    /** İlk şarkı yerinde kalır: DJ onu anons etmiştir. Ölçülmemiş şarkı her yere orta karar uyar. */
    fun arrange(songs: List<Long>, shapes: Map<Long, SongShape>): List<Long> {
        if (songs.size !in 3..MOST) return songs
        var best = songs
        var least = cost(songs, shapes)
        fun walk(done: List<Long>, left: List<Long>) {
            if (left.isEmpty()) {
                val now = cost(done, shapes)
                if (now < least - 1e-9) {
                    least = now
                    best = done
                }
                return
            }
            for (next in left) walk(done + next, left - next)
        }
        walk(songs.take(1), songs.drop(1))
        return best
    }

    private const val MOST = 6

    private fun cost(order: List<Long>, shapes: Map<Long, SongShape>) = order.zipWithNext { a, b -> apart(shapes[a], shapes[b]) }.sum()

    /** 0 kusursuz uyar, 1 hiç uymaz. */
    internal fun apart(a: SongShape?, b: SongShape?): Double {
        val from = a?.tail?.takeIf { it.trust >= 0.8 }
        val to = b?.head?.takeIf { it.trust >= 0.8 }
        val key = if (a == null || b == null || MixPlan.fits(a.key, b.key)) 0.0 else 0.25
        if (from == null || to == null) return 0.6 + key
        // İki kat hız aynı nabızdır.
        val steps = log2(to.period / from.period)
        val off = abs(steps - Math.round(steps))
        return (off / 0.14).coerceAtMost(0.75) + key
    }
}
