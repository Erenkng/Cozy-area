package com.eren.muzik.pc.audio

import java.io.IOException
import java.io.InputStream
import kotlin.concurrent.thread

/** Çözülmüş ses: 48 kHz, iki kanal, 32 bit. [from] ilk karenin şarkıdaki yeri. */
interface PcmStream {
    val from: Long

    /** Hazır olanı alır, beklemez. Şimdi yoksa 0, şarkı bittiyse -1. */
    fun read(to: FloatArray, at: Int, frames: Int): Int

    /** Okunmayı bekleyen kare. */
    val ready: Int

    /** Çalınamadıysa nedeni. */
    val problem: Throwable?
    fun close()
}

/**
 * [open]'ın verdiği akışı kendi iş parçacığında önden okur; ses motoru hiç beklemez. Ağır iş (dosya açma, internet)
 * de orada yapılır.
 */
class BufferedPcm(override val from: Long, private val open: () -> InputStream) : PcmStream {
    private val ring = FloatArray(SECONDS * RATE * 2)
    private var taken = 0L
    private var given = 0L
    private var ended = false
    private var closed = false
    private val lock = Object()
    private var source: InputStream? = null

    @Volatile override var problem: Throwable? = null
        private set

    private val reader = thread(name = "ses-okuma", isDaemon = true) { fill() }

    override val ready: Int get() = synchronized(lock) { ((given - taken) / 2).toInt() }

    override fun read(to: FloatArray, at: Int, frames: Int): Int = synchronized(lock) {
        val count = minOf(((given - taken) / 2).toInt(), frames)
        if (count == 0) return if (ended) -1 else 0
        for (i in 0 until count * 2) to[at * 2 + i] = ring[((taken + i) % ring.size).toInt()]
        taken += count * 2
        lock.notifyAll()
        count
    }

    private fun fill() {
        try {
            val input = open()
            synchronized(lock) {
                source = input
                if (closed) input.close()
            }
            val bytes = ByteArray(32 * 1024)
            var kept = 0
            while (true) {
                val count = input.read(bytes, kept, bytes.size - kept)
                if (count < 0) break
                val whole = (kept + count) / 8 * 8
                put(bytes, whole / 4)
                kept = kept + count - whole
                System.arraycopy(bytes, whole, bytes, 0, kept)
            }
            input.close()
        } catch (e: IOException) {
            if (!closed) problem = e
        } catch (_: InterruptedException) {
        } catch (e: RuntimeException) {
            problem = e
        }
        synchronized(lock) { ended = true }
    }

    private fun put(bytes: ByteArray, samples: Int) = synchronized(lock) {
        while (!closed && given - taken + samples > ring.size) lock.wait()
        if (closed) throw InterruptedException()
        for (i in 0 until samples) {
            val at = i * 4
            val bits = (bytes[at].toInt() and 0xFF) or (bytes[at + 1].toInt() and 0xFF shl 8) or (bytes[at + 2].toInt() and 0xFF shl 16) or (bytes[at + 3].toInt() shl 24)
            ring[((given + i) % ring.size).toInt()] = Float.fromBits(bits)
        }
        given += samples
    }

    override fun close() {
        synchronized(lock) {
            closed = true
            lock.notifyAll()
        }
        try {
            source?.close()
        } catch (_: IOException) {
        }
        reader.interrupt()
    }

    companion object {
        const val RATE = 48_000
        private const val SECONDS = 6
    }
}
