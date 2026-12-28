package com.eren.muzik.player

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.eren.muzik.core.Clock
import com.eren.muzik.settings.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

/** Sesin çıktığı aygıtı izler ve ayarları ona göre değiştirir ([DeviceBook]). Oynatıcı ya da ses sayfası açılınca başlar. */
class DeviceSounds(private val context: Context, private val settings: SettingsStore, private val clock: Clock, private val scope: CoroutineScope) {
    private val _device = MutableStateFlow<SoundDevice?>(null)

    /** null: daha bakılmadı. */
    val device: StateFlow<SoundDevice?> = _device
    private var started = false

    /** Ana iş parçacığından. Bir kez başlar, uygulama açık kaldıkça sürer. */
    fun start() {
        if (started) return
        started = true
        scope.launch(Dispatchers.Main) {
            val audio = context.getSystemService(AudioManager::class.java)
            callbackFlow {
                val callback = object : AudioDeviceCallback() {
                    override fun onAudioDevicesAdded(devices: Array<out AudioDeviceInfo>) { trySend(Unit) }
                    override fun onAudioDevicesRemoved(devices: Array<out AudioDeviceInfo>) { trySend(Unit) }
                }
                trySend(Unit)
                audio.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))
                awaitClose { audio.unregisterAudioDeviceCallback(callback) }
            }.collectLatest {
                // Haber geldiğinde ses yeni aygıta daha geçmemiş olabilir.
                for (wait in listOf(0L, 300L, 900L)) {
                    delay(wait)
                    _device.value = read(audio)
                }
            }
        }
        scope.launch(Dispatchers.Default) {
            moves(_device, settings.deviceSounds).collect { settings.moveDevice(it, clock.wallMs()) }
        }
    }

    internal companion object {
        /** Ayarların her yazılışı haber verir: yalnız aygıt ya da anahtar değişince taşınır, yoksa kendi yazdığını duyup durmadan yazardı. */
        fun moves(device: Flow<SoundDevice?>, on: Flow<Boolean>): Flow<SoundDevice> = combine(device, on) { one, wanted -> one.takeIf { wanted } }.distinctUntilChanged().filterNotNull()
    }

    @SuppressLint("InlinedApi", "SwitchIntDef")
    private fun read(audio: AudioManager): SoundDevice {
        val music = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build()
        val found = audio.getAudioDevicesForAttributes(music).firstOrNull()
        val kind = when (found?.type) {
            null, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE, AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> SoundDevice.Kind.PHONE
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_SCO, AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER, AudioDeviceInfo.TYPE_HEARING_AID,
            AudioDeviceInfo.TYPE_BLE_HEARING_AID,
            -> SoundDevice.Kind.BLUETOOTH
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_LINE_ANALOG -> SoundDevice.Kind.WIRED
            else -> SoundDevice.Kind.OTHER
        }
        // Telefonun kendi çıkışında ve adsız kablolu kulaklıkta ad telefonun modelidir.
        val name = found?.productName?.toString()?.trim().orEmpty().takeIf { kind != SoundDevice.Kind.PHONE && it != Build.MODEL }.orEmpty()
        return SoundDevice(name, kind)
    }
}
