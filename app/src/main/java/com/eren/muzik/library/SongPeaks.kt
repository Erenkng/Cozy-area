package com.eren.muzik.library

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Şarkının boydan boya dalgası: [COUNT] değer, 0-1. Dosyadan bir kez hesaplanır ve [dir] içinde saklanır. Uydurma
 * dalga yoktur: dosya telefonda değilse ya da okunamıyorsa null.
 */
class SongPeaks(private val sound: SongSound, private val dir: File) {
    private val turn = Mutex()

    suspend fun of(songId: Long, uri: String, durationMs: Long): FloatArray? = withContext(Dispatchers.Default) {
        val file = File(dir, "$songId")
        kept(file) ?: if (durationMs !in 1_000..LONGEST_MS || !sound.ready(uri)) null else turn.withLock {
            // Beklerken hesaplanmış olabilir.
            kept(file) ?: try {
                measure(uri, durationMs / 1_000.0)?.also { peaks ->
                    dir.mkdirs()
                    val part = File(dir, "$songId.yeni")
                    part.writeBytes(ByteArray(COUNT) { (peaks[it] * 255).toInt().toByte() })
                    part.renameTo(file)
                    trim()
                }
            } catch (_: IOException) {
                null
            }
        }
    }

    private fun kept(file: File): FloatArray? = try {
        if (!file.isFile) null else file.readBytes().takeIf { it.size == COUNT }?.let { bytes -> file.setLastModified(System.currentTimeMillis()); FloatArray(COUNT) { (bytes[it].toInt() and 0xFF) / 255f } }
    } catch (_: IOException) {
        null
    }

    private suspend fun measure(uri: String, seconds: Double): FloatArray? {
        val sums = DoubleArray(COUNT)
        val counts = IntArray(COUNT)
        var from = 0.0
        while (from < seconds) {
            coroutineContext.ensureActive()
            val pcm = sound.read(uri, from, minOf(from + PART_S, seconds)) ?: break
            gather(pcm.samples, pcm.frames, pcm.start, (seconds * com.eren.muzik.mix.Pcm.RATE).toLong(), sums, counts)
            from += PART_S
        }
        return if (counts.all { it == 0 }) null else scaled(sums, counts)
    }

    /** Çok şarkı dinlenince eskiler silinir; yeniden hesaplanabilirler. */
    private fun trim() {
        val all = dir.listFiles().orEmpty()
        if (all.size > MOST) all.sortedBy { it.lastModified() }.take(all.size - MOST).forEach { it.delete() }
    }

    companion object {
        const val COUNT = 480
        private const val PART_S = 20.0
        private const val MOST = 3_000
        private const val LONGEST_MS = 30 * 60_000L

        /** İki kanallı örnekleri şarkının boyundaki yerlerine dağıtır. */
        internal fun gather(samples: ShortArray, frames: Int, start: Long, whole: Long, sums: DoubleArray, counts: IntArray) {
            for (n in 0 until frames step 4) {
                val at = ((start + n) * COUNT / whole.coerceAtLeast(1)).toInt()
                if (at !in 0 until COUNT) continue
                val x = (abs(samples[2 * n].toInt()) + abs(samples[2 * n + 1].toInt())) / 65_536.0
                sums[at] += x * x
                counts[at]++
            }
        }

        /** Etkin değerler; en yükseği 1, sessizlik 0. Karekökten geçer ki kısık yerler de görünsün. */
        internal fun scaled(sums: DoubleArray, counts: IntArray): FloatArray {
            val level = DoubleArray(COUNT) { if (counts[it] == 0) 0.0 else sqrt(sums[it] / counts[it]) }
            val top = level.max().coerceAtLeast(0.01)
            return FloatArray(COUNT) { sqrt(level[it] / top).toFloat() }
        }
    }
}
