package com.eren.muzik.net

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.security.MessageDigest

class HttpDownloadTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val bytes = ByteArray(700_000) { (it * 31).toByte() }
    private val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0).apply {
        createContext("/dosya") { call -> call.sendResponseHeaders(200, bytes.size.toLong()); call.responseBody.use { it.write(bytes) } }
        // Arşiv dosyayı başka adrese yönlendirir.
        createContext("/yonlendir") { call -> call.responseHeaders.add("Location", "/dosya"); call.sendResponseHeaders(302, -1); call.close() }
        start()
    }
    private val base = "http://127.0.0.1:${server.address.port}"
    private val http = Http(allowPlain = true)

    @After
    fun stop() = server.stop(0)

    private fun digest(algorithm: String) = MessageDigest.getInstance(algorithm).digest(bytes).joinToString("") { "%02x".format(it) }

    @Test
    fun `dosya yonlendirmeyle de tam iner ve parmak izi dogrudur`() = runBlocking {
        val file = folder.newFile()
        val steps = mutableListOf<Long>()
        assertEquals(digest("SHA-256"), http.download("$base/dosya", file, bytes.size.toLong()) { steps += it })
        assertArrayEquals(bytes, file.readBytes())
        assertEquals(steps.sorted(), steps)
        assertEquals(digest("SHA-1"), http.download("$base/yonlendir", file, bytes.size.toLong(), "SHA-1") {})
    }

    @Test
    fun `boyu tutmayan ya da olmayan dosya kabul edilmez`() {
        for ((path, size) in listOf("/dosya" to bytes.size - 1L, "/dosya" to bytes.size + 1L, "/yok" to 5L)) {
            assertThrows(IOException::class.java) { runBlocking { http.download(base + path, folder.newFile(), size) {} } }
        }
    }
}
