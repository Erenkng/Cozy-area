package com.eren.muzik.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Sözler bu test için yazıldı; hiçbir şarkının değil. */
class LyricsBookTest {
    private val book = LyricsBook(
        listOf(
            1L to listOf("Şehrin ışıkları sönerken", "ben kapında beklerim", "Yağmur diner, yollar kurur", "gözlerin kalır aklımda"),
            2L to listOf("Beklerim ben yine de", "Yollar uzun, gece kısa", "Mavi bir tren geçer içimden"),
            3L to listOf("Paper boats across the river", "carry every word I said", "River, river, take me home"),
        ),
    )
    private fun ids(query: String) = book.find(query).map { it.songId }

    @Test
    fun `yanlis yazilan ve eksik hatirlanan soz bulunur`() {
        for (query in listOf("sehrin isiklari sonerken", "şehrin ışıkları sönerkn", "şehrin ışıkları söndüğünde ben kapında", "sehrin isikları sönerken ben")) assertEquals(query, 1L, ids(query).firstOrNull())
        assertEquals("aradaki sözcük unutulmuş", 3L, ids("paper boats the river carry word").first())
        assertEquals("yarım yazılmış son sözcük", 2L, ids("mavi bir tren geç").first())
    }

    @Test
    fun `iki satira bolunen soz iki satiriyla gosterilir`() {
        val hit = book.find("ışıkları sönerken ben kapında").first()
        assertEquals("Şehrin ışıkları sönerken / ben kapında beklerim", hit.line)
        assertTrue(hit.sure)
        assertEquals("gözlerin kalır aklımda", book.find("gözlerin kalır aklımda").first().line)
    }

    @Test
    fun `baska soz bulunmaz`() {
        assertEquals("sözcükler var ama düzeni başka", emptyList<Long>(), ids("tren mavi geçer yağmur köprü"))
        assertEquals(emptyList<Long>(), ids("bambaşka bir şarkının sözleri bunlar"))
        assertEquals("tek sözcükte benzeri değil kendisi", listOf(1L), ids("yağmur"))
        assertEquals("iki sözcük yan yana geçmeli", emptyList<Long>(), ids("yollar gece"))
        assertEquals("satır başındaki önce", listOf(2L, 1L), ids("beklerim"))
        assertEquals(emptyList<Long>(), ids("ab"))
        assertFalse(book.find("paper boats river home carry").any { it.sure })
    }

    @Test
    fun `binlerce sozde cabuk`() {
        val words = List(20_000) { i -> buildString { var n = i * 7919 + 13; repeat(6) { append("aeıioöbcdgklmnrst"[(n % 17 + 17) % 17]); n = n / 5 + i * 31 + it } } }
        val big = LyricsBook(List(3_000) { s -> s.toLong() to List(40) { l -> List(6) { w -> words[(s * 40 * 6 + l * 6 + w * 37) % words.size] }.joinToString(" ") } })
        big.find("ısınma turu olsun diye")
        val start = System.nanoTime()
        repeat(5) { big.find("${words[100]} ${words[137]} ${words[174]} ${words[211]}") }
        val ms = (System.nanoTime() - start) / 5_000_000
        println("SOZ ARAMA $ms ms")
        assertTrue("$ms ms", ms < 250)
    }
}
