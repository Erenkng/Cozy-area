package com.eren.muzik.together

import com.eren.muzik.player.Origin
import com.eren.muzik.player.QueueItem
import com.eren.muzik.player.QueueState
import com.eren.muzik.share.Invite
import com.eren.muzik.share.Peer
import com.eren.muzik.share.ShareChoice
import com.eren.muzik.share.ShareFile
import com.eren.muzik.share.ShareLibrary
import com.eren.muzik.share.ShareLink
import com.eren.muzik.share.ShareMeeting
import com.eren.muzik.share.ShareOffer
import com.eren.muzik.share.ShareProblem
import com.eren.muzik.share.ShareSong
import com.eren.muzik.share.ShareStep
import com.eren.muzik.share.TogetherKey
import com.eren.muzik.share.Wire
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import kotlin.math.abs

/** İki telefon gerçek bir soketle konuşur; çalarları gerçek zamanda akar, ses çıkmaz. Saatleri birbirinden farklıdır. */
class TogetherTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val main = Dispatchers.Default.limitedParallelism(1)
    private val scope = CoroutineScope(SupervisorJob() + main)
    private val server = ServerSocket(0, 1, InetAddress.getLoopbackAddress())
    private val invite = Invite.random()

    @After
    fun close() {
        scope.cancel()
        server.close()
    }

    private val link = ShareLink { _, host, _ ->
        runInterruptible(Dispatchers.IO) {
            val socket = if (host) server.accept() else Socket(server.inetAddress, server.localPort)
            object : Wire {
                override val input = socket.getInputStream()
                override val output = socket.getOutputStream()
                override fun close() = socket.close()
            }
        }
    }

    private object NoLibrary : ShareLibrary {
        override suspend fun free() = 0L
        override suspend fun offer(choices: List<ShareChoice>) = error("")
        override suspend fun file(songId: Long) = null
        override suspend fun owned(offer: ShareOffer) = error("")
        override suspend fun save(song: ShareSong, audio: File, cover: ByteArray?) = null
        override suspend fun finish(offer: ShareOffer, ids: List<Long?>, peer: Peer) = Unit
    }

    private fun ms() = System.nanoTime() / 1e6

    private inner class Deck : TogetherDeck {
        override val queue = MutableStateFlow(QueueState((1L..3L).map { QueueItem(it * 10, it, it.toDouble(), Origin.CONTEXT) }, 0))
        override val playing = MutableStateFlow(true)
        var base = 20_000.0
        var since = ms()
        val pressed = ArrayList<TogetherKey>()
        val at get() = if (playing.value) base + ms() - since else base
        override fun head() = Head(queue.value.current!!.id, at.toLong(), playing.value, 1f)
        override fun press(key: TogetherKey) {
            pressed += key
            if (key == TogetherKey.TOGGLE) { base = at; since = ms(); playing.value = !playing.value }
            if (key == TogetherKey.NEXT) { base = 0.0; since = ms(); queue.value = queue.value.copy(currentIndex = queue.value.currentIndex + 1) }
        }
    }

    private inner class Speaker : TogetherSpeaker {
        var tracks = emptyList<SpeakerTrack>()
        var closed = false
        private var base = 0.0
        private var since = 0.0
        private var rate = 1f
        override var track: Int? = null
        override var wanted = false
        override val held = MutableStateFlow(false)
        override val running get() = wanted && ms() > since
        val at get() = if (running) base + (ms() - since) * rate else base
        override val positionMs get() = at.toLong()
        override fun line(tracks: List<SpeakerTrack>) { this.tracks = tracks; if (tracks.none { it.number == track }) track = tracks.firstOrNull()?.number }
        override fun seek(track: Int, positionMs: Long) { this.track = track; base = positionMs.toDouble(); since = ms() + LAG }
        override fun play() { if (!wanted) { wanted = true; since = ms() + LAG } }
        override fun pause() { base = at; wanted = false }
        override fun speed(value: Float) { if (running) { base = at; since = ms() }; rate = value }
        override fun resume() { held.value = false }
        override fun close() { closed = true }
    }

    private inner class Shelf(private val files: Map<Long, ByteArray>) : TogetherShelf {
        override suspend fun song(id: Long) = files[id]?.let { ShareSong("Şarkı $id", "S", null, 180_000, it.size.toLong(), "mp3") to ShareFile(it.size.toLong(), { it.inputStream() }, ByteArray(200_000) { 5 }) }
        override suspend fun mine(song: ShareSong) = null
        override suspend fun free() = Long.MAX_VALUE / 4
    }

    private val files = (1L..3L).associateWith { id -> ByteArray(900_000 * id.toInt()) { (it * id).toByte() } }

    private inner class Phone(host: Boolean, skewUs: Long, name: String) {
        val deck = Deck()
        val speakers = ArrayList<Speaker>()
        val room = Together(scope, deck, Shelf(files), folder.newFolder(), { System.nanoTime() / 1_000 + skewUs }) { Speaker().also(speakers::add) }
        val meeting = ShareMeeting(scope, link, NoLibrary, folder.newFolder(), room) { Peer(name, null) }.apply { assertTrue(meet(invite, host, Peer("?", null))) }
        val speaker get() = speakers.last()
        suspend fun until(what: (TogetherState?) -> Boolean) = withTimeout(20_000) { room.state.first(what) }
    }

    private suspend fun gap(leader: Phone, guest: Phone) = withContext(main) { abs(guest.speaker.at - leader.deck.at) }

    @Test
    fun `iki telefon ayni anda calar, konuk da yonetir`() = runBlocking {
        val leader = Phone(host = false, skewUs = 0, "Önder")
        val guest = Phone(host = true, skewUs = 77_000_000_000, "Konuk")
        withContext(main) { leader.meeting.connect(); guest.meeting.connect(); leader.meeting.listenTogether() }
        withTimeout(10_000) { guest.meeting.state.first { it?.step == ShareStep.Called } }
        withContext(main) { guest.meeting.join(true) }
        val now = guest.until { it?.sync == Sync.TOGETHER && it.playing }!!
        assertEquals("Şarkı 1", now.song?.title)
        assertEquals("Önder", now.peer.name)
        assertEquals(200_000, now.cover?.size)
        assertTrue("fark ${gap(leader, guest)}", gap(leader, guest) < 35)
        assertArrayEquals(files[1], File(URI(guest.speaker.tracks.first().uri)).readBytes())
        leader.until { it?.leads == true && it.sync == Sync.TOGETHER }

        withContext(main) { guest.room.press(TogetherKey.TOGGLE) }
        guest.until { it?.playing == false }
        delay(400)
        assertEquals(false, guest.speaker.wanted)
        assertTrue(gap(leader, guest) < 60)
        withContext(main) { guest.room.press(TogetherKey.TOGGLE); guest.room.press(TogetherKey.NEXT) }
        guest.until { it?.song?.title == "Şarkı 2" && it.sync == Sync.TOGETHER && it.playing }
        assertTrue("fark ${gap(leader, guest)}", gap(leader, guest) < 35)
        assertEquals(2, guest.speaker.track)

        withContext(main) { leader.meeting.end() }
        withTimeout(5_000) { guest.meeting.state.first { it == null } }
        assertNull(guest.room.state.value)
        assertTrue(guest.speaker.closed)
    }

    @Test
    fun `ikisi de birlikte dinle sayfasindaysa sorulmaz, agi kuran onder olur`() = runBlocking {
        val a = Phone(host = true, 0, "A")
        val b = Phone(host = false, 1_000_000, "B")
        withContext(main) { listOf(a, b).forEach { it.meeting.wantsTogether = true; it.meeting.connect() } }
        assertEquals(true, a.until { it != null }!!.leads)
        assertEquals(false, b.until { it != null }!!.leads)
        // Kulaklık çıktı: kendi isteği olmadan yeniden başlamaz.
        b.until { it?.sync == Sync.TOGETHER }
        withContext(main) { b.speaker.pause(); b.speaker.held.value = true }
        b.until { it?.held == true }
        delay(600)
        assertEquals(false, b.speaker.wanted)
        withContext(main) { b.room.press(TogetherKey.TOGGLE) }
        b.until { it?.held == false && it.sync == Sync.TOGETHER }
        assertTrue(a.deck.pressed.isEmpty())
    }

    @Test
    fun `eski surume istek gonderilmez`() = runBlocking {
        val new = Phone(host = true, 0, "Yeni")
        val socket = withContext(Dispatchers.IO) {
            new.meeting.connect()
            Socket(server.inetAddress, server.localPort)
        }
        val old = com.eren.muzik.share.ShareTalk(socket.getInputStream(), socket.getOutputStream(), invite.secret, host = false)
        withContext(Dispatchers.IO) { old.greet() }
        withContext(main) { new.meeting.listenTogether() }
        val step = withTimeout(10_000) { new.meeting.state.first { it?.step is ShareStep.Failed } }!!.step
        assertEquals(ShareStep.Failed(ShareProblem.OLD_APP), step)
        socket.close()
    }

    private companion object {
        const val LAG = 160.0
    }
}
