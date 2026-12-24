package com.eren.muzik.data

import com.eren.muzik.data.db.CareSong
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TwinsTest {
    private fun song(id: Long, title: String, ms: Long = 200_000, codec: String = "mpeg", bitrate: Int = 128_000, artist: String? = "A", plays: Int = 0, uri: String = "content://media/$id") =
        CareSong(id, title, title, artist, null, ms, uri, null, "Music", 1_000 * id, codec, bitrate, null, null, false, false, false, plays, null, false)

    @Test
    fun `kopyalarin en iyisi kalir`() {
        val groups = Twins.find(listOf(song(1, "Işık", bitrate = 320_000), song(2, "isik", ms = 201_000), song(3, "IŞIK", codec = "flac", bitrate = 900_000), song(4, "Yol", bitrate = 1, plays = 9), song(5, "Yol", bitrate = 1)))
        assertEquals(listOf(4L to listOf(5L), 3L to listOf(1L, 2L)), groups.map { it.keep.id to it.extras.map { e -> e.id } })
    }

    @Test
    fun `baska surum ve internetteki sarki kopya degildir`() = assertTrue(
        Twins.find(
            listOf(song(1, "Işık"), song(2, "Işık", ms = 260_000), song(3, "Işık (Canlı)"), song(4, "Işık", artist = "B"), song(5, "Işık", uri = "youtube:x"), song(6, "Kayıt", artist = null), song(7, "Kayıt", artist = null)),
        ).isEmpty(),
    )
}
