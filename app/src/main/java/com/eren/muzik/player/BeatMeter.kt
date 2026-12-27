package com.eren.muzik.player

import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Çalan sesin davul ve bas vuruşları. Ses, hoparlöre gitmeden önce burada okunur; değiştirilmez. Okunan ses henüz
 * duyulmadığı için her vuruş kendi zamanıyla saklanır, [pulse] o anda duyulanı verir. Yalnız [active] iken çalışır.
 */
class BeatMeter {
    val active: Boolean get() = users.get() > 0
    private val users = AtomicInteger()

    /** Aynı anda iki ekran ölçebilir; biri kapanınca ötekininki sürer. */
    fun use() { users.incrementAndGet() }
    fun release() { users.decrementAndGet() }

    /** Vuruş: ses zamanı (µs) ve gücü (0-1). */
    private class Beat(val atUs: Long, val strength: Float)

    private val beats = ArrayDeque<Beat>()
    private var low = 0f
    private var lower = 0f
    private var energy = 0.0
    private var counted = 0
    private var before = 0f
    private var average = 0f
    private var loudest = 0.02f
    private var lastBeatUs = Long.MIN_VALUE / 2
    @Volatile private var heardUs = 0L
    @Volatile private var heardAt = 0L

    /** Mono örnekler, -1..1; [atUs] ilkinin zamanı. */
    @Synchronized
    fun feed(samples: FloatArray, count: Int, sampleRate: Int, atUs: Long) {
        // 140 Hz altı: bas davul ve bas gitar.
        val keep = 1f - exp(-2.0 * PI * 140 / sampleRate).toFloat()
        val hop = sampleRate / 100
        for (i in 0 until count) {
            low += keep * (samples[i] - low)
            lower += keep * (low - lower)
            energy += (lower * lower).toDouble()
            if (++counted < hop) continue
            hear(sqrt(energy / counted).toFloat(), atUs + i * 1_000_000L / sampleRate)
            energy = 0.0
            counted = 0
        }
    }

    private fun hear(level: Float, atUs: Long) {
        loudest = max(level, loudest * 0.9995f).coerceAtLeast(0.02f)
        val rise = level - before
        val strength = ((level - average * 1.25f) / loudest).coerceIn(0f, 1f)
        // Ani yükseliş ve son bir saniyenin ortalamasının belirgin üstü; iki vuruş arası en az 0,2 saniye.
        if (rise > 0.06f * loudest && strength > 0.12f && atUs - lastBeatUs > 200_000) {
            beats.addLast(Beat(atUs, strength))
            if (beats.size > 64) beats.removeFirst()
            lastBeatUs = atUs
        }
        average += 0.012f * (level - average)
        before = level
    }

    /** Sarınca ya da şarkı değişince zaman geriye gidebilir. */
    @Synchronized
    fun reset() {
        turn++
        beats.clear()
        lastBeatUs = Long.MIN_VALUE / 2
        low = 0f
        lower = 0f
        before = 0f
    }

    /** Her sarışta ya da şarkı değişiminde artar. */
    @Volatile var turn = 0
        private set

    /** [us] anından sonraki ilk vuruş: zamanı (µs) ve gücü. Daha duyulmamış olabilir. */
    @Synchronized
    fun after(us: Long): Pair<Long, Float>? = beats.firstOrNull { it.atUs > us }?.let { it.atUs to it.strength }

    /** Şu anda kulağa gelen sesin zamanı. */
    fun audibleUs(nowMs: Long): Long = heardUs + (nowMs - heardAt).coerceIn(0, 500) * 1_000

    fun heard(positionUs: Long, nowMs: Long) {
        heardUs = positionUs
        heardAt = nowMs
    }

    /** Şu anda duyulan vuruşun gücü: vurunca yükselir, çeyrek saniyede söner. */
    @Synchronized
    fun pulse(nowMs: Long): Float {
        val at = audibleUs(nowMs)
        return beats.maxOfOrNull { beat ->
            val age = (at - beat.atUs) / 1_000f
            when {
                age < 0f || age > 1_200f -> 0f
                age < 40f -> beat.strength * age / 40f
                else -> beat.strength * exp(-(age - 40f) / 240f)
            }
        } ?: 0f
    }
}
