package com.eren.muzik.link

import com.eren.muzik.net.Json
import com.eren.muzik.net.JsonObject
import com.eren.muzik.youtube.ApiKeyStore
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.Socket
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECPoint
import java.security.spec.ECPublicKeySpec
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Bilgisayar tarafının denemedeki hali; gerçeği `windows/src/Link.cpp`. */
private class FakePc(port: Int, private val secret: String?, private val swap: Boolean = false) {
    private val socket = Socket(InetAddress.getLoopbackAddress(), port).apply { soTimeout = 5_000 }
    private val input = DataInputStream(socket.getInputStream())
    private val output = DataOutputStream(socket.getOutputStream())
    private val master: ByteArray
    private var sent = 0L
    private var received = 0L
    val code: String
    val lasting: String

    init {
        val pair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        val public = pair.public as ECPublicKey
        fun fixed(n: java.math.BigInteger) = n.toByteArray().let { if (it.size > 32) it.copyOfRange(it.size - 32, it.size) else ByteArray(32 - it.size) + it }
        val raw = byteArrayOf(4) + fixed(public.w.affineX) + fixed(public.w.affineY)
        val promise = unframe()
        val mine = """{"v":2,"id":"pc","key":"${Base64.getEncoder().encodeToString(if (swap) raw.also { it[40] = (it[40] + 1).toByte() } else raw)}","n":"abc","known":${secret != null}}""".encodeToByteArray()
        frame(mine)
        val theirs = unframe()
        assertArrayEquals(promise, MessageDigest.getInstance("SHA-256").digest(theirs))
        val key = Base64.getDecoder().decode(Json.parse(theirs.decodeToString()).text("key"))
        val point = ECPoint(java.math.BigInteger(1, key.copyOfRange(1, 33)), java.math.BigInteger(1, key.copyOfRange(33, 65)))
        val shared = KeyAgreement.getInstance("ECDH").run { init(pair.private); doPhase(KeyFactory.getInstance("EC").generatePublic(ECPublicKeySpec(point, public.params)), true); generateSecret() }
        master = hmac(shared + secret.orEmpty().encodeToByteArray(), MessageDigest.getInstance("SHA-256").digest(theirs + mine))
        code = (hmac(master, "kod".encodeToByteArray()).take(4).fold(0L) { all, b -> all * 256 + (b.toInt() and 0xFF) } % 10_000).toString().padStart(4, '0')
        lasting = hmac(master, "sır".encodeToByteArray()).joinToString("") { "%02x".format(it) }
    }

    private fun hmac(key: ByteArray, what: ByteArray) = Mac.getInstance("HmacSHA256").run { init(SecretKeySpec(key, "HmacSHA256")); doFinal(what) }
    private fun frame(bytes: ByteArray) { output.writeInt(bytes.size); output.write(bytes); output.flush() }
    private fun unframe() = ByteArray(input.readInt()).also(input::readFully)
    private fun cipher(mode: Int, what: String, n: Long) = Cipher.getInstance("AES/GCM/NoPadding").apply {
        init(mode, SecretKeySpec(hmac(master, what.encodeToByteArray()), "AES"), GCMParameterSpec(128, ByteArray(12) { i -> if (i < 4) 0 else (n ushr (8 * (11 - i))).toByte() }))
    }

    fun send(text: String) = frame(cipher(Cipher.ENCRYPT_MODE, "bilgisayardan", sent++).doFinal(text.encodeToByteArray()))
    fun read(type: String): JsonObject {
        while (true) Json.parse(cipher(Cipher.DECRYPT_MODE, "telefondan", received++).doFinal(unframe()).decodeToString()).let { if (it.text("t") == type) return it }
    }
    fun close() = socket.close()
}

private class FakeStore(@Volatile var value: String? = null) : ApiKeyStore {
    override val hasKey = flowOf(true)
    override suspend fun get() = value
    override suspend fun save(key: String) { value = key }
    override suspend fun delete() { value = null }
}

private class FakeShelf : LinkShelf {
    override val state = MutableStateFlow(LinkShelfState(listOf(LinkList(3, "Yol", listOf(1, 2))), listOf(2)))
    override suspend fun now() = state.value
    override suspend fun songs() = listOf(LinkSong(1, "Bir \"şarkı\"", "Biri", null, 200_000), LinkSong(2, "İki", null, "Albüm", 100_000))
    val done = ArrayList<LinkOp>()
    override suspend fun apply(ops: List<LinkOp>): Map<Long, Long> {
        done += ops
        return ops.filterIsInstance<LinkOp.New>().associate { it.ref to it.ref + 100 }
    }
}

class PcLinkTest {
    private val scope = CoroutineScope(Dispatchers.Default)
    private val store = FakeStore()
    private val shelf = FakeShelf()
    private val asked = ArrayList<PcAsk?>()
    private val port = DatagramSocket(0).use { it.localPort }
    private val link = PcLink(scope, store, shelf, { "tel" }, { LinkMe("Deneme", "Telefon", -5, byteArrayOf(1, 2)) }, { 7L }, { asked += it }, port)

    @After fun close() = scope.cancel()

    private fun start(playing: Boolean = false) { link.onScreen.value = !playing; link.start(flowOf(true), flowOf(playing)) }

