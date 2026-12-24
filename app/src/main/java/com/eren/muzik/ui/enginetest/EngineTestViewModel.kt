package com.eren.muzik.ui.enginetest

import android.app.Application
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.eren.muzik.MuzikApp
import com.eren.muzik.R
import com.eren.muzik.download.AudioInspector
import com.eren.muzik.download.DownloadError
import com.eren.muzik.download.EngineInfo
import com.eren.muzik.download.ErrorMap
import com.eren.muzik.download.Measurement
import com.eren.muzik.download.ResolveMode
import com.eren.muzik.download.RunResult
import com.eren.muzik.download.YtDlpCommand
import com.eren.muzik.download.YtDlpLine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class Busy { PREPARING, UPDATING, RESOLVING, DOWNLOADING, CANCELLING }

data class EngineTestState(
    val url: String = "",
    val mode: ResolveMode = ResolveMode.FAST,
    val engine: EngineInfo? = null,
    val busy: Busy? = Busy.PREPARING,
    @param:StringRes val message: Int? = null,
    /** 0-1 arası; boyut bilinmiyorsa null. */
    val progress: Float? = null,
    val log: List<String> = emptyList(),
    val measurements: List<Measurement> = emptyList(),
    val lastFile: File? = null,
)

class EngineTestViewModel(private val app: Application) : AndroidViewModel(app) {
    private val container = (app as MuzikApp).container
    private val runner = container.ytDlpRunner
    private val clock = container.clock
    private val measurementLog = container.measurementLog

    private val _state = MutableStateFlow(EngineTestState())
    val state: StateFlow<EngineTestState> = _state.asStateFlow()

    /** Paylaşılacak rapor dosyasını hazırlar ve verir. */
    fun shareReport(onReady: (File) -> Unit) {
        viewModelScope.launch {
            val report = withContext(Dispatchers.IO) {
                container.runJournal.writeReport(measurementLog.file, File(app.filesDir, "olcum/rapor.txt"))
            }
            onReady(report)
        }
    }

    private var runningId: String? = null

