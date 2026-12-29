package com.eren.muzik.stream

import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.ConcurrentHashMap
import com.eren.muzik.core.Clock
import com.eren.muzik.data.OnlineQuality
import com.eren.muzik.download.DownloadError
import com.eren.muzik.download.ErrorMap
import com.eren.muzik.download.Motor
import com.eren.muzik.download.MotorException
import com.eren.muzik.download.ResolveMode
import com.eren.muzik.download.YtDlpCommand
import com.eren.muzik.net.Json
import com.eren.muzik.net.JsonException
import com.eren.muzik.player.OnlineAudioException
import com.eren.muzik.player.ProblemKind
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import java.io.File

/** Sesin geçici adresi. Birkaç saat geçerlidir ve ağ değişince bozulabilir; saklanmaz, günlüğe yazılmaz. */
class AudioAddress(val url: String, val userAgent: String?, val format: String, val validUntil: Long)

/**
 * Videonun ses adresini yt-dlp ile bulur. Önce Hızlı, olmazsa Uyumlu mod; ikisi de olmazsa motoru bir kez
 * güncelleyip yeniden dener. Aynı video için tek iş çalışır; başka videolar birbirini beklemez.
 */
class AudioResolver(private val motor: Motor, private val clock: Clock, private val cacheDir: File) {
    private val turns = ConcurrentHashMap<String, Mutex>()
    private val found = ConcurrentHashMap<String, AudioAddress>()
    private val count = AtomicInteger()

    /** YouTube "yavaşla" dediyse bu ana dek yeni istek yok. */
    @Volatile private var restUntil = Long.MIN_VALUE

    /** Son başarıdan beri kaç kez geri çevrildik; ara her seferinde ikiye katlanır. */
    @Volatile private var refusals = 0

    /** "Robot musun" denen şarkılar ve yeniden sorulabilecekleri an. Çoğu kez tek videodadır; öteki şarkılar beklemez. */
    private val refused = ConcurrentHashMap<String, Long>()

    /** Son başarıdan beri art arda kaç ayrı şarkıda "robot musun" dendi. */
    private val robots = AtomicInteger()

    /** YouTube'un isteksiz olduğu dönem: kullanıcının dokunmadığı hiçbir şey sorulmaz. */
    val strained: Boolean get() = refusals > 0 || robots.get() > 0

    /** Yeniden sorulabilmesine kaç dakika var; ara yoksa null. */
    val restMinutes: Int? get() = (restUntil - clock.elapsedMs()).takeIf { restUntil != Long.MIN_VALUE && it > 0 }?.let { ((it + 59_999) / 60_000).toInt() }

    /** Motoru önceden açar ki ilk şarkı beklemesin. Olmazsa ses çıkarmaz; çalarken yeniden denenir. */
    suspend fun warmUp() {
        try {
            prepare()
            motor.use { it.warm(listOf(YtDlpCommand.address(ResolveMode.FAST, cacheDir, OnlineQuality.HIGH.formats()), YtDlpCommand.search(cacheDir))) }
        } catch (_: OnlineAudioException) {
            // Çalarken söylenir.
        }
    }

