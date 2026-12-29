package com.eren.muzik.share

import kotlinx.coroutines.delay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket

/** İki telefon bu bilgisayarda gerçek bir soketle konuşur. */
class ShareMeetingTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))
    private val server = ServerSocket(0, 1, InetAddress.getLoopbackAddress())
    private val invite = Invite.random()

    @After
    fun close() {
        scope.cancel()
        server.close()
    }

    private class SocketWire(private val socket: Socket) : Wire {
        override val input = socket.getInputStream()
        override val output = socket.getOutputStream()
        override fun close() = socket.close()
    }

    private val link = ShareLink { _, host, _ ->
        runInterruptible(Dispatchers.IO) { SocketWire(if (host) server.accept() else Socket(server.inetAddress, server.localPort)) }
    }

    private class Library(private val songs: Map<Long, ByteArray>, private val have: Set<String> = emptySet()) : ShareLibrary {
        val saved = LinkedHashMap<String, ByteArray>()
        val covers = ArrayList<ByteArray?>()
        var lists: List<Pair<String, List<Long?>>>? = null

        override suspend fun free() = Long.MAX_VALUE / 4

        override suspend fun offer(choices: List<ShareChoice>): Pair<ShareOffer, List<Long>> {
            val ids = choices.flatMap { it.songIds }.distinct()
            return ShareOffer(
                choices.map { choice -> ShareList(choice.name, choice.songIds.map(ids::indexOf)) }, ids.map { ShareSong("Şarkı $it", "Sanatçı", null, 1_000, songs.getValue(it).size.toLong(), "mp3") },
            ) to ids
        }

        override suspend fun file(songId: Long) = songs.getValue(songId).let { ShareFile(it.size.toLong(), { it.inputStream() }, ByteArray(songId.toInt()) { 7 }) }
        override suspend fun owned(offer: ShareOffer) = offer.songs.map { if (it.title in have) 900L else null }
        override suspend fun save(song: ShareSong, audio: File, cover: ByteArray?): Long? {
            if (song.title.endsWith("4")) return null
            saved[song.title] = audio.readBytes()
            covers += cover
            return saved.size.toLong()
        }

        override suspend fun finish(offer: ShareOffer, ids: List<Long?>, peer: Peer) {
            lists = offer.lists.map { list -> list.name to list.songs.map { ids[it] } }
        }
    }

    private val songs = (1L..4L).associateWith { id -> ByteArray(300_000 * id.toInt()) { (it * id).toByte() } }

    private fun phone(library: ShareLibrary, host: Boolean, secret: Invite = invite) =
        ShareMeeting(scope, link, library, folder.newFolder()).apply { assertTrue(meet(secret, host, Peer("Karşı", null))) }

    private suspend inline fun <reified T : ShareStep> ShareMeeting.reach(): T = withTimeout(10_000) { state.first { it?.step is T }!!.step as T }

    @Test
    fun `al ve gonder, baglanmadan once secilse de olur`() = runBlocking {
        val from = phone(Library(songs), host = true)
        val library = Library(emptyMap(), have = setOf("Şarkı 2"))
        val to = phone(library, host = false)
        to.receive()
        from.connect()
        to.connect()
        assertTrue(withTimeout(10_000) { from.state.first { (it?.step as? ShareStep.Picking)?.asked == true } }!!.linked)
        from.send(listOf(ShareChoice("Yol", listOf(1, 2, 3)), ShareChoice("Gece", listOf(3, 4))))
        assertEquals(ShareStep.Finished(false, saved = 2, owned = 1, failed = 1), to.reach<ShareStep.Finished>())
        assertEquals(ShareStep.Finished(true, saved = 2, owned = 1, failed = 1), from.reach<ShareStep.Finished>())
        assertArrayEquals(songs[3], library.saved["Şarkı 3"])
        assertEquals(listOf(1, 3), library.covers.map { it?.size })
        assertEquals(listOf("Yol" to listOf(1L, 900L, 2L), "Gece" to listOf(2L, null)), library.lists)
        // Aynı bağlantıyla ters yönde bir daha.
        to.back()
        from.back()
        assertTrue(to.state.value!!.linked)
        to.end()
        assertNull(to.state.value)
    }

    @Test
    fun `kodla bulusan telefonlar birbirinin adini ogrenir`() = runBlocking {
        val code = Invite.newCode()
        val shows = ShareMeeting(scope, link, Library(songs), folder.newFolder(), me = { Peer("Gösteren", 7) })
        shows.showCode("Arkadaşın")
        val shown = withTimeout(10_000) { shows.state.first { it?.code != null } }!!
        assertEquals("Arkadaşın", shown.peer.name)
        assertEquals(Invite.ofCode(shown.code!!), shown.invite)
        val library = Library(emptyMap())
        val types = ShareMeeting(scope, link, library, folder.newFolder(), me = { Peer("Yazan", null) })
        types.enterCode(Invite.cleanCode(" ${shown.code!!.lowercase().chunked(4).joinToString("-")} "), "Arkadaşın")
        withTimeout(10_000) { types.state.first { it?.byCode == true } }
        types.receive()
        shows.connect()
        types.connect()
        assertEquals(Peer("Yazan", null), withTimeout(10_000) { shows.state.first { it?.peer?.name == "Yazan" } }!!.peer)
        assertEquals(Peer("Gösteren", 7), withTimeout(10_000) { types.state.first { it?.peer?.name == "Gösteren" } }!!.peer)
        withTimeout(10_000) { shows.state.first { it?.step is ShareStep.Picking } }
        shows.send(listOf(ShareChoice("Yol", listOf(1))))
        assertEquals(1, types.reach<ShareStep.Finished>().saved)
        assertTrue(Invite.ofCode(code) != shown.invite)
    }

    @Test
    fun `istemeden gelen once sorulur, reddedilebilir`() = runBlocking {
        val from = phone(Library(songs), host = false)
        val library = Library(emptyMap())
        val to = phone(library, host = true)
        to.connect()
        from.connect()
        from.pick()
        from.send(listOf(ShareChoice("Yol", listOf(1))))
        assertEquals(1, to.reach<ShareStep.Incoming>().offer.songs.size)
        to.answer(false)
        assertEquals(ShareProblem.REFUSED, from.reach<ShareStep.Failed>().problem)
        assertTrue(library.saved.isEmpty())
        from.pick()
        from.send(listOf(ShareChoice("Yol", listOf(1))))
        to.reach<ShareStep.Incoming>()
        to.answer(true)
        assertEquals(1, to.reach<ShareStep.Finished>().saved)
    }

    @Test
    fun `tam baglanirken gonderilen teklif bir kez gider`() = runBlocking {
        lateinit var from: ShareMeeting
        // Adı sorulduğu an: bağlantı kuruldu, ilk iletiler daha gidiyor.
        from = ShareMeeting(scope, link, Library(songs), folder.newFolder(), me = { from.send(listOf(ShareChoice("Yol", listOf(1)))); Peer("Ben", null) })
        assertTrue(from.meet(invite, false, Peer("Karşı", null)))
        val to = phone(Library(emptyMap()), host = true)
        to.receive()
        from.pick()
        to.connect()
        from.connect()
        withTimeout(10_000) { to.state.first { it?.step is ShareStep.Finished || it?.step is ShareStep.Failed } }
        assertEquals(1, (to.state.value!!.step as ShareStep.Finished).saved)
        delay(300)
        assertTrue("ikinci teklif gelmemeli", to.state.value!!.step is ShareStep.Finished)
    }

    @Test
    fun `gizli degeri bilmeyen baglanamaz`() = runBlocking {
        val to = phone(Library(emptyMap()), host = true)
        val stranger = phone(Library(songs), host = false, Invite.random())
        to.connect()
        stranger.connect()
        assertEquals(ShareProblem.NO_LINK, to.reach<ShareStep.Failed>().problem)
        assertFalse(to.state.value!!.linked)
    }

    @Test
    fun `karsidaki giderse soylenir`() = runBlocking {
        val a = phone(Library(songs), host = true)
        val b = phone(Library(songs), host = false)
        a.connect()
        b.connect()
        withTimeout(10_000) { a.state.first { it?.linked == true } }
        withTimeout(10_000) { b.state.first { it?.linked == true } }
        b.end()
        assertEquals(ShareProblem.LOST, a.reach<ShareStep.Failed>().problem)
    }

    @Test
    fun `iletiler aynen okunur, bozugu gecmez`() {
        val offer = ShareMessage.Offer(ShareOffer(listOf(ShareList("A \"b\"", listOf(0, 1))), listOf(ShareSong("Bir", null, "Albüm", 5, 9, "flac"), ShareSong("İki", "X", null, 5, 0, "", "deezer/1"))))
        for (message in listOf(offer, ShareMessage.Want, ShareMessage.Need(listOf(1, 2)), ShareMessage.File(1, 5_000_000_00, 3), ShareMessage.Got(1, 2, 3), ShareMessage.React(5), ShareMessage.Taste(mapOf("Mor ve \"Ötesi\"" to 100, "X" to 3)), ShareMessage.Taste(emptyMap(), false), ShareMessage.Rules(false), ShareMessage.Added("Ad", true), ShareMessage.Add(ShareSong("İki", "X", null, 5, 0, "", "deezer/1")))) {
            assertEquals(message, ShareTalk.decode(com.eren.muzik.net.Json.parse(ShareTalk.encode(message))))
        }
        val line = ShareTalk.decode(com.eren.muzik.net.Json.parse(ShareTalk.encode(ShareMessage.Line(listOf(NextSong("Bir", null, 5, true, byteArrayOf(1, 2)), NextSong("İki", "X", 6, false)))))) as ShareMessage.Line
        assertEquals(listOf("Bir null 5 true 2", "İki X 6 false null"), line.songs.map { "${it.title} ${it.artist} ${it.durationMs} ${it.guest} ${it.art?.size}" })
        assertEquals("yeni sürümün iletisi konuşmayı koparmaz", ShareMessage.Unknown, ShareTalk.decode(com.eren.muzik.net.Json.parse("""{"t":"yarinki"}""")))
        for (bad in listOf("""{"t":"file","song":1,"size":-1,"cover":0}""", """{"t":"offer","lists":[{"name":"a","songs":[4]}],"songs":[{"title":"a","size":1}]}""", """{"x":1}""", """{"t":"react","k":99}""")) {
            org.junit.Assert.assertThrows(java.io.IOException::class.java) { ShareTalk.decode(com.eren.muzik.net.Json.parse(bad)) }
        }
    }
}
