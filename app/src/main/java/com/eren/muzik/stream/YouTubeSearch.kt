package com.eren.muzik.stream

import com.eren.muzik.download.DownloadError
import com.eren.muzik.download.ErrorMap
import com.eren.muzik.download.Motor
import com.eren.muzik.download.MotorException
import com.eren.muzik.download.YtDlpCommand
import com.eren.muzik.net.Json
import com.eren.muzik.net.JsonException
import com.eren.muzik.youtube.YouTubeVideo
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

class SearchException(val error: DownloadError) : Exception("Arama olmadı: $error")

/** YouTube'da anahtarsız arama; motorla yapılır, arama hakkı harcamaz. Videoları tek tek açmaz, yalnız listeyi okur. */
class YouTubeSearch(private val motor: Motor, private val cacheDir: File) {
    private val count = AtomicInteger()

    suspend fun search(text: String, limit: Int): List<YouTubeVideo> = run("ytsearch$limit:$text")

    /** Listenin ilk 200 videosu. */
    suspend fun playlist(id: String): List<YouTubeVideo> = run("https://www.youtube.com/playlist?list=$id")

    private suspend fun run(target: String): List<YouTubeVideo> {
        val lines = mutableListOf<String>()
        try {
            motor.ready()
            withTimeout(45_000) {
                motor.use { runner ->
                    runner.quick(YtDlpCommand.search(cacheDir) + target, "ara-${count.incrementAndGet()}") { synchronized(lines) { lines += it } }
                }
            }
        } catch (_: MotorException) {
            throw SearchException(DownloadError.MOTOR_YOK)
        } catch (_: TimeoutCancellationException) {
            throw SearchException(DownloadError.ZAMAN_ASIMI)
        }
        val output = synchronized(lines) { lines.toList() }
        val videos = output.mapNotNull(::parse)
        if (videos.isEmpty() && output.any { it.startsWith("ERROR:") }) throw SearchException(ErrorMap.classify(output))
        return videos
    }

    companion object {
        internal fun parse(line: String): YouTubeVideo? {
            if (!line.startsWith("VIDEO|")) return null
            val json = try {
                Json.parse(line.substringAfter('|'))
            } catch (_: JsonException) {
                return null
            }
            val id = json.text("id")?.takeIf { it.length == 11 } ?: return null
            return YouTubeVideo(
                id = id,
                title = json.text("title") ?: return null,
                channel = json.text("channel") ?: json.text("uploader"),
                thumbnail = "https://i.ytimg.com/vi/$id/mqdefault.jpg",
                durationMs = json.double("duration")?.times(1000)?.toLong(),
                available = json.text("live_status") !in setOf("is_live", "is_upcoming"),
            )
        }
    }
}
