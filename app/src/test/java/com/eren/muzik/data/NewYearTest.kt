package com.eren.muzik.data

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NewYearTest {
    private val zone = ZoneId.of("Europe/Istanbul")
    private fun at(year: Int, month: Int, day: Int, hour: Int = 0, minute: Int = 0) = LocalDateTime.of(year, month, day, hour, minute).atZone(zone)
    private val day = LocalDate.of(2026, 12, 26).toEpochDay()
    private val now = at(2026, 12, 26, 12).toInstant().toEpochMilli()
    private val dayMs = 86_400_000L
    private fun song(id: Long, plays: Int = 0, liked: Boolean = false, online: Boolean = false, missing: Boolean = false) = SongListItem(id, "Şarkı $id", "Kum Saati", null, 200_000, null, null, missing, 0, plays, online, liked)

    @Test
    fun `kalan sure gece yarisinda biter`() {
        assertEquals(5L, NewYear.left(at(2026, 12, 26, 12)).toDays())
        assertEquals(1L, NewYear.left(at(2026, 12, 31, 23, 59)).toMinutes())
        assertEquals(365L, NewYear.left(at(2027, 1, 1)).toDays())
    }

    @Test
    fun `gosteri yilda bir kez, ilk uc gunde`() {
        assertNull(NewYear.due(at(2026, 12, 31, 23, 59), 0))
        assertEquals(2027, NewYear.due(at(2027, 1, 1), 0))
        assertNull(NewYear.due(at(2027, 1, 1, 9), 2027))
        assertEquals(2028, NewYear.due(at(2028, 1, 3), 2027))
        assertNull(NewYear.due(at(2027, 1, 4), 0))
        assertTrue(NewYear.fresh(at(2027, 1, 7)) && !NewYear.fresh(at(2027, 1, 8)))
    }

    @Test
    fun `hediye ayni gun degismez, telefondaki bir sarkidir`() {
        val songs = listOf(song(1, online = true), song(2, missing = true)) + (3L..40L).map { song(it) }
        val one = DailyGift.of(songs, emptyMap(), now, day, null)!!
        assertEquals(one, DailyGift.of(songs.shuffled(), emptyMap(), now, day, null))
        assertTrue(one.song.id >= 3 && !one.opened && one.reason == Gift.Reason.NEVER)
        assertTrue("günler değişince şarkı da değişir", (0L..9L).map { DailyGift.of(songs, emptyMap(), now, day + it, null)!!.song.id }.toSet().size > 5)
        assertNull(DailyGift.of(songs.take(2), emptyMap(), now, day, null))
    }

    @Test
    fun `acilan hediye kitaplik degisse de o gun ayni kalir, ertesi gun yenisi gelir`() {
        val songs = (3L..40L).map { song(it) }
        val note = DailyGift.note(day, 17)
        val same = DailyGift.of(songs + song(99), mapOf(17L to now), now, day, note)!!
        assertTrue(same.opened && same.song.id == 17L)
        assertFalse(DailyGift.of(songs, emptyMap(), now, day + 1, note)!!.opened)
        // Açılan şarkı silinmişse kutu yeniden kapanır.
        assertFalse(DailyGift.of(songs.filter { it.id != 17L }, emptyMap(), now, day, note)!!.opened)
        assertFalse(DailyGift.of(songs, emptyMap(), now, day, "bozuk")!!.opened)
    }

    @Test
    fun `yeni calan secilmez, eskiden sevilen one gecer`() {
        val songs = listOf(song(1, plays = 40), song(2, plays = 1), song(3, plays = 30), song(4, plays = 50))
        val last = mapOf(4L to now - dayMs, 3L to now - 60 * dayMs)
        val given = (0L..30L).map { DailyGift.of(songs, last, now, day + it, null)!! }
        assertTrue(given.all { it.song.id in setOf(1L, 3L) && it.reason == Gift.Reason.LONG })
    }
}
