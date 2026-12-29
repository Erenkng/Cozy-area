package com.eren.muzik.ui.library

import com.eren.muzik.data.SongListItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryIndexTest {
    private var id = 0L
    private fun song(title: String, artist: String?, album: String? = null, plays: Int = 0, liked: Boolean = false) =
        SongListItem(++id, title, artist, album, 200_000, null, null, false, 0, plays, liked = liked)

    private val songs = listOf(
        song("Gece Treni", "Mavi Kedi", "Raylar", 2), song("Gece", "Defne Ay", "Bahçe", 40), song("Kuzu Kuzu", "Uzak Şehir", "Raylar", 5),
        song("Yağmurdan Sonra", "Kum Saati", "Bahçe", 1, liked = true), song("Işık Hızında", "Uzak Şehir", "Gece Yarısı", 0),
    )
    private val index = LibraryIndex(songs)
    private fun titles(text: String) = index.find(text).map { it.title }

    @Test
    fun `yanlis harfle ve bitisik yazinca da bulunur`() {
        assertEquals("Yağmurdan Sonra", titles("yagmrdan sonra").first())
        assertEquals("Yağmurdan Sonra", titles("kum saatı yağmur").first())
        assertEquals(listOf("Kuzu Kuzu"), titles("kuzukuzu"))
        assertEquals("ISIK", "Işık Hızında", titles("ISIK HIZINDA").first())
        assertEquals(emptyList<String>(), titles("bambaska"))
        assertEquals(emptyList<String>(), titles("  "))
    }

    @Test
    fun `alfabeye gore degil tutmasina gore siralanir, album adi en altta`() {
        assertEquals(listOf("Gece", "Gece Treni", "Işık Hızında"), titles("gece"))
        assertEquals("yazdıkça", "Gece", titles("gec").first())
    }

    @Test
    fun `bes bin sarkida cabuk`() {
        val many = List(5_000) { i -> song("Şarkı ${i * 7919 % 9973} parça$i", "Sanatçı ${i % 700}", "Albüm ${i % 900}", i % 50) }
        val big = LibraryIndex(many)
        big.find("ısınma")
        val start = System.nanoTime()
        repeat(10) { assertTrue(big.find("sanatci parca12").isNotEmpty()) }
        val ms = (System.nanoTime() - start) / 10_000_000
        println("KITAPLIK ARAMA $ms ms")
        assertTrue("$ms ms", ms < 150)
    }
}
