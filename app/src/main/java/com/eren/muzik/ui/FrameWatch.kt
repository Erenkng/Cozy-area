package com.eren.muzik.ui

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.view.FrameMetrics
import android.view.Window
import com.eren.muzik.settings.EffectsMode
import com.eren.muzik.ui.motion.Effects
import com.eren.muzik.ui.motion.EffectsLevel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Son çizilen karelerin kaçı zamanında yetişti. */
data class FrameReport(val frames: Int = 0, val late: Int = 0) {
    val onTime: Int get() = if (frames == 0) 100 else (100 * (frames - late) / frames)
}

/**
 * Hangi ağırlıkta çizileceğine karar verir. "Otomatik"te kareler gecikmeye başlayınca ya da telefon ısınınca bir basamak
 * hafifler; uzun süre rahat giderse bir kez geri çıkmayı dener. Android'i bilmez, yalnız sayılara bakar.
 */
internal class EffectsJudge {
    var level = EffectsLevel.FULL
        private set
    private var bad = 0
    private var good = 0
    private var tried = 0

    /** Yaklaşık beş saniyelik pencere. [strained]: telefon ısınmış ya da pil tasarrufunda. */
    fun window(frames: Int, late: Int, strained: Boolean): EffectsLevel {
        if (strained) {
            good = 0
            level = EffectsLevel.LIGHT
            return level
        }
        if (frames < LEAST) return level
        val share = late.toFloat() / frames
        if (share > 0.12f) { bad++; good = 0 } else { good = if (share < 0.03f) good + 1 else 0; bad = 0 }
        if (bad >= 2 && level != EffectsLevel.LIGHT) {
            level = EffectsLevel.entries[level.ordinal + 1]
            bad = 0
        }
        // Geri çıkınca yine takılırsa bir daha denenmez; görüntü gidip gelmesin.
        if (good >= 12 && level != EffectsLevel.FULL && tried < 2) {
            level = EffectsLevel.entries[level.ordinal - 1]
            good = 0
            tried++
        }
        return level
    }

    private companion object { const val LEAST = 60 }
}

/** Pencerenin karelerini sayar; [mode] otomatikse [Effects.level]'ı da o belirler. */
class FrameWatch(private val activity: Activity) {
    private val judge = EffectsJudge()
    private val power = activity.getSystemService(Context.POWER_SERVICE) as PowerManager
    private val main = Handler(Looper.getMainLooper())
    private var frames = 0
    private var late = 0
    private val _report = MutableStateFlow(FrameReport())
    val report: StateFlow<FrameReport> = _report

    var mode = EffectsMode.AUTO
        set(value) {
            field = value
            Effects.level = when (value) {
                EffectsMode.AUTO -> judge.window(0, 0, strained())
                EffectsMode.FULL -> EffectsLevel.FULL
                EffectsMode.BALANCED -> EffectsLevel.BALANCED
                EffectsMode.LIGHT -> EffectsLevel.LIGHT
            }
        }

    private val onFrame = Window.OnFrameMetricsAvailableListener { _, metrics, _ ->
        // Pencerenin ilk karesi hep uzundur.
        if (metrics.getMetric(FrameMetrics.FIRST_DRAW_FRAME) == 1L) return@OnFrameMetricsAvailableListener
        frames++
        if (metrics.getMetric(FrameMetrics.TOTAL_DURATION) > metrics.getMetric(FrameMetrics.DEADLINE)) late++
    }
    private val look = object : Runnable {
        override fun run() {
            if (frames >= 30) _report.value = FrameReport(frames, late)
            val level = judge.window(frames, late, strained())
            if (mode == EffectsMode.AUTO) Effects.level = level
            frames = 0
            late = 0
            main.postDelayed(this, WINDOW_MS)
        }
    }

    private fun strained() = power.isPowerSaveMode || power.currentThermalStatus >= PowerManager.THERMAL_STATUS_SEVERE

    fun start() {
        activity.window.addOnFrameMetricsAvailableListener(onFrame, main)
        main.postDelayed(look, WINDOW_MS)
    }

    fun stop() {
        main.removeCallbacks(look)
        activity.window.removeOnFrameMetricsAvailableListener(onFrame)
    }

    private companion object { const val WINDOW_MS = 5_000L }
}
