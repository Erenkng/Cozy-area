package com.eren.muzik.map

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Haritaya girecek şarkı. [energy] kitaplığın ortalamasına göre hareketlilik (-2,5 ile 2,5), ölçülmemişse null. [artist]
 * aynı olanlar yan yana durur; [traits] sanatçının türleri.
 */
data class MapSong(val id: Long, val artist: String?, val energy: Double?, val minor: Boolean?, val year: Int?, val plays: Int, val traits: Set<String> = emptySet())

/** Haritadaki yer; bir birim iki yıldızın arasında kalan en az aralık. */
data class Star(val song: MapSong, val x: Float, val y: Float)

/** Bir sanatçının yıldızları ve onları birbirine bağlayan çizgiler ([lines], yıldız sıraları). */
class Cluster(val name: String, val stars: List<Int>, val lines: List<Pair<Int, Int>>, val x: Float, val y: Float)

/**
 * Kitaplığın gökyüzü. Soldan sağa sakinden harekete, aşağıdan yukarıya karanlıktan neşeye. Yer rastgele değildir: aynı
 * kitaplık hep aynı haritayı verir, bir şarkı eklenince ötekiler aynı bölgede kalır.
 */
class SongMap(val stars: List<Star>, val clusters: List<Cluster>, val radius: Float) {
    companion object {
        /** [together] art arda dinlenen sanatçı çiftleri ve kaç kez. */
        fun of(songs: List<MapSong>, together: Map<Pair<String, String>, Int> = emptyMap()): SongMap {
            if (songs.isEmpty()) return SongMap(emptyList(), emptyList(), 1f)
            val span = 0.62f * sqrt(songs.size.toFloat()) + 1.6f
            val groups = songs.indices.groupBy { songs[it].artist }
            // Ölçülmemiş şarkı sanatçısının ortalamasını, o da yoksa ortayı alır.
            fun mean(of: List<Int>, read: (MapSong) -> Double?): Double? = of.mapNotNull { read(songs[it]) }.takeIf { it.isNotEmpty() }?.average()
            val hopes = Array(songs.size) { floatArrayOf(0f, 0f) }
            groups.forEach { (artist, own) ->
                val energy = mean(own) { it.energy } ?: 0.0
                val bright = mean(own) { song -> song.minor?.let { if (it) -1.0 else 1.0 } } ?: 0.0
                val home = noise(artist.hashCode().toLong())
                own.forEach { i ->
                    val song = songs[i]
                    val shake = noise(song.id * 7919 + 13)
                    val x = (song.energy ?: energy) / 1.9
                    val y = 0.55 * (song.minor?.let { if (it) -1.0 else 1.0 } ?: bright) + 0.16 * x
                    hopes[i][0] = (((x + 0.16 * home.first + 0.10 * shake.first).coerceIn(-1.25, 1.25)) * span).toFloat()
                    hopes[i][1] = (((y + 0.42 * home.second + 0.12 * shake.second).coerceIn(-1.25, 1.25)) * span).toFloat()
                }
            }
            // Önce sanatçılar yerleşir: benzer türdekiler ve art arda dinlenenler birbirini çeker.
            val named = groups.filterKeys { it != null }.entries.sortedWith(compareBy({ -it.value.size }, { it.key }))
            val centers = named.map { (_, own) -> floatArrayOf(own.map { hopes[it][0] }.average().toFloat(), own.map { hopes[it][1] }.average().toFloat()) }
            settle(named.map { it.key!! }, named.map { it.value.size }, named.map { songs[it.value.first()].traits }, centers, together, span)
            val spots = Array(songs.size) { hopes[it].copyOf() }
            named.forEachIndexed { n, (_, own) ->
                // Tek şarkılık sanatçı kendi yerinde durur; çok şarkılılar bir takımyıldız olur.
                val pull = if (own.size == 1) 0.25f else 0.72f
                own.forEach { i -> for (k in 0..1) spots[i][k] = hopes[i][k] * (1 - pull) + centers[n][k] * pull }
            }
            spread(spots)
            val radius = spots.maxOf { hypot(it[0], it[1]) } + 1f
            val stars = songs.indices.map { Star(songs[it], spots[it][0], spots[it][1]) }
            val clusters = named.filter { it.value.size >= 2 }.map { (artist, own) ->
                Cluster(artist!!, own, tree(own, spots), own.map { spots[it][0] }.average().toFloat(), own.map { spots[it][1] }.average().toFloat())
            }
            return SongMap(stars, clusters, radius)
        }

        /** Kalabalık kitaplıkta da kısa sürsün: yalnız en çok şarkısı olan [MOST_ARTISTS] sanatçı birbirine bakar. */
        private fun settle(names: List<String>, sizes: List<Int>, traits: List<Set<String>>, at: List<FloatArray>, together: Map<Pair<String, String>, Int>, span: Float) {
            val many = names.size.coerceAtMost(MOST_ARTISTS)
            val rooms = FloatArray(many) { 0.62f * sqrt(sizes[it].toFloat()) + 0.4f }
            val homes = at.map { it.copyOf() }
            val place = names.withIndex().associate { it.value to it.index }
            class Bond(val a: Int, val b: Int, val strength: Float)
            val bonds = ArrayList<Bond>()
            for (a in 0 until many) for (b in 0 until a) {
                val shared = traits[a].count { it in traits[b] }
                if (shared > 0) bonds += Bond(a, b, 0.05f * shared / minOf(traits[a].size, traits[b].size))
            }
            together.forEach { (pair, times) ->
                val a = place[pair.first] ?: return@forEach
                val b = place[pair.second] ?: return@forEach
                if (a != b && a < many && b < many && times >= 2) bonds += Bond(a, b, 0.02f * times.coerceAtMost(4))
            }
            repeat(60) { round ->
                val calm = 1f - round / 70f
                bonds.forEach { bond ->
                    val dx = at[bond.b][0] - at[bond.a][0]
                    val dy = at[bond.b][1] - at[bond.a][1]
                    val far = hypot(dx, dy) - rooms[bond.a] - rooms[bond.b]
                    if (far <= 0) return@forEach
                    val step = bond.strength * calm * (far / (far + span))
                    at[bond.a][0] += dx * step; at[bond.a][1] += dy * step
                    at[bond.b][0] -= dx * step; at[bond.b][1] -= dy * step
                }
                for (a in 0 until many) for (b in 0 until a) {
                    val dx = at[a][0] - at[b][0]
                    val dy = at[a][1] - at[b][1]
                    val room = rooms[a] + rooms[b]
                    if (abs(dx) >= room || abs(dy) >= room) continue
                    val d = hypot(dx, dy)
                    if (d >= room) continue
                    val (ux, uy) = if (d < 1e-3f) noise((a * 31L + b)).let { it.first.toFloat() to it.second.toFloat() } else dx / d to dy / d
                    val push = (room - d) * 0.32f
                    at[a][0] += ux * push; at[a][1] += uy * push
                    at[b][0] -= ux * push; at[b][1] -= uy * push
                }
                for (a in 0 until many) for (k in 0..1) at[a][k] += (homes[a][k] - at[a][k]) * 0.06f
            }
        }

        /** Üst üste binen yıldızları aralar; her adımda yalnız komşu karelere bakılır. */
        private fun spread(spots: Array<FloatArray>) {
            repeat(70) {
                val cells = HashMap<Long, MutableList<Int>>()
                fun cell(x: Int, y: Int) = (x.toLong() shl 32) or (y.toLong() and 0xffffffffL)
                spots.forEachIndexed { i, p -> cells.getOrPut(cell(floor(p[0]).toInt(), floor(p[1]).toInt())) { ArrayList() } += i }
                var moved = false
                spots.forEachIndexed { i, p ->
                    val cx = floor(p[0]).toInt()
                    val cy = floor(p[1]).toInt()
                    for (gx in cx - 1..cx + 1) for (gy in cy - 1..cy + 1) cells[cell(gx, gy)]?.forEach { j ->
                        if (j <= i) return@forEach
                        val q = spots[j]
                        val dx = q[0] - p[0]
                        val dy = q[1] - p[1]
                        val d = hypot(dx, dy)
                        if (d >= 1f) return@forEach
                        moved = true
                        val (ux, uy) = if (d < 1e-3f) noise(i * 131L + j).let { it.first.toFloat() to it.second.toFloat() } else dx / d to dy / d
                        val push = (1.02f - d) * 0.5f
                        p[0] -= ux * push; p[1] -= uy * push
                        q[0] += ux * push; q[1] += uy * push
                    }
                }
                if (!moved) return
            }
        }

        /** En kısa toplam uzunlukla bütün yıldızları bağlar; çok uzak kalan bağlanmaz. */
        private fun tree(own: List<Int>, spots: Array<FloatArray>): List<Pair<Int, Int>> {
            // Yüzlerce şarkılık sanatçıda çizgiler zaten karalamaya döner.
            if (own.size !in 2..60) return emptyList()
            fun far(a: Int, b: Int) = hypot(spots[a][0] - spots[b][0], spots[a][1] - spots[b][1])
            val near = HashMap<Int, Int>()
            val left = own.drop(1).toMutableSet()
            left.forEach { near[it] = own[0] }
            val lines = ArrayList<Pair<Int, Int>>()
            while (left.isNotEmpty()) {
                val next = left.minWith(compareBy({ far(it, near.getValue(it)) }, { it }))
                left -= next
                if (far(next, near.getValue(next)) < LONGEST) lines += near.getValue(next) to next
                left.forEach { if (far(it, next) < far(it, near.getValue(it))) near[it] = next }
            }
            return lines
        }

        /** Aynı sayıya hep aynı küçük sapma, birim dairenin içinde. */
        private fun noise(seed: Long): Pair<Double, Double> {
            var z = seed * -7046029254386353131L
            z = (z xor (z ushr 30)) * -4658895280553007687L
            z = (z xor (z ushr 27)) * -7723592293110705685L
            z = z xor (z ushr 31)
            val angle = ((z ushr 32) and 0xFFFF) / 65_536.0 * 2 * Math.PI
            val out = sqrt((z and 0xFFFF) / 65_536.0)
            return cos(angle) * out to sin(angle) * out
        }

        private const val MOST_ARTISTS = 400
        private const val LONGEST = 5f
    }
}
