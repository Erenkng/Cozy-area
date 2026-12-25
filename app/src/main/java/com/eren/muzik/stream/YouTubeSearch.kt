package com.eren.muzik.stream

import com.eren.muzik.net.Http
import com.eren.muzik.data.CatalogList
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

    suspend fun search(text: String, limit: Int): List<YouTubeVideo> = videos("ytsearch$limit:$text")

    /** Listenin ilk 200 videosu. */
    suspend fun playlist(id: String): List<YouTubeVideo> = videos("https://www.youtube.com/playlist?list=$id")

    /** YouTube'un bu videodan yaptığı mix; ilki videonun kendisidir. Giriş gerektirmez. */
    suspend fun mix(id: String): List<YouTubeVideo> = videos("https://www.youtube.com/watch?v=$id&list=RD$id", YtDlpCommand.search(cacheDir, MIX_SIZE))

    /** Adı [text]'e uyan herkese açık listeler. */
    suspend fun lists(text: String): List<CatalogList> =
        run("https://www.youtube.com/results?search_query=${Http.encode(text)}&sp=EgIQAw%253D%253D", YtDlpCommand.lists(cacheDir), ::parseList)

    private suspend fun videos(target: String, command: List<String> = YtDlpCommand.search(cacheDir)): List<YouTubeVideo> = run(target, command, ::parse)

    private suspend fun <T> run(target: String, command: List<String>, parse: (String) -> T?): List<T> {
        val lines = mutableListOf<String>()
        try {
            motor.ready()
            withTimeout(45_000) {
                motor.use { runner ->
                    runner.quick(command + target, "ara-${count.incrementAndGet()}") { synchronized(lines) { lines += it } }
                }
            }
        } catch (_: MotorException) {
            throw SearchException(DownloadError.MOTOR_YOK)
        } catch (_: TimeoutCancellationException) {
            throw SearchException(DownloadError.ZAMAN_ASIMI)
        }
        val output = synchronized(lines) { lines.toList() }
        val found = output.mapNotNull(parse)
        if (found.isEmpty() && output.any { it.startsWith("ERROR:") }) throw SearchException(ErrorMap.classify(output))
        return found
    }

    companion object {
        private const val MIX_SIZE = 50

        /** Listenin kimliği "PL…", "OLAK…" ya da "RDCLAK…"; kanallar ve kişiye özel listeler alınmaz. */
        internal fun parseList(line: String): CatalogList? {
            if (!line.startsWith("LISTE|")) return null
            val json = try {
                Json.parse(line.substringAfter('|'))
            } catch (_: JsonException) {
                return null
            }
            val id = json.text("id")?.takeIf { LIST.matches(it) } ?: return null
            // Resimler küçükten büyüğe sıralıdır.
            val image = json.objects("thumbnails").mapNotNull { it.text("url") }.lastOrNull { it.startsWith("https://i.ytimg.com/") }
            return CatalogList(id, json.text("title") ?: return null, image, json.text("channel") ?: json.text("uploader"))
        }

        private val LIST = Regex("(?:PL|OLAK5uy_|RDCLAK5uy_)[\\w-]{10,60}")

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
