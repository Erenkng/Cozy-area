package com.eren.muzik.friends

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.ParcelUuid
import android.os.SystemClock
import com.eren.muzik.share.Peer
import com.eren.muzik.share.ShareMeeting
import com.eren.muzik.share.ShareStep
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.security.SecureRandom
import java.util.UUID

/** Yakındaki arkadaşlar ve onları çağırma. Yalnız uygulama ekrandayken yayar ve dinler. */
class NearFriends(private val context: Context, private val book: FriendBook, private val meeting: ShareMeeting, private val scope: CoroutineScope, private val wallMs: () -> Long) {
    private val bluetooth = context.getSystemService(BluetoothManager::class.java)?.adapter
    private val sense = NearSense()

    private val _near = MutableStateFlow<Near?>(null)
    val near: StateFlow<Near?> = _near

    private val _caller = MutableStateFlow<Heard?>(null)

    /** Bu telefonu birlikte dinlemeye çağıran arkadaş. */
    val caller: StateFlow<Heard?> = _caller
    private var calledAt = 0L

    /** Kapatılan çağrı yeniden gösterilmez. */
    private var ignored: String? = null

    private val calling = MutableStateFlow<Pair<Friend, Byte>?>(null)

    /** Birlikte dinle sayfası açıkken daha sık bakılır. */
    val searching = MutableStateFlow(false)

    val supported: Boolean get() = bluetooth?.bluetoothLeScanner != null || context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)
    val on: Boolean get() = bluetooth?.isEnabled == true
    val allowed: Boolean get() = PERMISSIONS.all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    /** Ekran önde olduğu sürece çalışır. */
    suspend fun run() = kotlinx.coroutines.coroutineScope {
        launch {
            // Bağlanınca çağrı biter.
            meeting.state.map { it == null || it.linked || it.step is ShareStep.Failed }.distinctUntilChanged().collect { if (it) calling.value = null }
        }
        try {
            while (isActive) {
                if (!allowed || !on || book.friends.value.isEmpty()) {
                    _near.value = null
                    delay(2_000)
                    continue
                }
                listenAndTell()
            }
        } finally {
            _near.value = null
            _caller.value = null
            sense.clear()
        }
    }

    private suspend fun listenAndTell() = kotlinx.coroutines.coroutineScope {
        val told = launch { combine(calling, epochs(), ::Pair).collectLatest { (call, _) -> tell(call) } }
        val heard = launch { searching.collectLatest { listen(it) } }
        while (allowed && on && book.friends.value.isNotEmpty()) {
            delay(400)
            val now = SystemClock.elapsedRealtime()
            _near.value = sense.nearest(now)
            if (now - calledAt > CALL_LOST_MS) _caller.value = null
        }
        told.cancel()
        heard.cancel()
    }

    /** Yayılan sayı on beş dakikada bir değişir. */
    private fun epochs() = kotlinx.coroutines.flow.flow {
        while (true) {
            emit(NearCode.epoch(wallMs()))
            delay(20_000)
        }
    }.distinctUntilChanged()

    @SuppressLint("MissingPermission") // run() bakıyor.
    private suspend fun tell(call: Pair<Friend, Byte>?) {
        val speaker = bluetooth?.bluetoothLeAdvertiser ?: return
        val mine = book.profile.first { it != null }!!
        val bytes = if (call == null) NearCode.hello(mine, wallMs()) else NearCode.call(mine, call.first, wallMs(), call.second)
        val settings = AdvertiseSettings.Builder().setAdvertiseMode(if (call == null) AdvertiseSettings.ADVERTISE_MODE_BALANCED else AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
            .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM).setConnectable(false).build()
        val data = AdvertiseData.Builder().setIncludeDeviceName(false).setIncludeTxPowerLevel(false).addServiceData(SERVICE, bytes).build()
        val callback = object : AdvertiseCallback() {}
        try {
            speaker.startAdvertising(settings, data, callback)
            awaitCancellation()
        } catch (_: SecurityException) {
            // İzin tam bu sırada geri alındı.
        } finally {
            quietly { speaker.stopAdvertising(callback) }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun listen(often: Boolean) {
        val ear = bluetooth?.bluetoothLeScanner ?: return
        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val bytes = result.scanRecord?.getServiceData(SERVICE) ?: return
                val rssi = result.rssi
                scope.launch { heard(bytes, rssi) }
            }
        }
        val settings = ScanSettings.Builder().setScanMode(if (often) ScanSettings.SCAN_MODE_LOW_LATENCY else ScanSettings.SCAN_MODE_BALANCED).build()
        try {
            ear.startScan(listOf(ScanFilter.Builder().setServiceData(SERVICE, ByteArray(0), ByteArray(0)).build()), settings, callback)
            awaitCancellation()
        } catch (_: SecurityException) {
            // İzin tam bu sırada geri alındı.
        } finally {
            quietly { ear.stopScan(callback) }
        }
    }

    private fun heard(bytes: ByteArray, rssi: Int) {
        val heard = NearCode.read(bytes, book.friends.value, wallMs()) ?: return
        val now = SystemClock.elapsedRealtime()
        sense.heard(heard.friend, rssi, now)
        val call = heard.call ?: return
        if (call.secret == ignored || meeting.state.value != null) return
        calledAt = now
        _caller.value = heard
    }

    /** Arkadaşı çağırır: ağ kurulur, o katılana dek beklenir. */
    fun call(friend: Friend) {
        val turn = SecureRandom().nextInt(256).toByte()
        if (!meeting.meetFriend(NearCode.invite(friend.pair, wallMs(), turn), host = true, Peer(friend.name, friend.color))) return
        calling.value = friend to turn
    }

    fun join() {
        val heard = _caller.value ?: return
        _caller.value = null
        heard.call?.let { meeting.meetFriend(it, host = false, Peer(heard.friend.name, heard.friend.color)) }
    }

    fun ignore() {
        ignored = _caller.value?.call?.secret
        _caller.value = null
    }

    private inline fun quietly(action: () -> Unit) {
        try {
            action()
        } catch (_: SecurityException) {
            // İzin geri alındı; sistem zaten durdurdu.
        } catch (_: IllegalStateException) {
            // Bluetooth kapandı.
        }
    }

    companion object {
        val PERMISSIONS = arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_ADVERTISE)
        private val SERVICE = ParcelUuid(UUID.fromString("6d757a69-6b2d-4b61-9d1e-6172b6461f01"))
        private const val CALL_LOST_MS = 6_000L
    }
}
