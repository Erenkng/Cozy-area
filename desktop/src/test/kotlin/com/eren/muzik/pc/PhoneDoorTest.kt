package com.eren.muzik.pc

import com.eren.muzik.backup.Backup
import com.eren.muzik.backup.BackupList
import com.eren.muzik.backup.BackupPlay
import com.eren.muzik.backup.BackupSong
import com.eren.muzik.link.FoundPc
import com.eren.muzik.link.LinkCommand
import com.eren.muzik.link.LinkFinder
import com.eren.muzik.link.LinkWire
import com.eren.muzik.link.PairProblem
import com.eren.muzik.link.PairedPc
import com.eren.muzik.link.PcLink
import com.eren.muzik.pc.audio.Tools
import com.eren.muzik.youtube.ApiKeyStore
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors
import kotlin.concurrent.thread
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Telefonun gerçek bağlantı kodu ile bilgisayarın gerçek kapısı, aynı makinede gerçek ağ üstünden konuşur. */
class PhoneDoorTest {
    @get:Rule val folder = TemporaryFolder()

    private class MemoryStore : ApiKeyStore {
        val value = MutableStateFlow<String?>(null)
        override val hasKey = MutableStateFlow(false)
        override suspend fun get() = value.value
        override suspend fun save(key: String) { value.value = key }
        override suspend fun delete() { value.value = null }
    }

    private val ui = Executors.newSingleThreadExecutor()
    private lateinit var app: PcContainer
    private val phoneScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val pc = MutableStateFlow<PairedPc?>(null)
    private val secret = MemoryStore()
    private val library = Backup(
        5, listOf(BackupSong("Kum", "Kum", "Kum Saati", null, 200_000, "abcdefghijk", liked = true, plays = 7), BackupSong("Yok", "Yok", "Biri", null, 100_000, null)),
        listOf(BackupList("Yol", 1, listOf(0))), listOf(BackupPlay(0, 1_000, 60_000, "completed")), emptyList(), mapOf("mix" to "OFF"),
    ).toJson()
    private lateinit var link: PcLink

    @Before fun build() = runBlocking {
        app = PcContainer(folder.newFolder("veri"), Tools(null), ui.asCoroutineDispatcher(), object : com.eren.muzik.pc.audio.SoundOut {
            private var frames = 0L
            override fun open() = true
            override fun write(sound: FloatArray, frames: Int): Int { this.frames += frames; Thread.sleep(5); return frames }
            override val heard get() = frames
            override fun pause() = Unit
            override fun resume() = Unit
            override fun flush() { frames = 0 }
            override fun close() = Unit
        }, finderPort = 0)
        app.phone.start()
        link = PcLink(pc, { pc.value = it }, secret, { library }, { "Telefonum" }, PcClock::elapsedMs) { listOfNotNull(app.phone.port?.let { FoundPc(InetAddress.getLoopbackAddress(), it, "PC", app.pc.id()) }) }
    }

    @After fun close() = runBlocking { phoneScope.cancel(); app.close(); ui.shutdown(); Unit }

    private suspend fun until(done: suspend () -> Boolean) = withTimeout(20_000) { while (!done()) delay(20) }

    private suspend fun pair() {
        app.phone.showCode()
        until { app.phone.view.value.code != null }
        link.pair(app.phone.view.value.code!!, phoneScope)
        until { link.view.value.connected && app.phone.view.value.connected }
    }

