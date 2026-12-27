package com.eren.muzik.data

import org.junit.Assert.assertEquals
import org.junit.Test

class SongSortTest {
    private fun song(id: Long, title: String, artist: String? = null, added: Long = 0, played: Int = 0) =
        SongListItem(id, title, artist, null, 1, null, null, false, added, played)

    private fun SongSort.titles(vararg songs: SongListItem) = apply(songs.toList()).map { it.title }

    @Test
    fun `adlar turkce alfabeyle siralanir`() {
        val titles = listOf("Zar", "Şal", "Sal", "İnci", "Işık", "Çam", "Cam", "Öz", "Oz", "Ünlü", "Un", "Ağ", "gece")
        assertEquals(
            listOf("Ağ", "Cam", "Çam", "gece", "Işık", "İnci", "Oz", "Öz", "Sal", "Şal", "Un", "Ünlü", "Zar"),
            SongSort.TITLE.titles(*titles.mapIndexed { i, t -> song(i.toLong(), t) }.toTypedArray()),
        )
    }

    @Test
    fun `sanatcisi bilinmeyen sonda, ayni sanatcida ada gore`() = assertEquals(
        listOf("a", "z", "b", "c"),
        SongSort.ARTIST.titles(song(1, "c"), song(2, "z", "Ay"), song(3, "b", "Çam"), song(4, "a", "Ay")),
    )

    @Test
    fun `son eklenen ve en cok calinan`() {
        val songs = arrayOf(song(1, "a", added = 1, played = 5), song(2, "b", added = 3), song(3, "c", added = 2, played = 9))
        assertEquals(listOf("b", "c", "a"), SongSort.ADDED.titles(*songs))
        assertEquals(listOf("c", "a", "b"), SongSort.PLAYED.titles(*songs))
    }

    @Test
    fun `ozel sirada dizilen yerinde durur, yeni gelen basta`() {
        val songs = listOf(song(1, "a", added = 1), song(2, "b", added = 2), song(3, "c", added = 3), song(4, "d", added = 4), song(5, "e", added = 5))
        assertEquals(listOf("e", "d", "c", "a", "b"), SongSort.OWN.apply(songs, listOf(3, 99, 1, 2)).map { it.title })
        assertEquals(emptyList<Pair<String, Int>>(), SongSort.OWN.letters(songs))
    }

    @Test
    fun `harf cubugu her harfin ilk yerini verir`() {
        val songs = SongSort.TITLE.apply(listOf("ışık", "Irmak", "inci", "1 Mayıs", "Ada").mapIndexed { i, t -> song(i.toLong(), t) })
        assertEquals(listOf("#" to 0, "A" to 1, "I" to 2, "İ" to 4), SongSort.TITLE.letters(songs))
        assertEquals(emptyList<Pair<String, Int>>(), SongSort.ADDED.letters(songs))
    }
}
