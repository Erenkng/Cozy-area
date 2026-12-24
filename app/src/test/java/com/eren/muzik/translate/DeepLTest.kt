package com.eren.muzik.translate

import com.eren.muzik.net.FakeServer
import com.eren.muzik.net.Http
import com.eren.muzik.net.Json
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class DeepLTest {
    private val secret = "gizli-anahtar:fx"
    private var time = 0L
    private var code = 200

    private fun server() = FakeServer { path ->
        code to if (path.startsWith("/v2/usage")) """{"character_count":1200,"character_limit":500000}""" else """{"translations":[{"text":"Yağmur"},{"text":"Kediler \"damda\""}]}"""
    }

    private fun deepL(server: FakeServer, key: String? = secret) = DeepL(Http(allowPlain = true), { key }, { time }, server.url)

    @Test
    fun `nakarat bir kez gider, satirlar yerine oturur, anahtar yalniz baslikta`() = server().use { server ->
        val lines = listOf("Rain", "", "Cats on the \"roof\"", "Rain")
        assertEquals(listOf("Yağmur", "", "Kediler \"damda\"", "Yağmur"), runBlocking { deepL(server).translate(lines, "en", "tr", "Rain\nCats") })
        val request = server.requests.single()
        assertEquals("DeepL-Auth-Key $secret", request.headers["authorization"])
        assertFalse(request.path.contains("gizli") || request.body.contains("gizli"))
        val body = Json.parse(request.body)
        assertEquals(listOf("Rain", "Cats on the \"roof\""), body.list("text"))
        assertEquals("TR" to "EN", body.text("target_lang") to body.text("source_lang"))
        assertEquals("Rain\nCats", body.text("context"))
        assertEquals("quality_optimized", body.text("model_type"))
    }

    @Test
    fun `hak bitince alti saat sorulmaz, hata metninde anahtar yok`() = server().use { server ->
        code = 456
        val deepL = deepL(server)
        val error = assertThrows(DeepLException::class.java) { runBlocking { deepL.translate(listOf("Rain", "Cats"), null, "tr", "") } }
        assertEquals(DeepLProblem.QUOTA, error.problem)
        assertFalse(error.toString().contains("gizli"))
        assertFalse(runBlocking { deepL.ready() })
        time += 7L * 60 * 60 * 1000
        assertTrue(runBlocking { deepL.ready() })
    }

    @Test
    fun `yanlis anahtar ve kullanim`() = server().use { server ->
        assertEquals(DeepLUsage(1200, 500_000), runBlocking { deepL(server).usage() })
        code = 403
        assertEquals(DeepLProblem.BAD_KEY, assertThrows(DeepLException::class.java) { runBlocking { deepL(server, null).usage(testKey = "yanlis") } }.problem)
        assertFalse(runBlocking { deepL(server, null).ready() })
    }
}