    /** [rejected]: bu adres çalışmadı, yenisini bul; dosyanın ortasında değişmesin diye aynı biçimde. */
    suspend fun resolve(videoId: String, quality: OnlineQuality, rejected: AudioAddress? = null): AudioAddress = turns.computeIfAbsent(videoId) { Mutex() }.withLock {
        val key = "$videoId|$quality"
        val formats = rejected?.format ?: quality.formats()
        found[key]?.takeIf { it !== rejected && it.validUntil > clock.wallMs() }?.let { return@withLock it }
        found.remove(key)
        if (clock.elapsedMs() < maxOf(restUntil, refused[videoId] ?: Long.MIN_VALUE)) throw OnlineAudioException(ProblemKind.ONLINE_BUSY)
        prepare()
        // Hızlı modun adresi geri çevrildiyse aynı yolu deneme.
        val modes = if (rejected == null) listOf(ResolveMode.FAST, ResolveMode.COMPAT) else listOf(ResolveMode.COMPAT)
        var error = DownloadError.BILINMEYEN
        for (mode in modes) {
            val result = run(videoId, mode, formats)
            result.address?.let { return@withLock keep(videoId, key, it) }
            error = result.error
            if (error in FINAL) break
        }
        if (error !in FINAL && motor.refresh()) {
            run(videoId, ResolveMode.FAST, formats).address?.let { return@withLock keep(videoId, key, it) }
        }
        val now = clock.elapsedMs()
        // "Çok istek" kesin bir sınırdır: bütün şarkılar uzun bekler. "Robot musun" önce yalnız o şarkıyı bekletir; art arda
        // üç ayrı şarkıda sorulursa ağın kendisine soruluyordur, hepsine kısa ara verilir.
        if (error == DownloadError.HIZ_SINIRI) restUntil = now + minOf(REST_MS shl refusals++.coerceAtMost(5), LONGEST_REST_MS)
        else if (error == DownloadError.BOT_KONTROLU) {
            refused[videoId] = now + SHORT_REST_MS
            val row = robots.incrementAndGet() - ROBOTS
            if (row >= 0) restUntil = maxOf(restUntil, now + minOf(SHORT_REST_MS shl row.coerceAtMost(5), REST_MS))
        }
        throw OnlineAudioException(error.toKind())
    }

    private fun keep(videoId: String, key: String, address: AudioAddress): AudioAddress {
        refusals = 0
        robots.set(0)
        refused.remove(videoId)
        found[key] = address
        return address
    }

    private class Result(val address: AudioAddress?, val error: DownloadError)

    private suspend fun run(videoId: String, mode: ResolveMode, formats: String): Result {
        val id = "dinle-${count.incrementAndGet()}"
        val lines = mutableListOf<String>()
        try {
            withTimeout(if (mode == ResolveMode.FAST) 45_000 else 90_000) {
                motor.use { runner ->
                    val command = YtDlpCommand.address(mode, cacheDir, formats) + "https://www.youtube.com/watch?v=$videoId"
                    if (mode == ResolveMode.FAST) runner.quick(command, id) { synchronized(lines) { lines += it } }
                    else runner.run(command, id) { synchronized(lines) { lines += it } }
                }
            }
        } catch (_: TimeoutCancellationException) {
            return Result(null, DownloadError.AG_YOK)
        }
        val output = synchronized(lines) { lines.toList() }
        return Result(parse(output, clock.wallMs()), ErrorMap.classify(output))
    }

    private suspend fun prepare() = try {
        motor.ready()
    } catch (_: MotorException) {
        throw OnlineAudioException(ProblemKind.ONLINE_ENGINE)
    }

    companion object {
        private const val REST_MS = 10 * 60 * 1000L
        private const val SHORT_REST_MS = 2 * 60 * 1000L
        private const val ROBOTS = 3
        private const val LONGEST_REST_MS = 60 * 60 * 1000L

        /** Başka modla da değişmeyecek hatalar. */
        private val FINAL = setOf(
            DownloadError.HIZ_SINIRI, DownloadError.YAS, DownloadError.BOLGE, DownloadError.YOK,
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
    }
}

internal fun DownloadError.toKind(): ProblemKind = when (this) {
    DownloadError.AG_YOK -> ProblemKind.OFFLINE
    DownloadError.HIZ_SINIRI, DownloadError.BOT_KONTROLU -> ProblemKind.ONLINE_BUSY
    DownloadError.YAS, DownloadError.BOLGE, DownloadError.YOK, DownloadError.HENUZ_YOK -> ProblemKind.ONLINE_GONE
    DownloadError.ESLESMEDI -> ProblemKind.ONLINE_NO_MATCH
    DownloadError.MOTOR_YOK -> ProblemKind.ONLINE_ENGINE
    else -> ProblemKind.ONLINE_FAILED
}
