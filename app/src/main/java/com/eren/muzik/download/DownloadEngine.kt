package com.eren.muzik.download

import com.eren.muzik.core.Clock
import com.eren.muzik.data.DownloadJob
import com.eren.muzik.data.DownloadQuality
import com.eren.muzik.data.DownloadStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.random.Random

enum class DownloadStep { RESOLVING, DOWNLOADING, PROCESSING, IMPORTING }

/** Şu an inen. Yalnız bellekte; saniyede birkaç kez değişir. */
data class ActiveDownload(val id: String, val title: String, val step: DownloadStep, val progress: Float? = null, val mode: ResolveMode = ResolveMode.FAST)

/** İnen dosyayı kütüphaneye alır. */
interface SongImporter {
    /** Şarkının kimliği. Olmazsa [ImportException]; yarım dosya bırakmaz. */
    suspend fun import(job: DownloadJob, audio: File, info: VideoInfo, cover: File?): Long
}

class LocateException(val error: DownloadError) : Exception("Video bulunamadı: $error")

class ImportException(val error: DownloadError) : Exception("İçe aktarılamadı: $error")

/** Hızlı modun son günlerdeki hali. */
interface ModeMemory {
    suspend fun startMode(): ResolveMode
    suspend fun record(mode: ResolveMode, success: Boolean)
}

/** Kuyruk neden durdu? */
sealed interface DrainResult {
    data object Idle : DrainResult
    data class Again(val afterMs: Long) : DrainResult
}

/**
 * Kuyruğu tek tek indirir. Ne zaman kesilirse kesilsin satır kuyrukta kalır; inen kısım durur ve yt-dlp oradan
 * sürdürür. Geçici klasör yalnız iş bitince, iptal edilince ya da kesin başarısız olunca silinir.
 */
