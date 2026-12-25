package com.eren.muzik.data

import com.eren.muzik.core.Clock
import com.eren.muzik.data.db.DownloadDao
import com.eren.muzik.data.db.DownloadEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/** İndirilmesi istenen şarkı. [videoId] katalog anahtarı da olabilir; videosu inerken bulunur. */
data class DownloadRequest(val videoId: String, val title: String, val channel: String?, val thumbnail: String?)

enum class EnqueueResult { ADDED, ALREADY_QUEUED, ALREADY_OWNED }

enum class DownloadQuality {
    /** AAC (m4a): her cihazda açılır, kapağı dosyanın içindedir. */
    COMPATIBLE,

    /** Opus: YouTube'un verdiği en iyi ses. */
    HIGH,

    /** Açık arşivde gerçek kayıpsızı varsa FLAC, yoksa [HIGH]. */
    LOSSLESS,
}

/** Veritabanındaki durum. Hangi adımda olduğu yalnız bellektedir; kesilen iş zaten baştan sıraya girer. */
enum class DownloadState { QUEUED, ACTIVE, WAITING_NETWORK, WAITING_RETRY, DONE, FAILED }

data class DownloadItem(
    val id: String,
    val videoId: String,
    val title: String,
    val channel: String?,
    val thumbnail: String?,
    val state: DownloadState,
    /** DownloadError adı. */
    val error: String?,
    val log: String?,
    val retryAt: Long?,
    val songId: Long?,
    /** Kitaplıktaki kapağı; listeden indirilen katalog şarkısının [thumbnail] adresi yoktur. */
    val coverKey: String? = null,
    val coverColor: Int? = null,
)

/** Sıradaki iş. [url] boşsa katalog şarkısıdır, videosu önce bulunur. [attempt]: ağ yüzünden kaç kez kesildi. */
data class DownloadJob(val id: String, val videoId: String, val url: String, val title: String, val channel: String?, val attempt: Int)

/** İndirme motorunun kuyruktan istedikleri. Hatalar DownloadError adıyla. Testte sahtesi kullanılır. */
interface DownloadStore {
    /** Uygulama ölünce yarım kalan işi sırasına döndürür. */
    suspend fun recover()
    suspend fun next(): DownloadJob?

    /** Bütün kuyruğun bekleyeceği an; yoksa null. */
    suspend fun waitUntil(): Long?
    suspend fun unfinishedIds(): Set<String>
    suspend fun started(id: String, mode: String)
    suspend fun requeue(id: String)
    suspend fun waitNetwork(id: String, error: String)
    suspend fun waitRetry(id: String, error: String, until: Long)
    suspend fun fail(id: String, error: String, log: String)
    suspend fun done(id: String, songId: Long)
    suspend fun remove(id: String)
}

/** İndirme kuyruğu. */
class DownloadRepo(private val dao: DownloadDao, private val clock: Clock) : DownloadStore {
    val items: Flow<List<DownloadItem>> = dao.observe().map { rows ->
        rows.map { (row, coverKey, coverColor) ->
            DownloadItem(
                row.id, row.videoId, row.title, row.channelTitle, row.thumbUrl,
                DownloadState.entries.find { it.name == row.state } ?: DownloadState.QUEUED,
                row.errorCode, row.errorLog, row.retryAt, row.songId, coverKey, coverColor,
            )
        }
    }

    /** Kütüphanede ya da sırada olan videolar; düğmesi tik gösterir. */
    val known: Flow<Set<String>> = combine(dao.observeOwned(), items) { owned, rows ->
        owned.toSet() + rows.filter { if (it.state == DownloadState.DONE) it.songId != null else it.state != DownloadState.FAILED }.map { it.videoId }
    }

    suspend fun enqueue(request: DownloadRequest): EnqueueResult {
        if (songOf(request.videoId) != null) return EnqueueResult.ALREADY_OWNED
        val now = clock.wallMs()
        // Biten ya da hatalı eski satır varsa (şarkı silinmiş olabilir) yerini yenisi alır.
        dao.removeFinished(request.videoId)
        val row = DownloadEntity(
            // Aynı zamanda klasör adı.
            id = "d-${request.videoId.replace('/', '-')}",
            videoId = request.videoId,
            url = if (OnlineUri.isCatalog(request.videoId)) "" else "https://www.youtube.com/watch?v=${request.videoId}",
            title = request.title,
            channelTitle = request.channel,
            thumbUrl = request.thumbnail,
            state = DownloadState.QUEUED.name,
            retryAt = null,
            errorCode = null,
            errorLog = null,
            songId = null,
            createdAt = now,
            updatedAt = now,
        )
        return if (dao.insert(row) == -1L) EnqueueResult.ALREADY_QUEUED else EnqueueResult.ADDED
    }

    /** Telefonda duran şarkı; yoksa null. */
    suspend fun songOf(videoId: String): Long? = dao.songOf(videoId)

    suspend fun retry(id: String) = dao.reset(id, clock.wallMs())

    suspend fun clearFinished() = dao.clearDone()

    override suspend fun recover() = dao.recover(clock.wallMs())
    override suspend fun next() = dao.next()?.let { DownloadJob(it.id, it.videoId, it.url, it.title, it.channelTitle, it.attempt) }
    override suspend fun waitUntil() = dao.waitUntil(clock.wallMs())
    override suspend fun unfinishedIds() = dao.unfinishedIds().toSet()
    override suspend fun started(id: String, mode: String) = dao.start(id, mode, clock.wallMs())
    override suspend fun requeue(id: String) = dao.setState(id, DownloadState.QUEUED.name, null, null, clock.wallMs())
    override suspend fun waitNetwork(id: String, error: String) = dao.waitNetwork(id, error, clock.wallMs())
    override suspend fun waitRetry(id: String, error: String, until: Long) =
        dao.setState(id, DownloadState.WAITING_RETRY.name, error, until, clock.wallMs())
    override suspend fun fail(id: String, error: String, log: String) = dao.fail(id, error, log, clock.wallMs())
    override suspend fun done(id: String, songId: Long) = dao.done(id, songId, clock.wallMs())
    override suspend fun remove(id: String) = dao.remove(id)
}
