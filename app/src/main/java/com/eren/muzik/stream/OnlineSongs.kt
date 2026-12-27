package com.eren.muzik.stream

import kotlinx.coroutines.delay
import com.eren.muzik.net.CoverSize
import com.eren.muzik.net.DataSaver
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
    private val saver: suspend () -> DataSaver,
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
        val side = saver().coverSide
        if (side <= 0) return false
        // Zaten net olan yeniden inmez.
        val sharp = song.coverKey?.takeIf { it.isNotEmpty() }?.let { kept -> withContext(Dispatchers.IO) { covers.side(kept) >= minOf(side, 1_000) * 0.95 && !covers.isPoor(kept) } } == true
        if (sharp) {
            upgraded += songId
            return false
        }
        for (url in largeUrls(key, song, side).flatMap { CoverSize.tries(it, side) }.distinct()) {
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

    /** Kitaplıktaki çevrimiçi şarkıların küçük kalmış kapakları; en çok [most] şarkı. */
    suspend fun sharpen(most: Int) {
        val small = withContext(Dispatchers.IO) { library.songs("").first().filter { it.online && !it.coverKey.isNullOrEmpty() && covers.side(it.coverKey) < SHARP } }
        for (song in small.take(most)) {
            largeCover(song.id)
            delay(400)
        }
    }

    private suspend fun largeUrls(key: String, song: PlayableSong, side: Int): List<String> = when {
        !OnlineUri.isCatalog(key) -> listOfNotNull(
            try {
                findCover(song)
            } catch (_: IOException) {
                null
            },
        ) + listOf("maxresdefault", "hq720", "mqdefault").drop(if (side >= 800) 0 else if (side >= 500) 1 else 2).map { "https://i.ytimg.com/vi/$key/$it.jpg" }
        key.startsWith("deezer/") -> try {
            listOfNotNull(deezer.coverOf(key.substringAfter('/')))
        } catch (_: IOException) {
            emptyList()
        }
        else -> listOfNotNull(coverUrls[key])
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

    private companion object {
        /** Bundan küçük kapak tam ekranda bulanık durur, piksel. */
        const val SHARP = 640
    }
}
