package com.eren.muzik.pc.audio

import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.LineUnavailableException
import javax.sound.sampled.SourceDataLine

/** Hoparlöre giden yol. Yalnız ses motorunun iş parçacığından kullanılır. Testte sahtesi var. */
interface SoundOut {
    /** Kullanılacak ses aygıtı yoksa false. */
    fun open(): Boolean

    /** [frames] kare yazar; yer yoksa bekler. Yarıda duraklatılırsa yazabildiğini döndürür. */
    fun write(sound: FloatArray, frames: Int): Int

    /** Açıldığından beri duyulan kare. */
    val heard: Long
    fun pause()
    fun resume()

    /** Bekleyen sesi atar; sayaç sıfırdan başlar. */
    fun flush()
    fun close()
}

/** Windows'un varsayılan ses aygıtı. Olabiliyorsa 24 bit, yoksa 16 bit. */
class SpeakerOut : SoundOut {
    private var line: SourceDataLine? = null
    private var width = 2
    private var bytes = ByteArray(0)
    private var base = 0L

    override fun open(): Boolean {
        close()
        for (bits in listOf(24, 16)) {
            val format = AudioFormat(BufferedPcm.RATE.toFloat(), bits, 2, true, false)
            try {
                val found = AudioSystem.getSourceDataLine(format)
                found.open(format, BufferedPcm.RATE / 1_000 * BUFFER_MS * 2 * bits / 8)
                found.start()
                line = found
                width = bits / 8
                base = 0
                return true
            } catch (_: LineUnavailableException) {
            } catch (_: IllegalArgumentException) {
                // Bu biçimi bilen aygıt yok.
            }
        }
        return false
    }

    override fun write(sound: FloatArray, frames: Int): Int {
        val line = line ?: return frames
        val samples = frames * 2
        if (bytes.size < samples * width) bytes = ByteArray(samples * width)
        val top = if (width == 3) 8_388_607.0 else 32_767.0
        for (i in 0 until samples) {
            // 16 bitte basamaklar duyulmasın diye bir basamaktan küçük gürültü.
            val dither = if (width == 2) Math.random() - Math.random() else 0.0
            val value = Math.round(sound[i].toDouble().coerceIn(-1.0, 1.0) * top + dither).coerceIn((-top - 1).toLong(), top.toLong()).toInt()
            for (b in 0 until width) bytes[i * width + b] = (value shr (8 * b)).toByte()
        }
        return line.write(bytes, 0, samples * width) / width / 2
    }

    override val heard: Long get() = (line?.longFramePosition ?: 0) - base

    override fun pause() {
        line?.stop()
    }

    override fun resume() {
        line?.start()
    }

    override fun flush() {
        val line = line ?: return
        line.stop()
        line.flush()
        base = line.longFramePosition
        line.start()
    }

    override fun close() {
        line?.close()
        line = null
    }

    private companion object {
        const val BUFFER_MS = 160
    }
}
