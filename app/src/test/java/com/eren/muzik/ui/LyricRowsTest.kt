package com.eren.muzik.ui

import com.eren.muzik.ui.player.follow
import com.eren.muzik.ui.player.splitBack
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
        assertEquals("Yağmur yağıyor" to "Rain", first.line!!.text to first.translation?.text)
        assertEquals("Yağmur" to null, second.line!!.text to second.translation?.text)
    }

    private fun words(vararg parts: Pair<Long, String>) = LyricLine(parts[0].first, parts.joinToString("") { it.second }.trim(), parts.map { LyricWord(it.first, it.second) })

    @Test
    fun `parantez ici arka ses olur, kelime zamanlari kalir`() {
        val (main, back) = splitBack(words(1_000L to "Come ", 1_400L to "back ", 2_000L to "(come ", 2_300L to "back) ", 3_000L to "now"))
        assertEquals("Come back now", main.text)
        assertEquals(listOf(1_000L, 1_400L, 3_000L), main.words.map { it.startMs })
        assertEquals("Come back now", main.words.joinToString("") { it.text })
        assertEquals("come back", back!!.text)
        assertEquals(listOf(2_000L, 2_300L), back.words.map { it.startMs })
        assertEquals("Gel" to "gel gel", splitBack(LyricLine(0, "Gel (gel gel)")).let { it.first.text to it.second?.text })
        assertEquals("bütünü parantezse satır kalır", "(Ooh)" to null, splitBack(LyricLine(0, "(Ooh)")).let { it.first.text to it.second })
        assertEquals("kapanmayan parantez", "Dur" to "bekle", splitBack(LyricLine(0, "Dur (bekle")).let { it.first.text to it.second?.text })
    }

    @Test
    fun `ceviri asil sozun temposunda ilerler`() {
        val source = words(1_000L to "aaaa ", 2_000L to "bbbb ", 5_000L to "cccc ")
        val turned = follow("bir iki uc", source, 9_000)
        assertEquals("bir iki uc", turned.words.joinToString("") { it.text })
        assertEquals(1_000L, turned.words.first().startMs)
        assertEquals(turned.words.map { it.startMs }.sorted(), turned.words.map { it.startMs })
        // Üçüncü kelime onda sekizde başlar; asıl söz orada üçüncü kelimesinin içindedir.
        assertEquals(5_360.0, turned.words.last().startMs.toDouble(), 5.0)
        assertEquals("asıl sözün zamanı yoksa çevirinin de olmaz", emptyList<LyricWord>(), follow("bir", LyricLine(0, "one"), 900).words)
    }

    private fun row(text: String, turned: String, swapped: Boolean) = lyricRows(Lyrics(listOf(LyricLine(0, text)), null), listOf(turned), swapped)[0]
        .let { listOf(it.line?.text, it.back?.text, it.translation?.text, it.translationBack?.text) }

    @Test
    fun `her dilin arka sesi kendi satirinin altinda, yinelenen yazilmaz`() {
        val text = "He'll smoke it, but I quit (boy)"
        val turned = "O içecek, ama ben bıraktım (vay)"
        assertEquals(listOf("O içecek, ama ben bıraktım", "vay", "He'll smoke it, but I quit", "boy"), row(text, turned, swapped = true))
        assertEquals(listOf("He'll smoke it, but I quit", "boy", "O içecek, ama ben bıraktım", "vay"), row(text, turned, swapped = false))
        assertEquals(listOf("Sev beni", "hey", "Love me", null), row("Love me (hey)", "Sev beni (Hey)", swapped = true).map { it?.replace("Hey", "hey") })
        assertEquals("çeviride parantez yoksa çevrilmemişi büyük satırın altına gelmez", listOf("Sev beni", null, "Love me", "hey"), row("Love me (hey)", "Sev beni", swapped = true))
    }
}
