package com.eren.muzik.player

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** Kulak testinin tek kulağa çalan saf sesi. Açılıp kapanması yumuşaktır, tık yapmaz. */
class TestTone {
    private val track = AudioTrack.Builder()
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
        // Çok kısık sesler 16 bitte bozulur.
        .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_FLOAT).setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
        .setTransferMode(AudioTrack.MODE_STREAM).setBufferSizeInBytes(RATE / 8 * 8).build()

    @Volatile private var on = false
    @Volatile private var hz = 1_000.0
    @Volatile private var volume = 0.0
    @Volatile private var right = false
    private var writer: Thread? = null

    /** Ses çıkışı açılamadıysa false. */
    fun start(): Boolean {
        if (track.state != AudioTrack.STATE_INITIALIZED) return false
        on = true
        track.play()
        writer = thread(name = "kulak testi") {
            val part = FloatArray(2 * RATE / 100)
            var angle = 0.0
            var now = 0.0
            var pitch = hz
            var side = right
            while (on) {
                // Perde ve kulak yalnız sessizken değişir.
                if (abs(now) < 1e-7) {
                    pitch = hz
                    side = right
                }
                val wanted = if (pitch == hz && side == right) volume else 0.0
                for (i in 0 until part.size / 2) {
                    now += (wanted - now) * SMOOTH
                    if (wanted == 0.0 && now < 1e-7) now = 0.0
                    angle += 2 * PI * pitch / RATE
                    if (angle > 2 * PI) angle -= 2 * PI
                    val x = (sin(angle) * now).toFloat()
                    part[2 * i] = if (side) 0f else x
                    part[2 * i + 1] = if (side) x else 0f
                }
                if (track.write(part, 0, part.size, AudioTrack.WRITE_BLOCKING) <= 0) break
            }
        }
        return true
    }

    fun play(hz: Float, db: Double, right: Boolean) {
        this.hz = hz.toDouble()
        this.right = right
        volume = amplitude(db)
    }

    fun hush() { volume = 0.0 }

    fun release() {
        if (on) {
            on = false
            track.pause()
            track.flush()
            writer?.join(500)
        }
        track.release()
    }

    private companion object {
        const val RATE = 48_000

        /** Yaklaşık 25 milisaniyede açılır; daha hızlısı tık diye duyulur. */
        const val SMOOTH = 0.0018
    }
}
