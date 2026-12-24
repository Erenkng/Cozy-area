package com.eren.muzik.transfer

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
    suspend fun read(text: String): TransferList {
        val link = TransferLink.find(text) ?: return fromText(text)
        return try {
            open(if (link is TransferLink.Short) TransferLink.find(http.get(link.url).url)?.takeIf { it !is TransferLink.Short } ?: throw TransferException(TransferProblem.UNKNOWN_LINK) else link)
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

    private suspend fun page(url: String): String {
        val answer = http.get(url, limit = 12_000_000)
        if (answer.code != 200) throw TransferException(TransferProblem.PRIVATE)
        return answer.text
    }

    companion object {
        /** Gömülü oynatıcı en çok bu kadar şarkı verir. */
        private const val SPOTIFY_MOST = 100
        private val ON_APPLE = Regex("\\s+on\\s+Apple\\s+Music$|^Apple\\s+Music[’']t[ea]\\s+")
        private val TITLE = Regex("<meta property=\"og:title\" content=\"([^\"]*)\"")

        private fun script(html: String, id: String): String? {
            val at = html.indexOf("id=\"$id\"").takeIf { it >= 0 } ?: return null
            val from = html.indexOf('>', at) + 1
            return html.substring(from, html.indexOf("</script>", from).takeIf { it >= 0 } ?: return null)
        }

        internal fun parseSpotify(html: String): TransferList {
            val root = Json.parse(script(html, "__NEXT_DATA__") ?: throw TransferException(TransferProblem.PRIVATE))
            val entity = listOf("props", "pageProps", "state", "data", "entity").fold(root as JsonObject?) { at, name -> at?.obj(name) }
                ?: throw TransferException(TransferProblem.PRIVATE)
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
