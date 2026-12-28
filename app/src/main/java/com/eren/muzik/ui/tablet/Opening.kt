package com.eren.muzik.ui.tablet

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalContext
import com.eren.muzik.ui.motion.Motion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.exp

/**
 * Menteşenin açısından açılışın payı, 0-1; Android'siz. Pay eli izler: el durunca o da durur, biraz bekleyince yerine
 * oturur. Açıyı kabaca (0, 90, 180) söyleyen telefonlarda [coarse] olur ve süreyi saat belirler.
 */
internal class HingePace(private val from: Float) {
    private var angle = from
    private var movedAt = Long.MIN_VALUE

    /** Durduğu yer; kapanış buradan ölçülür. */
    private var rest = from
    private var closing = false
    var coarse = false
        private set
    val known: Boolean get() = movedAt != Long.MIN_VALUE

    fun turn(value: Float, atMs: Long) {
        val step = abs(value - angle)
        if (step < 0.5f) return
        if (step > JUMP) coarse = true
        // Dururken az oynamak kapanma sayılmaz.
        if (value > angle) closing = false else if (rest - value > SLACK) closing = true
        angle = value
        movedAt = atMs
    }

    /** O andaki hedef. */
    fun target(atMs: Long): Float {
        if (coarse || !known) return 1f
        if (atMs - movedAt > REST_MS) {
            rest = angle
            closing = false
            return 1f
        }
        return if (closing) ((angle - SHUT) / (rest - SLACK - SHUT).coerceAtLeast(1f)).coerceIn(0f, 1f)
        else if (rest > from) 1f
        else ((angle - from) / (FLAT - from).coerceAtLeast(1f)).coerceIn(0f, 1f)
    }

    companion object {
        /** Bu açıda telefon düz sayılır; son dereceler elde hissedilmez. */
        private const val FLAT = 168f

        /** Sistem bu açının altında dış ekrana geçer. */
        private const val SHUT = 45f
        private const val SLACK = 14f
        private const val JUMP = 40f
        const val REST_MS = 300L
    }
}

/** Hedefi hiç geçmeden izleyen yay. */
internal class Follow(var at: Float) {
    private var speed = 0f

    fun step(target: Float, seconds: Float): Float {
        val gap = at - target
        val push = (speed + STIFF * gap) * seconds
        val fade = exp(-STIFF * seconds)
        speed = (speed - STIFF * push) * fade
        at = (target + (gap + push) * fade).coerceIn(0f, 1f)
        return at
    }

    private companion object {
        const val STIFF = 16f
    }
}

/**
 * Katlanabilirin açılışı: bütün düzenler [amount]'un işlevidir, geri de oynar, her yerde de durur. [full] telefonda tam
 * oynatıcı açıktı; değilse mini oynatıcılı sayfa. Yalnız çizerken okunur.
 */
@Stable
internal class Opening(val moves: Boolean, val full: Boolean) {
    private val state = mutableFloatStateOf(if (moves) 0f else 1f)
    val amount: () -> Float = { state.floatValue }
    val running: Boolean by derivedStateOf { state.floatValue < 1f }

    suspend fun play(angles: HingeAngles?) = coroutineScope {
        var pace: HingePace? = null
        val listener = angles?.let { source -> launch { source.collect { angle, at -> (pace ?: HingePace(angle).also { pace = it }).turn(angle, at) } } }
        try {
            if (moves) {
                val start = withFrameNanos { it }
                var last = start
                val follow = Follow(0f)
                var clock = false
                while (state.floatValue < 1f) {
                    val now = withFrameNanos { it }
                    val ms = (now - start) / 1_000_000
                    val hand = pace?.takeIf { it.known && !it.coarse }
                    // Menteşe konuşmuyorsa ya da kaba konuşuyorsa saat işler.
                    if (hand == null && (ms > LISTEN_MS || angles == null)) clock = true
                    if (clock) state.floatValue = maxOf(state.floatValue, EASE.transform((ms.toFloat() / OPEN_MS).coerceAtMost(1f)))
                    else if (hand != null) follow.step(hand.target(now / 1_000_000), (now - last) / 1e9f).let { state.floatValue = if (it > 0.998f) 1f else it }
                    last = now
                }
            }
            // Açıkken yalnız el kapatmaya başlayınca kare istenir.
            if (angles != null) followClosing { pace }
        } finally {
            listener?.cancel()
        }
    }

    private suspend fun followClosing(pace: () -> HingePace?) {
        val follow = Follow(1f)
        while (true) {
            kotlinx.coroutines.delay(IDLE_MS)
            val hand = pace()?.takeIf { it.known && !it.coarse } ?: continue
            var last = System.nanoTime()
            while (hand.target(System.nanoTime() / 1_000_000) < 1f || state.floatValue < 1f) withFrameNanos { now ->
                follow.step(hand.target(now / 1_000_000), ((now - last) / 1e9f).coerceIn(0f, 0.05f)).let { state.floatValue = if (it > 0.998f) 1f else it }
                last = now
            }
        }
    }

    private companion object {
        const val OPEN_MS = 520f
        const val LISTEN_MS = 90L
        const val IDLE_MS = 50L
        val EASE = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    }
}

/** Menteşe algılayıcısı; açı derece, zaman karenin saatiyle aynı, ms. */
internal class HingeAngles(private val manager: SensorManager, private val sensor: Sensor) {
    suspend fun collect(onAngle: (Float, Long) -> Unit) {
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) = onAngle(event.values[0], System.nanoTime() / 1_000_000)
            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
        }
        manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        try {
            kotlinx.coroutines.awaitCancellation()
        } catch (e: CancellationException) {
            throw e
        } finally {
            manager.unregisterListener(listener)
        }
    }

    companion object {
        fun of(context: Context): HingeAngles? {
            val manager = context.getSystemService(SensorManager::class.java) ?: return null
            return manager.getDefaultSensor(Sensor.TYPE_HINGE_ANGLE)?.let { HingeAngles(manager, it) }
        }
    }
}

/** Telefondan açık düzene geçince baştan başlar. [full] telefonda tam oynatıcı açık mı; değişim anında okunur. */
@Composable
internal fun rememberOpening(shape: TabletShape?, full: () -> Boolean): Opening {
    val context = LocalContext.current
    val before = remember { arrayOf<Any?>(false, null) }
    val opening = remember(shape) {
        val was = before[0] == true
        Snapshot.withoutReadObservation { Opening(was && before[1] == null && shape == TabletShape.BOOK && Motion.enabled, full()) }
    }
    SideEffect { before[0] = true; before[1] = shape }
    LaunchedEffect(opening) {
        val folds = shape == TabletShape.BOOK && Motion.enabled
        if (folds) opening.play(HingeAngles.of(context))
    }
    return opening
}
