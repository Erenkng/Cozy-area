package com.eren.muzik.catalog

import com.eren.muzik.data.CatalogTrack
import com.eren.muzik.data.Mood
import com.eren.muzik.data.SongMood
import com.eren.muzik.dj.DjPlay
import com.eren.muzik.dj.DjSong
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TasteRankTest {
    private val day = 24 * 60 * 60 * 1000L
    private val now = 1_800_000_000_000L
    private fun track(title: String, artist: String) = CatalogTrack("deezer/${(title + artist).hashCode()}", title, artist, null, 200_000, null)
    private fun plays(song: Long, times: Int, daysAgo: Int, done: Boolean = true, ms: Long = 200_000) = List(times) { DjPlay(song, now - daysAgo * day - it * 1_000, ms, done) }

    @Test
    fun `bitirilen artirir, atlanan dusurur, eski dinleme az sayilir`() {
        val songs = listOf(DjSong(1, "a", "Yeni"), DjSong(2, "b", "Eski"), DjSong(3, "c", "Atlanan"), DjSong(4, "d", "Beğenilen", liked = true), DjSong(5, "e", "Hiç"))
        val taste = TasteRank.taste(songs, plays(1, 6, 2) + plays(2, 6, 120) + plays(3, 4, 1, done = false, ms = 5_000), setOf("takip"), now)
        assertTrue(taste.getValue("yeni") > taste.getValue("eski"))
        assertTrue(taste.getValue("atlanan") < -1)
        assertTrue(taste.getValue("begenilen") > 0)
        assertTrue(taste.getValue("takip") > taste.getValue("begenilen"))
        assertEquals(0.0, taste.getValue("hic"), 0.0)
    }

    private val around = mapOf(
        "Bir" to listOf(track("Ortak", "Komşu"), track("Var olan", "Komşu")) + (1..30).map { track("b$it", "B sanatçı ${it / 3}") },
        "İki" to listOf(track("Ortak", "Komşu"), track("Sevilmeyen şarkı", "Sevilmeyen")) + (1..30).map { track("i$it", "I sanatçı ${it / 3}") },
        "Üç" to (1..30).map { track("u$it", "U sanatçı ${it / 3}") },
    )
    private val seeds = listOf("Bir" to 3.0, "İki" to 2.5, "Üç" to 1.0)

    @Test
    fun `iki sevdiginin cevresinde cikan one gecer, bilinen ve sevilmeyen onerilmez`() {
        val found = TasteRank.rank(seeds, around, mapOf("sevilmeyen" to -2.0), setOf(TasteRank.key("Var olan (Remastered 2011)", "Komşu")), 7)
        assertEquals("Ortak", found.picks.first().track.title)
        assertTrue(found.picks.none { it.track.title == "Var olan" || it.track.artist == "Sevilmeyen" })
        assertEquals(24, found.picks.size)
        assertTrue(found.picks.groupBy { it.track.artist }.values.all { it.size <= 2 })
        assertTrue(found.picks.zipWithNext().none { (a, b) -> a.track.artist == b.track.artist })
        assertTrue("birden çok kaynaktan", found.picks.map { it.because }.toSet().size >= 2)
        // Raflar ne birbirini ne seçilenleri yineler.
        val shelf = found.near.flatMap { it.second }.map(TasteRank::key)
        assertEquals(shelf.size, shelf.toSet().size)
        assertTrue(shelf.none { key -> found.picks.any { TasteRank.key(it.track) == key } })
    }

    @Test
    fun `ayni gun ayni, ertesi gun baska`() {
        fun on(day: Long) = TasteRank.rank(seeds, around, emptyMap(), emptySet(), day).picks.map { it.track.title }
        assertEquals(on(7), on(7))
        assertNotEquals(on(7), on(8))
        assertEquals(Suggestions(), TasteRank.rank(seeds, emptyMap(), emptyMap(), emptySet(), 7))
    }

    @Test
    fun `cekirdekler en sevilenler ve gunun sanslisi`() {
        val taste = (1..20).associate { "s$it" to (21.0 - it) } + ("kotu" to -3.0)
        val names = taste.keys.associateWith { it.uppercase() }
        val seeds = TasteRank.seeds(taste, names, 3)
        assertEquals((1..7).map { "S$it" }, seeds.take(7).map { it.first })
        assertEquals(8, seeds.size)
        assertTrue(seeds.last().first !in (1..7).map { "S$it" } && seeds.none { it.first == "KOTU" })
    }

    @Test
    fun `sakin ve hareketli ayrilir, yarim tempo aldatmaz`() {
        val rows = (1L..10).map { SongMood(it, -18.0 + it % 2, 72.0) } + (11L..20).map { SongMood(it, -8.0 + it % 2, 128.0) } + SongMood(21, -8.0, 64.0) + SongMood(22, -18.0, null)
        val moods = Mood.of(rows)
        assertTrue((1L..10).maxOf { moods.getValue(it) } < (11L..20).minOf { moods.getValue(it) })
        assertTrue("64 vuruş 128 sayılır", moods.getValue(21) > 0.5)
        assertTrue(moods.getValue(22) < 0)
        assertEquals(emptyMap<Long, Double>(), Mood.of(emptyList()))
    }
}
