package com.eren.muzik.map

import kotlin.math.abs
import kotlin.math.hypot

/** Haritadaki bir nokta. */
data class Spot(val x: Float, val y: Float)

/** Çizmeden seçilen yollar. */
enum class ReadyRoute { RISE, SLEEP, YEARS, LOVED }

/** Haritadan çalma listesi çıkarma. Sonuçlar [SongMap.stars] sıralarıdır, çalınacakları sırayla. */
object MapRoute {
    const val MOST = 100

    /** Hazır yolların ve "Buradan"ın uzunluğu. */
    const val USUAL = 25

    /**
     * Parmağın çizdiği yolun üstünden geçtiği yıldızlar, geçtiği sırayla. Yol kendine kapanıyorsa (daire) içinde
     * kalanlar da girer. [width] yolun iki yanından kaç birim uzağa bakılacağı.
     */
    fun along(map: SongMap, path: List<Spot>, width: Float): List<Int> {
        if (path.size < 2) return emptyList()
        val lengths = path.zipWithNext { a, b -> hypot(b.x - a.x, b.y - a.y) }
        val total = lengths.sum()
        if (total <= 0f) return emptyList()
        val loop = closed(path, total)
        class Found(val star: Int, val away: Float, val at: Float)
        val found = ArrayList<Found>()
        map.stars.forEachIndexed { i, star ->
            var best = Float.MAX_VALUE
            var at = 0f
            var walked = 0f
            for (k in lengths.indices) {
                val a = path[k]
                val b = path[k + 1]
                val part = if (lengths[k] <= 0f) 0f else (((star.x - a.x) * (b.x - a.x) + (star.y - a.y) * (b.y - a.y)) / (lengths[k] * lengths[k])).coerceIn(0f, 1f)
                val d = hypot(star.x - a.x - (b.x - a.x) * part, star.y - a.y - (b.y - a.y) * part)
                if (d < best) {
                    best = d
                    at = walked + part * lengths[k]
                }
                walked += lengths[k]
            }
            if (loop && inside(path, star.x, star.y)) found += Found(i, 0f, at) else if (best <= width) found += Found(i, best, at)
        }
        // Çoksa yola en yakın olanlar kalır.
        val kept = found.sortedWith(compareBy({ it.away }, { it.star })).take(MOST)
        return if (loop) chain(map, kept.map { it.star }) else lane(map, kept.sortedWith(compareBy({ it.at }, { it.star })).map { it.star to it.at }, width)
    }

    /** Yol boyunca ilerler ama iki kenar arasında zikzak yapmaz: biraz ilerideki yakın yıldız, yandaki uzağa yeğdir. */
    private fun lane(map: SongMap, sorted: List<Pair<Int, Float>>, width: Float): List<Int> {
        val left = sorted.toMutableList()
        val done = ArrayList<Int>()
        while (left.isNotEmpty()) {
            val reach = left.first().second + 1.5f + 2 * width
            val last = done.lastOrNull()?.let { map.stars[it] }
            val next = left.asSequence().takeWhile { it.second <= reach }.minWith(compareBy({ (star, at) -> (if (last == null) 0f else far(last, map.stars[star])) + 0.5f * (at - left.first().second) }, { it.first }))
            left -= next
            done += next.first
        }
        return done
    }

    private fun closed(path: List<Spot>, total: Float) = path.size > 6 && hypot(path.first().x - path.last().x, path.first().y - path.last().y) < 0.16f * total

    private fun inside(path: List<Spot>, x: Float, y: Float): Boolean {
        var within = false
        var j = path.lastIndex
        for (i in path.indices) {
            val a = path[i]
            val b = path[j]
            if ((a.y > y) != (b.y > y) && x < (b.x - a.x) * (y - a.y) / (b.y - a.y) + a.x) within = !within
            j = i
        }
        return within
    }

    /** İlkinden başlayıp her adımda en yakındakine geçer. */
    fun chain(map: SongMap, stars: List<Int>): List<Int> {
        if (stars.size < 3) return stars
        val left = stars.drop(1).toMutableList()
        val done = arrayListOf(stars[0])
        while (left.isNotEmpty()) {
            val from = map.stars[done.last()]
            val next = left.minWith(compareBy({ far(from, map.stars[it]) }, { it }))
            left -= next
            done += next
        }
        return done
    }

    /** [start] çalar, arkası en yakın yıldızdan yıldıza sürer; uzaklaşan yol başladığı yere bağlı kalır. */
    fun from(map: SongMap, start: Int, many: Int = USUAL): List<Int> {
        val home = map.stars[start]
        val left = map.stars.indices.filterTo(ArrayList()) { it != start }
        val done = arrayListOf(start)
        while (left.isNotEmpty() && done.size < many) {
            val from = map.stars[done.last()]
            val next = left.minWith(compareBy({ far(from, map.stars[it]) + 0.35f * far(home, map.stars[it]) }, { it }))
            left -= next
            done += next
        }
        return done
    }

    /** İki yıldızın arası: aradaki yol, en az [USUAL] yarısı kadar şarkı bulunana dek genişler. */
    fun between(map: SongMap, a: Int, b: Int): List<Int> {
        if (a == b) return listOf(a)
        val path = listOf(map.stars[a], map.stars[b]).map { Spot(it.x, it.y) }
        var width = 0.6f
        var found = along(map, path, width)
        while (found.size < USUAL / 2 && width < map.radius) {
            width *= 1.35f
            found = along(map, path, width)
        }
        return listOf(a) + found.filter { it != a && it != b }.take(MOST - 2) + b
    }

    fun ready(map: SongMap, route: ReadyRoute, many: Int = USUAL): List<Int> {
        fun songs(read: (MapSong) -> Double?) = map.stars.indices.mapNotNull { i -> read(map.stars[i].song)?.let { i to it } }
        return when (route) {
            ReadyRoute.RISE -> climb(map, songs { it.energy }, many)
            // Uykuya giderken en sakin yarıda kalınır.
            ReadyRoute.SLEEP -> songs { it.energy }.sortedBy { it.second }.let { all -> climb(map, all.take((all.size + 1) / 2).map { (i, energy) -> i to -energy }, many) }
            ReadyRoute.YEARS -> climb(map, songs { it.year?.toDouble() }, many)
            ReadyRoute.LOVED -> map.stars.indices.filter { map.stars[it].song.plays > 0 }.sortedWith(compareBy({ -map.stars[it].song.plays }, { it })).take(many).let { chain(map, it) }
        }
    }

    /** Değeri baştan sona artan yol: değerler eşit basamaklara bölünür, her basamaktan bir öncekine en yakın yıldız alınır. */
    private fun climb(map: SongMap, songs: List<Pair<Int, Double>>, many: Int): List<Int> {
        val sorted = songs.sortedWith(compareBy({ it.second }, { it.first })).map { it.first }
        if (sorted.size <= many) return sorted
        val done = ArrayList<Int>()
        repeat(many) { k ->
            val step = sorted.subList(k * sorted.size / many, (k + 1) * sorted.size / many)
            val before = done.lastOrNull()?.let { map.stars[it] }
            // Aynı sanatçı üst üste gelmesin.
            done += step.minWith(compareBy({ before != null && before.song.artist != null && map.stars[it].song.artist == before.song.artist }, { if (before == null) abs(map.stars[it].y) else far(before, map.stars[it]) }, { it }))
        }
        return done
    }

    private fun far(a: Star, b: Star) = hypot(a.x - b.x, a.y - b.y)
}
