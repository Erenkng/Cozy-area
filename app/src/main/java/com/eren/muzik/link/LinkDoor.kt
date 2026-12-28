package com.eren.muzik.link

import com.eren.muzik.net.Json
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * Telefonun ev ağındaki kapısı. Bilgisayar "neredesin" diye sorar, telefon yalnız kapı numarasını ve rastgele bir kimlik
 * söyler; ad ve fotoğraf şifreli hatta gider. Bağlantıyı bilgisayar açar ki Windows güvenlik duvarına takılmasın.
 * İnternetten gelen hiç kabul edilmez.
 */
class LinkDoor(private val id: String, private val port: Int = PORT) {
    /** İptal edilene dek açık kalır. [open] her bağlantı için bir kez çağrılır. */
    suspend fun run(open: suspend (Socket) -> Unit): Unit = coroutineScope {
        val server = ServerSocket(0, 8)
        val finder = try {
            DatagramSocket(null).apply {
                reuseAddress = true
                bind(InetSocketAddress(this@LinkDoor.port))
            }
        } catch (e: IOException) {
            server.close()
            throw e
        }
        try {
            launch(Dispatchers.IO) { answer(finder, server.localPort) }
            launch(Dispatchers.IO) {
                while (true) {
                    val socket = try {
                        server.accept()
                    } catch (_: IOException) {
                        return@launch
                    }
                    if (socket.inetAddress.isHome()) launch { socket.use { open(it) } } else socket.close()
                }
            }
            awaitCancellation()
        } finally {
            server.close()
            finder.close()
        }
    }

    private fun answer(socket: DatagramSocket, door: Int) {
        val buffer = ByteArray(64)
        val reply = """{"app":"muzik","id":${Json.quote(id)},"port":$door}""".encodeToByteArray()
        while (!socket.isClosed) {
            val packet = DatagramPacket(buffer, buffer.size)
            try {
                socket.receive(packet)
                if (packet.address.isHome() && packet.data.copyOf(packet.length).contentEquals(ASK)) socket.send(DatagramPacket(reply, reply.size, packet.socketAddress))
            } catch (_: IOException) {
                if (socket.isClosed) return
            }
        }
    }

    companion object {
        const val PORT = 47_831
        val ASK = "MUZIK-NEREDE/3".encodeToByteArray()

        internal fun InetAddress.isHome() = isSiteLocalAddress || isLinkLocalAddress || isLoopbackAddress || address.size == 16 && (address[0].toInt() and 0xFE) == 0xFC
    }
}
