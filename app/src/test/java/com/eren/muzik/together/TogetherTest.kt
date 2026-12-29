package com.eren.muzik.together

import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.channels.Channel
import com.eren.muzik.share.ShareMessage
import com.eren.muzik.share.NextSong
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
import kotlinx.coroutines.TimeoutCancellationException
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
        var tastes: Map<String, Int>? = null
        override fun taste(artists: Map<String, Int>) { tastes = artists }
        override suspend fun mine() = mapOf("Duman" to 100, "Mor ve Ötesi" to 40)
        override suspend fun add(song: ShareSong): Long? {
            if (song.title.startsWith("Yok")) return null
            queue.value = queue.value.let { it.copy(items = it.items.take(it.currentIndex + 1) + QueueItem(90, 9, 1.5, Origin.USER) + it.items.drop(it.currentIndex + 1)) }
            return 9
        }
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
        override suspend fun brief(ids: List<Long>) = ids.associateWith { NextSong("Şarkı $it", "S", 180_000, false, byteArrayOf(1)) }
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
    fun `ortak siraya konuk da ekler, tepki ikisinde gorunur, izin kapaninca dugmeler susar`() = runBlocking {
        val leader = Phone(host = true, 0, "Önder")
        val guest = Phone(host = false, 5_000_000, "Konuk")
        withContext(main) { listOf(leader, guest).forEach { it.meeting.wantsTogether = true; it.meeting.connect() } }
        fun List<NextSong>.names() = map { it.title + if (it.guest) "*" else "" }
        assertEquals(listOf("Şarkı 2", "Şarkı 3"), guest.until { it?.next?.size == 2 }!!.next.names())
        val answers = Channel<ShareMessage.Added>(Channel.UNLIMITED)
        val cheers = Channel<Reaction>(Channel.UNLIMITED)
        val watch = listOf(scope.launch { guest.room.added.collect(answers::send) }, scope.launch { leader.room.reactions.collect(cheers::send) })
        withContext(main) {
            guest.room.ask(ShareSong("Dokuz", "S", null, 180_000, 0, ""))
            guest.room.ask(ShareSong("Yok", null, null, 1, 0, ""))
            guest.room.react(2)
        }
        assertEquals(listOf(true, false), withTimeout(5_000) { listOf(answers.receive().found, answers.receive().found) })
        // Art arda istenenler istendiği sırayla cevaplanır.
        repeat(10) {
            withContext(main) { repeat(4) { i -> guest.room.ask(ShareSong("Yok $i", null, null, 1, 0, "")) } }
            assertEquals(List(4) { i -> "Yok $i" }, withTimeout(5_000) { List(4) { answers.receive().title } })
        }
        assertEquals(false, withTimeout(5_000) { cheers.receive() }.mine)
        for (phone in listOf(leader, guest)) assertEquals(listOf("Şarkı 9*", "Şarkı 2", "Şarkı 3"), phone.until { it?.next?.size == 3 && it.next.any(NextSong::guest) }!!.next.names())

        withContext(main) { leader.room.allowKeys(false) }
        guest.until { it?.guestKeys == false }
        withContext(main) { guest.room.press(TogetherKey.NEXT) }
        delay(300)
        assertTrue(leader.deck.pressed.isEmpty())
        withContext(main) { leader.room.allowKeys(true) }
        guest.until { it?.guestKeys == true }
        withContext(main) { guest.room.press(TogetherKey.NEXT) }
        guest.until { it?.next?.size == 2 }
        assertEquals(listOf(TogetherKey.NEXT), leader.deck.pressed.toList())
        // Konuk isterse DJ onu da bilir; istemeden hiçbir şey gitmez.
        guest.until { it?.blends == true }
        assertEquals(null, leader.deck.tastes)
        withContext(main) { guest.room.shareTaste(true) }
        leader.until { it?.tasted == true }
        assertEquals(mapOf("Duman" to 100, "Mor ve Ötesi" to 40), leader.deck.tastes)
        withContext(main) { guest.room.shareTaste(false) }
        leader.until { it?.tasted == false }
        assertEquals(emptyMap<String, Int>(), leader.deck.tastes)
        watch.forEach { it.cancel() }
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
    fun `ikisi ayni anda isteyince kimse cagrida kalmaz`() = runBlocking {
        // Karşıdakinin isteği kendi isteğimiz yola çıkmadan gelebilir; çok kez denenince görülür.
        // İşlemci doluyken sıra karışır; boş bilgisayarda bu hata görünmez.
        repeat(Runtime.getRuntime().availableProcessors() * 3) { scope.launch(Dispatchers.IO) { while (isActive) Math.sqrt(System.nanoTime().toDouble()) } }
        repeat(60) { n ->
            val a = Phone(host = true, 0, "A")
            val b = Phone(host = false, 0, "B")
            withContext(main) { listOf(a, b).forEach { it.meeting.wantsTogether = true; it.meeting.connect() } }
            try {
                withTimeout(3_000) {
                    for (phone in listOf(a, b)) phone.meeting.state.first { it?.step is ShareStep.Listening }
                    b.room.state.first { it?.next?.size == 2 }
                }
            } catch (_: TimeoutCancellationException) {
                throw AssertionError("$n. buluşma: ${a.meeting.state.value?.step} ${b.meeting.state.value?.step} ${b.room.state.value?.next?.size}")
            }
            withContext(main) { listOf(a, b).forEach { it.meeting.end() } }
            for (phone in listOf(a, b)) phone.until { it == null }
        }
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
