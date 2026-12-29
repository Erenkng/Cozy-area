package com.eren.muzik.player

import com.eren.muzik.data.ShuffleMode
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
    fun `gecmisten calinan calanin ardina girer, sira bozulmaz`() {
        val before = engine.addToQueue(list(4, tapped = 2), 100)
        val state = engine.insertNext(before, 50).check()
        assertEquals(listOf(1L, 2, 50, 100, 3, 4), state.ids())
        val jumped = engine.setCurrent(state, state.items[state.currentIndex + 1].id)
        assertEquals(50L, jumped.current?.songId)
        assertEquals("kalanı olduğu gibi", listOf(100L, 3, 4), jumped.items.drop(jumped.currentIndex + 1).map { it.songId })
        assertEquals("çalan sırada varken de", listOf(1L, 2, 4, 3, 4), engine.insertNext(list(4, tapped = 2), 4).check().ids())
        assertEquals(9L, engine.insertNext(QueueState(), 9).current?.songId)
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

    private fun shuffled(songs: List<QueueSong>, mode: ShuffleMode) = engine.playList(QueueState(), songs, null, all, shuffle = true, mode).check()

    @Test
    fun `her bicim listedeki her sarkiyi bir kez calar`() {
        val songs = songs(1..200) { (it % 7).toLong() }
        ShuffleMode.entries.forEach { mode ->
            assertEquals(mode.name, (1L..200).toList(), shuffled(songs, mode).ids().sorted())
            assertNotEquals(mode.name, shuffled(songs, mode).ids(), shuffled(songs, mode).ids())
        }
    }

    @Test
    fun `akilli bicim sanatciyi yayar, az once dinleneni sona birakir`() {
        // Şarkıların yarısı tek sanatçının.
        val songs = songs(1..100) { if (it <= 50) 1L else it.toLong() }
        val order = shuffled(songs, ShuffleMode.SMART).ids()
        assertEquals("üst üste gelmez", 0, order.zipWithNext().count { (a, b) -> a <= 50 && b <= 50 }.coerceAtMost(3) / 4)
        assertTrue("iki yarıda da var", order.take(50).count { it <= 50 } in 18..32)
        val heard = songs(1..100).map { it.copy(justPlayed = it.id <= 10) }
        assertTrue(shuffled(heard, ShuffleMode.SMART).ids().take(40).none { it <= 10 })
    }

    @Test
    fun `kesfet, sevdiklerin ve yeniler one cikarir`() {
        fun averagePlace(songs: List<QueueSong>, mode: ShuffleMode) = (1..30).map { shuffled(songs, mode).ids().withIndex().filter { it.value <= 20 }.map { it.index }.average() }.average()
        val songs = songs(1..100)
        assertTrue(averagePlace(songs.map { it.copy(playCount = if (it.id <= 20) 0 else 30) }, ShuffleMode.DISCOVER) < 20)
        assertTrue(averagePlace(songs.map { it.copy(liked = it.id <= 20) }, ShuffleMode.FAVORITES) < 32)
        assertTrue(averagePlace(songs.map { it.copy(addedAt = if (it.id <= 20) 100 else 1) }, ShuffleMode.FRESH) < 32)
    }
}
