package com.eren.muzik.pc.audio

import com.eren.muzik.data.OnlineUri
import com.eren.muzik.library.SongMeasure
import com.eren.muzik.library.SongSound
import com.eren.muzik.mix.Pcm
import com.eren.muzik.mix.RhythmMeter
import com.eren.muzik.player.LoudnessMeter
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.net.URI
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible

/** Bilgisayardaki dosya; çevrimiçi şarkıda null. */
fun fileOf(mediaUri: String): File? = if (mediaUri.startsWith("file:")) File(URI(mediaUri)) else null

/** Dosyaların ve tamamı inmiş çevrimiçi şarkıların ölçülmesi ve karıştırmak için okunması. */
class PcSound(private val tools: Tools, private val online: OnlineFiles) : SongSound {
    private val dispatcher = Dispatchers.IO.limitedParallelism(2)

    override suspend fun ready(mediaUri: String): Boolean = OnlineUri.key(mediaUri) == null || online.saved(mediaUri) != null

    private suspend fun file(mediaUri: String): File = (fileOf(mediaUri) ?: online.saved(mediaUri))?.takeIf { it.isFile } ?: throw FileNotFoundException()

    override suspend fun measure(mediaUri: String): SongMeasure? {
        val file = file(mediaUri)
        return runInterruptible(dispatcher) {
            val loudness = LoudnessMeter(Pcm.RATE, 2)
            val rhythm = RhythmMeter(Pcm.RATE)
            var any = false
            try {
                tools.decode(file, 0).use { from ->
                    each(from) { l, r ->
                        any = true
                        loudness.add(1) { if (it == 0) l.toDouble() else r.toDouble() }
                        rhythm.add((l + r) / 2.0)
                    }
                }
            } catch (_: IOException) {
                return@runInterruptible null
            }
            if (any) SongMeasure(loudness.result(), rhythm.result()) else null
        }
    }

    override suspend fun read(mediaUri: String, from: Double, to: Double): Pcm? {
        val file = file(mediaUri)
        val first = (from.coerceAtLeast(0.0) * Pcm.RATE).toLong()
        val frames = (to * Pcm.RATE).toLong().minus(first).toInt()
        return runInterruptible(dispatcher) {
            val out = ShortArray(frames * 2)
            var at = 0
            try {
                tools.decode(file, first, frames.toLong()).use { input ->
                    each(input) { l, r ->
                        if (at < out.size) {
                            out[at++] = (l * 32_768).roundToInt().coerceIn(-32_768, 32_767).toShort()
                            out[at++] = (r * 32_768).roundToInt().coerceIn(-32_768, 32_767).toShort()
                        }
                    }
                }
            } catch (_: IOException) {
                return@runInterruptible null
            }
            if (at == 0) null else Pcm(out, first)
        }
    }

    private val waves = java.util.Collections.synchronizedMap(object : LinkedHashMap<String, FloatArray>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, FloatArray>?) = size > 40
    })

    /** Sesin [WAVE] parçadaki tepeleri, 0-1; çizmek için. Şimdi okunamıyorsa null. */
    suspend fun wave(mediaUri: String): FloatArray? {
        waves[mediaUri]?.let { return it }
        val file = try {
            file(mediaUri)
        } catch (_: FileNotFoundException) {
            return null
        }
        return runInterruptible(dispatcher) {
            // Süre önden bilinmeden de olsun diye önce yarım saniyelik tepeler alınır, sonra bölünür.
            val tops = ArrayList<Float>()
            var top = 0f
            var count = 0
            try {
                tools.decode(file, 0).use { from ->
                    each(from) { l, r ->
                        top = maxOf(top, kotlin.math.abs(l), kotlin.math.abs(r))
                        if (++count == Pcm.RATE / 20) {
                            tops += top
                            top = 0f
                            count = 0
                        }
                    }
                }
            } catch (_: IOException) {
                return@runInterruptible null
            }
            if (tops.isEmpty()) return@runInterruptible null
            val most = tops.max().coerceAtLeast(0.01f)
            FloatArray(WAVE) { i ->
                val a = i * tops.size / WAVE
                val b = ((i + 1) * tops.size / WAVE).coerceAtLeast(a + 1).coerceAtMost(tops.size)
                (a until b).maxOf { tops[it.coerceAtMost(tops.lastIndex)] } / most
            }
        }?.also { waves[mediaUri] = it }
    }

    companion object {
        const val WAVE = 420
    }

    private inline fun each(input: InputStream, frame: (Float, Float) -> Unit) {
        val bytes = ByteArray(64 * 1024)
        val view = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        while (true) {
            val count = input.readNBytes(bytes, 0, bytes.size)
            if (Thread.interrupted()) throw InterruptedException()
            for (at in 0 until count / 8 * 8 step 8) frame(view.getFloat(at), view.getFloat(at + 4))
            if (count < bytes.size) return
        }
    }
}
