package com.eren.muzik.pc.download

import com.eren.muzik.download.EngineInfo
import com.eren.muzik.download.HotEngine
import com.eren.muzik.download.ProcessHost
import com.eren.muzik.download.RunResult
import com.eren.muzik.download.YtDlpRunner
import com.eren.muzik.net.Http
import com.eren.muzik.net.Json
import com.eren.muzik.pc.audio.Tools
import java.io.File
import java.io.IOException
import java.util.Collections
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext

/**
 * yt-dlp'nin bilgisayardaki hali: telefondaki gibi python ile çalışan tek dosya. yt-dlp.exe kullanılmaz, çünkü her
 * çağrıda kendini yeniden açar ve saniyeler kaybettirir. Değişkenler komut satırıyla değil dosyayla verilir; Windows
 * tırnaklı yazıları bozar. Güncelleme yt-dlp'nin kendi GitHub sayfasından, parmak izi denetlenerek iner.
 */
class PcYtDlp(private val tools: Tools, private val dir: File, private val http: Http, scope: CoroutineScope) : YtDlpRunner {
    private val host = ProcessHost { pid -> ProcessHandle.of(pid.toLong()).ifPresent { root -> (root.descendants().toList() + root).forEach { it.destroyForcibly() } } }
    private val program = File(dir, "yt-dlp")
    private val runner = File(dir, "calistir.py")
    private val server = File(dir, "acik.py")
    private val hot = HotEngine(scope) {
        ProcessBuilder(tools.python, "-X", "utf8", server.path, program.path).redirectError(ProcessBuilder.Redirect.DISCARD).start()
    }

    private val engineArgs: List<String> by lazy {
        (if (File(tools.quickJs).isFile) listOf("--js-runtimes", "quickjs:${tools.quickJs}") else emptyList()) +
            if (File(tools.ffmpeg).isFile) listOf("--ffmpeg-location", tools.ffmpeg) else emptyList()
    }

    override suspend fun init(): EngineInfo = withContext(Dispatchers.IO) {
        dir.mkdirs()
        runner.writeText(RUNNER)
        server.writeText(HotEngine.SERVER)
        if (!program.isFile) tools.ytDlp?.copyTo(program)
        info()
    }

    override suspend fun update(): EngineInfo {
        val sums = http.get("$HOME/SHA2-256SUMS", limit = 100_000)
        val digest = sums.text.takeIf { sums.code == 200 }?.lines()?.firstNotNullOfOrNull { line -> line.trim().split(Regex("\\s+")).takeIf { it.size == 2 && it[1] == "yt-dlp" }?.first() } ?: throw IOException("Sürüm bilgisi yok")
        val fresh = File(dir, "yt-dlp.yeni")
        if (withContext(Dispatchers.IO) { program.isFile && Files.digest(program) == digest }) return info()
        if (http.download("$HOME/yt-dlp", fresh, 0) {} != digest) {
            fresh.delete()
            throw IOException("Dosya bozuk")
        }
        // Açık motor dosyayı tutar; önce kapanır.
        hot.close()
        withContext(Dispatchers.IO) {
            program.delete()
            if (!fresh.renameTo(program)) throw IOException("Yerine konamadı")
        }
        return info()
    }

    private suspend fun info(): EngineInfo {
        var version: String? = null
        if (program.isFile) run(listOf("--version"), "surum") { if (Regex("\\d{4}\\.\\d.*").matches(it)) version = it }
        // Paketteki sürüm yenidir; ilk güncelleme beklenmez, haftalık olan arkada yapılır.
        return EngineInfo(version, null, null, everUpdated = version != null)
    }

    override suspend fun run(args: List<String>, id: String, onLine: (String) -> Unit): RunResult = runInterruptible(Dispatchers.IO) {
        val saved = File.createTempFile("istek", ".json", dir)
        try {
            saved.writeText((engineArgs + args).joinToString(",", "[", "]") { Json.quote(it) })
            host.run(listOf(tools.python, "-X", "utf8", runner.path, program.path, saved.path), emptyMap(), id, onLine)
        } finally {
            saved.delete()
        }
    }

    override suspend fun quick(args: List<String>, id: String, onLine: (String) -> Unit): RunResult {
        val lines = Collections.synchronizedList(mutableListOf<String>())
        val result = hot.run(engineArgs + args, id) { lines += it } ?: return run(args, id, onLine)
        lines.forEach(onLine)
        return result
    }

    override suspend fun warm(commands: List<List<String>>) = hot.warm(commands.map { engineArgs + it })

    override suspend fun cancel(id: String) = withContext(Dispatchers.IO) { host.cancel(id) }

    override suspend fun liveProcesses(): List<String> = emptyList()

    suspend fun close() = hot.close()

    private object Files {
        fun digest(file: File): String = java.security.MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { "%02x".format(it) }
    }

    private companion object {
        const val HOME = "https://github.com/yt-dlp/yt-dlp/releases/latest/download"
        const val RUNNER = "import sys, json\nsys.path.insert(0, sys.argv[1])\nimport yt_dlp\nyt_dlp.main(json.load(open(sys.argv[2], encoding='utf-8')))\n"
    }
}
