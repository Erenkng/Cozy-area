package com.eren.muzik.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import com.eren.muzik.core.Clock
import java.nio.ByteBuffer
import java.nio.ByteOrder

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
