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
import com.eren.muzik.data.OnlineQuality
import com.eren.muzik.data.OnlineUri
import com.eren.muzik.player.OnlineAudioException
import kotlinx.coroutines.runBlocking
import java.io.File
import java.io.InterruptedIOException

/**
 * Oynatıcının okuduğu yer. Telefondaki dosya doğrudan açılır; ağa, motora ve önbelleğe hiç dokunulmaz. YouTube şarkısı
 * önbellekte tamsa oradan (internetsiz de), değilse ağdan gelir ve önbelleğe yazılır.
 */
@OptIn(UnstableApi::class)
class PlaybackSources(
    private val context: Context,
    /** Şu anki ağın ayarı. */
    private val quality: suspend () -> OnlineQuality,
    /** Katalog anahtarından video kimliği. */
    private val locate: suspend (key: String) -> String,
    resolver: () -> AudioResolver,
) : DataSource.Factory {
    /** Motor yalnız çevrimiçi şarkıda kurulur; bozulursa yerel çalma etkilenmez. */
    private val resolver by lazy(resolver)

    /** En yüksek kalitede yaklaşık 80 şarkı; dolunca en eskisi silinir. Yalnız çevrimiçi çalınca kurulur. */
    private val cache by lazy {
        SimpleCache(File(context.cacheDir, "cevrimici"), LeastRecentlyUsedCacheEvictor(400L * 1024 * 1024), StandaloneDatabaseProvider(context))
    }

    override fun createDataSource(): DataSource = Router()

    private fun online(source: String): DataSource {
        val videoId = runBlockingOrStop {
            try {
                locate(source)
            } catch (e: SearchException) {
                throw OnlineAudioException(e.error.toKind())
            }
        }
        val uri = OnlineUri.of(videoId)
        // Tamamı telefondaysa hangi kalitede olduğu önemsiz; internet ve bekleme gerekmez.
        val complete = cache.keys.firstOrNull { it.startsWith("$uri|") && isComplete(it) }
        val choice = runBlockingOrStop { quality() }
        // Farklı biçimlerin parçaları karışmasın diye önbellek anahtarında biçim de var.
        val key = complete ?: "$uri|${runBlockingOrStop { resolver.resolve(videoId, choice) }.format}"
        return CacheDataSource.Factory()
            .setCache(cache)
            .setCacheKeyFactory { key }
            .setUpstreamDataSourceFactory {
                OnlineDataSource(videoId, DefaultHttpDataSource.Factory().createDataSource(), { id, rejected -> resolver.resolve(id, choice, rejected) })
            }
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
            .createDataSource()
    }

    private fun isComplete(key: String): Boolean {
        val size = ContentMetadata.getContentLength(cache.getContentMetadata(key))
        return size > 0 && cache.isCached(key, 0, size)
    }

    private fun <T> runBlockingOrStop(action: suspend () -> T): T = try {
        runBlocking { action() }
    } catch (_: InterruptedException) {
        // Kullanıcı başka şarkıya geçti.
        throw InterruptedIOException()
    }

    private inner class Router : DataSource {
        private val listeners = mutableListOf<TransferListener>()
        private var active: DataSource? = null

        override fun addTransferListener(transferListener: TransferListener) {
            listeners += transferListener
        }

        override fun open(dataSpec: DataSpec): Long {
            val key = OnlineUri.key(dataSpec.uri.toString())
            val source = if (key != null) online(key) else DefaultDataSource.Factory(context).createDataSource()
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
}
