package com.eren.muzik.dj

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlin.random.Random

class DjBrainTest {
    private val now = LocalDateTime.of(2026, 12, 25, 20, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
    private val day = 24 * 60 * 60 * 1000L
    private val songs = (1L..80L).map { DjSong(it, "Şarkı $it", "Sanatçı ${it % 10}", liked = it % 9 == 0L, playCount = if (it <= 60) 3 else 0, year = 1990 + (it % 30).toInt()) }

    /** İlk 40 şarkı son günlerde, sonraki 20 aylar önce dinlendi. */
    private val plays = (1L..40L).flatMap { id -> List(2) { DjPlay(id, now - day * (1 + id % 9) - it * day, 200_000, true) } } + (41L..60L).map { DjPlay(it, now - 100 * day, 200_000, true) }

    private fun brain(songs: List<DjSong> = this.songs, plays: List<DjPlay> = this.plays, rest: Int = 3, seed: Int = 1) = DjBrain(songs, plays, now, ZoneOffset.UTC, rest, Random(seed))

    @Test
    fun `her bolum dort ayri sarkidir ve az once dinlenen gelmez`() {
        for (seed in 1..20) for (kind in DjKind.entries.filter { !it.online && it != DjKind.REQUEST && it != DjKind.SET }) {
            val block = brain(seed = seed).block(kind, emptySet())
            assertNotNull("$kind", block)
            assertEquals("$kind", 4, block!!.songs.distinct().size)
            val recent = plays.filter { now - it.startedAt < 3 * day }.map { it.songId }.toSet()
            if (kind != DjKind.REPEAT) assertTrue("$kind", block.songs.none { it in recent })
            if (kind != DjKind.ARTIST) assertEquals("$kind: sanatçılar ayrı", 4, block.songs.map { it % 10 }.distinct().size)
        }
    }

    @Test
    fun `soylenen gercek ilk sarkiya aittir`() {
        val back = brain().block(DjKind.THROWBACK, emptySet())!!
        assertTrue(back.songs.all { it in 41..60 })
        assertEquals("Sanatçı ${back.songs[0] % 10}" to 3, back.facts.name to back.facts.number)
        val now = brain().block(DjKind.NOW, emptySet())!!
        assertEquals("Sanatçı ${now.songs[0] % 10}", now.facts.name)
        val unheard = brain().block(DjKind.UNHEARD, emptySet())!!
        assertTrue(unheard.songs.all { it > 60 })
        assertEquals(1990, brain().block(DjKind.DECADE, emptySet(), "1990")!!.facts.number)
    }

    @Test
    fun `atlanan ve yasaklanan sarki gelmez, oturumda tekrar olmaz`() {
        val skipped = plays + (61L..70L).map { DjPlay(it, now - 5 * day, 4_000, false) }
        val banned = songs.map { if (it.id > 75) it.copy(blocked = true) else it }
        val brain = brain(banned, skipped)
        val used = HashSet<Long>()
        while (true) used += brain.block(DjKind.LIKED, used)?.songs ?: break
        assertTrue(used.isNotEmpty())
        repeat(30) { seed ->
            val songs = DjKind.entries.mapNotNull { brain(banned, skipped, seed = seed).block(it, emptySet()) }.flatMap { it.songs }
            assertTrue(songs.none { it in 61..70 || it > 75 })
        }
        assertNull(brain.block(DjKind.LIKED, used))
    }

    @Test
    fun `kucuk kitaplikta da calar, bos kitaplikta calmaz`() {
        val few = songs.take(8)
        assertNotNull(brain(few, few.map { DjPlay(it.id, now - 60_000, 200_000, true) }).block(DjKind.ARTIST, emptySet(), "Sanatçı 1") ?: brain(few).order(DjMemory(), emptyList(), DjTaste.FAMILIAR, false).firstNotNullOfOrNull { brain(few).block(it, emptySet()) })
        assertTrue(DjKind.entries.all { brain(emptyList(), emptyList()).block(it, emptySet()) == null })
    }

    @Test
    fun `tutan tur sik gelir ama otekiler de denenir`() {
        var memory = DjMemory()
        repeat(20) { memory = memory.heard(DjKind.LIKED, true).heard(DjKind.DECADE, false) }
        val firsts = (1..400).map { brain(seed = it).order(memory, emptyList(), DjTaste.BALANCED, online = true).first() }.groupingBy { it }.eachCount()
        assertTrue("$firsts", firsts.getOrDefault(DjKind.LIKED, 0) > 4 * (firsts[DjKind.NOW] ?: 0) / 2)
        assertTrue("$firsts", firsts.getOrDefault(DjKind.DECADE, 0) < 8)
        assertTrue("$firsts", firsts.size >= 5)
        assertEquals(memory.scores.keys, DjMemory.restore(memory.save()).scores.keys)
        assertEquals(DjMemory(), DjMemory.restore("bozuk"))
    }

    @Test
    fun `tanidik yeni ayari ve internetsizlik`() {
        fun share(taste: DjTaste) = (1..300).count { brain(seed = it).order(DjMemory(), emptyList(), taste, online = true).first().online }
        assertTrue(share(DjTaste.NEW) > share(DjTaste.BALANCED) && share(DjTaste.BALANCED) > share(DjTaste.FAMILIAR))
        repeat(50) { seed ->
            assertFalse(DjKind.DISCOVER in brain(seed = seed).order(DjMemory(), emptyList(), DjTaste.FAMILIAR, online = true))
            assertTrue(brain(seed = seed).order(DjMemory(), emptyList(), DjTaste.NEW, online = false).none { it.online })
            assertFalse(DjKind.LIKED in brain(seed = seed).order(DjMemory(), listOf(DjKind.LIKED), DjTaste.BALANCED, online = true))
        }
    }

    @Test
    fun `istek anlasilir`() {
        val artists = listOf("Mor ve Ötesi", "Duman", "Mor")
        fun of(text: String) = DjWish.of(text, artists)
        assertEquals(DjWish.Kind(DjKind.ARTIST, "Mor ve Ötesi"), of("biraz mor ve ötesi çal"))
        assertEquals(DjWish.Kind(DjKind.DECADE, "1990"), of("90'lar"))
        assertEquals(DjWish.Kind(DjKind.DECADE, "2000"), of("2000ler türkçe"))
        assertEquals(DjWish.Kind(DjKind.DECADE, "2010"), of("2010 lu yıllar"))
        assertEquals(DjWish.Kind(DjKind.LIKED), of("beğendiklerim"))
        assertEquals(DjWish.Kind(DjKind.THROWBACK), of("Unuttuğum şarkılar"))
        assertEquals(DjWish.Kind(DjKind.DISCOVER), of("yeni bir şey çal"))
        assertEquals(DjWish.Search("koşu için hızlı"), of(" koşu için hızlı "))
        assertEquals("dumanlı Duman değildir", DjWish.Search("dumanlı"), of("dumanlı"))
    }
}
