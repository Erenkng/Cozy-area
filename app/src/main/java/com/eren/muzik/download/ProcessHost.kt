package com.eren.muzik.download

import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap
import kotlin.concurrent.thread

/** Süreç başlatır, çıktısını satır satır verir, kimlikle iptal eder. Android'e bağlı değil. */
class ProcessHost(/** Süreci ve başlattıklarını öldürür. */ private val kill: (pid: Int) -> Unit) {
    private class Job {
        var process: Process? = null
        var cancelled = false
    }

    private val jobs = ConcurrentHashMap<String, Job>()

    /** Süreç bitene kadar bekler. stdout ve stderr satırları aynı [onLine]'a, üst üste binmeden gider. */
    fun run(
        command: List<String>,
        environment: Map<String, String>,
        id: String,
        onLine: (String) -> Unit,
    ): RunResult {
        val job = Job()
        check(jobs.putIfAbsent(id, job) == null) { "Bu kimlikle bir iş zaten çalışıyor: $id" }
        try {
            val process = synchronized(job) {
                if (job.cancelled) return RunResult(EXIT_KILLED, cancelled = true)
                ProcessBuilder(command)
                    .apply { environment().putAll(environment) }
                    .start()
                    .also { job.process = it }
            }
            process.outputStream.close()
            val lock = Any()
            val readers = listOf(process.inputStream, process.errorStream).map { stream ->
                thread(name = "ytdlp-$id") { stream.forEachLineUntilClosed { synchronized(lock) { onLine(it) } } }
            }
            val exitCode = try {
                process.waitFor()
            } catch (e: InterruptedException) {
                cancel(id)
                throw e
            }
            // Geride kalan bir alt süreç boruyu açık tutsa bile sonsuza dek bekleme.
            readers.forEach { it.join(READER_GRACE_MS) }
            return RunResult(exitCode, synchronized(job) { job.cancelled })
        } finally {
            jobs.remove(id)
        }
    }

    fun cancel(id: String) {
        val job = jobs[id] ?: return
        synchronized(job) {
            job.cancelled = true
            val process = job.process ?: return
            if (!process.isAlive) return
            val pid = process.pidOrNull()
            if (pid != null) kill(pid)
            process.destroyForcibly()
        }
    }

    private fun InputStream.forEachLineUntilClosed(action: (String) -> Unit) {
        try {
            bufferedReader().useLines { lines -> lines.forEach(action) }
        } catch (_: java.io.IOException) {
            // Süreç öldürülünce akış okurken kapanabilir; beklenen durum.
        }
    }

    /** Process.pid() SDK'nın sürüm tablosunda yok; hem Android hem JVM toString() içinde "pid=123" yazar. */
    private fun Process.pidOrNull(): Int? = PID.find(toString())?.groupValues?.get(1)?.toInt()

    private companion object {
        val PID = Regex("""pid=(\d+)""")
        const val EXIT_KILLED = 137
        const val READER_GRACE_MS = 2_000L
    }
}
