package com.eren.muzik.dj

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset
import kotlin.math.abs
import kotlin.random.Random

class DjSetTest {
    private val artists = listOf("Duman", "Mor ve Ötesi", "Mor", "Sezen Aksu", "Arctic Monkeys")
    private fun order(text: String) = DjOrder.of(text, artists)

    @Test
    fun `karisik istek tek seferde anlasilir`() {
        assertEquals(DjOrder(like = "Duman", most = 0.0, years = 2010..2100), order("Duman gibi ama daha sakin, 2010 sonrası"))
        assertEquals(DjOrder(least = 0.35, topic = DjTopic.ROAD, turkish = true), order("yolda giderken hareketli Türkçe şarkılar"))
        assertEquals(DjOrder(artist = "Mor ve Ötesi", years = 1990..1999), order("Mor ve Ötesi 90'lar"))
        assertEquals(DjOrder(without = setOf("Sezen Aksu"), liked = true), order("beğendiklerimden çal ama Sezen Aksu olmasın"))
        assertEquals(DjOrder(years = 1995..2005, known = false), order("1995 ile 2005 arası hiç dinlemediğim"))
        assertEquals(45, order("45 dakika çal")!!.minutes)
        assertEquals(DjOrder(minutes = 120, most = -0.35), order("2 saat sakin bir şeyler"))
        assertNull("tanınmayan yazı eskisi gibi aranır", order("lo-fi hip hop"))
        assertNull(order("bir şeyler çal"))
    }

    @Test
    fun `kural olarak soylenen yok tersine doner`() {
        assertEquals(DjOrder(least = -0.2), order("bu gece yavaş şarkı yok"))
        assertEquals(DjOrder(most = 0.2), order("hızlı şarkı istemiyorum"))
        assertEquals(DjOrder(silent = true), order("konuşmadan çal"))
        val both = order("bu gece yavaş şarkı yok")!!.with(order("Duman olmasın")!!)
        assertEquals(DjOrder(least = -0.2, without = setOf("Duman")), both)
        assertEquals("sonra söylenen geçer", DjOrder(most = -0.35, without = setOf("Duman")), both.with(order("sakin olsun")!!))
    }

    private val random = Random(2)
    private val songs = (1L..160L).map { DjSong(it, "Ş$it", "S${it % 40}", durationMs = random.nextLong(150_000, 280_000), playCount = 2, year = 1980 + (it % 40).toInt()) }
    private val feels = songs.associate { it.id to DjFeel(random.nextDouble(-1.6, 1.6), bpm = random.nextDouble(70.0, 180.0)) }
    private fun brain(songs: List<DjSong> = this.songs, rules: DjOrder = DjOrder(), seed: Int = 1) = DjBrain(songs, emptyList(), 0, ZoneOffset.UTC, 3, Random(seed), feels = feels, rules = rules)

    @Test
    fun `cizilen enerji izlenir`() {
        val set = DjSet(DjSet.Kind.CURVE, 60, listOf(0f, 0.25f, 0.5f, 0.75f, 1f, 0.75f, 0.5f, 0.25f, 0f))
        val stops = List(16) { DjStop(set.energy((it + 0.5) / 16)) }
        repeat(5) { seed ->
            val ids = brain(seed = seed).leg(stops, emptySet(), null)!!
            assertEquals(16, ids.toSet().size)
            val off = ids.mapIndexed { i, id -> abs(feels.getValue(id).energy - stops[i].energy!!) }.average()
            assertTrue("sapma $off", off < 0.35)
            assertTrue("aynı sanatçı peş peşe gelmez", ids.zipWithNext().none { (a, b) -> a % 40 == b % 40 })
        }
        assertEquals(DjSet.TOP, set.energy(0.5)!!, 0.01)
    }

    @Test
    fun `sure tutturulur`() {
        repeat(8) { seed ->
            val wanted = 11 * 60_000L + seed * 20_000L
            val ids = brain(seed = seed).leg(List(3) { DjStop() }, emptySet(), null, fillMs = wanted)!!
            val length = ids.sumOf { id -> songs[id.toInt() - 1].durationMs }
            assertTrue("$wanted yerine $length", abs(length - wanted) < 30_000)
        }
    }

