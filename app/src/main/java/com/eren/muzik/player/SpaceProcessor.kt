package com.eren.muzik.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.roundToInt

/** Zincirin sonu: önce oda, sonra kulağa göre düzeltme. İkisi de kapalıyken örnekler aynen geçer. */
@OptIn(UnstableApi::class)
class SpaceProcessor : BaseAudioProcessor() {
    @Volatile var room = RoomTuning()

    /** Yalnız kulaklıkta verilir; hoparlörde boştur. */
    @Volatile var hearing = HearingProfile()

    private var space: RoomFlow? = null
    private var ears: HearingFlow? = null
    private var frame = DoubleArray(2)

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat =
        if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT && inputAudioFormat.channelCount in 1..2) inputAudioFormat else AudioProcessor.AudioFormat.NOT_SET

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size == 0) return
        val out = replaceOutputBuffer(size)
        val channels = inputAudioFormat.channelCount
        val space = space ?: RoomFlow(inputAudioFormat.sampleRate, channels).also { space = it }
        val ears = ears ?: HearingFlow(inputAudioFormat.sampleRate, channels).also { ears = it }
        val open = space.idle(room)
        val plain = ears.idle(hearing)
        if (open && plain) {
            out.put(inputBuffer)
            out.flip()
            return
        }
        while (inputBuffer.remaining() >= 2 * channels) {
            for (channel in 0 until channels) frame[channel] = inputBuffer.short.toDouble()
            if (!open) space.pass(frame)
            if (!plain) ears.pass(frame)
            for (channel in 0 until channels) out.putShort(frame[channel].roundToInt().coerceIn(-32_768, 32_767).toShort())
        }
        inputBuffer.position(inputBuffer.limit())
        out.flip()
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        space = null
        ears = null
    }

    override fun onReset() {
        space = null
        ears = null
    }
}
