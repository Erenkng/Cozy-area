package com.eren.muzik.stream

import java.util.concurrent.ConcurrentHashMap
import com.eren.muzik.data.LibraryRepo
import com.eren.muzik.catalog.FreeSource
import com.eren.muzik.data.OnlineUri
import com.eren.muzik.download.DownloadError
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Katalog şarkısının YouTube videosunu bulur ve şarkının satırına yazar; ikinci kez aranmaz. */
class VideoLocator(private val library: LibraryRepo, private val search: YouTubeSearch) {
    private val turns = ConcurrentHashMap<String, Mutex>()

    /** Aynı video başka satırda kayıtlıysa buraya yazılamaz; bellekte durur. */
    private val found = ConcurrentHashMap<String, String>()

    /** Aramadan: bilinmiyorsa null. */
    suspend fun known(key: String): String? = if (!OnlineUri.isCatalog(key) || FreeSource.of(key) != null) key else found[key] ?: library.onlineRow(OnlineUri.of(key))?.videoId

    /** [key] zaten video kimliğiyse kendisi. Bulunamazsa [SearchException]. */
    suspend fun videoId(key: String): String {
        if (!OnlineUri.isCatalog(key) || FreeSource.of(key) != null) return key
        return turns.computeIfAbsent(key) { Mutex() }.withLock {
            found[key]?.let { return@withLock it }
            val song = library.onlineRow(OnlineUri.of(key)) ?: throw SearchException(DownloadError.ESLESMEDI)
            song.videoId?.let { return@withLock it }
            val videos = search.search(listOfNotNull(song.artist, song.title).joinToString(" "), limit = 12)
            val video = VideoMatcher.pick(song.title, song.artist, song.durationMs, videos) ?: throw SearchException(DownloadError.ESLESMEDI)
            found[key] = video.id
            library.setVideo(song.id, video.id)
            video.id
        }
    }
}
