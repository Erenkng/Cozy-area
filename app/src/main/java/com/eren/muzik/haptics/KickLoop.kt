package com.eren.muzik.haptics

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTimestamp
import android.media.AudioTrack
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Ayar sırasında dönen davul: her [BEAT_MS]'de bir bas vuruş. Müzikle aynı yoldan, akış halinde çalar ki sesin duyulduğu an
 * da müzikteki gibi çıkışın saatinden okunsun: burada bulunan ayar müzikte de geçerlidir.
 */
class KickLoop {
    private val track = AudioTrack.Builder()
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
        .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
        .setTransferMode(AudioTrack.MODE_STREAM).setBufferSizeInBytes(RATE).build()
    private val stamp = AudioTimestamp()
    @Volatile private var on = false
    private var writer: Thread? = null

    /** Ses çıkışı açılamadıysa false; o zaman yalnız titreşim denenir. */
    fun play(): Boolean {
        if (track.state != AudioTrack.STATE_INITIALIZED) return false
        on = true
        track.play()
        writer = thread(name = "davul") {
            val sound = sound()
            // Kapanırken yarıda kalan yazma eksi sayı döner; o zaman çıkılır.
            while (on && track.write(sound, 0, sound.size) > 0) Unit
        }
        return true
    }

    fun release() {
        if (on) {
            on = false
            track.pause()
            track.flush()
            writer?.join(500)
        }
        track.release()
    }

    /** Bir sonraki vuruşa kaç milisaniye var; çıkış daha başlamadıysa null. */
    fun untilKick(nowNs: Long): Double? {
        if (!on || !track.getTimestamp(stamp) || stamp.framePosition <= 0) return null
        val frames = stamp.framePosition + (nowNs - stamp.nanoTime) * RATE / 1e9
        return BEAT_MS - (frames * 1_000 / RATE).mod(BEAT_MS)
    }

    companion object {
        const val RATE = 48_000
        const val BEAT_MS = 700.0
        private const val LENGTH = (RATE * 0.7).toInt()

        /** Bir vuruş, iki kanal. */
        internal fun sound(): ShortArray = ShortArray(2 * LENGTH) { i ->
            val t = i / 2 / RATE.toDouble()
            // Perdesi hızla inen kısa bir davul; ucunda tokmağın tıkı.
            val body = sin(2 * PI * (52 * t + 3.2 * (1 - exp(-t * 34)))) * exp(-t * 9)
            val click = sin(2 * PI * 1_900 * t) * exp(-t * 420)
            ((0.86 * body + 0.18 * click) * 30_000).toInt().coerceIn(-32_768, 32_767).toShort()
        }
    }
}
