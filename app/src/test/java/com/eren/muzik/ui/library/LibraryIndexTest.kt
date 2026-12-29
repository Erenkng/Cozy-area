package com.eren.muzik.ui.library

import com.eren.muzik.data.SongListItem
import com.eren.muzik.data.SongSort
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
    fun `yalniz sayac degisince ne dizin ne sira bastan kurulur, sonuc aynidir`() {
        val played = songs.map { if (it.title == "Gece Treni") it.copy(playCount = 90, liked = true) else it }
        assertEquals("yeni sayaçla sıra değişir", LibraryIndex(played).find("gece t"), index.renewed(played).find("gece t"))
        assertEquals(90, index.renewed(played).find("gece treni").first().playCount)
        val renamed = songs.map { if (it.title == "Gece") it.copy(title = "Sabah") else it }
        assertEquals(listOf("Sabah"), index.renewed(renamed).find("sabah").map { it.title })
        for (sort in listOf(SongSort.TITLE, SongSort.ARTIST)) {
            val kept = KeptOrder(songs, sort, sort.apply(songs), sort.letters(sort.apply(songs)))
            assertTrue(kept.fits(played, sort))
            assertEquals("$sort", sort.apply(played), kept.again(played))
            assertTrue("ad değişince baştan", !kept.fits(renamed, sort))
            assertTrue("şarkı gelince baştan", !kept.fits(songs + song("Yeni", null), sort))
        }
        assertTrue("dinlenmeye göre dizilen hep baştan", !KeptOrder(songs, SongSort.PLAYED, songs, emptyList()).fits(songs, SongSort.PLAYED))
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
