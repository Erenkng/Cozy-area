package com.eren.muzik.stream

import com.eren.muzik.data.PlayableSong
import com.eren.muzik.catalog.DeezerCatalog
import com.eren.muzik.core.Clock
import com.eren.muzik.core.TitleRules
import com.eren.muzik.data.CoverResult
import com.eren.muzik.data.LibraryRepo
import com.eren.muzik.data.OnlineSong
import com.eren.muzik.data.OnlineUri
import com.eren.muzik.library.CoverStore
import com.eren.muzik.net.Http
import com.eren.muzik.youtube.Thumbnails
import com.eren.muzik.youtube.YouTubeVideo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.IOException

/** YouTube videolarını çalınabilir şarkıya çevirir ve kapaklarını hazırlar. */
class OnlineSongs(
    private val library: LibraryRepo,
    private val covers: CoverStore,
    private val thumbnails: Thumbnails,
    private val http: Http,
    private val deezer: DeezerCatalog,
    private val clock: Clock,
    /** YouTube şarkısının albüm kapağı katalogda; kesin eşleşme yoksa null. Video resminde kapak çoğu zaman çerçeve içinde küçüktür. */
    private val findCover: suspend (PlayableSong) -> String?,
) {
    private val upgraded = HashSet<Long>()
    private val coverUrls = HashMap<String, String?>()

    /** Şarkı kimlikleri, [videos] sırasında. Zaten indirilmişse telefondaki şarkının kimliği. */
    suspend fun save(videos: List<YouTubeVideo>): List<Long> = library.saveOnline(
        videos.map { video ->
            coverUrls[video.id] = video.thumbnail
            // Katalogda ad ve sanatçı zaten ayrıdır.
            if (OnlineUri.isCatalog(video.id)) {
                return@map OnlineSong(video.id, video.title, video.title, video.channel, null, video.durationMs ?: 0, video.album)
            }
            val names = TitleRules.split(video.title, video.channel.orEmpty())
            OnlineSong(video.id, names.title, video.title, names.artist.ifEmpty { null }, video.channel, video.durationMs ?: 0)
        },
        clock.wallMs(),
    )

    /** Listede görünen küçük resimler; çoğu ekranda gösterildiği için zaten telefonda. */
    suspend fun smallCovers(videos: List<YouTubeVideo>, ids: List<Long>) = videos.zip(ids).forEach { (video, id) ->
        val song = library.song(id).first()
        if (song == null || song.coverKey != null || !song.online) return@forEach
        val bytes = video.thumbnail?.let { thumbnails.file(it) }?.let { file -> withContext(Dispatchers.IO) { file.readBytes() } }
        if (bytes != null) setCover(id, bytes)
    }

    /** Çalmaya başlayan şarkının büyük kapağı. Değiştiyse true. */
    suspend fun largeCover(songId: Long): Boolean {
        val song = library.song(songId).first() ?: return false
        val key = OnlineUri.key(song.mediaUri) ?: return false
        if (songId in upgraded) return false
        for (url in largeUrls(key, song)) {
            val answer = try {
                http.get(url, limit = 3_000_000)
            } catch (_: IOException) {
                return false
            }
            if (answer.code == 200) {
                upgraded += songId
                return setCover(songId, answer.body)
            }
        }
        return false
    }

    private suspend fun largeUrls(key: String, song: PlayableSong): List<String> = when {
        !OnlineUri.isCatalog(key) -> listOfNotNull(
            try {
                findCover(song)
            } catch (_: IOException) {
                null
            },
        ) + listOf("maxresdefault", "hq720", "mqdefault").map { "https://i.ytimg.com/vi/$key/$it.jpg" }
        key.startsWith("deezer/") -> try {
            listOfNotNull(deezer.coverOf(key.substringAfter('/')))
        } catch (_: IOException) {
            emptyList()
        }
        else -> listOfNotNull(coverUrls[key]?.replace("300x300", "1000x1000"))
    }

    private suspend fun setCover(songId: Long, bytes: ByteArray): Boolean {
        val cover = try {
            // Şarkı videolarında albüm kapağı karenin ortasındadır, yanları bulanık dolgudur.
            withContext(Dispatchers.IO) { covers.makeFrom(bytes, square = true) }
        } catch (_: IOException) {
            null
        } ?: return false
        library.setCovers(listOf(CoverResult(songId, cover.key, cover.color)))
        return true
    }
}
