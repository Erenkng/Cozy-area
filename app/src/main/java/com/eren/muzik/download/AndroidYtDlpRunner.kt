package com.eren.muzik.download

import kotlinx.coroutines.CoroutineScope
import android.content.Context
import android.util.Log
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * Motorun açılması ve güncellenmesi youtubedl-android'den, sürecin çalıştırılması bizden.
 *
 * Kütüphanenin `execute()` çağrısı kullanılmıyor, çünkü: hatada çıkış kodunu vermiyor, alt süreçleri
 * öldürmüyor ve komuta kendi seçeneklerini ekliyor. Aynı ortam değişkenleri ve aynı iki ek seçenek
 * ([engineArgs]) burada açıkça veriliyor. Ayrıntı: docs/olcumler.md.
 */
class AndroidYtDlpRunner(private val context: Context, scope: CoroutineScope) : YtDlpRunner {
    private val tree = ProcessTree(signal = android.os.Process::sendSignal)
    private val host = ProcessHost(tree::killTree)

    private val nativeDir = File(context.applicationInfo.nativeLibraryDir)
    private val python = File(nativeDir, "libpython.so")
    private val quickJs = File(nativeDir, "libqjs.so")
    private val ffmpeg = File(nativeDir, "libffmpeg.so")

    private val baseDir = File(context.noBackupFilesDir, YoutubeDL.baseName)
    private val archive = File(baseDir, "${YoutubeDL.ytdlpDirName}/${YoutubeDL.ytdlpBin}")
    private val unpacker = EngineUnpacker(File(context.noBackupFilesDir, "motor"))

    /** Çalıştırılan yt-dlp: açılmış klasör, açılamazsa zip'in kendisi (yalnız daha yavaş). */
    @Volatile
    private var ytDlp: File = archive

    private val hot = HotEngine(scope) {
        ProcessBuilder(python.path, "-c", HotEngine.SERVER, ytDlp.path).apply { environment().putAll(environment) }.redirectError(ProcessBuilder.Redirect.to(File("/dev/null"))).start()
    }

    private val environment: Map<String, String> by lazy {
        val packages = File(baseDir, "packages")
        val pythonHome = File(packages, "python/usr").path
        mapOf(
            "LD_LIBRARY_PATH" to "$pythonHome/lib:${File(packages, "ffmpeg/usr/lib").path}",
            "SSL_CERT_FILE" to "$pythonHome/etc/tls/cert.pem",
            "PATH" to "${System.getenv("PATH")}:${nativeDir.path}",
            "PYTHONHOME" to pythonHome,
            "HOME" to pythonHome,
            "TMPDIR" to context.cacheDir.path,
        )
    }

    private val engineArgs: List<String>
        get() = listOf("--js-runtimes", "quickjs:${quickJs.path}", "--ffmpeg-location", ffmpeg.path)

    override suspend fun init(): EngineInfo = withContext(Dispatchers.IO) {
        YoutubeDL.init(context)
        FFmpeg.init(context)
        prepareEngine()
        readInfo()
    }

    override suspend fun update(): EngineInfo = withContext(Dispatchers.IO) {
        // Dosyaları değişecek; sonraki iş yenisini açar.
        hot.close()
        YoutubeDL.updateYoutubeDL(context, YoutubeDL.UpdateChannel.STABLE)
        prepareEngine()
        readInfo()
    }

    override suspend fun run(args: List<String>, id: String, onLine: (String) -> Unit): RunResult =
        runInterruptible(Dispatchers.IO) {
            host.run(listOf(python.path, ytDlp.path) + engineArgs + args, environment, id, onLine)
        }

    override suspend fun quick(args: List<String>, id: String, onLine: (String) -> Unit): RunResult {
        // Açık motor yarıda ölürse iş baştan yapılır; satırlar iki kez gelmesin diye önce toplanır.
        val lines = java.util.Collections.synchronizedList(mutableListOf<String>())
        val result = hot.run(engineArgs + args, id) { lines += it } ?: return run(args, id, onLine)
        lines.forEach(onLine)
        return result
    }

    override suspend fun rest() = hot.rest()

    override suspend fun warm(commands: List<List<String>>) = hot.warm(commands.map { engineArgs + it })

    override suspend fun cancel(id: String) = withContext(Dispatchers.IO) { host.cancel(id) }

    override suspend fun liveProcesses(): List<String> = withContext(Dispatchers.IO) {
        tree.alive().map { it.command }.filter { it.startsWith(nativeDir.path) && HOT_MARK !in it }
    }

    private companion object {
        /** Açık motor bir işin artığı değildir. */
        const val HOT_MARK = "import sys, json, threading"
    }

    private fun prepareEngine() {
        ytDlp = try {
            unpacker.unpack(archive)
        } catch (e: IOException) {
            Log.w("Motor", "yt-dlp klasöre açılamadı, zip'ten çalışacak", e)
            archive
        }
        // YouTube bölümünü şimdi derlet ki ilk indirme beklemesin. Derlenmişse hemen biter.
        val warmUp = "import sys; sys.path.insert(0, sys.argv[1]); import yt_dlp, yt_dlp.extractor.youtube"
        host.run(listOf(python.path, "-c", warmUp, ytDlp.path), environment, "derleme") {}
    }

    private fun readInfo() = EngineInfo(
        ytDlp = firstLine("surum-ytdlp", python.path, ytDlp.path, "--version"),
        python = firstLine("surum-python", python.path, "-c", "import platform; print(platform.python_version())"),
        // "QuickJS version 2025-04-26"; qjs yardım metninden sonra 1 ile çıkar, kod önemsiz.
        quickJs = firstLine("surum-qjs", quickJs.path, "--help")?.substringAfter("version ", ""),
        everUpdated = YoutubeDL.versionName(context) != null,
    )

    private fun firstLine(id: String, vararg command: String): String? {
        var first: String? = null
        host.run(command.toList(), environment, id) { line -> if (first == null && line.isNotBlank()) first = line }
        return first
    }
}
