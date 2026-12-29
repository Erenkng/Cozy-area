package com.eren.muzik.dj

import kotlin.math.abs
import kotlin.math.ln

/**
 * Şarkıları tek tek değil, bütün gidişi birlikte seçer: bir şarkının iyi olması yetmez, öncekinden gelmeli ve sonrakine
 * götürmelidir. Her durakta en umutlu [BEAM] yol tutulur, sonunda en iyisi kalır.
 */
internal class DjPath(
    private val brain: DjBrain,
    private val feels: Map<Long, DjFeel>,
    /** İki şarkının seste ne kadar zor karışacağı, 0-1. */
    private val apart: (Long, Long) -> Double = { _, _ -> 0.0 },
) {
    private class Road(val songs: List<DjSong>, val score: Double, val length: Long)

    /**
     * [stops] kadar şarkı; bulunamazsa null. [from] önce çalan. [goal] varılacak şarkı: yol ona doğru benzer ve onunla biter.
     * [fillMs] verilirse şarkıların toplam süresi ona yaklaşır. [pace] koşu adımı.
     */
    fun walk(pool: List<DjSong>, stops: List<DjStop>, from: DjSong?, goal: DjSong? = null, fillMs: Long? = null, pace: Int? = null): List<DjSong>? {
        if (stops.isEmpty()) return null
        val base = pool.associate { it.id to brain.appeal(it) }
        fun alone(song: DjSong, stop: DjStop): Double {
            val feel = feels[song.id]
            var sum = 0.55 * base.getValue(song.id)
            if (stop.energy != null) sum -= if (feel == null) 1.1 else 1.7 * abs(feel.energy - stop.energy)
            if (pace != null) sum += 3.2 * DjSet.stride(feel?.bpm, pace)
            if (stop.close) sum += 1.1 * (brain.know.chosen(song) + brain.know.love(song))
            if (goal != null) sum += 2.6 * stop.closer * brain.know.near(song, goal) + 0.8 * (1 - stop.closer) * (from?.let { brain.know.near(it, song) } ?: 0.0)
            return sum
        }
        // Son durak varış şarkısının kendisidir.
        val steps = if (goal == null) stops else stops.dropLast(1)
        var roads = listOf(Road(emptyList(), 0.0, 0))
        steps.forEachIndexed { i, stop ->
            val worth = pool.map { it to alone(it, stop) }.sortedByDescending { it.second }.take(if (i == steps.lastIndex && fillMs != null) pool.size else WIDTH)
            val last = i == steps.lastIndex
            roads = roads.flatMap { road ->
                val before = road.songs.lastOrNull() ?: from
                worth.mapNotNull { (song, alone) ->
                    if (road.songs.any { it.id == song.id } || song.id == goal?.id) return@mapNotNull null
                    var score = road.score + alone
                    if (before != null) score += 0.9 * brain.fits(before, song) - 0.5 * apart(before.id, song.id)
                    if (song.artist != null && road.songs.takeLast(2).any { it.artist == song.artist } || song.artist != null && before?.artist == song.artist) score -= 2.2
                    else if (song.artist != null && road.songs.any { it.artist == song.artist }) score -= 1.6
                    // Setin son şarkısı sonuna dek çalar.
                    val length = road.length + if (last && goal == null) song.durationMs else song.heardMs
                    // Süre yalnız son şarkıya bırakılmaz: her durakta payına yakın durulur.
                    if (!last && fillMs != null) score -= abs(length - fillMs * (i + 1.0) / stops.size) / 45_000.0
                    if (last && fillMs != null) score -= abs(length + (goal?.durationMs ?: 0) - fillMs) / 8_000.0
                    if (last && goal != null) score += 0.9 * brain.fits(song, goal) - 0.5 * apart(song.id, goal.id)
                    Road(road.songs + song, score, length)
                }
            }.sortedByDescending { it.score }.take(BEAM).ifEmpty { return null }
        }
        return roads.maxByOrNull { it.score }?.songs?.let { if (goal == null) it else it + goal }
    }

    companion object {
        private const val BEAM = 24
        private const val WIDTH = 90

        /** Sıradan şarkının süresi; daha seçilmemiş duraklar bununla sayılır. */
        const val USUAL_MS = 210_000L
        internal fun odds(chance: Double) = chance.coerceIn(0.01, 0.99).let { ln(it / (1 - it)) }
    }
}
