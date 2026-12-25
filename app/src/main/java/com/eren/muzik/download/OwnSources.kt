package com.eren.muzik.download

import com.eren.muzik.core.TextKey
import com.eren.muzik.net.Http
import com.eren.muzik.net.HttpResponse
import com.eren.muzik.net.Json
import com.eren.muzik.net.JsonException
import com.eren.muzik.transfer.TransferMatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.IOException
import java.net.URI
import java.net.URISyntaxException
import java.net.URLDecoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

enum class SourceKind {
    /** Subsonic dilini konuşan müzik sunucusu: Navidrome, Airsonic, Gonic, Jellyfin eklentisi. */
    SUBSONIC,

    /** İçindeki dosyaları listeleyen web klasörü. */
    FOLDER,
}

/** Kullanıcının eklediği kaynak. Parolası burada durmaz. */
data class OwnSource(val id: String, val kind: SourceKind, val url: String, val user: String) {
    /** Ekranda görünen adı. */
    val name: String get() = url.substringAfter("://").trimEnd('/')

    companion object {
        /** "ev.local:4533" yazılırsa başına uygun olanı eklenir. Adres değilse null. */
        fun address(typed: String): String? {
            val text = typed.trim().trimEnd('/')
            val full = if ("://" in text) text else (if (Http.isHome(text.substringBefore('/').substringBeforeLast(':', text.substringBefore('/')))) "http://" else "https://") + text
            val uri = try {
                URI(full)
            } catch (_: URISyntaxException) {
                return null
            }
            // Adresin içine yazılan parola ekranda ve ayarlarda açık dururdu.
            if (uri.scheme !in setOf("http", "https") || uri.host.isNullOrEmpty() || uri.userInfo != null || uri.rawQuery != null || uri.rawFragment != null) return null
            return full
        }

        fun save(sources: List<OwnSource>): String =
            sources.joinToString(",", """{"sources":[""", "]}") { """{"id":${Json.quote(it.id)},"kind":"${it.kind}","url":${Json.quote(it.url)},"user":${Json.quote(it.user)}}""" }

        fun restore(text: String?): List<OwnSource> = try {
            text?.let(Json::parse)?.objects("sources").orEmpty().mapNotNull { row ->
                val kind = SourceKind.entries.find { it.name == row.text("kind") } ?: return@mapNotNull null
                OwnSource(row.text("id") ?: return@mapNotNull null, kind, row.text("url") ?: return@mapNotNull null, row.text("user").orEmpty())
            }
        } catch (_: JsonException) {
            emptyList()
        }
    }
}

/** Kaynakta bulunan şarkı. [size] bilinmiyorsa 0. */
class SourceSong(val extension: String, val size: Long, val fetch: suspend (File, (Float) -> Unit) -> Unit)

enum class SourceProblem { ADDRESS, INSECURE, OFFLINE, LOGIN, WRONG_KIND, EMPTY }

class SourceException(val problem: SourceProblem) : IOException(problem.name)

/** Kaynaklardan şarkı bulur. Adres ve parola hata iletisine ve günlüğe yazılmaz. */
class OwnSources(private val http: Http, private val sources: suspend () -> List<OwnSource>, private val password: suspend (id: String) -> String?) {
    private class Entry(val url: String, val folder: String, val name: String)

    private val turn = Mutex()
    private val shelves = HashMap<String, Pair<Long, List<Entry>>>()

    /** Ulaşılamayan kaynak: evden uzaktayken her şarkıda yeniden beklenmesin. */
    private val away = ConcurrentHashMap<String, Long>()

    /** Eklendiği sırayla bakar. Birine ulaşılamazsa ötekine geçilir. */
    suspend fun find(wanted: LosslessWanted): SourceSong? {
        for (source in sources()) {
            if (System.nanoTime() - (away[source.id] ?: Long.MIN_VALUE / 2) < AWAY_NS) continue
            try {
                val secret = password(source.id).orEmpty()
                val song = if (source.kind == SourceKind.SUBSONIC) subsonic(source, secret, wanted) else folder(source, secret, wanted)
                if (song != null) return song
            } catch (_: SourceException) {
                continue
            } catch (_: JsonException) {
                continue
            } catch (_: IOException) {
                away[source.id] = System.nanoTime()
            }
        }
        return null
    }

