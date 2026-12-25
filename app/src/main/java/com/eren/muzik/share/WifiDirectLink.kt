package com.eren.muzik.share

import android.os.Build
import kotlinx.coroutines.withTimeoutOrNull
import java.net.BindException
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

    override suspend fun open(invite: Invite, host: Boolean, patient: Boolean): Wire {
        if (PERMISSIONS.any { context.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }) throw ShareException(ShareProblem.PERMISSION)
        if (!context.getSystemService(WifiManager::class.java).isWifiEnabled) throw ShareException(ShareProblem.WIFI_OFF)
        val manager = manager ?: throw ShareException(ShareProblem.NO_LINK)
        val channel = manager.initialize(context, Looper.getMainLooper(), null) ?: throw ShareException(ShareProblem.NO_LINK)
        var done = false
        try {
            val socket = withTimeout(if (patient) PATIENT_MS else LONGEST_MS) {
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
        val address = groupAddress(manager, channel)
        return runInterruptible(Dispatchers.IO) {
            // Yalnız kurulan ağdan dinlenir, evdeki ağdan değil.
            ServerSocket().use { server ->
                server.reuseAddress = true
                // Ağ kuruldu denince adres daha verilmemiş olabilir; birkaç saniye denenir.
                var tries = 0
                while (!server.isBound) try {
                    server.bind(InetSocketAddress(address, PORT), 1)
                } catch (e: BindException) {
                    if (++tries > 40) throw e
                    Thread.sleep(250)
                }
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
        // Karşıdaki ağı kurana dek bulunamaz (izin sorusu ekranda olabilir). Bulamayan deneme Android'de iki dakika açık
        // kalır ve yenisine "meşgul" dedirtir; bu yüzden her denemeden önce eskisi iptal edilir.
        var address: InetAddress? = null
        while (address == null) {
            if (manager.act { connect(channel, config, it) }) address = withTimeoutOrNull(TRY_MS) { groupAddress(manager, channel) }
            if (address == null) {
                manager.act { cancelConnect(channel, it) }
                delay(800)
            }
        }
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

    private suspend fun groupAddress(manager: WifiP2pManager, channel: Channel): InetAddress {
        while (true) {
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
        /** Tek soru olarak sorulur: "yakındaki cihazlar". İkincisi Android 17 ile geldi, yerel ağdaki soketler için; 16'da sorulsa hep reddedilmiş görünür. */
        val PERMISSIONS =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN) arrayOf(Manifest.permission.NEARBY_WIFI_DEVICES, Manifest.permission.ACCESS_LOCAL_NETWORK)
            else arrayOf(Manifest.permission.NEARBY_WIFI_DEVICES)
        private const val PORT = 47_301
        private const val LONGEST_MS = 75_000L

        /** Kodu gösteren, ötekinin yazmasını bekler. */
        private const val PATIENT_MS = 300_000L
        private const val TRY_MS = 12_000L
    }
}
