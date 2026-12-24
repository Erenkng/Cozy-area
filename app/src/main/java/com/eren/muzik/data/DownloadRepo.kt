package com.eren.muzik.data

import com.eren.muzik.core.Clock
import com.eren.muzik.data.db.DownloadEntity
import com.eren.muzik.data.db.YouTubeDao
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/** İndirilmesi istenen video. */
data class DownloadRequest(val videoId: String, val title: String, val channel: String?, val thumbnail: String?)

enum class EnqueueResult { ADDED, ALREADY_QUEUED, ALREADY_OWNED }

data class DownloadItem(val id: String, val videoId: String, val title: String, val channel: String?, val thumbnail: String?, val state: String)

/** İndirme kuyruğu. İndirmenin kendisi Aşama 5'te. */
class DownloadRepo(private val dao: YouTubeDao, private val clock: Clock) {
    val items: Flow<List<DownloadItem>> = dao.observeDownloads()
        .map { rows -> rows.map { DownloadItem(it.id, it.videoId, it.title, it.channelTitle, it.thumbUrl, it.state) } }

    /** Kütüphanede ya da sırada olan videolar; düğmesi tik gösterir. */
    val known: Flow<Set<String>> = combine(dao.observeOwned(), dao.observeDownloads()) { owned, queued -> owned.toSet() + queued.map { it.videoId } }

    suspend fun enqueue(request: DownloadRequest): EnqueueResult {
        if (dao.songOf(request.videoId) != null) return EnqueueResult.ALREADY_OWNED
        val now = clock.wallMs()
        val row = DownloadEntity(
            id = "d-${request.videoId}",
            videoId = request.videoId,
            url = "https://www.youtube.com/watch?v=${request.videoId}",
            title = request.title,
            channelTitle = request.channel,
            thumbUrl = request.thumbnail,
            state = QUEUED,
            retryAt = null,
            errorCode = null,
            errorLog = null,
            songId = null,
            createdAt = now,
            updatedAt = now,
        )
        return if (dao.enqueue(row) == -1L) EnqueueResult.ALREADY_QUEUED else EnqueueResult.ADDED
    }

    suspend fun remove(id: String) = dao.removeDownload(id)

    private companion object {
        const val QUEUED = "QUEUED"
    }
}