    @Test
    fun `yolculuk varis sarkisina yaklasarak biter`() {
        val goal = songs.maxBy { feels.getValue(it.id).energy }
        val from = songs.minBy { feels.getValue(it.id).energy }
        val brain = brain()
        val ids = brain.leg(List(7) { DjStop(closer = (it + 1) / 7.0) }, emptySet(), from.id, goal.id)!!
        assertEquals(goal.id, ids.last())
        assertEquals(7, ids.toSet().size)
        fun near(id: Long) = brain.know.near(brain.song(id)!!, goal)
        assertTrue("sonlar baştan yakın", ids.drop(4).dropLast(1).map(::near).average() > ids.take(2).map(::near).average() + 0.1)
    }

    @Test
    fun `kosuda sarkinin hizi adima uyar`() {
        assertEquals(1.0, DjSet.stride(160.0, 160), 1e-9)
        assertEquals("iki adımda bir vuruş", 1.0, DjSet.stride(80.0, 160), 1e-9)
        assertTrue(DjSet.stride(140.0, 160) < 0.05 && DjSet.stride(null, 160) == 0.0)
        val ids = brain().leg(List(4) { DjStop() }, emptySet(), null, pace = 160)!!
        assertTrue(ids.map { DjSet.stride(feels.getValue(it).bpm, 160) }.average() > 0.6)
    }

    @Test
    fun `kurallarin disina hic cikilmaz`() {
        val rules = DjOrder(least = 0.0, years = 1990..2005)
        val brain = brain(rules = rules)
        assertTrue(brain.enough)
        val ids = DjKind.entries.mapNotNull { brain.block(it, emptySet()) }.flatMap { it.songs }
        assertTrue(ids.isNotEmpty() && ids.all { id -> feels.getValue(id).energy >= 0.0 && songs[id.toInt() - 1].year!! in 1990..2005 })
        assertTrue("çok dar kural yetersizdir", !brain(rules = DjOrder(artist = "S1")).enough)
    }

    @Test
    fun `gibi denen sanatcinin kendisi gelmez`() {
        val block = brain().fit(DjOrder(like = "S5"), emptySet())!!
        assertTrue(block.songs.none { it % 40 == 5L })
        assertNotNull(brain().fit(DjOrder(most = -0.35, years = 1980..1999), emptySet()))
        assertNull(brain().fit(DjOrder(artist = "Yok"), emptySet()))
    }

    @Test
    fun `sozun dili bulunur`() {
        val ours = List(8) { "Bir gün gelir de sen beni ararsan $it ne olur gitme" }.joinToString("\n")
        val theirs = List(8) { "And I will be there when you call my name $it in the night" }.joinToString("\n")
        assertEquals(true, DjTopics.turkish(ours))
        assertEquals(false, DjTopics.turkish(theirs))
        assertNull(DjTopics.turkish("la la la"))
    }

    @Test
    fun `ortak dj ikisinin sevdigini one alir`() {
        fun share(guest: Map<String, Int>) = (1..30).sumOf { seed ->
            DjBrain(songs, emptyList(), 0, ZoneOffset.UTC, 3, Random(seed), feels = feels, guest = guest).leg(List(4) { DjStop() }, emptySet(), null)!!.count { it % 40 in 5L..8L }
        } / 120.0
        val alone = share(emptyMap())
        val both = share(mapOf("s5" to 100, "S6" to 90, "S7" to 80, "S8" to 70))
        assertTrue("$alone, $both", both > alone + 0.15 && both < 0.9)
        val why = DjBrain(songs, emptyList(), 0, ZoneOffset.UTC, 3, Random(1), guest = mapOf("S5" to 100)).why(5, null, null, null)
        assertEquals(DjWhy.Kind.GUEST, why.first().kind)
    }
}
