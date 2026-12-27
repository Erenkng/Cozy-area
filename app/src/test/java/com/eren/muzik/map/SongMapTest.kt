package com.eren.muzik.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

class SongMapTest {
    private fun library(many: Int, artists: Int = many / 9 + 1): List<MapSong> {
        val dice = Random(5)
        val homes = List(artists) { dice.nextDouble(-1.6, 1.6) to dice.nextBoolean() }
        return List(many) { i ->
            val a = (dice.nextDouble() * dice.nextDouble() * artists).toInt()
            MapSong(i + 1L, "Sanatçı $a", (homes[a].first + dice.nextDouble(-0.6, 0.6)).takeIf { i % 11 != 0 }, homes[a].second.takeIf { i % 7 != 0 }, 1980 + dice.nextInt(45), dice.nextInt(30), setOf("tür ${a % 5}"))
        }
    }

    private val map = SongMap.of(library(400))
    private fun far(a: Star, b: Star) = hypot(a.x - b.x, a.y - b.y)

    @Test
    fun `yildizlar ust uste binmez, harita dagilmaz`() {
        for (many in listOf(1, 2, 9, 60, 400, 1500)) {
            val one = SongMap.of(library(many))
            assertEquals(many, one.stars.size)
            assertTrue(one.stars.all { it.x.isFinite() && it.y.isFinite() })
            val nearest = one.stars.map { a -> one.stars.filter { it !== a }.minOfOrNull { far(a, it) } ?: 9f }
            assertTrue("$many ${nearest.min()}", nearest.min() > 0.7f)
            assertTrue("$many ${one.radius}", one.radius < 2.6f * kotlin.math.sqrt(many.toFloat()) + 5)
        }
        assertEquals(0, SongMap.of(emptyList()).stars.size)
    }

    @Test
    fun `hepsi ayni olan kitaplik da acilir`() {
        val same = SongMap.of(List(200) { MapSong(it + 1L, null, null, null, null, 0) })
        assertTrue(same.stars.all { a -> same.stars.all { it === a || far(a, it) > 0.5f } })
    }

    @Test
    fun `ayni kitaplik ayni haritayi verir, yeni sarki otekileri savurmaz`() {
        val songs = library(400)
        assertEquals(map.stars, SongMap.of(songs).stars)
        val more = SongMap.of(songs + MapSong(9_999, "Sanatçı 3", 0.4, true, 2024, 0, setOf("tür 3")))
        val moved = songs.indices.map { far(map.stars[it], more.stars[it]) }.sorted()
        assertTrue("${moved[200]} ${moved.last()}", moved[200] < map.radius * 0.15f)
    }

    @Test
    fun `sagda hareketli, yukarida neseli, yakinda ayni sanatci`() {
        fun mean(of: List<Star>, read: (Star) -> Float) = of.map(read).average()
        val (wild, calm) = map.stars.filter { it.song.energy != null }.partition { it.song.energy!! > 0 }
        assertTrue(mean(wild) { it.x } > mean(calm) { it.x } + map.radius * 0.4)
        val (dark, bright) = map.stars.filter { it.song.minor != null }.partition { it.song.minor!! }
        assertTrue(mean(bright) { it.y } > mean(dark) { it.y } + map.radius * 0.3)
        val same = map.stars.count { star -> map.stars.filter { it !== star }.sortedBy { far(star, it) }.take(3).any { it.song.artist == star.song.artist } }
        assertTrue("$same", same > 260)
    }

    @Test
    fun `sanatcinin cizgileri agac olur ve uzamaz`() = map.clusters.forEach { one ->
        assertTrue(one.lines.size <= (one.stars.size - 1).coerceAtLeast(0))
        assertTrue(one.lines.all { (a, b) -> map.stars[a].song.artist == one.name && map.stars[b].song.artist == one.name && far(map.stars[a], map.stars[b]) < 5f })
    }

