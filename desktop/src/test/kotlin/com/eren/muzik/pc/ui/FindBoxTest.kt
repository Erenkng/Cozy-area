package com.eren.muzik.pc.ui

import com.eren.muzik.data.SongListItem
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FindBoxTest {
    @Test fun `arama kutusu komutlari anlar sarki adini komut sanmaz`() {
        assertEquals(Command.Volume(40), Command.of("ses 40"))
        assertEquals(Command.Volume(100), Command.of("Ses 250"))
        assertEquals(Command.Sleep(30), Command.of("uyku 30 dk"))
        assertEquals(Command.Pause, Command.of("Durdur"))
        assertEquals(Command.Next, Command.of("geç"))
        assertEquals(Command.Shuffle, Command.of("karıştır"))
        assertNull(Command.of("sessizlik"))
        assertNull(Command.of("uyku tutmuyor"))
        assertNull(Command.of("geçmişe yolculuk"))
        assertNull(Command.of(""))
    }

    private fun song(id: Long, plays: Int, artist: String = "S$id") = SongListItem(id, "Ş$id", artist, null, 200_000, null, null, false, 0, plays)

    @Test fun `haritada kimse ust uste binmez hareketli sagda cok dinlenen yukarida durur`() {
        val songs = (1L..400L).map { song(it, plays = if (it % 2 == 0L) 40 else 0) }
        val tempo = songs.associate { it.id to if (it.id <= 200) 70 + (it.id % 10).toInt() else 150 + (it.id % 10).toInt() }
        val map = SongMap.of(songs, tempo)
        assertEquals(400, map.size)
        assertEquals(400, map.map { it.x to it.y }.toSet().size)
        assertTrue(map.filter { it.song.id > 200 }.map { it.x }.average() > map.filter { it.song.id <= 200 }.map { it.x }.average() + 4)
        assertTrue(map.filter { it.song.playCount > 0 }.map { it.y }.average() < map.filter { it.song.playCount == 0 }.map { it.y }.average() - 2)
        // Aynı kitaplık her açılışta aynı haritadır.
        assertTrue(map.zip(SongMap.of(songs, tempo)).all { (a, b) -> a.song.id == b.song.id && abs(a.x - b.x) + abs(a.y - b.y) == 0f })
        assertTrue(SongMap.of(emptyList(), emptyMap()).isEmpty())
    }
}
