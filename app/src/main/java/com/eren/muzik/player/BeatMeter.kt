package com.eren.muzik.player

import java.util.concurrent.atomic.AtomicInteger
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import com.eren.muzik.core.Clock
import java.nio.ByteBuffer
import java.nio.ByteOrder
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
        beats.clear()
        lastBeatUs = Long.MIN_VALUE / 2
        low = 0f
        lower = 0f
        before = 0f
    }

    fun heard(positionUs: Long, nowMs: Long) {
        heardUs = positionUs
        heardAt = nowMs
    }

    /** Şu anda duyulan vuruşun gücü: vurunca yükselir, çeyrek saniyede söner. */
    @Synchronized
    fun pulse(nowMs: Long): Float {
        val at = heardUs + (nowMs - heardAt).coerceIn(0, 500) * 1_000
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

/** Sesi [meter]'a da gösteren çıkış. Çözülmemiş biçimde (passthrough) ölçülmez. */
@OptIn(UnstableApi::class)
class BeatSink(sink: AudioSink, private val meter: BeatMeter, private val clock: Clock) : ForwardingAudioSink(sink) {
    private var format: Format? = null
    private var seenUs = Long.MIN_VALUE
    private var samples = FloatArray(0)

    override fun configure(config: AudioSink.AudioSinkConfig) {
        format = config.format
        super.configure(config)
    }

    override fun handleBuffer(buffer: ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean {
        // Aynı tampon, tamamı yazılana dek yeniden verilir; bir kez ölçülür.
        if (meter.active && presentationTimeUs != seenUs) {
            seenUs = presentationTimeUs
            measure(buffer, presentationTimeUs)
        }
        return super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
    }

    override fun getCurrentPositionUs(sourceEnded: Boolean): Long = super.getCurrentPositionUs(sourceEnded).also {
        if (it != AudioSink.CURRENT_POSITION_NOT_SET) meter.heard(it, clock.elapsedMs())
    }

    override fun flush() {
        seenUs = Long.MIN_VALUE
        meter.reset()
        super.flush()
    }

    private fun measure(buffer: ByteBuffer, atUs: Long) {
        val format = format ?: return
        val channels = format.channelCount.takeIf { it > 0 } ?: return
        val rate = format.sampleRate.takeIf { it > 0 } ?: return
        val bytes = when (format.pcmEncoding) {
            C.ENCODING_PCM_16BIT -> 2
            C.ENCODING_PCM_24BIT -> 3
            C.ENCODING_PCM_32BIT, C.ENCODING_PCM_FLOAT -> 4
            else -> return
        }
        val view = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val start = view.position()
        val frames = view.remaining() / (bytes * channels)
        if (samples.size < frames) samples = FloatArray(frames)
        for (i in 0 until frames) {
            var sum = 0f
            // İlk iki kanal yeter.
            val used = minOf(channels, 2)
            for (channel in 0 until used) {
                val at = start + (i * channels + channel) * bytes
                sum += when (format.pcmEncoding) {
                    C.ENCODING_PCM_16BIT -> view.getShort(at) / 32_768f
                    C.ENCODING_PCM_24BIT -> ((view.get(at + 2).toInt() shl 16) or (view.get(at + 1).toInt() and 0xFF shl 8) or (view.get(at).toInt() and 0xFF)) / 8_388_608f
                    C.ENCODING_PCM_32BIT -> view.getInt(at) / 2_147_483_648f
                    else -> view.getFloat(at)
                }
            }
            samples[i] = sum / used
        }
        meter.feed(samples, frames, rate, atUs)
    }
}