    /** Telefonu bilgisayar gibi arar. */
    private fun door(): Int? = DatagramSocket().use { socket ->
        socket.soTimeout = 250
        repeat(12) {
            socket.send(DatagramPacket(LinkDoor.ASK, LinkDoor.ASK.size, InetAddress.getLoopbackAddress(), port))
            val packet = DatagramPacket(ByteArray(300), 300)
            try {
                socket.receive(packet)
                val text = String(packet.data, 0, packet.length)
                // Ad ve fotoğraf açıkta gitmez.
                assertFalse("Deneme" in text)
                return Json.parse(text).int("port")
            } catch (_: IOException) {
                Thread.sleep(50)
            }
        }
        null
    }

    private suspend fun view(what: (PcView) -> Boolean) = withTimeout(5_000) { link.view.first(what) }

    @Test fun `onaylaninca iki taraf ayni sirri saklar ve sonra sormadan baglanir`() = runBlocking {
        start()
        val pc = FakePc(door()!!, null)
        assertEquals("Deneme", pc.read("me").text("name"))
        pc.send("""{"t":"ask","name":"Ev"}""")
        val ask = view { it.ask != null }.ask!!
        assertEquals("Ev", ask.name)
        assertEquals(pc.code, ask.code)
        assertNull(store.value)
        link.approve()
        pc.read("yes")
        pc.send("""{"t":"paired"}""")
        view { it.connected && it.fresh }
        val kept = PairedPc.restore(store.value)!!
        assertEquals(pc.lasting, kept.secret)
        // Kitaplık gelir: bir kez şarkılarla.
        val state = pc.read("state")
        assertEquals("Yol", state.objects("lists").single().text("name"))
        assertEquals(2, state.list("songs").size)
        pc.close()
        view { !it.connected }
        val again = FakePc(door()!!, kept.secret)
        again.read("me")
        again.send("""{"t":"paired"}""")
        assertNull(view { it.connected }.ask)
        again.close()
    }

    @Test fun `reddedilen bilgisayar baglanmaz`() = runBlocking {
        start()
        val pc = FakePc(door()!!, null)
        pc.read("me")
        pc.send("""{"t":"ask","name":"Yabancı"}""")
        view { it.ask != null }
        link.reject()
        pc.read("no")
        assertNull(view { it.ask == null }.paired)
        assertNull(store.value)
        // Onaysız "eşleştik" demek bir şey getirmez.
        pc.send("""{"t":"paired"}""")
        pc.send("""{"t":"want"}""")
        delay(150)
        assertFalse(link.view.value.connected)
        pc.close()
    }

    @Test fun `sirri bilmeyen ya da bozuk anahtarli bilgisayar iceri giremez`() = runBlocking {
        store.value = PairedPc("pc", "Ev", "dogru").save()
        start()
        val pc = FakePc(door()!!, "yanlis")
        assertTrue(runCatching { pc.read("me") }.isFailure)
        pc.send("""{"t":"paired"}""")
        delay(200)
        assertFalse(link.view.value.connected)
        assertTrue(runCatching { FakePc(door()!!, null, swap = true) }.isFailure)
        assertNotEquals(null, store.value)
    }

    @Test fun `degisiklik yalniz gorulen hale gore uygulanir`() = runBlocking {
        store.value = PairedPc("pc", "Ev", "sir").save()
        start()
        val pc = FakePc(door()!!, "sir")
        pc.read("me")
        pc.send("""{"t":"paired"}""")
        val rev = pc.read("state").text("rev")
        // Telefonda bu arada liste değişti.
        shelf.state.value = LinkShelfState(listOf(LinkList(3, "Yol", listOf(1))), emptyList())
        pc.send("""{"t":"do","rev":"$rev","ops":[{"k":"drop","id":3}]}""")
        assertFalse(pc.read("did").bool("ok"))
        assertTrue(shelf.done.isEmpty())
        val fresh = pc.read("state")
        assertTrue("şarkılar ikinci kez gelmez", fresh.list("songs").isEmpty())
        pc.send("""{"t":"do","rev":"${fresh.text("rev")}","ops":[{"k":"new","ref":9,"name":"Gece","songs":[2,1]},{"k":"like","id":1,"on":true},{"k":"songs","id":3,"songs":[]},{"k":"bilinmeyen","id":1}]}""")
        val did = pc.read("did")
        assertTrue(did.bool("ok"))
        assertEquals(listOf(9.0, 109.0), did.list("made").single())
        assertEquals(listOf(LinkOp.New(9, "Gece", listOf(2, 1)), LinkOp.Like(1, true), LinkOp.Songs(3, emptyList())), shelf.done)
        pc.send("""{"t":"synced"}""")
        assertEquals(7L, view { it.syncedAt != null }.syncedAt)
        pc.send("""{"t":"forget"}""")
        assertNull(view { !it.connected }.paired)
        assertNull(store.value)
    }

    @Test fun `ekranda degilken bildirimle sorar ve bilgisayar vazgecince kapanir`() = runBlocking {
        start(playing = true)
        val pc = FakePc(door()!!, null)
        pc.read("me")
        pc.send("""{"t":"ask","name":"Ev"}""")
        val ask = view { it.ask != null }.ask
        delay(100)
        assertEquals(ask, asked.last())
        pc.send("""{"t":"never"}""")
        view { it.ask == null }
        delay(100)
        assertNull(asked.last())
        pc.close()
    }

    @Test fun `ayar kapaliyken telefon gorunmez`() {
        link.onScreen.value = true
        link.start(flowOf(false), flowOf(true))
        assertNull(door())
    }
}
