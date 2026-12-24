package com.eren.muzik.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class ListeningTest {
    private val zone = ZoneId.of("Europe/Istanbul")
    private val now = LocalDateTime.of(2026, 12, 24, 21, 0).atZone(zone).toInstant().toEpochMilli()
    private val day = 24 * 60 * 60 * 1000L

    private fun play(song: Long, artist: String, daysAgo: Int, minutes: Int) =
        PlayRow(song, "Şarkı $song", artist, null, null, now - daysAgo * day, minutes * 60_000L)

    private fun song(id: Long, artist: String, plays: Int = 0, liked: Boolean = false) =
        SongListItem(id, "Şarkı $id", artist, null, 200_000, null, null, false, 0, plays, liked = liked)

    @Test
    fun `haftanin ozeti gun gun toplanir`() {
        val summary = ListeningSummary.of(
            listOf(play(1, "Duman", 0, 10), play(1, "Duman", 1, 5), play(2, "Tarkan", 1, 20), play(3, "Eski", 9, 40), play(2, "Tarkan", 3, 4)), now, zone,
        )
        assertEquals(listOf(0, 0, 0, 4, 0, 25, 10), summary.days.map { it.second })
        assertEquals(39 to 40, summary.minutes to summary.before)
        assertEquals("bugün ve dün", 2, summary.streak)
        assertEquals(listOf("Tarkan" to 24, "Duman" to 15), summary.artists.map { it.name to it.minutes })
        assertEquals("bugün dinlemediyse dizi bozulmaz", 1, ListeningSummary.of(listOf(play(1, "Duman", 1, 5)), now, zone).streak)
    }

    @Test
    fun `ay ve yil ozeti kendi araligini toplar`() {
        val rows = listOf(play(1, "Duman", 0, 10), play(1, "Duman", 29, 5), play(2, "Tarkan", 31, 20), play(3, "Eski", 420, 40))
        val month = ListeningSummary.of(rows, now, zone, StatsRange.MONTH)
        assertEquals(Triple(30, 15, 20), Triple(month.days.size, month.minutes, month.before))
        assertEquals(2 to 1, month.plays to month.different)
        val year = ListeningSummary.of(rows, now, zone, StatsRange.YEAR)
        assertEquals(Triple(12, 35, 40), Triple(year.days.size, year.minutes, year.before))
        assertEquals("ayların toplamı yılı verir", year.minutes, year.days.sumOf { it.second })
    }

    private val songs = (1L..60L).map { song(it, "Sanatçı ${it % 6}", plays = (it % 5).toInt(), liked = it % 7 == 0L) }
    private val plays = (0 until 200).map { play((it % 30 + 1).toLong(), "Sanatçı ${(it % 30 + 1) % 6}", it % 40, 3) }

    @Test
    fun `karisimlar gun boyu ayni, ertesi gun yenidir`() {
        val today = DailyMixes.of(songs, plays, now, zone)
        assertEquals(today, DailyMixes.of(songs, plays, now + 60_000, zone))
        assertNotEquals(today.first().songs, DailyMixes.of(songs, plays, now + day, zone).first().songs)
        assertEquals(MixKind.DAILY, today.first().kind)
        today.forEach { mix ->
            assertEquals("${mix.id}: tekrar yok", mix.songs.size, mix.songs.distinctBy { it.id }.size)
            assertTrue("${mix.id}: sanatçı yan yana gelmez", mix.songs.zipWithNext().count { (a, b) -> a.artist == b.artist } <= 3)
        }
        assertTrue(today.count { it.kind == MixKind.ARTIST } in 1..3)
        assertTrue(today.first { it.kind == MixKind.UNHEARD }.songs.all { it.playCount == 0 })
    }

    @Test
    fun `yillar, kapsul ve sureli karisimlar`() {
        val old = songs.map { if (it.id > 40) it.copy(playCount = 4) else it }
        val mixes = DailyMixes.of(old, plays, now, zone, old.associate { it.id to if (it.id <= 30) 1994 else 2011 })
        assertEquals(setOf("1990", "2010"), mixes.filter { it.kind == MixKind.DECADE }.map { it.name }.toSet())
        assertTrue(mixes.first { it.kind == MixKind.CAPSULE }.songs.all { it.id > 30 })
        assertTrue(mixes.first { it.kind == MixKind.SHORT }.songs.sumOf { it.durationMs } in 28 * 60_000L..34 * 60_000L)
    }

    @Test
    fun `az sarkiyla karisim onerilmez, cevrimici ve dosyasi olmayan girmez`() {
        assertEquals(emptyList<Mix>(), DailyMixes.of(songs.take(5), plays, now, zone))
        val some = songs.map { if (it.id > 30) it.copy(missing = true) else if (it.id > 20) it.copy(online = true) else it }
        assertTrue(DailyMixes.of(some, plays, now, zone).flatMap { it.songs }.all { it.id <= 20 })
    }
}
