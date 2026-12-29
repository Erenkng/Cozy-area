package com.eren.muzik.download

import java.io.IOException
import com.eren.muzik.catalog.FreeSource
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
import java.util.concurrent.ConcurrentHashMap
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

/** YouTube yakında sınır koyduysa yavaş gidilir. */
interface PaceMemory {
    suspend fun careful(): Boolean
    suspend fun slowDown()
}

/** Kuyruk neden durdu? */
sealed interface DrainResult {
    data object Idle : DrainResult
    data class Again(val afterMs: Long) : DrainResult
}

/**
 * Kuyruğu indirir: aynı anda [lanes] şarkı, başlangıçları birbirinden biraz aralı. YouTube sınır koyarsa bir gün boyunca
 * tek tek ve daha seyrek ([PaceMemory]). Ne zaman kesilirse kesilsin satır kuyrukta kalır; inen kısım durur ve yt-dlp oradan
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
    private val pace: PaceMemory,
    private val lossless: LosslessSource,
    /** Kullanıcının kendi eklediği kaynaklar. */
    private val own: suspend (LosslessWanted) -> SourceSong?,
    /** Kayıpsızı aranacak ad ve süre; bilinmiyorsa null. */
    private val wanted: suspend (key: String) -> LosslessWanted?,
    /** Audius ya da Jamendo şarkısının dosyası; sanatçı indirmeye izin vermiyorsa null. Bağlantı yoksa IOException. */
    private val free: suspend (key: String) -> SourceSong? = { null },
    /** YouTube vermeyince aynı şarkının indirilebilir hali. */
    private val elsewhere: suspend (LosslessWanted) -> SourceSong? = { null },
    private val lanes: Int = 3,
    private val betweenMs: (careful: Boolean) -> Long = { if (it) Random.nextLong(5_000, 10_000) else Random.nextLong(800, 1_800) },
) {
    private val turn = Mutex()
    private val claiming = Mutex()

    /** İçe aktarma, yarım kalmış gizli dosyaları da siler; ikisi birden çalışırsa biri ötekinin dosyasını siler. */
    private val importing = Mutex()
    private val _active = MutableStateFlow<List<ActiveDownload>>(emptyList())
    val active: StateFlow<List<ActiveDownload>> = _active
    private val cancelled: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** Bir [drain] boyunca ortak: kuyruk durduysa nedeni ve son başlangıç. */
    private class Run(val careful: Boolean) {
        @Volatile var stop: DrainResult? = null
        var startedAt: Long? = null
    }

    /** Kuyruk bitene, durdurulana ya da beklemek gerekene dek çalışır. Aynı anda bir tane. */
    suspend fun drain(): DrainResult = turn.withLock {
        store.recover()
        cleanLeftovers()
        val run = Run(pace.careful())
        try {
            coroutineScope { repeat(if (run.careful) 1 else lanes) { launch { lane(run) } } }
        } finally {
            _active.value = emptyList()
        }
        run.stop ?: DrainResult.Idle
    }

    private suspend fun lane(run: Run) {
        while (true) {
            val job = claiming.withLock { claim(run) }
            if (job == null) {
                // Ötekiler inerken eklenen şarkı da beklemeden başlasın.
                if (run.stop != null || _active.value.isEmpty()) return
                delay(IDLE_MS)
                continue
            }
            try {
                process(job)?.let { if (run.stop == null) run.stop = it }
            } finally {
                _active.update { list -> list.filter { it.id != job.id } }
            }
        }
    }

    /** Sıradaki işi bu şeride ayırır. İş yoksa ya da kuyruk durduysa null. */
    private suspend fun claim(run: Run): DownloadJob? {
        // YouTube'a aynı anda yüklenme.
        val last = run.startedAt
        if (last != null && run.stop == null && store.next() != null) delay(last + betweenMs(run.careful) - clock.elapsedMs())
        if (run.stop != null) return null
        if (isPaused()) return null.also { run.stop = DrainResult.Idle }
        val wait = (store.waitUntil() ?: 0) - clock.wallMs()
        if (wait > 0) return null.also { run.stop = DrainResult.Again(wait) }
        val job = store.next() ?: return null
        val mode = memory.startMode()
        cancelled -= job.id
        store.started(job.id, mode.csvName)
        _active.update { it + ActiveDownload(job.id, job.title, DownloadStep.RESOLVING, mode = mode) }
        run.startedAt = clock.elapsedMs()
        return job
    }

    private fun show(id: String, change: (ActiveDownload) -> ActiveDownload) = _active.update { list -> list.map { if (it.id == id) change(it) else it } }

    /** Sıradakini ya da ineni iptal eder; satır ve geçici dosya silinir. */
    suspend fun cancel(id: String) {
        val running = _active.value.any { it.id == id }
        if (running) {
            cancelled += id
            motor.cancel(id)
        }
        store.remove(id)
        if (!running) workDir(id).deleteAsync()
    }

    /** Kuyruk durmalıysa nedeni, sürebilirse null. */
    private suspend fun process(job: DownloadJob): DrainResult? {
        val since = clock.elapsedMs()
        var mode = memory.startMode()
        var updated = false
        try {
            if (FreeSource.of(job.videoId) != null) return takeFree(job)
            if (takeOther(job, own)) return null
            if (quality() == DownloadQuality.LOSSLESS && takeOther(job, ::archived)) return null
            while (true) {
                show(job.id) { ActiveDownload(job.id, job.title, DownloadStep.RESOLVING, mode = mode) }
                store.started(job.id, mode.csvName)
                val attempt = attempt(job, mode)
                if (job.id in cancelled) {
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
                val next = DownloadRules.next(error, mode, updated, job.attempt)
                // YouTube vermiyor: beklemeden ya da vazgeçmeden önce aynı şarkı öteki servislerde aranır.
                if ((next is DownloadRules.Next.WaitAll || next == DownloadRules.Next.Fail) && takeOther(job, elsewhere)) return null
                when (next) {
                    is DownloadRules.Next.Try -> mode = next.mode
                    DownloadRules.Next.Update -> {
                        updated = true
                        if (!motor.refresh(since)) return fail(job, error, attempt.log)
                        mode = ResolveMode.FAST
                    }
                    is DownloadRules.Next.WaitAll -> {
                        pace.slowDown()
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

    /** Servisin kendi dosyası; YouTube'da karşılığı aranmaz. */
    private suspend fun takeFree(job: DownloadJob): DrainResult? {
        store.started(job.id, ResolveMode.FAST.csvName)
        val song = try {
            free(job.videoId) ?: return fail(job, DownloadError.IZIN_YOK, emptyList())
        } catch (_: IOException) {
            null
        }
        if (song != null) {
            if (takeOther(job) { song }) return null
            // Servise ulaşılıyor ama dosya bir türlü inmiyor: sonsuza dek denenmez.
            if (job.attempt >= FREE_TRIES) return fail(job, DownloadError.AG_YOK, emptyList())
        }
        val wait = DownloadRules.next(DownloadError.AG_YOK, ResolveMode.FAST, false, job.attempt) as DownloadRules.Next.WaitNetwork
        store.waitNetwork(job.id, DownloadError.AG_YOK.name)
        return DrainResult.Again(wait.ms)
    }

    /** İndi ya da iptal edildiyse true. Yoksa veya bir şey ters giderse YouTube yolu sürer. */
    private suspend fun takeOther(job: DownloadJob, find: suspend (LosslessWanted) -> SourceSong?): Boolean {
        var audio: File? = null
        try {
            val song = wanted(job.videoId)?.let { find(it) } ?: return false
            val file = File(workDir(job.id), "$OTHER.${song.extension}").also { audio = it }
            withContext(Dispatchers.IO) { workDir(job.id).mkdirs() }
            show(job.id) { it.copy(step = DownloadStep.DOWNLOADING, progress = if (song.size > 0) 0f else null) }
            song.fetch(file) { share ->
                if (job.id in cancelled) throw IOException("İptal edildi")
                show(job.id) { it.copy(step = DownloadStep.DOWNLOADING, progress = share.coerceIn(0f, 1f)) }
            }
            if (job.id !in cancelled && import(job, file) == null) return true
        } catch (_: IOException) {
            // Bağlantı gerçekten yoksa sonraki yol da bunu görür ve bekler.
        }
        if (job.id in cancelled) {
            workDir(job.id).deleteAsync()
            return true
        }
        withContext(Dispatchers.IO) { audio?.delete() }
        return false
    }

    private suspend fun archived(wanted: LosslessWanted): SourceSong? = lossless.find(wanted)?.let { file -> SourceSong("flac", file.size) { to, onProgress -> lossless.fetch(file, to, onProgress) } }

    private suspend fun fail(job: DownloadJob, error: DownloadError, log: List<String>): DrainResult? {
        store.fail(job.id, error.name, log.takeLast(LOG_LINES).joinToString("\n"))
        workDir(job.id).deleteAsync()
        return null
    }

    /** Bittiyse null, olmadıysa nedeni. */
    private suspend fun import(job: DownloadJob, audio: File): DownloadError? {
        show(job.id) { it.copy(step = DownloadStep.IMPORTING, progress = null) }
        val dir = workDir(job.id)
        return try {
            val json = withContext(Dispatchers.IO) { dir.listFiles()?.firstOrNull { it.name.endsWith(".info.json") }?.readText() }
            val cover = dir.listFiles()?.firstOrNull { it.extension == "jpg" }
            val songId = importing.withLock { importer.import(job, audio, VideoInfo.of(json, job.title, job.channel), cover) }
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
                    show(job.id) { it.copy(step = DownloadStep.DOWNLOADING) }
                }
                is YtDlpLine.Progress -> {
                    resolved = true
                    val total = parsed.total?.takeIf { it > 0 }
                    val share = if (total == null || parsed.downloaded == null) null else (parsed.downloaded.toFloat() / total).coerceIn(0f, 1f)
                    show(job.id) { it.copy(step = DownloadStep.DOWNLOADING, progress = share) }
                }
                is YtDlpLine.PostProcess -> {
                    processed = true
                    show(job.id) { it.copy(step = DownloadStep.PROCESSING, progress = null) }
                }
                is YtDlpLine.Output -> path = parsed.path
                else -> Unit
            }
            if (!line.startsWith("DL|")) synchronized(log) { log += line }
        }
        val result = try {
            motor.ready()
            if (job.id in cancelled) return Attempt(null, DownloadError.BILINMEYEN, emptyList())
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

    companion object {
        const val FREE_TRIES = 5
        /** YouTube dışından inen dosyanın geçici adı. */
        const val OTHER = "kaynak"
        private const val FAST_MS = 25_000L
        private const val COMPAT_MS = 90_000L
        private const val STALL_MS = 120_000L
        private const val LOG_LINES = 60
        private const val IDLE_MS = 1_000L
        private val AUDIO = setOf("m4a", "opus", "webm", "ogg", "mp4", "mp3", "aac")
    }
}
