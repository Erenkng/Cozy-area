package com.eren.muzik.ui.player

import android.os.Looper
import android.os.Handler
import android.os.Build
import android.media.RouteDiscoveryPreference
import android.media.MediaRoute2Info
import android.media.AudioDeviceCallback
import android.annotation.SuppressLint
import android.Manifest
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaRouter2
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay

enum class OutputKind { PHONE, HEADPHONES, WIRED, SPEAKER, OTHER }

/** Sesin çıktığı yer. [battery] 0-100; okunamıyorsa null. */
data class Output(val name: String?, val kind: OutputKind, val bluetooth: Boolean, val battery: Int? = null)

/** Kulaklık takılınca, çıkınca ve [refresh] değişince (izin verilince) kendiliğinden yenilenir. */
@Composable
fun rememberOutput(refresh: Any?): Output {
    val context = LocalContext.current
    val router = remember { MediaRouter2.getInstance(context) }
    var output by remember { mutableStateOf(readOutput(context, router, null)) }
    var ticks by remember { mutableIntStateOf(0) }
    DisposableEffect(router) {
        val callback = object : MediaRouter2.ControllerCallback() {
            override fun onControllerUpdated(controller: MediaRouter2.RoutingController) {
                ticks++
            }
        }
        val main = ContextCompat.getMainExecutor(context)
        router.registerControllerCallback(main, callback)
        // Yönlendirici, dinlediği yollar yoksa sistemden haber almaz: boş da olsa bir dinleyici gerekir.
        val routes = object : MediaRouter2.RouteCallback() {
            override fun onRoutesUpdated(routes: List<MediaRoute2Info>) { ticks++ }
        }
        router.registerRouteCallback(main, routes, RouteDiscoveryPreference.Builder(emptyList(), false).build())
        // Asıl haber: takılan ve çıkan ses aygıtı. Oynatıcı açıkken de ad hemen değişir.
        val audio = context.getSystemService(AudioManager::class.java)
        val devices = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) { ticks++ }
            override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) { ticks++ }
        }
        audio.registerAudioDeviceCallback(devices, Handler(Looper.getMainLooper()))
        onDispose {
            audio.unregisterAudioDeviceCallback(devices)
            router.unregisterRouteCallback(routes)
            router.unregisterControllerCallback(callback)
        }
    }
    // Sistem şarj değişimini kulaklık bildirdikçe yayınlar. Bluetooth ayrı bir süreç olduğu için alıcı dışa açık olmalı;
    // yayın korumalıdır, başka uygulama gönderemez.
    var heard by remember { mutableStateOf<Pair<String, Int>?>(null) }
    DisposableEffect(refresh) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                val device = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                val level = intent.getIntExtra(BATTERY_LEVEL, -1)
                if (device != null) heard = (device.address to level).takeIf { level in 0..100 }
                ticks++
            }
        }
        ContextCompat.registerReceiver(context, receiver, IntentFilter(BATTERY_CHANGED), ContextCompat.RECEIVER_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }
    LaunchedEffect(ticks, refresh) {
        output = readOutput(context, router, heard)
        // Aygıt eklendiği haber verildiğinde ses daha ona geçmemiş olabilir.
        for (wait in listOf(250L, 700L, 1_500L)) {
            delay(wait)
            output = readOutput(context, router, heard)
        }
        // Yeni bağlanan kulaklık şarjını birkaç saniye sonra bildirir.
        repeat(3) {
            if (!output.bluetooth || output.battery != null) return@LaunchedEffect
            delay(2_500)
            output = readOutput(context, router, heard)
        }
    }
    return output
}

fun canReadBattery(context: Context): Boolean =
    context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

/** Android'in kendi "ses çıkışı" penceresi. */
fun openOutputSwitcher(context: Context) {
    MediaRouter2.getInstance(context).showSystemOutputSwitcher()
}

private fun readOutput(context: Context, router: MediaRouter2, heard: Pair<String, Int>?): Output {
    val music = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build()
    val device = context.getSystemService(AudioManager::class.java).getAudioDevicesForAttributes(music).firstOrNull()
    val type = device?.type
    val bluetooth = type in BLUETOOTH
    // Aygıtın kendi adı yönlendiricininkinden önce gelir; telefonun hoparlöründe bu ad telefonun modelidir, kullanılmaz.
    val own = device?.takeIf { type !in PHONE }?.productName?.toString()?.trim()?.takeIf { it.isNotEmpty() && it != Build.MODEL }
    val name = own ?: router.systemController.selectedRoutes.firstOrNull()?.name?.toString()
    val kind = when {
        type == null || type in PHONE -> OutputKind.PHONE
        type in WIRED -> OutputKind.WIRED
        type == AudioDeviceInfo.TYPE_BLE_SPEAKER -> OutputKind.SPEAKER
        bluetooth -> OutputKind.HEADPHONES
        else -> OutputKind.OTHER
    }
    return Output(name, kind, bluetooth, if (bluetooth) battery(context, device, name, heard) else null)
}

/**
 * Kulaklığın şarjı. Android bunu uygulamalara açık bir yolla vermiyor: `getBatteryLevel` SDK'da yok. İzin varken çoğu
 * telefonda yine de çağrılabiliyor. Çağrılamazsa sistemin son yayını ([heard]: adres, yüzde) kullanılır; o da yoksa null.
 */
private fun battery(context: Context, output: AudioDeviceInfo?, name: String?, heard: Pair<String, Int>?): Int? {
    if (!canReadBattery(context)) return null
    return try {
        val devices = context.getSystemService(BluetoothManager::class.java).adapter?.bondedDevices.orEmpty()
        val device = devices.find { it.address.equals(output?.address, ignoreCase = true) } ?: devices.find { it.name == name || it.alias == name }
        device?.let { level(it) ?: heard?.takeIf { (address, _) -> address == it.address }?.second }
    } catch (_: SecurityException) {
        null
    }
}

private fun level(device: BluetoothDevice): Int? = try {
    (BluetoothDevice::class.java.getMethod("getBatteryLevel").invoke(device) as? Int)?.takeIf { it in 0..100 }
} catch (_: ReflectiveOperationException) {
    null
}

private val PHONE = setOf(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE)
private val WIRED = setOf(AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_USB_HEADSET)
// Android 17'nin türü; 16'da hiç gelmeyen bir sayıdır.
@SuppressLint("InlinedApi")
private val BLUETOOTH = setOf(
    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_SCO, AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER,
    AudioDeviceInfo.TYPE_HEARING_AID, AudioDeviceInfo.TYPE_BLE_HEARING_AID,
)

private const val BATTERY_CHANGED = "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED"
private const val BATTERY_LEVEL = "android.bluetooth.device.extra.BATTERY_LEVEL"
