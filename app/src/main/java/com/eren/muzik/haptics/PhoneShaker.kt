package com.eren.muzik.haptics

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.VibratorManager
import kotlinx.coroutines.delay
import kotlin.math.sqrt

/** Telefonun titreşim motoru. "Müzik" titreşimi sayılır: telefonun dokunma titreşimi kapalı olsa da çalışır. */
class PhoneShaker(context: Context) : Shaker {
    private val motor = context.getSystemService(VibratorManager::class.java).defaultVibrator
    private val music = VibrationAttributes.createForUsage(VibrationAttributes.USAGE_MEDIA)

    /** Gücü ayarlanamayan motor basın şiddetini anlatamaz. */
    override val works: Boolean get() = motor.hasVibrator()
    val graded: Boolean get() = motor.hasAmplitudeControl()

    override fun shake(pulse: BassPulse) = motor.vibrate(
        if (graded) VibrationEffect.createWaveform(pulse.timings, pulse.amplitudes, -1) else VibrationEffect.createOneShot(pulse.lengthMs, VibrationEffect.DEFAULT_AMPLITUDE), music,
    )

    fun once(amplitude: Int, ms: Int) = motor.vibrate(VibrationEffect.createOneShot(ms.toLong(), if (graded) amplitude.coerceIn(1, 255) else VibrationEffect.DEFAULT_AMPLITUDE), music)
}

/** Motoru ivme ölçerle dinler: sırayla vurur, titremenin ne zaman başladığını ve hangi güçte seçildiğini ölçer. Seçilemezse null. */
suspend fun measureMotor(context: Context, shaker: PhoneShaker, onStep: (Float) -> Unit): MotorReading? {
    val sensors = context.getSystemService(SensorManager::class.java)
    val sensor = sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return null
    val jolts = ArrayList<Jolt>()
    val taps = ArrayList<Tap>()
    val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            val (x, y, z) = event.values
            synchronized(jolts) { jolts += Jolt(event.timestamp, sqrt(x * x + y * y + z * z)) }
        }

        override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
    }
    // Okumalar ekranın işini beklemesin.
    val thread = HandlerThread("motor").apply { start() }
    // İzin istemeyen en sık aralık saniyede 200 okumadır.
    if (!sensors.registerListener(listener, sensor, 5_000, 0, Handler(thread.looper))) return null.also { thread.quitSafely() }
    try {
        delay(700)
        val plan = MotorProbe.STEPS.flatMap { step -> List(MotorProbe.ROUNDS) { step } }
        plan.forEachIndexed { i, amplitude ->
            onStep(i / plan.size.toFloat())
            taps += Tap(SystemClock.elapsedRealtimeNanos(), amplitude, MotorProbe.TAP_MS)
            shaker.once(amplitude, MotorProbe.TAP_MS)
            delay(MotorProbe.GAP_MS)
        }
        onStep(1f)
        delay(200)
    } finally {
        sensors.unregisterListener(listener)
        thread.quitSafely()
    }
    return MotorProbe.read(synchronized(jolts) { jolts.toList() }, taps)
}

/** Müzik şu an nereden çıkıyor? */
@SuppressLint("InlinedApi")
fun outlet(context: Context): Outlet {
    val music = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build()
    return when (context.getSystemService(AudioManager::class.java).getAudioDevicesForAttributes(music).firstOrNull()?.type) {
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_SCO, AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_BLE_SPEAKER, AudioDeviceInfo.TYPE_HEARING_AID,
        AudioDeviceInfo.TYPE_BLE_HEARING_AID,
        -> Outlet.BLUETOOTH
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_LINE_ANALOG -> Outlet.WIRED
        else -> Outlet.PHONE
    }
}
