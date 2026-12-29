package com.eren.muzik.player

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Adımların zamanından dakikadaki adım. Android'siz. */
class Cadence {
    private val steps = ArrayDeque<Long>()

    /** [atMs] adımın atıldığı an. Koşulmuyorsa ya da daha belli değilse null. */
    fun step(atMs: Long): Int? {
        // Algılayıcı bekleyen adımları toplu verebilir; sırası bozuk olan atılır.
        if (steps.lastOrNull()?.let { atMs <= it } == true) return pace(atMs)
        steps += atMs
        return pace(atMs)
    }

    fun pace(nowMs: Long): Int? {
        while (steps.isNotEmpty() && nowMs - steps.first() > WINDOW_MS) steps.removeFirst()
        if (steps.size < LEAST || nowMs - steps.last() > STOPPED_MS) return null
        // Ortanca aralık: tek bir kaçan adım hızı bozmasın.
        val gaps = steps.zipWithNext { a, b -> b - a }.sorted()
        return (60_000.0 / gaps[gaps.size / 2]).roundToInt().takeIf { it in 90..220 }
    }

    private companion object {
        const val WINDOW_MS = 12_000L
        const val STOPPED_MS = 3_000L
        const val LEAST = 10
    }
}

/** Telefonun adım algılayıcısı; yalnız koşu setinde ve izin varsa dinlenir, adımlar saklanmaz. */
class StepMeter(private val context: Context, private val scope: CoroutineScope) {
    private val _pace = MutableStateFlow<Int?>(null)

    /** Dakikadaki adım; ölçülemiyorsa null. */
    val pace: StateFlow<Int?> = _pace
    private val manager = context.getSystemService(SensorManager::class.java)
    private val sensor: Sensor? = manager?.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)
    val works get() = sensor != null
    val allowed get() = context.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED

    /** İptal edilene dek ölçer. */
    suspend fun run() {
        if (sensor == null || !allowed) return
        val cadence = Cadence()
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) { cadence.step(event.timestamp / 1_000_000)?.let { _pace.value = it } }
            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
        }
        manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL, 0)
        val watch = scope.launch {
            while (true) {
                delay(2_000)
                _pace.value = cadence.pace(SystemClock.elapsedRealtime())
            }
        }
        try {
            awaitCancellation()
        } finally {
            watch.cancel()
            manager.unregisterListener(listener)
            _pace.value = null
        }
    }
}
