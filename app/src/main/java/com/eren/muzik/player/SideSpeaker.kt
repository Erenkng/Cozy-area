package com.eren.muzik.player

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Process
import kotlin.concurrent.thread

/**
 * Oynatıcının yanındaki ikinci ses yolu: geçişin denenmesi ve elle çevrilen plak. [fill] parçayı doldurur, false derse biter.
 * [quick] dokunuşla ses arasındaki gecikmeyi en aza indirir. Ses odağı alınır; asıl müzik ya da başka uygulama başlarsa susar.
 */
class SideSpeaker(context: Context, private val quick: Boolean, private val onEnd: () -> Unit, private val fill: (ShortArray) -> Boolean) {
    private val manager = context.getSystemService(AudioManager::class.java)
    private val music = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(music)
        .setOnAudioFocusChangeListener { if (it == AudioManager.AUDIOFOCUS_LOSS || it == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) finish() }.build()
    @Volatile private var on = false
    private var track: AudioTrack? = null
    private var writer: Thread? = null

    /** Şu ana dek duyulan kare. */
    val heard: Long get() = track?.playbackHeadPosition?.toLong() ?: 0

    fun start(): Boolean {
        val format = AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build()
        val least = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT)
        val made = try {
            AudioTrack.Builder().setAudioAttributes(music).setAudioFormat(format).setTransferMode(AudioTrack.MODE_STREAM)
                .setPerformanceMode(if (quick) AudioTrack.PERFORMANCE_MODE_LOW_LATENCY else AudioTrack.PERFORMANCE_MODE_NONE)
                .setBufferSizeInBytes(maxOf(least, if (quick) 0 else RATE)).build()
        } catch (_: UnsupportedOperationException) {
            return false
        }
        if (made.state != AudioTrack.STATE_INITIALIZED || manager.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            made.release()
            return false
        }
        track = made
        on = true
        made.play()
        writer = thread(name = "yan ses") {
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
            val part = ShortArray(2 * PART)
            while (on && fill(part)) if (made.write(part, 0, part.size) < 0) break
            // Arabellektekiler duyulsun; durdurulduysa beklenmez.
            if (on) {
                made.stop()
                val end = System.nanoTime() + 2_000_000_000
                var last = -1
                while (on && System.nanoTime() < end && made.playbackHeadPosition != last) {
                    last = made.playbackHeadPosition
                    Thread.sleep(60)
                }
                if (on) onEnd()
            }
        }
        return true
    }

    /** Odak gitti: bir daha çalmaz, sahibi haber alır. */
    private fun finish() {
        if (!on) return
        stop()
        onEnd()
    }

    fun stop() {
        val made = track ?: return
        track = null
        on = false
        made.pause()
        made.flush()
        writer?.takeIf { it !== Thread.currentThread() }?.join(500)
        made.release()
        manager.abandonAudioFocusRequest(focus)
    }

    companion object {
        const val RATE = 48_000

        /** Bir seferde yazılan kare: beş milisaniye. */
        private const val PART = 240
    }
}