    init {
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) {
                // Önceki oturumdan kalan deneme dosyaları.
                File(app.cacheDir, "dl").listFiles()?.filterNot { it.name.startsWith("d-") }?.forEach { it.deleteRecursively() }
                measurementLog.load()
            }
            _state.update { it.copy(measurements = saved) }
            prepareEngine()
        }
    }

    fun setUrl(url: String) = _state.update { it.copy(url = url, message = null) }

    fun setMode(mode: ResolveMode) = _state.update { it.copy(mode = mode) }

    fun updateEngine() {
        if (_state.value.busy != null) return
        _state.update { it.copy(busy = Busy.UPDATING, message = null) }
        viewModelScope.launch { runUpdate() }
    }

    fun resolve() = start(Measurement.Action.RESOLVE)

    fun download() = start(Measurement.Action.DOWNLOAD)

    fun cancel() {
        val id = runningId ?: return
        if (_state.value.busy == Busy.CANCELLING) return
        _state.update { it.copy(busy = Busy.CANCELLING) }
        viewModelScope.launch { runner.cancel(id) }
    }

    private suspend fun prepareEngine() {
        try {
            val info = runner.init()
            _state.update { it.copy(engine = info) }
            if (info.everUpdated) {
                _state.update { it.copy(busy = null) }
            } else {
                // Pakette gelen yt-dlp (2025.11.12) hızlı moddaki visionos istemcisini tanımıyor.
                _state.update { it.copy(busy = Busy.UPDATING) }
                runUpdate()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            appendLog("! $e")
            _state.update { it.copy(busy = null, message = R.string.engine_init_failed) }
        }
    }

    private suspend fun runUpdate() {
        try {
            val info = container.motor.updateNow()
            _state.update { it.copy(engine = info, busy = null, message = R.string.engine_updated) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            appendLog("! $e")
            _state.update { it.copy(busy = null, message = R.string.engine_update_failed) }
        }
    }

    private fun start(action: Measurement.Action) {
        val current = _state.value
        if (current.busy != null || current.engine == null) return
        val url = current.url.trim()
        if (!url.startsWith("https://") && !url.startsWith("http://")) {
            _state.update { it.copy(message = R.string.bad_link) }
            return
        }
        val id = "d${clock.wallMs()}"
        runningId = id
        _state.update {
            it.copy(
                busy = if (action == Measurement.Action.RESOLVE) Busy.RESOLVING else Busy.DOWNLOADING,
                message = null,
                progress = null,
                log = emptyList(),
                lastFile = null,
            )
        }
        viewModelScope.launch {
            try {
                measure(action, current.mode, url, id, current.engine.ytDlp)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                appendLog("! $e")
                _state.update { it.copy(message = R.string.engine_run_failed) }
            } finally {
                runningId = null
                _state.update { it.copy(busy = null) }
            }
        }
    }

    private suspend fun measure(
        action: Measurement.Action,
        mode: ResolveMode,
        url: String,
        id: String,
        engineVersion: String?,
    ) {
        val args = when (action) {
            Measurement.Action.RESOLVE -> YtDlpCommand.resolve(mode, app.cacheDir)
            Measurement.Action.DOWNLOAD -> YtDlpCommand.download(mode, app.cacheDir, id)
        } + url
        val network = networkName()
        val seen = Seen()
        val startedAt = clock.elapsedMs()
        val result = runner.run(args, id) { line -> onLine(line, seen, startedAt) }
        val totalMs = clock.elapsedMs() - startedAt

        val file = seen.outputPath?.let(::File)?.takeIf { it.isFile }
        val details = file?.let { withContext(Dispatchers.IO) { AudioInspector.inspect(it) } }
        val error = errorOf(action, result, seen, file)
        val leftovers = if (result.cancelled) countAfterCancel() else null
        if (error != null) {
            withContext(Dispatchers.IO) { YtDlpCommand.workDir(app.cacheDir, id).deleteRecursively() }
        }

        val measurement = Measurement(
            time = TIME.format(Instant.ofEpochMilli(clock.wallMs()).atZone(ZoneId.systemDefault())),
            action = action,
            mode = mode,
            network = network,
            videoId = seen.videoId,
            resolveMs = seen.resolvedAfterMs,
            totalMs = totalMs,
            format = seen.format,
            sizeBytes = file?.length(),
            exitCode = result.exitCode,
            error = error,
            engineVersion = engineVersion,
            container = file?.extension,
            cover = details?.cover,
            title = details?.title,
            artist = details?.artist,
            durationMs = details?.durationMs,
            processesAfterCancel = leftovers,
            note = Measurement.NOTE_OLD_ENGINE.takeIf { seen.unsupportedClient },
        )
        val appVersion = app.packageManager.getPackageInfo(app.packageName, 0).versionName
        val header = listOf(
            measurement.time, action.csvName, mode.csvName, network, "uygulama $appVersion", "yt-dlp $engineVersion",
            "çıkış ${result.exitCode}", error ?: "tamam",
        ).joinToString(" · ")
        withContext(Dispatchers.IO) {
            measurementLog.append(measurement)
            container.runJournal.append(header, _state.value.log)
        }
        _state.update {
            it.copy(
                measurements = it.measurements + measurement,
                lastFile = file.takeIf { error == null },
                message = when {
                    seen.unsupportedClient -> R.string.engine_too_old
                    error == Measurement.CANCELLED ->
                        if (leftovers == 0) R.string.cancel_clean else R.string.cancel_dirty
                    error != null -> DownloadError.valueOf(error).message
                    action == Measurement.Action.DOWNLOAD -> R.string.download_done
                    else -> R.string.resolve_done
                },
            )
        }
    }

    /** Çıktıdan toplananlar. ProcessHost satırları tek tek verdiği için kilit gerekmez. */
    private class Seen {
        val lines = mutableListOf<String>()
        var videoId: String? = null
        var format: String? = null
        var resolvedAfterMs: Long? = null
        var outputPath: String? = null
        var unsupportedClient = false
    }

    private fun onLine(line: String, seen: Seen, startedAt: Long) {
        fun markResolved() {
            if (seen.resolvedAfterMs == null) seen.resolvedAfterMs = clock.elapsedMs() - startedAt
        }
        when (val parsed = YtDlpLine.parse(line)) {
            is YtDlpLine.Progress -> {
                markResolved()
                val total = parsed.total
                if (parsed.downloaded != null && total != null && total > 0) {
                    _state.update { it.copy(progress = parsed.downloaded.toFloat() / total) }
                }
            }
            is YtDlpLine.Info -> {
                markResolved()
                seen.videoId = parsed.videoId
                seen.format = parsed.formatId
            }
            is YtDlpLine.ChosenFormat -> {
                seen.videoId = parsed.videoId
                seen.format = parsed.formatId
            }
            is YtDlpLine.Output -> seen.outputPath = parsed.path
            YtDlpLine.UnsupportedClient -> seen.unsupportedClient = true
            is YtDlpLine.PostProcess, is YtDlpLine.Other -> Unit
        }
        if (!line.startsWith("DL|")) seen.lines += line
        // Saniyeler sürenin hangi adımda geçtiğini gösterir.
        appendLog(String.format(Locale.ROOT, "%5.1f  %s", (clock.elapsedMs() - startedAt) / 1000.0, line))
    }

    private fun errorOf(action: Measurement.Action, result: RunResult, seen: Seen, file: File?): String? {
        val hasOutcome = when (action) {
            Measurement.Action.RESOLVE -> seen.resolvedAfterMs != null
            Measurement.Action.DOWNLOAD -> file != null
        }
        return when {
            result.cancelled -> Measurement.CANCELLED
            // Çıkış kodu 0 olsa da dosya gelmeyebilir: canlı yayın elenince yt-dlp hatasız biter.
            result.exitCode == 0 && hasOutcome -> null
            else -> ErrorMap.classify(seen.lines).name
        }
    }

    private suspend fun countAfterCancel(): Int {
        delay(CANCEL_CHECK_MS)
        val left = runner.liveProcesses()
        left.forEach { appendLog("! $it") }
        return left.size
    }

    /** Art arda gelen DL satırları tek satır olarak güncellenir, günlük taşmaz. */
    private fun appendLog(line: String) = _state.update { state ->
        val replaceLast = PROGRESS_LOG in line && state.log.lastOrNull()?.contains(PROGRESS_LOG) == true
        val kept = if (replaceLast) state.log.dropLast(1) else state.log
        state.copy(log = (kept + line).takeLast(LOG_LIMIT))
    }

    private fun networkName(): String {
        val manager = app.getSystemService(ConnectivityManager::class.java)
        val capabilities = manager.getNetworkCapabilities(manager.activeNetwork)
        return when {
            capabilities == null -> "yok"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "mobil"
            else -> "diger"
        }
    }

    private companion object {
        const val PROGRESS_LOG = "  DL|"
        const val LOG_LIMIT = 400
        const val CANCEL_CHECK_MS = 3_000L
        val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
    }
}
