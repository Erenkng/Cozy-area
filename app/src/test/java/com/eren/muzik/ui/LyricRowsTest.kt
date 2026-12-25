package com.eren.muzik.ui

import com.eren.muzik.data.LyricLine
import com.eren.muzik.data.LyricWord
import com.eren.muzik.data.Lyrics
import com.eren.muzik.ui.player.activeRow
import com.eren.muzik.ui.player.lyricRows
import org.junit.Assert.assertEquals
import org.junit.Test

class LyricRowsTest {
    private val line = LyricLine(10_000, "Bir iki", listOf(LyricWord(10_000, "Bir "), LyricWord(10_500, "iki")))
    private val rows = lyricRows(Lyrics(listOf(line, LyricLine(12_000, ""), LyricLine(20_000, "Üç"), LyricLine(22_000, ""), LyricLine(23_000, "Dört")), null))

    @Test
    fun `giris ve uzun ara nokta olur, kisa ara olmaz`() {
        assertEquals(listOf(0L to null, 10_000L to "Bir iki", 12_000L to null, 20_000L to "Üç", 23_000L to "Dört"), rows.map { it.startMs to it.line?.text })
    }

    @Test
    fun `soylenen satir zamana gore bulunur`() {
        assertEquals(listOf(-1, 0, 1, 2, 4), listOf(-5L, 0, 11_999, 12_000, 99_000).map { activeRow(rows, it) })
    }

    @Test
    fun `ceviri buyukken ozgun soz altta, cevirisi olmayan satir oldugu gibi kalir`() {
        val lyrics = Lyrics(listOf(LyricLine(0, "Rain"), LyricLine(3_000, "Yağmur")), null)
        val (first, second) = lyricRows(lyrics, listOf("Yağmur yağıyor", ""), swapped = true)
        assertEquals("Yağmur yağıyor" to "Rain", first.line!!.text to first.translation)
        assertEquals("Yağmur" to null, second.line!!.text to second.translation)
    }
}