    @Test fun `kodla eslesir kitapligi gonderir ve kumanda eder`() = runBlocking {
        pair()
        assertEquals("Telefonum", app.phone.view.value.name)
        assertNull(app.phone.view.value.code)
        assertNotNull(secret.value.value)
        until { link.view.value.synced != null }
        // Çevrimiçi şarkı, beğenisi, listesi ve geçmişiyle geldi; dosyası olmayan sayıldı ama uydurulmadı.
        assertEquals(1, link.view.value.synced!!.songs)
        val song = app.collections.songs(com.eren.muzik.data.CollectionType.LIKED, "").first().single()
        assertEquals("Kum", song.title)
        assertTrue(song.liked)
        assertEquals("Yol", app.collections.playlists.first().single().name)
        // Telefonun ayarı bilgisayarınkini değiştirmez.
        assertEquals(com.eren.muzik.mix.MixMode.ALWAYS, app.settings.mixMode.first())
        // Yeniden eşitlemek hiçbir şeyi çoğaltmaz.
        link.sync()
        until { !link.view.value.syncing }
        assertEquals(1, app.backup.make().plays.size)
        assertEquals(1, app.collections.playlists.first().single().count)
        link.command(LinkCommand.Volume(0.25f))
        until { app.player.volume.value == 0.25f }
        app.player.addToQueue(listOf(song.id))
        until { link.view.value.state.title == "Kum" }
        assertEquals(listOf("Kum"), link.view.value.state.queue.map { it.title })
        link.command(LinkCommand.Like)
        until { app.collections.songs(com.eren.muzik.data.CollectionType.LIKED, "").first().isEmpty() }
    }

    @Test fun `kopunca kalici sirla kendiliginden baglanir ve eslesme kaldirilabilir`() = runBlocking {
        pair()
        val keeper = phoneScope.launch { link.keep() }
        app.phone.close()
        until { !link.view.value.connected }
        app.phone.start()
        until { link.view.value.connected }
        app.phone.forget()
        until { pc.value == null && secret.value.value == null && !link.view.value.connected }
        keeper.cancel()
        until { app.phone.port == null }
    }

    @Test fun `yanlis kod reddedilir ve bes denemede kod degisir`() = runBlocking {
        app.phone.showCode()
        until { app.phone.view.value.code != null && app.phone.port != null }
        val code = app.phone.view.value.code!!
        val wrong = if (code == "ABCDEFGH") "HGFEDCBA" else "ABCDEFGH"
        repeat(5) {
            link.pair(wrong, phoneScope)
            assertEquals(PairProblem.WRONG_CODE, link.view.value.problem)
        }
        until { app.phone.view.value.code != code }
        assertNull(secret.value.value)
        assertFalse(app.phone.view.value.connected)
    }

    @Test fun `hat dinleyene ve degistirene kapali`() {
        ServerSocket(0).use { server ->
            val seen = java.io.ByteArrayOutputStream()
            thread { server.accept().use { socket -> LinkWire(socket.getInputStream(), socket.getOutputStream(), "gizli-sır", phone = false).run { greet(); send(read() + "!") } } }
            Socket(InetAddress.getLoopbackAddress(), server.localPort).use { socket ->
                val out = object : java.io.FilterOutputStream(socket.getOutputStream()) {
                    override fun write(b: ByteArray, off: Int, len: Int) { seen.write(b, off, len); out.write(b, off, len) }
                }
                val wire = LinkWire(socket.getInputStream(), out, "gizli-sır", phone = true)
                wire.greet()
                wire.send("çok özel bir söz")
                assertEquals("çok özel bir söz!", wire.read())
            }
            assertFalse(seen.toString(Charsets.UTF_8).contains("özel"))
            assertFalse(seen.toString(Charsets.UTF_8).contains("gizli-sır"))
        }
    }

    @Test fun `agda sorunca bilgisayar cevap verir`() {
        val socket = LinkFinder.listen(0)
        val answering = thread { LinkFinder.answer(socket, { "Masaüstü" }, "kimlik-1", 4_242) }
        val found = LinkFinder.find(900, socket.localPort)
        socket.close()
        answering.join(1_000)
        // Bu makinede yayın kapalıysa bulunmayabilir; bulunursa doğru olmalı.
        org.junit.Assume.assumeTrue(found.isNotEmpty())
        assertEquals("Masaüstü", found.single().name)
        assertEquals(4_242, found.single().port)
    }
}
