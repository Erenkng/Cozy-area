package com.eren.muzik.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class PastTest {
    private val zone = ZoneId.of("Europe/Istanbul")
    private fun play(song: Long, at: String) = PlayRow(song, "Şarkı $song", null, null, null, LocalDateTime.parse(at).atZone(zone).toInstant().toEpochMilli(), 200_000)

    @Test
    fun `gunlere bolunur, ust uste calinan bir kez yazilir`() {
        val rows = listOf(
            play(1, "2026-12-29T00:10:00"), play(1, "2026-12-29T00:05:00"), play(2, "2026-12-29T00:01:00"),
            play(1, "2026-12-28T23:55:00"), play(3, "2026-12-26T12:00:00"),
        )
        val days = pastDays(rows, zone)
        assertEquals(listOf(29, 28, 26).map { LocalDate.of(2026, 12, it) }, days.map { it.date })
        assertEquals("yeniden çalınan başka yerde yine görünür", listOf(listOf(1L, 2), listOf(1L), listOf(3L)), days.map { day -> day.plays.map { it.songId } })
        assertEquals("en son çalınışı", rows[0].startedAt, days[0].plays[0].startedAt)
        assertEquals(emptyList<PastDay>(), pastDays(emptyList(), zone))
    }
}
