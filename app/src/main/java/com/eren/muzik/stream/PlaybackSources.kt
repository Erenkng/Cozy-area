package com.eren.muzik.stream

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import com.eren.muzik.data.OnlineUri
import kotlinx.coroutines.runBlocking
import java.io.File
import java.io.InterruptedIOException

/**
 * Oynatıcının okuduğu yer. Telefondaki dosya doğrudan açılır; ağa, motora ve önbelleğe hiç dokunulmaz. YouTube şarkısı
 * önbellekte tamsa oradan (internetsiz de), değilse ağdan gelir ve önbelleğe yazılır.
 */
@OptIn(UnstableApi::class)
class PlaybackSources(private val context: Context, resolver: () -> AudioResolver) : DataSource.Factory {
    /** Motor yalnız çevrimiçi şarkıda kurulur; bozulursa yerel çalma etkilenmez. */
    private val resolver by lazy(resolver)

    /** 128 kbps'de 80-100 şarkı; dolunca en eskisi silinir. Yalnız çevrimiçi çalınca kurulur. */
    private val cache by lazy {
        SimpleCache(File(context.cacheDir, "cevrimici"), LeastRecentlyUsedCacheEvictor(400L * 1024 * 1024), StandaloneDatabaseProvider(context))
    }

    override fun createDataSource(): DataSource = Router()

    private fun online(videoId: String, uri: Uri): DataSource {
        val key = uri.toString()
        val size = ContentMetadata.getContentLength(cache.getContentMetadata(key))
        val network = DataSource.Factory { OnlineDataSource(videoId, DefaultHttpDataSource.Factory().createDataSource(), { id, rejected -> resolver.resolve(id, rejected) }) }
        val complete = size > 0 && cache.isCached(key, 0, size)
        // Yarım kalan dosya başka biçimle tamamlanırsa bozulur; yalnız hep aynı olan 140 önbelleğe girer.
        if (!complete && resolve(videoId).format != CACHED_FORMAT) return network.createDataSource()
        return CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(network)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
            .createDataSource()
    }

    private fun resolve(videoId: String) = try {
        runBlocking { resolver.resolve(videoId) }
    } catch (_: InterruptedException) {
        throw InterruptedIOException()
    }

    private inner class Router : DataSource {
        private val listeners = mutableListOf<TransferListener>()
        private var active: DataSource? = null

        override fun addTransferListener(transferListener: TransferListener) {
            listeners += transferListener
        }

        override fun open(dataSpec: DataSpec): Long {
            val videoId = OnlineUri.videoId(dataSpec.uri.toString())
            val source = if (videoId != null) online(videoId, dataSpec.uri) else DefaultDataSource.Factory(context).createDataSource()
            listeners.forEach(source::addTransferListener)
            active = source
            return source.open(dataSpec)
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int = checkNotNull(active).read(buffer, offset, length)

        override fun getUri(): Uri? = active?.uri

        override fun getResponseHeaders(): Map<String, List<String>> = active?.responseHeaders.orEmpty()

        override fun close() {
            active?.close()
            active = null
        }
    }

    private companion object {
        const val CACHED_FORMAT = "140"
    }
}
