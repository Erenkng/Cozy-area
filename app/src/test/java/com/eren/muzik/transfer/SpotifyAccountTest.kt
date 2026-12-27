package com.eren.muzik.transfer

import com.eren.muzik.net.FakeServer
import com.eren.muzik.net.Http
import com.eren.muzik.youtube.ApiKeyStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URLDecoder

class SpotifyAccountTest {
    private class Memory(text: String? = null) : ApiKeyStore {
        val held = MutableStateFlow(text)
        override val hasKey = held.map { it != null }
        override suspend fun get() = held.value
        override suspend fun save(key: String) { held.value = key }
        override suspend fun delete() { held.value = null }
    }

    private val client = "0123456789abcdef0123456789abcdef"
    private var time = 0L
    private val id = Memory()
    private val token = Memory()
    private val waiting = Memory()
    private fun account(server: FakeServer) = SpotifyAccount(Http(allowPlain = true), id, token, waiting, { time }, server.url, server.url)
    private fun problem(action: suspend () -> Unit) = assertThrows(SpotifyException::class.java) { runBlocking { action() } }.problem
    private fun fields(query: String) = query.split('&').associate { it.substringBefore('=') to URLDecoder.decode(it.substringAfter('='), "UTF-8") }
    private val granted = 200 to """{"access_token":"gizli-giris","token_type":"Bearer","expires_in":3600,"refresh_token":"gizli-yenileme"}"""

    @Test
    fun `izin istenir, donen kod kisa sureli girise cevrilir`() = runBlocking {
        FakeServer { granted }.use { server ->
            val spotify = account(server)
            val page = spotify.begin(" $client\n")
            val asked = fields(page.substringAfter('?'))
            assertEquals(client, asked["client_id"])
            assertEquals("muzik-spotify://callback", asked["redirect_uri"])
            assertEquals("S256", asked["code_challenge_method"])
            assertFalse("yalnız okuma izni", asked.getValue("scope").contains("modify"))
            assertTrue(spotify.finish("muzik-spotify://callback?code=abc%2B1&state=${asked["state"]}"))
            val sent = fields(server.requests.single().body)
            assertEquals("abc+1", sent["code"])
            assertEquals("authorization_code", sent["grant_type"])
            // Gönderilen sır, istekte söylenen özetle tutar.
            assertEquals(asked["code_challenge"], SpotifyAccount.challenge(sent.getValue("code_verifier")))
            assertTrue(sent.getValue("code_verifier").length in 43..128)
            assertEquals("gizli-yenileme", token.held.value)
            assertNull(waiting.held.value)
        }
    }

    @Test
    fun `baskasinin gonderdigi adres sayilmaz, vazgecince soylenir`() = runBlocking {
        FakeServer { granted }.use { server ->
            val spotify = account(server)
            assertFalse("beklenen yok", spotify.finish("muzik-spotify://callback?code=x&state=y"))
            val state = fields(spotify.begin(client).substringAfter('?'))["state"]
            assertFalse(spotify.finish("muzik-spotify://callback?code=x&state=baska"))
            assertFalse(spotify.finish("https://ornek.com/?code=x&state=$state"))
            assertEquals(SpotifyProblem.REFUSED, problem { spotify.finish("muzik-spotify://callback?error=access_denied&state=$state") })
            assertTrue(server.requests.isEmpty())
            assertEquals(SpotifyProblem.BAD_ID, problem { spotify.begin("yanlış") })
        }
    }

    @Test
    fun `listeler ve sarkilar sayfa sayfa okunur, yeni ve eski bicimde`() = runBlocking {
        lateinit var url: String
        FakeServer { path ->
            when {
                path.startsWith("/api/token") -> granted
                path == "/v1/me/playlists?limit=50" -> 200 to """{"total":3,"next":"$url/v1/me/playlists?offset=50&limit=50","items":[{"id":"a1","name":"Yol","items":{"total":120},"owner":{"display_name":"Ben"},"images":[{"url":"https://i.scdn.co/x"}]},null]}"""
                path.startsWith("/v1/me/playlists?offset") -> 200 to """{"total":3,"next":null,"items":[{"id":"b2","name":"Eski","tracks":{"total":7}}]}"""
                path.startsWith("/v1/playlists/a1/items") -> 200 to """{"total":4,"next":"https://kotu.ornek/calar","items":[{"item":{"type":"track","name":"Sis","artists":[{"name":"Ayaz"},{"name":"Tuz"}],"duration_ms":200000}},
                    {"track":{"name":"Kıyıda","artists":[{"name":"Lodos"}],"duration_ms":1}},{"item":{"type":"episode","name":"Bölüm"}},{"item":null}]}"""
                else -> 404 to "{}"
            }
        }.use { server ->
            url = server.url
            id.save(client)
            token.save("eski")
            val spotify = account(server)
            val lists = spotify.lists("Beğendiklerim")
            assertEquals(listOf(null, "a1", "b2"), lists.map { it.id })
            assertEquals(listOf(-1, 120, 7), lists.map { it.count })
            val pages = ArrayList<Pair<Int, Int>>()
            val songs = spotify.songs(lists[1]) { done, total -> pages += done to total }
            assertEquals(listOf(TransferTrack("Sis", "Ayaz, Tuz", 200_000), TransferTrack("Kıyıda", "Lodos", 1)), songs)
            assertEquals(listOf(4 to 4), pages)
            assertEquals("izin bir kez alınır, başka siteye gitmez", 1, server.requests.count { it.path == "/api/token" })
            assertTrue(server.requests.filter { it.path.startsWith("/v1") }.all { it.headers["authorization"] == "Bearer gizli-giris" })
            assertEquals(SpotifyProblem.FORBIDDEN, problem { spotify.songs(lists[0]) })
        }
    }

    @Test
    fun `suresi dolan giris yenilenir, biten izin unutulur`() = runBlocking {
        var alive = true
        FakeServer { path -> if (path == "/api/token") if (alive) 200 to """{"access_token":"g","expires_in":3600}""" else 400 to """{"error":"invalid_grant"}""" else 200 to """{"items":[]}""" }.use { server ->
            id.save(client)
            token.save("yenileme")
            val spotify = account(server)
            spotify.lists("B")
            spotify.lists("B")
            assertEquals(1, server.requests.count { it.path == "/api/token" })
            assertEquals("yenisi gelmezse eldeki kalır", "yenileme", token.held.value)
            time += 3_600_000
            spotify.lists("B")
            assertEquals(2, server.requests.count { it.path == "/api/token" })
            alive = false
            time += 3_600_000
            assertEquals(SpotifyProblem.EXPIRED, problem { spotify.lists("B") })
            assertNull(token.held.value)
            assertEquals("yeniden bağlanmak kolay olsun", client, id.held.value)
        }
    }

    @Test
    fun `hata metninde anahtar gorunmez`() = runBlocking {
        FakeServer { path -> if (path == "/api/token") granted else 401 to "{}" }.use { server ->
            id.save(client)
            token.save("gizli-yenileme")
            val error = assertThrows(SpotifyException::class.java) { runBlocking { account(server).lists("B") } }
            assertFalse(error.stackTraceToString().contains("gizli"))
            assertFalse(error.stackTraceToString().contains(client))
        }
    }
}
