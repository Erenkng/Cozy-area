package com.eren.muzik.haptics

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTimestamp
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/** Ayar sırasında dönen davul: her [BEAT_MS]'de bir bas vuruş. Sesin duyulduğu an, müzik çalarkenki gibi, çıkışın saatinden okunur. */
class KickLoop {
    private val track = AudioTrack.Builder()
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
        .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
        .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(2 * LENGTH).build().apply {
            val sound = sound()
            write(sound, 0, sound.size)
            setLoopPoints(0, LENGTH, -1)
        }
    private val stamp = AudioTimestamp()

    fun play() = track.play()

    fun release() {
        track.pause()
        track.release()
    }

    /** Bir sonraki vuruşa kaç milisaniye var; çıkış daha başlamadıysa null. */
    fun untilKick(nowNs: Long): Double? {
        if (!track.getTimestamp(stamp) || stamp.nanoTime == 0L) return null
        val frames = stamp.framePosition + (nowNs - stamp.nanoTime) * RATE / 1e9
        return BEAT_MS - frames * 1_000 / RATE % BEAT_MS
    }

    companion object {
        const val RATE = 48_000
        const val BEAT_MS = 700.0
        private const val LENGTH = (RATE * 0.7).toInt()

        internal fun sound(): ShortArray = ShortArray(LENGTH) { i ->
            val t = i / RATE.toDouble()
            // Perdesi hızla inen kısa bir davul; ucunda tokmağın tıkı.
            val body = sin(2 * PI * (52 * t + 3.2 * (1 - exp(-t * 34)))) * exp(-t * 9)
            val click = sin(2 * PI * 1_900 * t) * exp(-t * 420)
            ((0.86 * body + 0.18 * click) * 30_000).toInt().coerceIn(-32_768, 32_767).toShort()
        }
    }
}
