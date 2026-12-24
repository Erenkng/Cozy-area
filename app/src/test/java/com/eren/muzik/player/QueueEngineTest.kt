package com.eren.muzik.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class QueueEngineTest {
    private val engine = QueueEngine(Random(1))
    private val all = PlayContext("all")

    private fun songs(range: IntRange, artist: (Int) -> Long? = { it.toLong() }) = range.map { QueueSong(it.toLong(), artist(it)) }
    private fun QueueState.ids() = items.map { it.songId }
    private fun list(size: Int, tapped: Long, shuffle: Boolean = false) =
        engine.playList(QueueState(), songs(1..size), tapped, all, shuffle)

    /** Görünen sıra ile çalan sıra aynıdır: konumlar hep artar. */
    private fun QueueState.check(): QueueState = also {
        assertEquals(items.sortedBy { it.position }, items)
        assertEquals(items.size, items.map { it.id }.toSet().size)
        assertEquals(items.size, items.map { it.position }.toSet().size)
    }

    @Test
    fun `dokunulan calar, liste sirasi korunur`() {
        val state = list(5, tapped = 3).check()
        assertEquals(listOf(1L, 2, 3, 4, 5), state.ids())
        assertEquals(3L, state.current?.songId)
    }

    @Test
    fun `karistirma acikken de dokunulan calar ve butun liste gelir`() {
        val state = list(50, tapped = 30, shuffle = true).check()
        assertEquals(30L, state.current?.songId)
        assertEquals(0, state.currentIndex)
        assertEquals((1L..50).toSet(), state.ids().toSet())
        assertEquals(50, state.items.size)
    }

    /** [Q34] */
    @Test
    fun `500 sarkilik karisik listede tekrar ve liste disi sarki yok`() {
        val state = engine.playList(QueueState(), songs(1..500), null, all, shuffle = true).check()
        assertEquals((1L..500).toList(), state.ids().sorted())
        assertNotEquals((1L..500).toList(), state.ids())
    }

    /** [Q35] */
    @Test
    fun `baska listeye gecince eskisinden sarki kalmaz`() {
        val old = engine.addToQueue(list(5, 1), 4)
        val new = engine.playList(old, songs(10..12), 11, PlayContext("album", "7"), shuffle = false).check()
        assertEquals(listOf(10L, 11, 12), new.ids())
        assertTrue("kimlikler tekrar etmemeli", new.items.none { item -> old.items.any { it.id == item.id } })
    }

    @Test
    fun `siraya ekle calandan ve oncekilerden sonra, listeden once`() {
        var state = list(4, tapped = 2)
        state = engine.addToQueue(state, 100)
        state = engine.addToQueue(state, 101).check()
        assertEquals(listOf(1L, 2, 100, 101, 3, 4), state.ids())
        assertEquals(2L, state.current?.songId)
    }

    @Test
    fun `bos siraya eklenince o calar`() {
        val state = engine.addToQueue(QueueState(), 9)
        assertEquals(9L, state.current?.songId)
    }

    @Test
    fun `karistirinca calan ve elle eklenen yerinde kalir, kapatinca liste sirasi doner`() {
        val start = engine.addToQueue(list(30, tapped = 5), 100)
        val shuffled = engine.setShuffle(start, true, songs(1..30)).check()
        assertEquals(start.ids().take(6), shuffled.ids().take(6))
        assertEquals(start.ids().sorted(), shuffled.ids().sorted())
        assertNotEquals(start.ids(), shuffled.ids())
        val back = engine.setShuffle(shuffled, false, songs(1..30)).check()
        assertEquals(start.ids(), back.ids())
        assertEquals(5L, back.current?.songId)
    }

    @Test
    fun `karisikta ilerleyip kapatinca calan sarkinin listedeki yerinden surer`() {
        val shuffled = list(20, tapped = 7, shuffle = true)
        val later = shuffled.copy(currentIndex = 10)
        val current = later.current!!.songId
        val back = engine.setShuffle(later, false, songs(1..20)).check()
        assertEquals((1L..20).toList(), back.ids())
        assertEquals(current, back.current?.songId)
    }

    @Test
    fun `elle eklenen calarken karistirma kapaninca liste kaldigi yerden surer`() {
        val state = engine.addToQueue(list(6, tapped = 3), 100).let { it.copy(currentIndex = it.currentIndex + 1) }
        val back = engine.setShuffle(state, false, songs(1..6)).check()
        assertEquals(listOf(1L, 2, 3, 100, 4, 5, 6), back.ids())
        assertEquals(100L, back.current?.songId)
    }

    @Test
    fun `ayni sanatci mumkunse arka arkaya gelmez`() {
        val songs = songs(1..60) { (it % 6).toLong() }
        val state = engine.playList(QueueState(), songs, null, all, shuffle = true)
        val artists = state.ids().map { it % 6 }
        val pairs = artists.zipWithNext().count { (a, b) -> a == b }
        assertTrue("yan yana: $pairs", pairs <= 2)
    }

    @Test
    fun `tek sanatcili liste zorlanmaz`() {
        val state = engine.playList(QueueState(), songs(1..10) { 1 }, null, all, shuffle = true).check()
        assertEquals(10, state.items.size)
    }

    @Test
    fun `bir daha calma ve eksik sarkilar kendiliginden gelmez ama dokunulan calar`() {
        val songs = listOf(QueueSong(1, 1), QueueSong(2, 1, neverPlay = true), QueueSong(3, 1, missing = true), QueueSong(4, 1))
        assertEquals(listOf(1L, 4), engine.playList(QueueState(), songs, 1, all, false).ids())
        val tapped = engine.playList(QueueState(), songs, 2, all, false)
        assertEquals(listOf(1L, 2, 4), tapped.ids())
        assertEquals(2L, tapped.current?.songId)
    }

    @Test
    fun `calinacak sarki yoksa eski sira kalir`() {
        val old = list(3, 1)
        assertEquals(old, engine.playList(old, emptyList(), null, all, false))
    }

    @Test
    fun `surukleme yalniz tasinanin yerini degistirir`() {
        val state = list(5, tapped = 2)
        val moved = engine.move(state, 4, 1).check()
        assertEquals(listOf(1L, 5, 2, 3, 4), moved.ids())
        assertEquals(2L, moved.current?.songId)
        assertEquals(1.5, moved.items[1].position, 0.0)
        assertEquals(state.items[1].position, moved.items[2].position, 0.0)
    }

    @Test
    fun `aralik bitince sira yeniden numaralanir`() {
        var state = list(3, tapped = 1)
        repeat(60) { state = engine.move(state, 2, 1).check() }
        assertTrue(state.items.zipWithNext().all { (a, b) -> b.position - a.position >= 0.0001 })
    }

    @Test
    fun `cikarinca calan degismez, calan cikarsa siradaki gelir`() {
        val state = list(4, tapped = 3)
        assertEquals(3L, engine.remove(state, state.items[0].id).current?.songId)
        assertEquals(4L, engine.remove(state, state.current!!.id).current?.songId)
        val last = state.copy(currentIndex = 3)
        assertEquals(3L, engine.remove(last, last.current!!.id).current?.songId)
    }
}