class DownloadEngine(
    private val store: DownloadStore,
    private val motor: Motor,
    private val importer: SongImporter,
    private val memory: ModeMemory,
    private val clock: Clock,
    private val cacheDir: File,
    private val quality: suspend () -> DownloadQuality,
    private val isPaused: suspend () -> Boolean,
    /** Katalog şarkısının videosu. Bulunamazsa [LocateException]. */
    private val locate: suspend (key: String) -> String,
    private val betweenMs: () -> Long = { Random.nextLong(5_000, 10_000) },
) {
    private val turn = Mutex()
    private val _active = MutableStateFlow<ActiveDownload?>(null)
    val active: StateFlow<ActiveDownload?> = _active

    @Volatile
    private var cancelledId: String? = null

    /** Kuyruk bitene, durdurulana ya da beklemek gerekene dek çalışır. Aynı anda bir tane. */
    suspend fun drain(): DrainResult = turn.withLock {
        store.recover()
        cleanLeftovers()
        while (true) {
            if (isPaused()) return@withLock DrainResult.Idle
            val wait = (store.waitUntil() ?: 0) - clock.wallMs()
            if (wait > 0) return@withLock DrainResult.Again(wait)
            val job = store.next() ?: return@withLock DrainResult.Idle
            val stop = try {
                process(job)
            } finally {
                _active.value = null
            }
            if (stop != null) return@withLock stop
            // YouTube'a art arda yüklenme.
            if (store.next() != null) delay(betweenMs())
        }
        @Suppress("UNREACHABLE_CODE")
        DrainResult.Idle
    }

    /** Sıradakini ya da ineni iptal eder; satır ve geçici dosya silinir. */
    suspend fun cancel(id: String) {
        if (_active.value?.id == id) {
            cancelledId = id
            motor.use { it.cancel(id) }
        }
        store.remove(id)
        if (_active.value?.id != id) workDir(id).deleteAsync()
    }

    /** Kuyruk durmalıysa nedeni, sürebilirse null. */
    private suspend fun process(job: DownloadJob): DrainResult? {
        cancelledId = null
        var mode = memory.startMode()
        var updated = false
        try {
            while (true) {
                _active.value = ActiveDownload(job.id, job.title, DownloadStep.RESOLVING, mode = mode)
                store.started(job.id, mode.csvName)
                val attempt = attempt(job, mode)
                if (cancelledId == job.id) {
                    workDir(job.id).deleteAsync()
                    return null
                }
                var error = attempt.error
                if (attempt.audio != null) {
                    memory.record(mode, success = true)
                    error = import(job, attempt.audio) ?: return null
                }
                checkNotNull(error)
                if (attempt.audio == null && DownloadRules.blamesMode(error)) memory.record(mode, success = false)
                when (val next = DownloadRules.next(error, mode, updated, job.attempt)) {
                    is DownloadRules.Next.Try -> mode = next.mode
                    DownloadRules.Next.Update -> {
                        updated = true
                        if (!motor.refresh()) return fail(job, error, attempt.log)
                        mode = ResolveMode.FAST
                    }
                    is DownloadRules.Next.WaitAll -> {
                        store.waitRetry(job.id, error.name, clock.wallMs() + next.ms)
                        return DrainResult.Again(next.ms)
                    }
                    is DownloadRules.Next.WaitNetwork -> {
                        store.waitNetwork(job.id, error.name)
                        return DrainResult.Again(next.ms)
                    }
                    DownloadRules.Next.Fail -> return fail(job, error, attempt.log)
                    DownloadRules.Next.FailAndStop -> {
                        fail(job, error, attempt.log)
                        return DrainResult.Idle
                    }
                }
            }
        } catch (e: CancellationException) {
            // Sistem işi durdurdu (ağ koştu, süre doldu, duraklatıldı): inen kısım kalsın, sırasına dönsün.
            withContext(NonCancellable) { store.requeue(job.id) }
            throw e
        }
    }

    private suspend fun fail(job: DownloadJob, error: DownloadError, log: List<String>): DrainResult? {
        store.fail(job.id, error.name, log.takeLast(LOG_LINES).joinToString("\n"))
        workDir(job.id).deleteAsync()
        return null
    }

    /** Bittiyse null, olmadıysa nedeni. */
    private suspend fun import(job: DownloadJob, audio: File): DownloadError? {
        _active.update { it?.copy(step = DownloadStep.IMPORTING, progress = null) }
        val dir = workDir(job.id)
        return try {
            val json = withContext(Dispatchers.IO) { dir.listFiles()?.firstOrNull { it.name.endsWith(".info.json") }?.readText() }
            val cover = dir.listFiles()?.firstOrNull { it.extension == "jpg" }
            val songId = importer.import(job, audio, VideoInfo.of(json, job.title, job.channel), cover)
            store.done(job.id, songId)
            dir.deleteAsync()
            null
        } catch (e: ImportException) {
            e.error
        }
    }

    private class Attempt(val audio: File?, val error: DownloadError?, val log: List<String>)

    private suspend fun attempt(job: DownloadJob, mode: ResolveMode): Attempt {
        val log = mutableListOf<String>()
        var resolved = false
        var processed = false
        var path: String? = null
        var lastLineAt = clock.elapsedMs()
        var timedOut: DownloadError? = null
        fun onLine(line: String) {
            lastLineAt = clock.elapsedMs()
            when (val parsed = YtDlpLine.parse(line)) {
                is YtDlpLine.ChosenFormat -> {
                    resolved = true
                    _active.update { it?.copy(step = DownloadStep.DOWNLOADING) }
                }
                is YtDlpLine.Progress -> {
                    resolved = true
                    val total = parsed.total?.takeIf { it > 0 }
                    val share = if (total == null || parsed.downloaded == null) null else (parsed.downloaded.toFloat() / total).coerceIn(0f, 1f)
                    _active.update { it?.copy(step = DownloadStep.DOWNLOADING, progress = share) }
                }
                is YtDlpLine.PostProcess -> {
                    processed = true
                    _active.update { it?.copy(step = DownloadStep.PROCESSING, progress = null) }
                }
                is YtDlpLine.Output -> path = parsed.path
                else -> Unit
            }
            if (!line.startsWith("DL|")) synchronized(log) { log += line }
        }
        val result = try {
            motor.ready()
            if (cancelledId == job.id) return Attempt(null, DownloadError.BILINMEYEN, emptyList())
            val url = job.url.ifEmpty { "https://www.youtube.com/watch?v=${locate(job.videoId)}" }
            motor.use { runner ->
                coroutineScope {
                    val startedAt = clock.elapsedMs()
                    lastLineAt = startedAt
                    val limit = if (mode == ResolveMode.FAST) FAST_MS else COMPAT_MS
                    val watch = launch {
                        while (true) {
                            delay(1_000)
                            val now = clock.elapsedMs()
                            if (!resolved && now - startedAt > limit) timedOut = DownloadError.ZAMAN_ASIMI
                            if (resolved && now - lastLineAt > STALL_MS) timedOut = DownloadError.AG_YOK
                            if (timedOut != null) {
                                runner.cancel(job.id)
                                return@launch
                            }
                        }
                    }
                    try {
                        runner.run(YtDlpCommand.download(mode, cacheDir, job.id, quality()) + url, job.id, ::onLine)
                    } finally {
                        watch.cancel()
                    }
                }
            }
        } catch (e: LocateException) {
            return Attempt(null, e.error, listOf("YouTube karşılığı aranıyordu"))
        } catch (_: MotorException) {
            return Attempt(null, DownloadError.MOTOR_YOK, listOf("Motor hazırlanamadı"))
        }
        val output = synchronized(log) { log.toList() }
        timedOut?.let { return Attempt(null, it, output + "Zaman aşımı") }
        val file = path?.let(::File)?.takeIf { it.isFile && result.exitCode == 0 }
            // Kapak ya da etiket adımı bozulduysa ses yine sağlamdır; süresi içe aktarırken denetlenir.
            ?: if (processed) finishedAudio(job.id) else null
        return if (file != null) Attempt(file, null, output) else Attempt(null, ErrorMap.classify(output), output)
    }

    private fun finishedAudio(id: String): File? =
        workDir(id).listFiles()?.firstOrNull { it.extension in AUDIO && ".temp" !in it.name && it.length() > 0 }

    private fun workDir(id: String) = YtDlpCommand.workDir(cacheDir, id)

    private suspend fun File.deleteAsync() = withContext(Dispatchers.IO + NonCancellable) { deleteRecursively() }

    /** Kuyrukta karşılığı kalmamış geçici klasörler. */
    private suspend fun cleanLeftovers() {
        val waiting = store.unfinishedIds()
        File(cacheDir, "dl").listFiles()?.filter { it.name.startsWith("d-") && it.name !in waiting }?.forEach { it.deleteAsync() }
    }

    private companion object {
        const val FAST_MS = 25_000L
        const val COMPAT_MS = 90_000L
        const val STALL_MS = 120_000L
        const val LOG_LINES = 60
        val AUDIO = setOf("m4a", "opus", "webm", "ogg", "mp4", "mp3", "aac")
    }
}
