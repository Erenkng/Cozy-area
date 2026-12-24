package com.eren.muzik.stream

import com.eren.muzik.core.Clock
import com.eren.muzik.data.OnlineQuality
import com.eren.muzik.download.DownloadError
import com.eren.muzik.download.ErrorMap
import com.eren.muzik.download.ResolveMode
import com.eren.muzik.download.YtDlpCommand
import com.eren.muzik.download.YtDlpRunner
import com.eren.muzik.net.Json
import com.eren.muzik.net.JsonException
import com.eren.muzik.player.OnlineAudioException
import com.eren.muzik.player.ProblemKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import java.io.File

/** Sesin geçici adresi. Birkaç saat geçerlidir ve ağ değişince bozulabilir; saklanmaz, günlüğe yazılmaz. */
class AudioAddress(val url: String, val userAgent: String?, val format: String, val validUntil: Long)

/**
 * Videonun ses adresini yt-dlp ile bulur. Önce Hızlı, olmazsa Uyumlu mod; ikisi de olmazsa motoru bir kez
 * güncelleyip yeniden dener. Aynı anda tek iş çalışır.
 */
class AudioResolver(private val runner: YtDlpRunner, private val clock: Clock, private val cacheDir: File) {
    private val turn = Mutex()
    private val found = HashMap<String, AudioAddress>()
    private var ready = false
    private var updated = false
    private var count = 0

    /** YouTube "yavaşla" dediyse bu ana dek yeni istek yok. */
    private var restUntil = Long.MIN_VALUE

    /** Motoru önceden açar ki ilk şarkı beklemesin. Olmazsa ses çıkarmaz; çalarken yeniden denenir. */
    suspend fun warmUp() {
        try {
            turn.withLock { prepare() }
        } catch (_: OnlineAudioException) {
            // Çalarken söylenir.
        }
    }

    /** [rejected]: bu adres çalışmadı, yenisini bul; dosyanın ortasında değişmesin diye aynı biçimde. */
    suspend fun resolve(videoId: String, quality: OnlineQuality, rejected: AudioAddress? = null): AudioAddress = turn.withLock {
        val key = "$videoId|$quality"
        val formats = rejected?.format ?: quality.formats()
        found[key]?.takeIf { it !== rejected && it.validUntil > clock.wallMs() }?.let { return@withLock it }
        found.remove(key)
        if (clock.elapsedMs() < restUntil) throw OnlineAudioException(ProblemKind.ONLINE_BUSY)
        prepare()
        // Hızlı modun adresi geri çevrildiyse aynı yolu deneme.
        val modes = if (rejected == null) listOf(ResolveMode.FAST, ResolveMode.COMPAT) else listOf(ResolveMode.COMPAT)
        var error = DownloadError.BILINMEYEN
        for (mode in modes) {
            val result = run(videoId, mode, formats)
            result.address?.let { found[key] = it; return@withLock it }
            error = result.error
            if (error in FINAL) break
        }
        if (error !in FINAL && !updated) {
            update()
            run(videoId, ResolveMode.FAST, formats).address?.let { found[key] = it; return@withLock it }
        }
        if (error == DownloadError.HIZ_SINIRI || error == DownloadError.BOT_KONTROLU) restUntil = clock.elapsedMs() + REST_MS
        throw OnlineAudioException(error.toKind())
    }

    private class Result(val address: AudioAddress?, val error: DownloadError)

    private suspend fun run(videoId: String, mode: ResolveMode, formats: String): Result {
        val id = "dinle-${count++}"
        val lines = mutableListOf<String>()
        try {
            withTimeout(if (mode == ResolveMode.FAST) 45_000 else 90_000) {
                runner.run(YtDlpCommand.address(mode, cacheDir, formats) + "https://www.youtube.com/watch?v=$videoId", id) {
                    synchronized(lines) { lines += it }
                }
            }
        } catch (_: TimeoutCancellationException) {
            return Result(null, DownloadError.AG_YOK)
        }
        val output = synchronized(lines) { lines.toList() }
        return Result(parse(output, clock.wallMs()), ErrorMap.classify(output))
    }

    private suspend fun prepare() {
        if (ready) return
        engine {
            val info = runner.init()
            // Pakette gelen yt-dlp eski, YouTube'u okuyamaz.
            if (!info.everUpdated) {
                runner.update()
                updated = true
            }
            ready = true
        }
    }

    private suspend fun update() {
        updated = true
        engine { runner.update() }
    }

    private suspend fun engine(action: suspend () -> Unit) {
        try {
            action()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Kütüphane her türden istisna atabiliyor; en olası neden güncellemenin inememesi.
            throw OnlineAudioException(ProblemKind.ONLINE_ENGINE)
        }
    }

    companion object {
        private const val REST_MS = 10 * 60 * 1000L

        /** Başka modla da değişmeyecek hatalar. */
        private val FINAL = setOf(
            DownloadError.HIZ_SINIRI, DownloadError.BOT_KONTROLU, DownloadError.YAS, DownloadError.BOLGE, DownloadError.YOK,
            DownloadError.HENUZ_YOK, DownloadError.AG_YOK,
        )

        private val EXPIRE = Regex("[?&]expire=(\\d{9,11})(?:&|$)")

        /** `ADRES|{...}` satırı. Süresi adresin içinde yazar; yazmıyorsa bir saat sayılır. */
        internal fun parse(lines: List<String>, now: Long): AudioAddress? {
            val line = lines.firstOrNull { it.startsWith("ADRES|") } ?: return null
            val json = try {
                Json.parse(line.substringAfter('|'))
            } catch (_: JsonException) {
                return null
            }
            val url = json.text("url")?.takeIf { it.startsWith("https://") } ?: return null
            val expire = EXPIRE.find(url)?.groupValues?.get(1)?.toLong()?.times(1000)
            return AudioAddress(
                url = url,
                userAgent = json.obj("http_headers")?.text("User-Agent"),
                format = json.text("format_id").orEmpty(),
                validUntil = if (expire != null) expire - 10 * 60 * 1000 else now + 60 * 60 * 1000,
            )
        }

        private fun OnlineQuality.formats() = when (this) {
            OnlineQuality.HIGH -> "ba[protocol=https]"
            OnlineQuality.NORMAL -> "140/ba[protocol=https][abr<=140]/ba[protocol=https]"
            OnlineQuality.LOW -> "250/249/139/wa[protocol=https]"
        }

        private fun DownloadError.toKind() = when (this) {
            DownloadError.AG_YOK -> ProblemKind.OFFLINE
            DownloadError.HIZ_SINIRI, DownloadError.BOT_KONTROLU -> ProblemKind.ONLINE_BUSY
            DownloadError.YAS, DownloadError.BOLGE, DownloadError.YOK, DownloadError.HENUZ_YOK -> ProblemKind.ONLINE_GONE
            else -> ProblemKind.ONLINE_FAILED
        }
    }
}
