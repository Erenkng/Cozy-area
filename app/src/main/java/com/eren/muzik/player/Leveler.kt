package com.eren.muzik.player

import androidx.media3.common.MimeTypes
import androidx.media3.common.util.Util
import androidx.media3.exoplayer.audio.DefaultAudioSink
import com.eren.muzik.mix.Pcm
import android.content.Context
import android.os.Handler
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Format
import androidx.media3.common.Timeline
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import androidx.media3.exoplayer.audio.MediaCodecAudioRenderer
import androidx.media3.exoplayer.mediacodec.MediaCodecAdapter
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.MediaSource
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

/** Baştan sona çalınan şarkının ölçümü; [mediaId] sıradaki öğe. */
data class HeardLoudness(val mediaId: String, val sound: Loudness, val seconds: Double)

/**
 * Eşit ses. Kazanç yeni şarkının ilk örneğinde değişir: ses hoparlöre gitmeden yarım saniye önce işlendiği için
 * ekrandaki şarkı değişimini beklemek geç kalırdı. Çalan şarkının kazancı sonradan öğrenilirse yavaşça geçilir.
 * Geçerken [heard] ölçer de; çevrimiçi şarkıların dosyası olmadığı için tek ölçüm yolu budur.
 */
@OptIn(UnstableApi::class)
class LevelProcessor(private val heard: (HeardLoudness) -> Unit = {}) : BaseAudioProcessor() {
    /** Sıradaki öğelerin kazancı, desibel. */
    @Volatile var gains: Map<String, Double> = emptyMap()

    /** Yalnız bunlar ölçülür. */
    @Volatile var measured: Set<String> = emptySet()

    private var song: String? = null
    private var gain = 0.0
    private var jump = true
    private var meter: LoudnessMeter? = null

    /** Şarkının ilk örneği daha gelmedi. */
    private var fresh = false

    /** Bundan sonraki örnekler bu şarkınındır; oynatma iş parçacığında çağrılır. */
    fun begin(mediaId: String?) {
        if (mediaId == song) return
        finish()
        song = mediaId
        jump = true
        fresh = true
    }

    private fun finish() {
        val done = meter ?: return
        meter = null
        song?.let { heard(HeardLoudness(it, done.result(), done.seconds)) }
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat =
        if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT) inputAudioFormat else AudioProcessor.AudioFormat.NOT_SET

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size == 0) return
        val channels = inputAudioFormat.channelCount
        val start = inputBuffer.position()
        if (fresh) {
            fresh = false
            if (song in measured) meter = LoudnessMeter(inputAudioFormat.sampleRate, channels)
        }
        meter?.add(size / 2 / channels) { inputBuffer.getShort(start + it * 2) / 32_768.0 }
        val out = replaceOutputBuffer(size)
        val target = song?.let(gains::get) ?: 0.0
        if (jump) gain = target
        jump = false
        if (gain == 0.0 && target == 0.0) {
            out.put(inputBuffer)
            out.flip()
            return
        }
        val step = SLIDE_DB / inputAudioFormat.sampleRate
        var factor = 10.0.pow(gain / 20)
        while (inputBuffer.remaining() >= 2 * channels) {
            if (gain != target) {
                gain = if (abs(target - gain) <= step) target else gain + if (target > gain) step else -step
                factor = 10.0.pow(gain / 20)
            }
            for (channel in 0 until channels) out.putShort((inputBuffer.short * factor).roundToInt().coerceIn(-32_768, 32_767).toShort())
        }
        inputBuffer.position(inputBuffer.limit())
        out.flip()
    }

    override fun onQueueEndOfStream() = finish()

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        // Sarıldı: baştan sona ölçülmüş sayılmaz. İlk örnekten önceki boşaltmanın zararı yok.
        meter = null
    }

    override fun onReset() {
        meter = null
        jump = true
    }

    private companion object {
        /** Saniyede en çok bu kadar değişir; fark edilmez. */
        const val SLIDE_DB = 4.0
    }
}

/** Akışların başladığı yer ile şarkıların eşleşmesi; yalnız oynatma iş parçacığında. */
class SongBounds(private val level: LevelProcessor, private val mix: MixProcessor) {
    private val expected = LinkedHashMap<Long, Pair<String?, Long>>()
    private var offsetUs = 0L

    /** [lengthUs] şarkının süresi; bilinmiyorsa 0. */
    fun expect(offsetUs: Long, mediaId: String?, lengthUs: Long = 0) {
        expected.remove(offsetUs)
        expected[offsetUs] = mediaId to lengthUs * Pcm.RATE / 1_000_000
        while (expected.size > 8) expected.remove(expected.keys.first())
    }

    /** Çözülmeden atlanan toplam süre. Çıkış, zamanın kesintisiz aktığını sanmalı; yoksa sesi boşaltıp baştan kurar. */
    private var leaptUs = 0L
    private var leaping = false
    private var seenUs = C.TIME_UNSET
    private var nextUs = C.TIME_UNSET

    /** Okunan şarkıda çözülmeden geçilecek yer, µs; yoksa null. */
    fun leap(mediaId: String?): Long? = mix.leap(mediaId)
    fun leapt() { leaping = true }

    /** [timeUs] anında başlayan tamponun çıkışa söylenecek zamanı. Aynı tampon birkaç kez gelebilir. */
    fun smooth(timeUs: Long, durationUs: Long): Long {
        if (timeUs != seenUs) {
            if (leaping && nextUs != C.TIME_UNSET && timeUs - nextUs > LEAP_US) {
                leaptUs += timeUs - nextUs
                mix.leapt = leaptUs * Pcm.RATE / 1_000_000
            }
            seenUs = timeUs
            nextUs = timeUs + durationUs
        }
        return timeUs - leaptUs
    }

