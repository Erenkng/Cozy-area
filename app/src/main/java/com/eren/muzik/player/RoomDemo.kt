package com.eren.muzik.player

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/** Oda taklidinin sesli örneği: kısa bir ezgi, sırayla başka başka yerlerde. Müzik dosyası gerekmez, ses burada üretilir. */
class RoomDemo {
    private val track = AudioTrack.Builder()
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
        .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
        .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(FRAMES * 4).build()

    /** Ses çıkışı açılamadıysa false. */
    fun play(sound: ShortArray): Boolean {
        if (track.state == AudioTrack.STATE_UNINITIALIZED) return false
        if (track.playState == AudioTrack.PLAYSTATE_PLAYING) track.stop()
        if (track.write(sound, 0, sound.size) <= 0) return false
        track.reloadStaticData()
        track.play()
        return true
    }

    fun release() = track.release()

    companion object {
        const val RATE = 48_000
        const val LENGTH_MS = 3_600L
        private const val FRAMES = (RATE * LENGTH_MS / 1_000).toInt()

        /** Çalınan yerler, sırasıyla: önce olduğu gibi. */
        val PLACES = listOf(RoomPlace.OFF, RoomPlace.CAR, RoomPlace.BATHROOM, RoomPlace.CLUB, RoomPlace.HALL, RoomPlace.DOME, RoomPlace.STADIUM)

        /** Ezginin odadaki hali, iki kanal. */
        fun render(place: RoomPlace): ShortArray {
            val flow = RoomFlow(RATE, 2)
            val tuning = RoomTuning(place, 0.5f, 0.55f, 100)
            val frame = DoubleArray(2)
            val out = ShortArray(FRAMES * 2)
            for (i in 0 until FRAMES) {
                val t = i / RATE.toDouble()
                frame[0] = tune(t, side = -1) * 32_768
                frame[1] = tune(t, side = 1) * 32_768
                if (!flow.idle(tuning)) flow.pass(frame)
                // Son yarım saniyede kısılır: sonraki yere atlarken kesilmesin.
                val fade = ((LENGTH_MS / 1_000.0 - t) / 0.45).coerceIn(0.0, 1.0)
                for (c in 0..1) out[2 * i + c] = (frame[c] * fade).toInt().coerceIn(-32_768, 32_767).toShort()
            }
            return out
        }

        private val NOTES = listOf(0.0 to 0, 0.22 to 7, 0.44 to 12, 0.66 to 15, 0.88 to 19, 1.32 to 12)
        private val CLAPS = listOf(0.44, 1.32)

        /** Çekilen tel gibi beş ses, iki alkış; sonrası sessizlik ki yankı duyulsun. */
        private fun tune(t: Double, side: Int): Double {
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
                    val noise = sin((t * RATE).toInt() * 127.1 + 11.7).let { (it * 43_758.5453).let { v -> v - kotlin.math.floor(v) } } * 2 - 1
                    sum += 0.30 * noise * exp(-age * 38)
                }
            }
            return sum
        }
    }
}
