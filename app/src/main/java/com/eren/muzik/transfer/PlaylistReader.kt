package com.eren.muzik.transfer

import kotlinx.coroutines.delay
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.async
import com.eren.muzik.catalog.DeezerCatalog
import com.eren.muzik.net.Http
import com.eren.muzik.net.Json
import com.eren.muzik.net.JsonException
import com.eren.muzik.net.JsonObject
import java.io.IOException

/**
 * Paylaşılan bağlantıdan ya da metinden şarkı listesi. Hesap ve anahtar yok, dışarı yalnız listenin adresi gider.
 * Deezer'ın açık servisi vardır; Spotify ve Apple Music'te herkese açık sayfanın içindeki veri okunur, biçimi değişirse
 * [TransferProblem.PRIVATE] döner ve metin ya da CSV yolu kalır.
 */
class PlaylistReader(
    private val http: Http,
    private val deezer: DeezerCatalog,
    private val spotify: String = "https://open.spotify.com",
) {
    /** Birden çok bağlantı alt alta yazılmışsa hepsi tek listede toplanır. [progress] uzun sürerse kaçıncı şarkıda olduğu. */
    suspend fun read(text: String, progress: (done: Int, total: Int) -> Unit = { _, _ -> }): TransferList {
        val links = TransferLink.all(text)
        val songs = if (links.isEmpty()) TransferLink.songs(text).take(MOST) else emptyList()
        if (links.isEmpty() && songs.isEmpty()) return fromText(text)
        return try {
            if (songs.isNotEmpty()) return songs(songs, progress)
            val lists = links.map { link -> open(if (link is TransferLink.Short) TransferLink.find(http.get(link.url).url)?.takeIf { it !is TransferLink.Short } ?: throw TransferException(TransferProblem.UNKNOWN_LINK) else link) }
            lists.singleOrNull() ?: TransferList(lists.first().name, lists.flatMap { it.tracks }.distinct())
        } catch (e: TransferException) {
            throw e
        } catch (_: JsonException) {
            throw TransferException(TransferProblem.PRIVATE)
        } catch (_: IOException) {
            throw TransferException(TransferProblem.OFFLINE)
        }.also { if (it.tracks.isEmpty()) throw TransferException(TransferProblem.PRIVATE) }
    }

    private fun fromText(text: String): TransferList {
        val tracks = SongText.parse(text)
        if (tracks.isNotEmpty()) return TransferList("", tracks)
        throw TransferException(if ("://" in text) TransferProblem.UNKNOWN_LINK else TransferProblem.EMPTY)
    }

    private suspend fun open(link: TransferLink): TransferList = when (link) {
        is TransferLink.Deezer -> {
            val (name, tracks) = try {
                deezer.playlist(link.number)
            } catch (e: DeezerCatalog.RefusedException) {
                throw TransferException(TransferProblem.PRIVATE)
            }
            TransferList(name, tracks.map { TransferTrack(it.title, it.artist, it.durationMs, it) })
        }
        is TransferLink.Spotify -> parseSpotify(page("$spotify/embed/playlist/${link.id}"))
        is TransferLink.Apple -> parseApple(page(link.url))
        is TransferLink.Short -> throw TransferException(TransferProblem.UNKNOWN_LINK)
    }

    /** Her şarkının herkese açık küçük sayfası okunur. Kaldırılmış şarkı atlanır. */
    private suspend fun songs(ids: List<String>, progress: (Int, Int) -> Unit): TransferList {
        val tracks = ArrayList<TransferTrack>(ids.size)
        ids.chunked(TOGETHER).forEach { some ->
            progress(tracks.size, ids.size)
            tracks += coroutineScope { some.map { id -> async { song(id) } }.awaitAll() }.filterNotNull()
            delay(PAUSE_MS)
        }
        if (tracks.isEmpty()) throw TransferException(TransferProblem.PRIVATE)
        return TransferList("", tracks)
    }

    private suspend fun song(id: String): TransferTrack? {
        var wait = 2_000L
        while (true) {
            val answer = http.get("$spotify/embed/track/$id", limit = 2_000_000)
            if (answer.code == 200) return parseSong(answer.text)
            // Çok sorulunca beklemek gerekir; yarım liste vermektense yavaşlanır.
            if (answer.code != 429 && answer.code < 500) return null
            if (wait > 40_000) throw IOException("Spotify ${answer.code}")
            delay(wait)
            wait *= 2
        }
    }

    private suspend fun page(url: String): String {
        val answer = http.get(url, limit = 12_000_000)
        if (answer.code != 200) throw TransferException(TransferProblem.PRIVATE)
        return answer.text
    }

    companion object {
        /** Gömülü oynatıcı en çok bu kadar şarkı verir. */
        private const val SPOTIFY_MOST = 100
        /** Tek seferde okunan şarkı. */
        private const val MOST = 3_000
        private const val TOGETHER = 4
        private const val PAUSE_MS = 150L
        private val ON_APPLE = Regex("\\s+on\\s+Apple\\s+Music$|^Apple\\s+Music[’']t[ea]\\s+")
        private val TITLE = Regex("<meta property=\"og:title\" content=\"([^\"]*)\"")

        private fun script(html: String, id: String): String? {
            val at = html.indexOf("id=\"$id\"").takeIf { it >= 0 } ?: return null
            val from = html.indexOf('>', at) + 1
            return html.substring(from, html.indexOf("</script>", from).takeIf { it >= 0 } ?: return null)
        }

        private fun entity(html: String): JsonObject? =
            script(html, "__NEXT_DATA__")?.let { listOf("props", "pageProps", "state", "data", "entity").fold(Json.parse(it) as JsonObject?) { at, name -> at?.obj(name) } }

        internal fun parseSong(html: String): TransferTrack? {
            val song = entity(html) ?: return null
            return TransferTrack(song.text("name") ?: song.text("title") ?: return null, song.objects("artists").mapNotNull { it.text("name") }.joinToString(", "), song.long("duration") ?: 0)
        }

        internal fun parseSpotify(html: String): TransferList {
            val entity = entity(html) ?: throw TransferException(TransferProblem.PRIVATE)
            val tracks = entity.objects("trackList").mapNotNull { item ->
                TransferTrack(item.text("title") ?: return@mapNotNull null, item.text("subtitle").orEmpty().replace('\u00A0', ' '), item.long("duration") ?: 0)
            }
            return TransferList(entity.text("name") ?: entity.text("title").orEmpty(), tracks, partial = tracks.size >= SPOTIFY_MOST)
        }

        internal fun parseApple(html: String): TransferList {
            // Kökü dizi de nesne de olabiliyor.
            val root = Json.parse("""{"data":${script(html, "serialized-server-data") ?: throw TransferException(TransferProblem.PRIVATE)}}""")
            val tracks = mutableListOf<TransferTrack>()
            fun walk(value: Any?) {
                when (value) {
                    is List<*> -> value.forEach(::walk)
                    is JsonObject -> {
                        val title = value.text("title")
                        val artist = value.text("artistName")
                        val length = value.long("duration")
                        if (title != null && artist != null && length != null) tracks += TransferTrack(title, artist, length)
                        else value.names.forEach { name -> walk(value.obj(name) ?: value.list(name)) }
                    }
                }
            }
            walk(root)
            val name = TITLE.find(html)?.groupValues?.get(1).orEmpty().replace("&amp;", "&").replace("&#39;", "'").replace("&#x27;", "'").replace("&quot;", "\"").replace(ON_APPLE, "").trim()
            return TransferList(name, tracks.distinct())
        }
    }
}