    fun reach(offsetUs: Long) {
        if (!mix.hurrying) leaping = false
        this.offsetUs = offsetUs
        val (song, end) = expected[offsetUs] ?: (null to 0L)
        level.begin(song)
        mix.begin(song, end)
    }

    /** Bu tamponun ilk karesi şarkının neresi? */
    fun arrive(timeUs: Long) = mix.arrive((timeUs - offsetUs) * Pcm.RATE / 1_000_000)

    fun seek() {
        leaptUs = 0
        leaping = false
        seenUs = C.TIME_UNSET
        nextUs = C.TIME_UNSET
        mix.seek()
    }

    val hurrying: Boolean get() = mix.hurrying

    private companion object {
        /** Bundan küçük boşluk atlama değil, dosyanın kendi yuvarlamasıdır. */
        const val LEAP_US = 100_000L
    }
}

/** Karışımda atlanan yer konuma eklenir; yoksa ekrandaki süre ve sözler geri kalırdı. */
@OptIn(UnstableApi::class)
class MixChain(private val mix: MixProcessor, vararg processors: AudioProcessor) : DefaultAudioSink.DefaultAudioProcessorChain(*processors) {
    override fun applyPlaybackParameters(playbackParameters: PlaybackParameters): PlaybackParameters = super.applyPlaybackParameters(playbackParameters).also { mix.speed = it.speed }

    /** Oynatıcı süreyi yalnız duyulan ses son akıştaysa sorar; sormadan atılanı sorarsa duyulan hâlâ önceki akıştadır. */
    private var last = false

    override fun getMediaDuration(playoutDurationUs: Long): Long {
        last = true
        return super.getMediaDuration(playoutDurationUs)
    }

    override fun getSkippedOutputFrameCount(): Long {
        val frames = if (last) mix.dropped else mix.droppedBefore
        last = false
        return super.getSkippedOutputFrameCount() + frames
    }
}

/** Çözülen sesin hangi şarkıya ait olduğunu [bounds]'a bildirir. */
@OptIn(UnstableApi::class)
class SongRenderer(
    context: Context,
    codecs: MediaCodecAdapter.Factory,
    selector: MediaCodecSelector,
    fallback: Boolean,
    handler: Handler,
    listener: AudioRendererEventListener,
    sink: AudioSink,
    private val bounds: SongBounds,
) : MediaCodecAudioRenderer(context, codecs, selector, fallback, handler, listener, sink) {
    /** Şu an okunan şarkı; duyulandan ileridedir. */
    private var reading: String? = null

    override fun onStreamChanged(formats: Array<Format>, startPositionUs: Long, offsetUs: Long, mediaPeriodId: MediaSource.MediaPeriodId) {
        val line = timeline
        val index = line.getIndexOfPeriod(mediaPeriodId.periodUid)
        val song = if (index == C.INDEX_UNSET) null else line.getWindow(line.getPeriod(index, Timeline.Period()).windowIndex, Timeline.Window()).mediaItem.mediaId
        reading = song
        val length = if (index == C.INDEX_UNSET) C.TIME_UNSET else line.getPeriod(index, Timeline.Period()).durationUs
        bounds.expect(offsetUs, song, if (length == C.TIME_UNSET) 0 else length)
        super.onStreamChanged(formats, startPositionUs, offsetUs, mediaPeriodId)
    }

    /** Karışımın yarısında atılacak ses çözülmeden geçilir; yüklenmediyse yüklendikçe. */
    override fun render(positionUs: Long, elapsedRealtimeUs: Long) {
        bounds.leap(reading)?.let { if (skipSource(streamOffsetUs + it) > 0) bounds.leapt() }
        super.render(positionUs, elapsedRealtimeUs)
    }

    /** Çıkış doluyken oynatıcı yarım saniyeyi aşan aralarla uyanır; karışımda atılacak ses varken sık uyanmalı. */
    override fun getDurationToProgressUs(positionUs: Long, elapsedRealtimeUs: Long, isOnBufferAvailableListenerRegistered: Boolean): Long =
        if (bounds.hurrying) HURRY_US else super.getDurationToProgressUs(positionUs, elapsedRealtimeUs, isOnBufferAvailableListenerRegistered)

    private companion object {
        const val HURRY_US = 10_000L
    }
}

/** Yeni şarkının ilk örneği gelmeden hemen önce haber alır. */
@OptIn(UnstableApi::class)
class SongSink(sink: AudioSink, private val bounds: SongBounds) : ForwardingAudioSink(sink) {
    override fun setOutputStreamOffsetUs(outputStreamOffsetUs: Long) {
        bounds.reach(outputStreamOffsetUs)
        super.setOutputStreamOffsetUs(outputStreamOffsetUs)
    }

    private var format: Format? = null

    override fun configure(config: AudioSink.AudioSinkConfig) {
        format = config.format
        super.configure(config)
    }

    private fun lengthUs(buffer: ByteBuffer): Long {
        val format = format ?: return 0
        val frame = Util.getByteDepth(format.pcmEncoding) * format.channelCount
        return if (frame <= 0 || format.sampleRate <= 0) 0 else buffer.remaining() / frame * 1_000_000L / format.sampleRate
    }

    override fun handleBuffer(buffer: ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean {
        bounds.arrive(presentationTimeUs)
        val pcm = format?.sampleMimeType == MimeTypes.AUDIO_RAW
        return super.handleBuffer(buffer, if (pcm) bounds.smooth(presentationTimeUs, lengthUs(buffer)) else presentationTimeUs, encodedAccessUnitCount)
    }

    override fun flush() {
        bounds.seek()
        super.flush()
    }
}
