package com.eren.muzik.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.roundToInt

/** Eşitleyicinin oynatıcıdaki yeri. [tuning] çalarken değişebilir; geçiş 50 milisaniyeye yayılır, çıtlamaz. */
@OptIn(UnstableApi::class)
class EqualizerProcessor : BaseAudioProcessor() {
    @Volatile var tuning = SoundTuning()

    private var flow: EqualizerFlow? = null

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat =
        if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT) inputAudioFormat else AudioProcessor.AudioFormat.NOT_SET

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size == 0) return
        val out = replaceOutputBuffer(size)
        val channels = inputAudioFormat.channelCount
        val flow = flow ?: EqualizerFlow(inputAudioFormat.sampleRate, channels).also { flow = it }
        if (flow.idle(tuning)) {
            out.put(inputBuffer)
            out.flip()
            return
        }
        while (inputBuffer.remaining() >= 2 * channels) {
            for (channel in 0 until channels) out.putShort(flow.one(channel, inputBuffer.short.toDouble()).roundToInt().coerceIn(-32_768, 32_767).toShort())
            flow.endFrame()
        }
        inputBuffer.position(inputBuffer.limit())
        out.flip()
    }

    /** Sarma ya da yeni biçim: süzgeçler yeni örnekleme hızına göre baştan kurulur. */
    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        flow = null
    }

    override fun onReset() {
        flow = null
    }
}