    /** Kaydetmeden önce. Çalışmıyorsa [SourceException]. */
    suspend fun test(source: OwnSource, password: String) {
        if (source.url.startsWith("http://") && !Http.isHome(URI(source.url).host)) throw SourceException(SourceProblem.INSECURE)
        try {
            when (source.kind) {
                SourceKind.SUBSONIC -> ask(source, password, "ping")
                SourceKind.FOLDER -> if (list(source, password, most = 40).isEmpty()) throw SourceException(SourceProblem.EMPTY)
            }
        } catch (e: SourceException) {
            throw e
        } catch (_: JsonException) {
            throw SourceException(SourceProblem.WRONG_KIND)
        } catch (_: IOException) {
            throw SourceException(SourceProblem.OFFLINE)
        }
    }

    // --- Subsonic

    /** Parola gönderilmez; tuzla karılmış özeti gider. */
    private fun call(source: OwnSource, password: String, method: String, extra: String = ""): String {
        val salt = ByteArray(8).also(SecureRandom()::nextBytes).hex()
        val token = MessageDigest.getInstance("MD5").digest((password + salt).encodeToByteArray()).hex()
        return "${source.url}/rest/$method.view?u=${Http.encode(source.user)}&t=$token&s=$salt&v=1.13.0&c=Muzik&f=json$extra"
    }

    private suspend fun ask(source: OwnSource, password: String, method: String, extra: String = "") = http.get(call(source, password, method, extra)).let { answer ->
        if (answer.code == 401 || answer.code == 403) throw SourceException(SourceProblem.LOGIN)
        val body = Json.parse(answer.text).obj("subsonic-response") ?: throw SourceException(SourceProblem.WRONG_KIND)
        if (body.text("status") != "ok") throw SourceException(if (body.obj("error")?.int("code") in setOf(40, 41, 44, 50)) SourceProblem.LOGIN else SourceProblem.WRONG_KIND)
        body
    }

    private suspend fun subsonic(source: OwnSource, password: String, wanted: LosslessWanted): SourceSong? {
        val query = Http.encode("${wanted.artist} ${TransferMatcher.base(wanted.title)}")
        val found = ask(source, password, "search3", "&query=$query&songCount=20&albumCount=0&artistCount=0").obj("searchResult3")?.objects("song").orEmpty()
        val song = found.filter { it.text("id") != null && it.text("suffix")?.lowercase() in AUDIO && fits(wanted, it.text("title").orEmpty(), it.text("artist").orEmpty(), (it.long("duration") ?: 0) * 1000) }
            // Aynı şarkının kayıpsızı ve bit hızı yüksek olanı önce.
            .maxWithOrNull(compareBy({ it.text("suffix")?.lowercase() in LOSSLESS }, { it.int("bitRate") ?: 0 })) ?: return null
        val size = song.long("size") ?: 0
        return SourceSong(song.text("suffix").orEmpty().lowercase(), size) { to, onProgress ->
            // "download" dosyanın aslını verir; "stream" sunucuda dönüştürebilir.
            http.download(call(source, password, "download", "&id=${Http.encode(song.text("id").orEmpty())}"), to, size) { if (size > 0) onProgress(it.toFloat() / size) }
        }
    }

    // --- Web klasörü

    private suspend fun folder(source: OwnSource, password: String, wanted: LosslessWanted): SourceSong? {
        val entries = turn.withLock {
            val kept = shelves[source.id]?.takeIf { System.nanoTime() - it.first < KEEP_NS }
            kept?.second ?: list(source, password, MOST_PAGES).also { shelves[source.id] = System.nanoTime() to it }
        }
        val entry = entries.filter { named(it, wanted) }.minByOrNull { AUDIO.indexOf(it.name.substringAfterLast('.').lowercase()) } ?: return null
        return SourceSong(entry.name.substringAfterLast('.').lowercase(), 0) { to, _ -> http.download(entry.url, to, 0, headers = login(source, password)) {} }
    }

