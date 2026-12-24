package com.eren.muzik.share

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.net.wifi.WifiManager
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pInfo
import android.net.wifi.p2p.WifiP2pManager
import android.net.wifi.p2p.WifiP2pManager.Channel
import android.os.Looper
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import kotlin.coroutines.resume

/**
 * İki telefonun kendi arasında kurduğu ağ (Wi-Fi Direct); modem ve internet gerekmez. Ağın adı ve parolası NFC ile
 * verildiğinden kullanıcıya eşleştirme sorulmaz. Bağlantı bitince ağ silinir.
 */
class WifiDirectLink(private val context: Context) : ShareLink {
    private val manager: WifiP2pManager? = context.getSystemService(WifiP2pManager::class.java)

    override suspend fun open(invite: Invite, host: Boolean): Wire {
        if (PERMISSIONS.any { context.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }) throw ShareException(ShareProblem.PERMISSION)
        if (!context.getSystemService(WifiManager::class.java).isWifiEnabled) throw ShareException(ShareProblem.WIFI_OFF)
        val manager = manager ?: throw ShareException(ShareProblem.NO_LINK)
        val channel = manager.initialize(context, Looper.getMainLooper(), null) ?: throw ShareException(ShareProblem.NO_LINK)
        var done = false
        try {
            val socket = withTimeout(LONGEST_MS) {
                // Önceki buluşmadan kalan ağ varsa kalksın.
                manager.act { removeGroup(channel, it) }
                val config = WifiP2pConfig.Builder().setNetworkName(invite.network).setPassphrase(invite.pass).enablePersistentMode(false).build()
                if (host) host(manager, channel, config) else join(manager, channel, config)
            }
            socket.tcpNoDelay = true
            done = true
            return object : Wire {
                override val input = socket.getInputStream()
                override val output = socket.getOutputStream()

                override fun close() {
                    socket.close()
                    manager.removeGroup(channel, null)
                    channel.close()
                }
            }
        } catch (_: TimeoutCancellationException) {
            throw ShareException(ShareProblem.NO_LINK)
        } finally {
            if (!done) {
                manager.cancelConnect(channel, null)
                manager.removeGroup(channel, null)
                channel.close()
            }
        }
    }

    @SuppressLint("MissingPermission") // open() bakıyor.
    private suspend fun host(manager: WifiP2pManager, channel: Channel, config: WifiP2pConfig): Socket {
        while (!manager.act { createGroup(channel, config, it) }) delay(700)
        val address = groupAddress(manager, channel) { }
        return runInterruptible(Dispatchers.IO) {
            // Yalnız kurulan ağdan dinlenir, evdeki ağdan değil.
            ServerSocket().use { server ->
                server.reuseAddress = true
                server.bind(InetSocketAddress(address, PORT), 1)
                server.soTimeout = 1_000
                var socket: Socket? = null
                while (socket == null) {
                    if (Thread.interrupted()) throw InterruptedException()
                    socket = try {
                        server.accept()
                    } catch (_: SocketTimeoutException) {
                        null
                    }
                }
                socket
            }
        }
    }

    @SuppressLint("MissingPermission") // open() bakıyor.
    private suspend fun join(manager: WifiP2pManager, channel: Channel, config: WifiP2pConfig): Socket {
        // Karşıdaki ağı kurana dek bulunamaz; birkaç saniyede bir yeniden denenir.
        val address = groupAddress(manager, channel) { manager.act { connect(channel, config, it) } }
        while (true) {
            val socket = Socket()
            try {
                runInterruptible(Dispatchers.IO) { socket.connect(InetSocketAddress(address, PORT), 3_000) }
                return socket
            } catch (_: IOException) {
                socket.close()
                delay(300)
            }
        }
    }

    private suspend fun groupAddress(manager: WifiP2pManager, channel: Channel, retry: suspend () -> Unit): InetAddress {
        var tick = 0
        while (true) {
            if (tick++ % RETRY_TICKS == 0) retry()
            val info = suspendCancellableCoroutine<WifiP2pInfo?> { next -> manager.requestConnectionInfo(channel) { next.resume(it) } }
            if (info?.groupFormed == true) info.groupOwnerAddress?.let { return it }
            delay(250)
        }
    }

    /** Android'in "başladı" cevabı; olmadıysa false. */
    private suspend fun WifiP2pManager.act(run: WifiP2pManager.(WifiP2pManager.ActionListener) -> Unit): Boolean = suspendCancellableCoroutine { next ->
        run(Answer(next))
    }

    private class Answer(private val next: CancellableContinuation<Boolean>) : WifiP2pManager.ActionListener {
        override fun onSuccess() = next.resume(true)
        override fun onFailure(reason: Int) = next.resume(false)
    }

    companion object {
        /** Tek soru olarak sorulur: "yakındaki cihazlar". İkincisi Android 17'de yerel ağdaki soketler için. */
        val PERMISSIONS = arrayOf(Manifest.permission.NEARBY_WIFI_DEVICES, Manifest.permission.ACCESS_LOCAL_NETWORK)
        private const val PORT = 47_301
        private const val LONGEST_MS = 60_000L
        private const val RETRY_TICKS = 32
    }
}
