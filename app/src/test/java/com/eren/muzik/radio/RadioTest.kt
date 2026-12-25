package com.eren.muzik.radio

import com.eren.muzik.data.CatalogList
import com.eren.muzik.player.Origin
import com.eren.muzik.player.PlayContext
import com.eren.muzik.player.QueueItem
import com.eren.muzik.player.QueueState
import com.eren.muzik.stream.YouTubeSearch
import com.eren.muzik.youtube.YouTubeVideo
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RadioTest {
    private fun video(n: Int, title: String = "Şarkı $n", channel: String = "Sanatçı $n", seconds: Long = 200) = YouTubeVideo("video%06d".format(n), title, channel, null, seconds * 1000)

    private fun clip(n: Int) = video(n)

    private val names = HashMap<Long, YouTubeVideo>()
    private var connected = true
    private var found = listOf<CatalogList>()

    /** Her videonun çevresi kendisi ve ondan sonraki dört videodur. */
    private val source = object : RadioSource {
        override suspend fun online() = connected
        override suspend fun video(songId: Long) = "video%06d".format(songId)
        override suspend fun key(songId: Long) = names[songId]?.let(RadioPick::key)
        override suspend fun around(videoId: String) = videoId.removePrefix("video").toInt().let { n -> (n..n + 4).map(::clip) }
        override suspend fun lists(text: String) = found
        override suspend fun list(id: String) = id.toInt().let { n -> (n until n + 6).map(::clip) }
        override suspend fun search(text: String) = listOf(clip(700))
        override suspend fun save(videos: List<YouTubeVideo>) = videos.map { v -> v.id.removePrefix("video").toLong().also { names[it] = v } }
    }
    private val log = ArrayList<String>()
    private val deck = object : RadioDeck {
        override val queue = MutableStateFlow(QueueState())
        override fun start(songs: List<Long>, from: PlayContext) {
            log += "başlat"
            queue.value = QueueState(songs.mapIndexed { i, id -> QueueItem(i + 1L, id, i + 1.0, Origin.CONTEXT) }, 0, context = from)
        }
        override fun steer(from: PlayContext) {
            log += "sür"
            queue.value = queue.value.let { it.copy(items = it.items.take(it.currentIndex + 1), context = from) }
        }
        override fun extend(songs: List<Long>, from: PlayContext) {
            if (queue.value.context == from) queue.value = queue.value.let { it.copy(items = it.items + songs.mapIndexed { i, id -> QueueItem(it.items.last().id + i + 1, id, 0.0, Origin.CONTEXT) }) }
        }
        fun songs() = queue.value.items.map { it.songId }
    }

    @Test
    fun `sarkidan mix hemen calar, arkasi dolar, sona gelince uzar`() = runTest {
        val radio = Radio(source, deck, backgroundScope)
        backgroundScope.launch { radio.watch() }
        source.save(listOf(video(10)))
        radio.start(RadioSeed.Song(10, "Şarkı 10"))
        runCurrent()
        assertEquals(listOf("başlat"), log)
        assertEquals("ad sıranın adıdır", PlayContext(Radio.TYPE, "Şarkı 10"), deck.queue.value.context)
        assertEquals((10L..14L).toList(), deck.songs())
        assertEquals(RadioState(), radio.state.value)
        deck.queue.value = deck.queue.value.copy(currentIndex = 1)
        runCurrent()
        assertEquals("üç şarkı kalınca sonuncunun çevresi eklenir, tekrar yok", (10L..18L).toList(), deck.songs())
    }

    @Test
    fun `calan sarki kesilmez`() = runTest {
        deck.queue.value = QueueState(listOf(QueueItem(1, 5, 1.0, Origin.CONTEXT), QueueItem(2, 90, 2.0, Origin.CONTEXT)), 0, context = PlayContext("album"))
        Radio(source, deck, backgroundScope).start(RadioSeed.Song(5, "Şarkı 5"))
        runCurrent()
        assertEquals(listOf("sür"), log)
        assertEquals((5L..9L).toList(), deck.songs())
    }

    @Test
    fun `turden mix listeleri harmanlar, liste yoksa sarki aranir`() = runTest {
        found = listOf(100, 200, 300).map { CatalogList("$it", "Liste", null) }
        val radio = Radio(source, deck, backgroundScope)
        radio.start(RadioSeed.Text("türkçe rock"))
        runCurrent()
        assertEquals((100L..105L).toSet() + (200L..205L) + (300L..305L), deck.songs().toSet())
        assertEquals("ilk üç şarkı ayrı listelerden", 3, deck.songs().take(3).map { it / 100 }.toSet().size)
        found = emptyList()
        radio.start(RadioSeed.Text("bir şarkı"))
        runCurrent()
        assertEquals((700L..704L).toList(), deck.songs())
    }

    @Test
    fun `internet yoksa sira bozulmaz`() = runTest {
        connected = false
        val radio = Radio(source, deck, backgroundScope)
        radio.start(RadioSeed.Text("pop"))
        runCurrent()
        assertEquals(RadioProblem.OFFLINE, radio.state.value.problem)
        assertTrue(log.isEmpty())
    }

    @Test
    fun `ayni sarkinin baska videosu, uzun kayit ve karaoke gelmez`() {
        val picked = RadioPick.songs(
            listOf(
                video(1, "Mavi Kedi - Gece Treni (Official Video)", "Mavi Kedi"), video(2, "Mavi Kedi - Gece Treni (Lyrics)", "Sözler"), video(3, "Mavi Kedi - Uzak", "Mavi Kedi"),
                video(4, "Kum Saati - Sahil", "Kum Saati"), video(5, "Kum Saati - Sahil Karaoke", "K"), video(6, "En iyi rock", "Liste", seconds = 3_600), video(7).copy(available = false),
            ),
            heard = emptySet(),
        )
        assertEquals("aynı sanatçı üst üste gelmez", listOf(1, 4, 3).map { video(it).id }, picked.map { it.id })
        assertEquals(emptyList<YouTubeVideo>(), RadioPick.songs(listOf(video(4, "Kum Saati - Sahil", "Kum Saati")), setOf(RadioPick.key("Sahil", "Kum Saati"))))
    }

    @Test
    fun `liste satiri okunur`() {
        val line = """LISTE|{"id": "PLabcdefghijklmnop", "title": "Yol", "channel": null, "uploader": "Biri", "thumbnails": [{"url": "https://i.ytimg.com/vi/a/default.jpg"}, {"url": "https://i.ytimg.com/vi/a/hq720.jpg?x=1"}]}"""
        assertEquals(CatalogList("PLabcdefghijklmnop", "Yol", "https://i.ytimg.com/vi/a/hq720.jpg?x=1", "Biri"), YouTubeSearch.parseList(line))
        assertNull("kanal", YouTubeSearch.parseList("""LISTE|{"id": "UCabcdefghijklmnop", "title": "Kanal"}"""))
    }
}
