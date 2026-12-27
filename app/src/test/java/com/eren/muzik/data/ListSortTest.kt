package com.eren.muzik.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ListSortTest {
    private fun song(id: Long, title: String, artist: String?, plays: Int = 0, ms: Long = 1_000, added: Long = id) = SongListItem(id, title, artist, null, ms, null, null, false, added, plays)

    private val songs = listOf(song(1, "Zor", "Duman", 3, 300), song(2, "ışık", null, 9, 100), song(3, "İnce", "Çilekeş", 9, 200), song(4, "Cam", "Ceza", 0, 400))

    private fun ids(order: ListOrder, added: Map<Long, Long> = emptyMap()) = order.apply(songs, added).map { it.id }

    @Test
    fun `her dizilis soyledigi gibi, Turkce alfabeyle`() {
        assertEquals(listOf(1L, 2L, 3L, 4L), ids(ListOrder(ListSort.OWN)))
        assertEquals(listOf(4L, 2L, 3L, 1L), ids(ListOrder(ListSort.TITLE)))
        // Sanatçısı bilinmeyen sonda.
        assertEquals(listOf(4L, 3L, 1L, 2L), ids(ListOrder(ListSort.ARTIST)))
        assertEquals(listOf(2L, 3L, 1L, 4L), ids(ListOrder(ListSort.PLAYS)))
        assertEquals(listOf(2L, 3L, 1L, 4L), ids(ListOrder(ListSort.LENGTH)))
        assertEquals(listOf(4L, 1L, 3L, 2L), ids(ListOrder(ListSort.LENGTH, reversed = true)))
    }

    @Test
    fun `son eklenen listeye eklendigi ana bakar, birlikte eklenenlerde sondaki uste gelir`() {
        assertEquals(listOf(4L, 3L, 2L, 1L), ids(ListOrder(ListSort.ADDED)))
        assertEquals(listOf(2L, 4L, 3L, 1L), ids(ListOrder(ListSort.ADDED), mapOf(1L to 5L, 2L to 90L, 3L to 7L, 4L to 7L)))
    }

    @Test
    fun `kaydedilen okunur, albumun sirasi degismez`() {
        for (sort in ListSort.entries) for (reversed in listOf(false, true)) assertEquals(ListOrder(sort, reversed), ListOrder.restore(ListOrder(sort, reversed).save()))
        assertNull(ListOrder.restore("YOK"))
        assertTrue(ListSort.choices(CollectionType.ALBUM, "1").isEmpty())
        assertTrue(ListSort.choices(CollectionType.SMART, SmartList.TOP.name).isEmpty())
        assertEquals(ListSort.OWN, ListSort.choices(CollectionType.PLAYLIST, "1").first())
        assertTrue(ListSort.OWN !in ListSort.choices(CollectionType.LIKED, ""))
    }

    @Test
    fun `kitapliktaki listeler elle dizilir, yeni liste uste gelir`() {
        fun list(id: String, title: String, used: Long) = ShelfEntry(CollectionType.PLAYLIST, id, title, null, 1, emptyList(), used)
        val lists = listOf(list("1", "Yol", 5), list("2", "Ağır", 9), list("3", "Çay", 1), list("4", "Yeni", 0))
        assertEquals(listOf("4", "3", "1", "2"), ShelfSort.OWN.apply(lists, listOf("3", "1", "2")).map { it.id })
        assertEquals(listOf("2", "1", "3", "4"), ShelfSort.RECENT.apply(lists, emptyList()).map { it.id })
        assertEquals(listOf("2", "3", "4", "1"), ShelfSort.TITLE.apply(lists, emptyList()).map { it.id })
        assertEquals(listOf("4", "3", "2", "1"), ShelfSort.ADDED.apply(lists, emptyList()).map { it.id })
    }
}
