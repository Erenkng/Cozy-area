package com.eren.muzik.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.roundToInt

/** Ses efektinin oynatıcıdaki yeri; zincirin sonundadır. [tuning] çalarken değişebilir. Kapalıyken örnekler aynen geçer. */
@OptIn(UnstableApi::class)
class SceneProcessor : BaseAudioProcessor() {
    @Volatile var tuning = SceneTuning()

    private var flow: SceneFlow? = null
    private var frame = DoubleArray(2)

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat =
        if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT && inputAudioFormat.channelCount in 1..2) inputAudioFormat else AudioProcessor.AudioFormat.NOT_SET

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size == 0) return
        val out = replaceOutputBuffer(size)
        val channels = inputAudioFormat.channelCount
        val flow = flow ?: SceneFlow(inputAudioFormat.sampleRate, channels).also { flow = it }
        if (flow.idle(tuning)) {
            out.put(inputBuffer)
            out.flip()
            return
        }
        while (inputBuffer.remaining() >= 2 * channels) {
            for (channel in 0 until channels) frame[channel] = inputBuffer.short.toDouble()
            flow.pass(frame)
            for (channel in 0 until channels) out.putShort(frame[channel].roundToInt().coerceIn(-32_768, 32_767).toShort())
        }
        inputBuffer.position(inputBuffer.limit())
        out.flip()
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        flow = null
    }

    override fun onReset() {
        flow = null
    }
}
