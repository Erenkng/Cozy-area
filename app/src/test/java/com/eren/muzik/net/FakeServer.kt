package com.eren.muzik.net

import java.net.InetAddress
import java.net.ServerSocket
import java.net.SocketException
import kotlin.concurrent.thread

/** Bu bilgisayarda çalışan küçük HTTP sunucusu; istekleri saklar. */
class FakeServer(private val answer: (path: String) -> Pair<Int, String>) : AutoCloseable {
    class Request(val path: String, val headers: Map<String, String>, val body: String)

    private val socket = ServerSocket(0, 20, InetAddress.getLoopbackAddress())
    val requests: MutableList<Request> = java.util.Collections.synchronizedList(mutableListOf())
    val url = "http://127.0.0.1:${socket.localPort}"

    private val worker = thread(isDaemon = true) {
        try {
            while (true) socket.accept().use { client ->
                val reader = client.getInputStream().bufferedReader()
                val lines = generateSequence { reader.readLine() }.takeWhile { it.isNotEmpty() }.toList()
                if (lines.isEmpty()) return@use
                val path = lines.first().split(' ')[1]
                val headers = lines.drop(1).associate { it.substringBefore(':').lowercase() to it.substringAfter(": ") }
                var left = headers["content-length"]?.toInt() ?: 0
                val sent = buildString {
                    while (left > 0) {
                        val char = reader.read().takeIf { it >= 0 }?.toChar() ?: break
                        append(char)
                        left -= char.toString().encodeToByteArray().size
                    }
                }
                requests += Request(path, headers, sent)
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

    /** Bekleyen iş parçacığı bitmeden dönmez; yoksa kapanırken bir isteğe daha cevap verebiliyordu. */
    override fun close() {
        socket.close()
        worker.join(5_000)
    }
}

fun webSample(name: String): String =
    checkNotNull(FakeServer::class.java.getResource("/web/$name")) { name }.readText()
