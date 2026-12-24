package com.eren.muzik.net

import java.net.InetAddress
import java.net.ServerSocket
import java.net.SocketException
import kotlin.concurrent.thread

/** Bu bilgisayarda çalışan küçük HTTP sunucusu; istekleri saklar. */
class FakeServer(private val answer: (path: String) -> Pair<Int, String>) : AutoCloseable {
    class Request(val path: String, val headers: Map<String, String>)

    private val socket = ServerSocket(0, 20, InetAddress.getLoopbackAddress())
    val requests: MutableList<Request> = java.util.Collections.synchronizedList(mutableListOf())
    val url = "http://127.0.0.1:${socket.localPort}"

    init {
        thread(isDaemon = true) {
            try {
                while (true) socket.accept().use { client ->
                    val lines = client.getInputStream().bufferedReader().lineSequence().takeWhile { it.isNotEmpty() }.toList()
                    if (lines.isEmpty()) return@use
                    val path = lines.first().split(' ')[1]
                    requests += Request(path, lines.drop(1).associate { it.substringBefore(':').lowercase() to it.substringAfter(": ") })
                    val (code, body) = answer(path)
                    val bytes = body.encodeToByteArray()
                    client.getOutputStream().apply {
                        write("HTTP/1.1 $code X\r\nContent-Type: application/json\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".encodeToByteArray())
                        write(bytes)
                        flush()
                    }
                }
            } catch (_: SocketException) {
                // Kapatıldı.
            }
        }
    }

    override fun close() = socket.close()
}

fun webSample(name: String): String =
    checkNotNull(FakeServer::class.java.getResource("/web/$name")) { name }.readText()
