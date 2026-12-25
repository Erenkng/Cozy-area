package com.eren.muzik.link

import com.eren.muzik.net.Json
import com.eren.muzik.net.JsonException
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.SocketTimeoutException

/** Ev ağında bulunan bilgisayar. */
data class FoundPc(val address: InetAddress, val port: Int, val name: String, /** Bilgisayarın kendi kimliği; adresi değişse de aynı kalır. */ val id: String)

/**
 * Bilgisayarı ev ağında bulma. Telefon ağa kısa bir soru yayar, bilgisayar adını ve kapısını söyler. Yalnız yerel ağda
 * kalır; içinde sır yoktur, bağlanmak için eşleşme gerekir.
 */
object LinkFinder {
    const val PORT = 47_831
    private val ASK = "MUZIK-NEREDE/1".encodeToByteArray()

    /** Telefonda: [waitMs] boyunca cevap veren bilgisayarlar. */
    fun find(waitMs: Int = 1_500, port: Int = PORT): List<FoundPc> = DatagramSocket().use { socket ->
        socket.broadcast = true
        val targets = NetworkInterface.getNetworkInterfaces().asSequence().filter { it.isUp && !it.isLoopback }.flatMap { it.interfaceAddresses }.mapNotNull { it.broadcast }.toSet() + InetAddress.getByName("255.255.255.255")
        fun ask() = targets.forEach {
            try {
                socket.send(DatagramPacket(ASK, ASK.size, it, port))
            } catch (_: IOException) {
                // O ağdan yayına izin yok.
            }
        }
        val found = LinkedHashMap<String, FoundPc>()
        val end = System.nanoTime() + waitMs * 1_000_000L
        var asked = 0
        while (true) {
            val left = ((end - System.nanoTime()) / 1_000_000).toInt()
            if (left <= 0) break
            // Yayın paketi kaybolabilir; birkaç kez sorulur.
            if ((waitMs - left) >= asked * 400) {
                asked++
                ask()
            }
            socket.soTimeout = minOf(left, 200)
            val packet = DatagramPacket(ByteArray(600), 600)
            try {
                socket.receive(packet)
            } catch (_: SocketTimeoutException) {
                continue
            }
            parse(packet)?.let { found[it.id] = it }
        }
        found.values.toList()
    }

    private fun parse(packet: DatagramPacket): FoundPc? = try {
        val json = Json.parse(String(packet.data, packet.offset, packet.length))
        if (json.text("app") != "muzik-pc") null
        else FoundPc(packet.address, json.int("port")?.takeIf { it in 1..65_535 } ?: return null, json.text("name")?.filter { it >= ' ' }?.take(40) ?: return null, json.text("id")?.take(64) ?: return null)
    } catch (_: JsonException) {
        null
    }

    /** Bilgisayarda: sorulunca cevap verir. Kesilene ([DatagramSocket.close]) dek çalışır. */
    fun answer(socket: DatagramSocket, name: () -> String, id: String, port: Int) {
        val buffer = ByteArray(64)
        while (!socket.isClosed) {
            val packet = DatagramPacket(buffer, buffer.size)
            try {
                socket.receive(packet)
                if (!packet.data.copyOf(packet.length).contentEquals(ASK)) continue
                val reply = """{"app":"muzik-pc","name":${Json.quote(name())},"id":${Json.quote(id)},"port":$port}""".encodeToByteArray()
                socket.send(DatagramPacket(reply, reply.size, packet.socketAddress))
            } catch (_: IOException) {
                if (socket.isClosed) return
            }
        }
    }

    fun listen(port: Int = PORT): DatagramSocket = DatagramSocket(null).apply {
        reuseAddress = true
        bind(InetSocketAddress(port))
    }
}
