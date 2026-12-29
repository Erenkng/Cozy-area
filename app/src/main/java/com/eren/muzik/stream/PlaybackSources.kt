package com.eren.muzik.stream

import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import com.eren.muzik.library.SavedAudio
import androidx.media3.common.C
import android.media.MediaDataSource
import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.core.net.toUri
import com.eren.muzik.catalog.FreeAudio
import com.eren.muzik.catalog.FreeSource
import com.eren.muzik.player.ProblemKind
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import com.eren.muzik.data.OnlineQuality
import com.eren.muzik.data.OnlineUri
import com.eren.muzik.player.OnlineAudioException
import kotlinx.coroutines.runBlocking
import java.io.File
import java.io.IOException
import java.io.InterruptedIOException
import java.util.concurrent.ConcurrentHashMap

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
    /** Videosu daha önce bulunduysa kimliği; aramaz. */
    private val known: suspend (key: String) -> String?,
    /** Audius ve Jamendo şarkısının adresi. */
    private val free: suspend (key: String) -> FreeAudio?,
    /** YouTube vermeyince aynı şarkının oradaki anahtarı; emin olunamazsa null. */
    private val elsewhere: suspend (key: String) -> String?,
    resolver: () -> AudioResolver,
) : DataSource.Factory, SavedAudio {
    /** Motor yalnız çevrimiçi şarkıda kurulur; bozulursa yerel çalma etkilenmez. */
    private val resolver by lazy(resolver)

    /** En yüksek kalitede yaklaşık 80 şarkı; dolunca en eskisi silinir. Yalnız çevrimiçi çalınca kurulur. */
    private val cache by lazy {
        SimpleCache(File(context.cacheDir, "cevrimici"), LeastRecentlyUsedCacheEvictor(400L * 1024 * 1024), StandaloneDatabaseProvider(context))
    }

    override fun createDataSource(): DataSource = Router()

    /** YouTube'un vermediği şarkıların öteki servisteki anahtarı; önbellekte onun adıyla durur. */
    private val replaced = ConcurrentHashMap<String, String>()

    private fun online(source: String, flags: Int = CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR): CacheDataSource {
        if (FreeSource.of(source) != null) return direct(source, flags)
        replaced[source]?.takeIf { complete(OnlineUri.of(it)) != null }?.let { return direct(it, flags) }
        return try {
            fromYouTube(source, flags)
        } catch (e: OnlineAudioException) {
            // İnternet yoksa orada da yoktur; adı tutmayan video için de başka bir şarkı çalınmaz.
            if (e.kind == ProblemKind.OFFLINE) throw e
            val other = runBlockingOrStop { elsewhere(source) } ?: throw e
            replaced[source] = other
            direct(other, flags)
        }
    }

    /** Servisin kendi adresinden; YouTube motoruna hiç dokunmaz. Adres her açılışta yeniden sorulur, saklanmaz. */
    private fun direct(source: String, flags: Int): CacheDataSource {
        val uri = OnlineUri.of(source)
        val key = complete(uri) ?: "$uri|ses"
        return CacheDataSource.Factory()
            .setCache(cache)
            .setCacheKeyFactory { key }
            .setUpstreamDataSourceFactory(ResolvingDataSource.Factory(DefaultHttpDataSource.Factory()) { spec ->
                val audio = try {
                    runBlockingOrStop { free(source) }
                } catch (e: InterruptedIOException) {
                    throw e
                } catch (_: IOException) {
                    throw OnlineAudioException(ProblemKind.OFFLINE)
                }
                spec.buildUpon().setUri((audio ?: throw OnlineAudioException(ProblemKind.ONLINE_GONE)).url.toUri()).build()
            })
            .setFlags(flags)
            .createDataSource()
    }

    private fun fromYouTube(source: String, flags: Int): CacheDataSource {
        val videoId = runBlockingOrStop {
            try {
                locate(source)
            } catch (e: SearchException) {
                throw OnlineAudioException(e.error.toKind())
            }
        }
        val uri = OnlineUri.of(videoId)
        // Tamamı telefondaysa hangi kalitede olduğu önemsiz; internet ve bekleme gerekmez.
        val complete = complete(uri)
        val choice = runBlockingOrStop { quality() }
        // Farklı biçimlerin parçaları karışmasın diye önbellek anahtarında biçim de var.
        val key = complete ?: "$uri|${runBlockingOrStop { resolver.resolve(videoId, choice) }.format}"
        return CacheDataSource.Factory()
            .setCache(cache)
            .setCacheKeyFactory { key }
            .setUpstreamDataSourceFactory {
                OnlineDataSource(videoId, DefaultHttpDataSource.Factory().createDataSource(), { id, rejected -> resolver.resolve(id, choice, rejected) })
            }
            .setFlags(flags)
            .createDataSource()
    }

    private fun complete(uri: String): String? = cache.keys.firstOrNull { it.startsWith("$uri|") && isComplete(it) }

    private suspend fun saved(mediaUri: String): String? = OnlineUri.key(mediaUri)?.let { key ->
        listOfNotNull(replaced[key], known(key)).firstNotNullOfOrNull { complete(OnlineUri.of(it)) }
    }

    /** YouTube ara istediyse kalan dakika. */
    val restMinutes: Int? get() = resolver.restMinutes

    /** Sırası yaklaşan şarkının videosunu ve ses adresini önden bulur; sesi indirmez. Olmazsa susar, çalarken yeniden denenir. */
    suspend fun ahead(mediaUri: String) {
        val key = OnlineUri.key(mediaUri) ?: return
        if (FreeSource.of(key) != null || resolver.strained) return
        try {
            if (withContext(Dispatchers.IO) { saved(mediaUri) } == null) resolver.resolve(locate(key), quality())
        } catch (_: OnlineAudioException) {
        } catch (_: SearchException) {
        }
    }

    override suspend fun ready(mediaUri: String): Boolean = withContext(Dispatchers.IO) { saved(mediaUri) != null }

    /**
     * Çevrimiçi şarkının önbellekteki boşluklarını doldurur: ileri sarılınca arası inmemiş kalır, geçiş ise şarkının tamamını
     * dinler. Adres zaten bulunmuştur, YouTube'a yeniden sorulmaz. Olmazsa susar.
     */
    suspend fun fetch(mediaUri: String) {
        val key = OnlineUri.key(mediaUri) ?: return
        if (FreeSource.of(key) == null && resolver.strained) return
        withContext(Dispatchers.IO) {
            try {
                runInterruptible {
                    // Oynatıcı aynı yeri indiriyorsa beklenir, ikinci kez indirilmez.
                    var writer: CacheWriter? = null
                    writer = CacheWriter(online(key, CacheDataSource.FLAG_BLOCK_ON_CACHE), DataSpec(mediaUri.toUri()), null) { _, _, _ -> if (Thread.currentThread().isInterrupted) writer?.cancel() }
                    writer.cache()
                }
            } catch (_: IOException) {
                // Çalarken söylenir.
            }
        }
    }

    override suspend fun open(mediaUri: String): MediaDataSource? = withContext(Dispatchers.IO) { saved(mediaUri)?.let(::CachedAudio) }

    /** Yalnız önbellekten okur; eksik çıkarsa hata verir, ağa gitmez. */
    private inner class CachedAudio(private val key: String) : MediaDataSource() {
        private val length = ContentMetadata.getContentLength(cache.getContentMetadata(key))
        private var source: DataSource? = null
        private var at = -1L

        override fun getSize(): Long = length

        @Synchronized
        override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
            if (position >= length) return -1
            if (size == 0) return 0
            if (position != at) {
                close()
                val fresh = CacheDataSource.Factory().setCache(cache).setCacheKeyFactory { key }.setCacheWriteDataSinkFactory(null).createDataSource()
                source = fresh
                fresh.open(DataSpec.Builder().setUri(key).setKey(key).setPosition(position).build())
                at = position
            }
            var done = 0
            // Parça sınırında kısa döner; çözücü eksik okumayı dosya sonu sanmasın.
            while (done < size) {
                val read = checkNotNull(source).read(buffer, offset + done, size - done)
                if (read == C.RESULT_END_OF_INPUT) break
                done += read
            }
            at += done
            return if (done == 0) -1 else done
        }

        @Synchronized
        override fun close() {
            source?.close()
            source = null
            at = -1
        }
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
