package com.eren.muzik.player

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/**
 * Oda taklidinin sesli örneği: kısa bir ezgi döner durur, [tuning] değiştikçe ses gerçek [RoomFlow] ile o yere taşınır.
 * Müzik dosyası gerekmez, ses burada üretilir.
 */
class RoomDemo {
    private val track = AudioTrack.Builder()
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
        .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
        // Parmağa çabuk yetişsin diye küçük tampon.
        .setTransferMode(AudioTrack.MODE_STREAM).setBufferSizeInBytes(maxOf(AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT), RATE / 12 * 4)).build()

    @Volatile var tuning = RoomTuning()
    @Volatile private var on = false
    private var writer: Thread? = null

    /** Ses çıkışı açılamadıysa false. */
    fun start(): Boolean {
        if (track.state != AudioTrack.STATE_INITIALIZED) return false
        on = true
        track.play()
        writer = thread(name = "oda örneği") {
            val sound = RoomDemoSound()
            val part = ShortArray(BLOCK * 2)
            while (on) {
                sound.next(part, tuning)
                if (track.write(part, 0, part.size) <= 0) break
            }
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

    companion object {
        const val RATE = 48_000
        private const val BLOCK = RATE / 100
    }
}

/** Örneğin sesi, parça parça; Android'siz. */
class RoomDemoSound(private val flow: RoomFlow = RoomFlow(RoomDemo.RATE, 2)) {
    private val frame = DoubleArray(2)
    private var at = 0L

    /** İki kanallı [out] doldurulur; ezgi kaldığı yerden sürer. */
    fun next(out: ShortArray, tuning: RoomTuning) {
        val plain = flow.idle(tuning)
        for (i in 0 until out.size / 2) {
            val t = (at++ % LENGTH) / RoomDemo.RATE.toDouble()
            frame[0] = tune(t, side = -1) * 32_768
            frame[1] = tune(t, side = 1) * 32_768
            if (!plain) flow.pass(frame)
            for (c in 0..1) out[2 * i + c] = frame[c].toInt().coerceIn(-32_768, 32_767).toShort()
        }
    }

    companion object {
        /** Bir tur: 1,8 saniye ezgi, gerisi sessizlik ki yankı duyulsun. */
        const val LENGTH = RoomDemo.RATE * 3L

        private val NOTES = listOf(0.0 to 0, 0.22 to 7, 0.44 to 12, 0.66 to 15, 0.88 to 19, 1.32 to 12)
        private val CLAPS = listOf(0.44, 1.32)

        /** Çekilen tel gibi beş ses, iki alkış; sonrası sessizlik ki yankı duyulsun. */
        internal fun tune(t: Double, side: Int): Double {
            var sum = 0.0
            NOTES.forEachIndexed { i, (at, step) ->
                val age = t - at
                if (age in 0.0..1.2) {
                    val hz = 220 * 2.0.pow(step / 12.0)
                    val body = sin(2 * PI * hz * age) + 0.45 * exp(-age * 9) * sin(4 * PI * hz * age) + 0.22 * exp(-age * 16) * sin(6 * PI * hz * age)
                    val place = if (i % 2 == 0) 1 - 0.25 * side else 1 + 0.25 * side
                    sum += 0.17 * place * body * exp(-age * 5.5) * (age / 0.004).coerceAtMost(1.0)
                }
            }
            for (at in CLAPS) {
                val age = t - at
                if (age in 0.0..0.25) {
                    // Aynı kare hep aynı gürültü: üretim rastgele değildir.
                    val noise = sin((t * RoomDemo.RATE).toInt() * 127.1 + 11.7).let { (it * 43_758.5453).let { v -> v - kotlin.math.floor(v) } } * 2 - 1
                    sum += 0.30 * noise * exp(-age * 38)
                }
            }
            return sum
        }
    }
}
