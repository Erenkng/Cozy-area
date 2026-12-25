package com.eren.muzik.pc.audio

import com.eren.muzik.mix.Pcm
import java.io.File
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.util.Locale
import kotlin.concurrent.thread

/** Uygulamayla gelen araçlar. Kurulu olanda uygulamanın kendi klasöründe, geliştirirken bilgisayarda bulunur. */
class Tools(private val dir: File?) {
    val ffmpeg = find("ffmpeg")
    val ffprobe = find("ffprobe")
    val python = find("python/python", "python3")
    val quickJs = find("qjs")

    /** Pakette gelen yt-dlp; ilk açılışta kullanıcı klasörüne kopyalanır ve orada güncellenir. */
    val ytDlp: File? = dir?.resolve("yt-dlp")?.takeIf { it.isFile }

    private fun find(name: String, plain: String = name): String {
        val own = dir?.resolve(if (WINDOWS) "$name.exe" else name)
        return if (own?.isFile == true) own.path else plain
    }

    /**
     * Dosyanın [fromFrame] karesinden sonrası: 48 kHz, iki kanal, 32 bit. [feed] doluysa dosya yerine ondan okunur; o
     * zaman sarılamaz, baştan çözülüp atlanır. Opus'ta da öyle yapılır: zaman damgaları milisaniyeye yuvarlandığı için
     * sarınca ses sekiz milisaniye kayar, iki şarkının karışımı yerine oturmaz.
     */
    fun decode(file: File?, fromFrame: Long, frames: Long? = null, feed: InputStream? = null): InputStream {
        val skip = fromFrame > 0 && (feed != null || file!!.extension.lowercase() in LOOSE && fromFrame < LONG)
        val command = listOf(ffmpeg, "-v", "error", "-nostdin") + (if (fromFrame > 0 && !skip) listOf("-ss", seconds(fromFrame)) else emptyList()) +
            listOf("-i", if (feed == null) file!!.path else "pipe:0") +
            (if (frames != null && !skip) listOf("-t", seconds(frames)) else emptyList()) +
            listOf("-map", "0:a:0", "-ac", "2", "-ar", "${Pcm.RATE}", "-f", "f32le", "pipe:1")
        val process = ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.DISCARD).start()
        if (feed == null) process.outputStream.close()
        else thread(name = "ses-besleme", isDaemon = true) {
            try {
                process.outputStream.use { to -> feed.use { it.copyTo(to) } }
            } catch (_: IOException) {
                // Şarkı değişti ya da internet koptu; kopma ötekinden anlaşılır.
            }
        }
        return Decoded(process, feed, if (skip) fromFrame * 8 else 0, frames?.times(8) ?: Long.MAX_VALUE)
    }

    /** Bozuk dosyada hiç ses çıkmadan biter; sessizce geçilmesin. */
    private class Decoded(private val process: Process, private val feed: InputStream?, private var skip: Long, private var left: Long) : FilterInputStream(process.inputStream) {
        private var any = false

        override fun read(to: ByteArray, at: Int, size: Int): Int {
            while (skip > 0) {
                val count = `in`.read(to, at, minOf(skip, size.toLong()).toInt())
                if (count < 0) break
                any = true
                skip -= count
            }
            if (left <= 0) return -1
            val count = super.read(to, at, minOf(size.toLong(), left).toInt())
            if (count > 0) any = true
            left -= count.coerceAtLeast(0)
            if (count < 0) {
                (feed as? Growing)?.problem?.let { throw it }
                if (!any && process.waitFor() != 0) throw IOException("Çözülemedi")
            }
            return count
        }

        override fun close() {
            process.destroyForcibly()
            feed?.close()
            super.close()
        }
    }

    /** Dosya hakkında ffprobe'un JSON'u; okunamıyorsa null. */
    fun probe(file: File): String? = output(listOf(ffprobe, "-v", "error", "-of", "json", "-show_format", "-show_streams", file.path))?.decodeToString()

    /** Dosyaya gömülü kapak; yoksa null. */
    fun cover(file: File): ByteArray? = output(listOf(ffmpeg, "-v", "error", "-nostdin", "-i", file.path, "-map", "0:v:0", "-frames:v", "1", "-c:v", "copy", "-f", "image2pipe", "pipe:1"))?.takeIf { it.isNotEmpty() }

    private fun output(command: List<String>): ByteArray? = try {
        val process = ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.DISCARD).start()
        process.outputStream.close()
        val bytes = process.inputStream.use { it.readNBytes(MOST) }
        if (process.waitFor() == 0) bytes else null
    } catch (_: IOException) {
        null
    }

    private fun seconds(frames: Long) = String.format(Locale.ROOT, "%.6f", frames / Pcm.RATE.toDouble())

    companion object {
        val WINDOWS = System.getProperty("os.name").startsWith("Windows")
        private const val MOST = 40_000_000

        /** Opus taşıyabilen dosyalar; "ses" çevrimiçi şarkının önbellekteki hali. */
        private val LOOSE = setOf("webm", "opus", "ogg", "oga", "mka", "ses")

        /** Yirmi dakikadan sonrası için baştan çözmek uzun sürer. */
        private const val LONG = 20L * 60 * Pcm.RATE
    }
}

/** Daha inmekte olan dosyayı baştan okur; yetişirse yenisi gelene dek bekler. */
abstract class Growing : InputStream() {
    abstract val problem: IOException?
}
