package com.eren.muzik.radio

import com.eren.muzik.data.CatalogList
import com.eren.muzik.data.LibraryRepo
import com.eren.muzik.data.OnlineUri
import com.eren.muzik.stream.OnlineSongs
import com.eren.muzik.stream.SearchException
import com.eren.muzik.stream.VideoLocator
import com.eren.muzik.stream.VideoMatcher
import com.eren.muzik.stream.YouTubeSearch
import com.eren.muzik.youtube.YouTubeVideo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Mix'in gerçek kaynağı. YouTube'a girişsiz, motorla gidilir. */
class RadioLibrary(
    private val library: LibraryRepo,
    /** Motor ilk istekte kurulur; oynatma servisi açılırken onu beklemez. */
    findYouTube: () -> YouTubeSearch,
    findLocator: () -> VideoLocator,
    private val onlineSongs: OnlineSongs,
    private val connected: suspend () -> Boolean,
    private val scope: CoroutineScope,
) : RadioSource {
    private val youTube by lazy(findYouTube)
    private val locator by lazy(findLocator)

    override suspend fun online() = connected()

    override suspend fun video(songId: Long): String? {
        val song = library.song(songId).first() ?: return null
        return try {
            OnlineUri.key(song.mediaUri)?.let { locator.videoId(it) } ?: VideoMatcher.pick(
                song.title, song.artist, song.durationMs, youTube.search(listOfNotNull(song.artist, song.title).joinToString(" "), limit = 12),
            )?.id
        } catch (_: SearchException) {
            null
        }
    }

    override suspend fun key(songId: Long): String? = library.song(songId).first()?.let { RadioPick.key(it.title, it.artist) }
    override suspend fun around(videoId: String): List<YouTubeVideo> = youTube.mix(videoId)
    override suspend fun lists(text: String): List<CatalogList> = youTube.lists(text)
    override suspend fun list(id: String): List<YouTubeVideo> = youTube.playlist(id)
    override suspend fun search(text: String): List<YouTubeVideo> = youTube.search(text, limit = 5)

    override suspend fun save(videos: List<YouTubeVideo>): List<Long> = onlineSongs.save(videos).also { ids ->
        // Kapaklar müziği bekletmez.
        scope.launch { onlineSongs.smallCovers(videos, ids) }
    }
}