    @Test
    fun `cizilen yol gectigi yildizlari sirayla alir`() {
        val r = map.radius
        val path = List(40) { Spot(-r + 2 * r * it / 39, 2f * sin(it / 6f)) }
        val found = MapRoute.along(map, path, 1f)
        assertTrue("${found.size}", found.size in 10..MapRoute.MOST)
        assertEquals(found.size, found.distinct().size)
        assertTrue(found.zipWithNext().all { (a, b) -> map.stars[b].x > map.stars[a].x - 4f })
        assertEquals(found.toSet(), MapRoute.along(map, path.reversed(), 1f).toSet())
        // Zikzak yapmaz: yolun boyu, çizilenin üç katını aşmaz.
        val walked = found.zipWithNext().sumOf { (a, b) -> far(map.stars[a], map.stars[b]).toDouble() }
        assertTrue("$walked", walked < 3 * path.zipWithNext().sumOf { (a, b) -> hypot(a.x - b.x, a.y - b.y).toDouble() })
        assertTrue(MapRoute.along(map, path, 2f).size > found.size)
        assertEquals(emptyList<Int>(), MapRoute.along(map, path.take(1), 1f))
        assertEquals(emptyList<Int>(), MapRoute.along(map, List(5) { Spot(0f, 0f) }, 1f))
    }

    @Test
    fun `daire icindekileri alir, acik yol almaz`() {
        val ring = List(41) { Spot(6f * cos(it * 0.157f), 6f * sin(it * 0.157f)) }
        val within = map.stars.indices.filter { hypot(map.stars[it].x, map.stars[it].y) < 5.8f }
        assertTrue(MapRoute.along(map, ring, 0.1f).containsAll(within.take(MapRoute.MOST)))
        val half = MapRoute.along(map, ring.take(22), 0.3f)
        assertTrue(half.none { hypot(map.stars[it].x, map.stars[it].y) < 5f })
    }

    @Test
    fun `hazir yollar soyledigini yapar`() {
        fun values(route: ReadyRoute, read: (MapSong) -> Double) = MapRoute.ready(map, route).also { assertEquals(it.size, it.distinct().size); assertEquals(MapRoute.USUAL, it.size) }.map { read(map.stars[it].song) }
        val rise = values(ReadyRoute.RISE) { it.energy!! }
        assertEquals(rise.sorted(), rise)
        val sleep = values(ReadyRoute.SLEEP) { it.energy!! }
        assertEquals(sleep.sortedDescending(), sleep)
        val years = values(ReadyRoute.YEARS) { it.year!!.toDouble() }
        assertEquals(years.sorted(), years)
        val loved = values(ReadyRoute.LOVED) { it.plays.toDouble() }.min()
        assertTrue(map.stars.count { it.song.plays > loved } <= MapRoute.USUAL)
        val small = SongMap.of(library(6))
        ReadyRoute.entries.forEach { assertTrue(MapRoute.ready(small, it).size <= 6) }
        ReadyRoute.entries.forEach { assertEquals(emptyList<Int>(), MapRoute.ready(SongMap.of(emptyList()), it)) }
    }

    @Test
    fun `dokunulan yildiz ilk calar, arkasi yakinindan gelir`() {
        val route = MapRoute.from(map, 42)
        assertEquals(42, route.first())
        assertEquals(route.size, route.distinct().size)
        assertTrue(route.all { far(map.stars[42], map.stars[it]) < map.radius * 0.6f })
        val way = MapRoute.between(map, 3, 77)
        assertEquals(3, way.first())
        assertEquals(77, way.last())
        assertTrue(way.size >= MapRoute.USUAL / 2 && way.size == way.distinct().size)
    }

    @Test
    fun `buyuk kitaplik da kisa surer`() {
        val songs = library(4_000)
        SongMap.of(songs)
        val start = System.nanoTime()
        SongMap.of(songs)
        println("HARITA 4000 sarki ${(System.nanoTime() - start) / 1_000_000} ms")
        assertTrue((System.nanoTime() - start) / 1e9 < 4)
    }
}
