package com.eren.muzik.friends

import com.eren.muzik.youtube.ApiKeyStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val NOW = 1_798_000_000_000L

class FriendBookTest {
    @get:Rule
    val folder = TemporaryFolder()

    private class Memory(var text: String? = null) : ApiKeyStore {
        override val hasKey: Flow<Boolean> = flowOf(true)
        override suspend fun get() = text
        override suspend fun save(key: String) { text = key }
        override suspend fun delete() { text = null }
    }

    private val scope = CoroutineScope(Dispatchers.Default.limitedParallelism(1) + Job())

    @Test
    fun `tanisan iki telefon ayni anahtari cikarir, kapaninca unutmaz`() = runBlocking {
        val stores = listOf(Memory() to Memory(), Memory() to Memory())
        val (a, b) = stores.mapIndexed { i, (own, friends) -> FriendBook(own, friends, folder.newFolder(), scope, { NOW }) { "Telefon $i" } }
        a.profile.first { it != null }
        a.rename("  Eren\n ")
        withTimeout(5_000) { a.profile.first { it?.name == "Eren" } }
        a.setPhoto(ByteArray(900) { 3 })
        withTimeout(5_000) { a.photos.first { it > 0 } }
        val cards = a.card() to b.card()
        assertEquals("Telefon 1", cards.second.name)
        val atB = b.meet(cards.first, cards.second)!!
        val atA = a.meet(cards.second, cards.first)!!
        assertEquals(atA.pair, atB.pair)
        assertEquals("Eren", atB.name)
        assertArrayEquals(ByteArray(900) { 3 }, b.photo(atB.id).readBytes())
        assertNull(a.meet(cards.first, cards.first))

        val again = FriendBook(stores[1].first, stores[1].second, folder.newFolder(), scope, { NOW }) { "x" }
        assertEquals(b.profile.value, withTimeout(5_000) { again.profile.first { it != null } })
        assertEquals(listOf(atB), again.friends.value)
        again.forget(atB.id)
        withTimeout(5_000) { again.friends.first { it.isEmpty() } }
        assertFalse(stores[1].second.text!!.contains(atB.pair))
    }
}

class NearCodeTest {
    private val me = Profile.fresh().copy(name = "Eren")
    private val pair = "ab".repeat(32)
    private fun asFriend(profile: Profile, pair: String) = Friend(profile.id, profile.name, profile.color, profile.presence, pair, 0)

    @Test
    fun `arkadas tanir, yabanci taniyamaz, isaret degisir`() {
        val hello = NearCode.hello(me, NOW)
        assertTrue(hello.size <= 10)
        val stranger = asFriend(Profile.fresh(), "cd".repeat(32))
        assertEquals("Eren", NearCode.read(hello, listOf(stranger, asFriend(me, pair)), NOW)?.friend?.name)
        assertNull(NearCode.read(hello, listOf(stranger), NOW))
        // Saati birkaç dakika farklı telefon da tanır, yarım saat sonra eski işaret geçmez.
        assertEquals("Eren", NearCode.read(hello, listOf(asFriend(me, pair)), NOW + 12 * 60_000)?.friend?.name)
        assertNull(NearCode.read(hello, listOf(asFriend(me, pair)), NOW + 40 * 60_000))
        assertNotEquals(hello.toList(), NearCode.hello(me, NOW + 16 * 60_000).toList())
        assertNull(NearCode.read(byteArrayOf(1, 2), listOf(asFriend(me, pair)), NOW))
    }

    @Test
    fun `cagri yalniz cagrilana gider, iki yan ayni agi cikarir`() {
        val friend = asFriend(Profile.fresh(), pair)
        val call = NearCode.call(me, friend, NOW, 77)
        assertTrue(call.size <= 10)
        val heard = NearCode.read(call, listOf(asFriend(me, pair)), NOW + 5_000)!!
        assertEquals(NearCode.invite(pair, NOW, 77), heard.call)
        assertTrue(Regex("DIRECT-[a-zA-Z0-9]{2}-[a-zA-Z0-9]{1,20}").matches(heard.call!!.network))
        // Aynı kişinin başka arkadaşı onu görür ama çağrıldığını sanmaz.
        val other = NearCode.read(call, listOf(asFriend(me, "ef".repeat(32))), NOW)!!
        assertNull(other.call)
        assertNotEquals(NearCode.invite(pair, NOW, 77), NearCode.invite(pair, NOW, 78))
    }

    @Test
    fun `yakina gelen gorunur, oynayan sinyalde yanip sonmez, gidince kalkar`() {
        val sense = NearSense()
        val friend = asFriend(me, pair)
        var now = 0L
        fun hear(vararg levels: Int) = levels.map { sense.heard(friend, it, now); now += 300; sense.nearest(now) != null }
        assertTrue(hear(-85, -80, -78, -82).none { it })
        assertTrue(hear(-60, -55, -52, -50).last())
        assertTrue(hear(-64, -58, -70, -61, -66, -59).all { it })
        assertTrue(sense.nearest(now)!!.close in 0f..1f)
        assertFalse(hear(*IntArray(14) { -88 }).last())
        hear(-50, -45, -45)
        assertNull(sense.nearest(now + 8_000))
    }
}