    /** "Sanatçı - Ad.flac", "01 Ad.flac" (sanatçı klasör adında) ya da ikisi birden. */
    private fun named(entry: Entry, wanted: LosslessWanted): Boolean {
        val artist = TextKey.norm(wanted.artist)
        val title = TextKey.norm(TransferMatcher.base(wanted.title))
        val plain = entry.name.substringBeforeLast('.').replace(LEADING, "")
        val parts = plain.split(" - ").map(String::trim)
        if (!TransferMatcher.sameVersion(wanted.title, plain)) return false
        val last = TextKey.norm(TransferMatcher.base(parts.last().replace(LEADING, "")))
        val near = " " + TextKey.norm(entry.folder + " " + parts.dropLast(1).joinToString(" ")) + " "
        return artist.isNotEmpty() && last == title && " $artist " in near
    }

    /** Alt klasörlere iner; klasörün dışına çıkmaz. */
    private suspend fun list(source: OwnSource, password: String, most: Int): List<Entry> {
        val root = source.url.trimEnd('/') + "/"
        val waiting = ArrayDeque(listOf(root to 0))
        val seen = hashSetOf(root)
        val found = ArrayList<Entry>()
        var pages = 0
        while (waiting.isNotEmpty() && pages < most && found.size < MOST_SONGS) {
            val (page, depth) = waiting.removeFirst()
            val answer = http.get(page, login(source, password))
            if (answer.code == 401 || answer.code == 403) throw SourceException(SourceProblem.LOGIN)
            if (answer.code != 200) if (pages == 0) throw SourceException(SourceProblem.WRONG_KIND) else continue
            pages++
            for (link in links(page, answer)) {
                if (!link.startsWith(root) || !seen.add(link)) continue
                val path = readable(link.removePrefix(root))
                if (link.endsWith("/")) {
                    if (depth < MOST_DEPTH) waiting += link to depth + 1
                } else if (path.substringAfterLast('.').lowercase() in AUDIO) {
                    found += Entry(link, readable(root.substringAfter("://")) + path.substringBeforeLast('/', ""), path.substringAfterLast('/'))
                }
            }
        }
        return found
    }

    private fun links(page: String, answer: HttpResponse): List<String> = HREF.findAll(answer.text).mapNotNull { match ->
        val raw = match.groupValues[1].ifEmpty { match.groupValues[2] }.replace("&amp;", "&")
        if (raw.isEmpty() || raw.startsWith("?") || raw.startsWith("#")) return@mapNotNull null
        try {
            URI(page).resolve(URI(raw.replace(" ", "%20"))).normalize().toString().substringBefore('?')
        } catch (_: URISyntaxException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }.toList()

    private fun login(source: OwnSource, password: String): Map<String, String> =
        if (source.user.isEmpty()) emptyMap() else mapOf("Authorization" to "Basic " + Base64.getEncoder().encodeToString("${source.user}:$password".encodeToByteArray()))

    private fun readable(path: String): String = try {
        URLDecoder.decode(path.replace("+", "%2B"), "UTF-8")
    } catch (_: IllegalArgumentException) {
        path
    }

    private fun fits(wanted: LosslessWanted, title: String, artist: String, durationMs: Long): Boolean {
        val theirs = " ${TextKey.norm(artist)} "
        return TextKey.norm(TransferMatcher.base(title)) == TextKey.norm(TransferMatcher.base(wanted.title)) && TransferMatcher.sameVersion(wanted.title, title) &&
            " ${TextKey.norm(wanted.artist)} " in theirs && (durationMs == 0L || wanted.durationMs == 0L || abs(durationMs - wanted.durationMs) <= SAME_MS)
    }

    private fun ByteArray.hex() = joinToString("") { "%02x".format(it) }

    companion object {
        /** İyiden kötüye. */
        private val AUDIO = listOf("flac", "wav", "opus", "m4a", "ogg", "mp3", "aac")
        private val LOSSLESS = setOf("flac", "wav")
        private val HREF = Regex("<a\\s[^>]*href\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)')", RegexOption.IGNORE_CASE)
        private val LEADING = Regex("^\\s*\\d{1,3}[\\s._-]+")
        private const val SAME_MS = 3_000
        private const val MOST_PAGES = 400
        private const val MOST_SONGS = 20_000
        private const val MOST_DEPTH = 4
        private const val AWAY_NS = 5 * 60 * 1_000_000_000L
        private const val KEEP_NS = 15 * 60 * 1_000_000_000L
    }
}
