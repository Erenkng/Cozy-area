package com.eren.muzik.pc.audio

import com.eren.muzik.data.OnlineQuality
import com.eren.muzik.data.OnlineUri
import com.eren.muzik.player.OnlineAudioException
import com.eren.muzik.player.ProblemKind
import com.eren.muzik.stream.AudioAddress
import com.eren.muzik.stream.AudioResolver
import com.eren.muzik.stream.SearchException
import com.eren.muzik.stream.toKind
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import kotlin.concurrent.thread
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

/** Çevrimiçi hatanın akışlardan geçebilen hali. */
class OnlineProblem(val kind: ProblemKind) : IOException("Çevrimiçi ses: $kind")

/**
 * Çevrimiçi şarkıların dosyaları. Çalmaya başlayan şarkı bir yandan bilgisayara iner; inmesi bitmeden baştan dinlenir,
 * bitince her yerine sarılır ve internetsiz de çalar. En çok 2 GB tutulur, dolunca en eski dinlenenler silinir.
 */
class OnlineFiles(
    private val dir: File,
    private val quality: suspend () -> OnlineQuality,
    private val locate: suspend (String) -> String,
    private val known: suspend (String) -> String?,
    private val resolver: () -> AudioResolver,
) {
    private val loads = ConcurrentHashMap<String, Load>()

    private fun complete(videoId: String): File? = dir.listFiles()?.firstOrNull { it.name.substringBeforeLast('.') == videoId && it.extension != PART }

    /** Tamamı bilgisayardaysa dosyası; değilse null. İnternete çıkmaz. */
    suspend fun saved(mediaUri: String): File? = withContext(Dispatchers.IO) { OnlineUri.key(mediaUri)?.let { known(it) }?.let(::complete) }

    /** Sırası yaklaşan şarkının adresi; olmazsa susar, çalarken yeniden denenir. */
    suspend fun ahead(mediaUri: String) {
        val key = OnlineUri.key(mediaUri) ?: return
        try {
            if (saved(mediaUri) == null) resolver().resolve(locate(key), quality())
        } catch (_: OnlineAudioException) {
        } catch (_: SearchException) {
        }
    }

    /** Sıradaki şarkıyı baştan sona indirir. */
    suspend fun fetch(mediaUri: String) {
        // Dosyası bilgisayarda olanın indirilecek bir şeyi yok.
        if (OnlineUri.key(mediaUri) == null || saved(mediaUri) != null) return
        withContext(Dispatchers.IO) {
            try {
                load(mediaUri)
            } catch (_: OnlineProblem) {
            }
        }
    }

    /** Çalma iş parçacığında; ağdan bekleyebilir. */
    fun open(tools: Tools, mediaUri: String, fromFrame: Long): InputStream {
        val load = when (val found = load(mediaUri)) {
            is File -> return tools.decode(found.also { it.setLastModified(System.currentTimeMillis()) }, fromFrame)
            else -> found as Load
        }
        load.finished?.let { return tools.decode(it, fromFrame) }
        return tools.decode(null, fromFrame, feed = load.reader())
    }

    /** Dosyanın kendisi ya da süren indirmesi. */
    private fun load(mediaUri: String): Any = blocking {
        val key = checkNotNull(OnlineUri.key(mediaUri))
        val videoId = locate(key)
        complete(videoId) ?: loads[videoId]?.takeIf { it.problem == null } ?: run {
            val choice = quality()
            val address = resolver().resolve(videoId, choice)
            loads.compute(videoId) { _, now -> now?.takeIf { it.problem == null } ?: Load(videoId, choice, address) }!!
        }
    }

    private fun <T> blocking(action: suspend () -> T): T = try {
        runBlocking { action() }
    } catch (e: OnlineAudioException) {
        throw OnlineProblem(e.kind)
    } catch (e: SearchException) {
        throw OnlineProblem(e.error.toKind())
    } catch (_: InterruptedException) {
        throw InterruptedIOException()
    }

    private inner class Load(private val videoId: String, private val choice: OnlineQuality, private var address: AudioAddress) {
        private val part = File(dir, "$videoId.$PART")
        private val lock = Object()
        private var size = 0L
        private var over = false
        @Volatile var problem: OnlineProblem? = null
        @Volatile var finished: File? = null

        init {
            dir.mkdirs()
            part.delete()
            thread(name = "ses-indirme", isDaemon = true) { run() }
        }

        private fun run() {
            try {
                part.outputStream().use { to ->
                    var total = -1L
                    var tries = 0
                    while (total < 0 || size < total) {
                        // Sunucu tek istekte bütün dosyayı isteyeni yavaşlatıyor.
                        val connection = URI(address.url).toURL().openConnection() as HttpURLConnection
                        connection.connectTimeout = 10_000
                        connection.readTimeout = 20_000
                        address.userAgent?.let { connection.setRequestProperty("User-Agent", it) }
                        connection.setRequestProperty("Range", "bytes=$size-${size + CHUNK - 1}")
                        try {
                            val code = connection.responseCode
                            if (code != 206 && code != 200) {
                                if (++tries > 2 || code != 403 && code != 410) throw OnlineProblem(ProblemKind.ONLINE_FAILED)
                                address = blocking { resolver().resolve(videoId, choice, address) }
                                continue
                            }
                            total = connection.getHeaderField("Content-Range")?.substringAfterLast('/')?.toLongOrNull() ?: (size + connection.contentLengthLong)
                            val before = size
                            connection.inputStream.use { from ->
                                val buffer = ByteArray(64 * 1024)
                                while (true) {
                                    val count = from.read(buffer)
                                    if (count < 0) break
                                    to.write(buffer, 0, count)
                                    to.flush()
                                    synchronized(lock) {
                                        size += count
                                        lock.notifyAll()
                                    }
                                }
                            }
                            if (size == before) throw OnlineProblem(ProblemKind.ONLINE_FAILED)
                        } catch (e: OnlineProblem) {
                            throw e
                        } catch (_: IOException) {
                            // Kısa kopmalarda kaldığı yerden sürer.
                            if (++tries > 4) throw OnlineProblem(ProblemKind.OFFLINE)
                            Thread.sleep(1_000L * tries)
                        } finally {
                            connection.disconnect()
                        }
                    }
                }
                val whole = File(dir, "$videoId.ses")
                // Okuyan varken Windows dosyanın adını değiştirmez; o zaman kopyası çıkar.
                if (!part.renameTo(whole)) part.copyTo(whole, overwrite = true)
                finished = whole
                trim()
            } catch (e: OnlineProblem) {
                problem = e
            } catch (_: IOException) {
                problem = OnlineProblem(ProblemKind.ONLINE_FAILED)
            } catch (_: InterruptedException) {
                problem = OnlineProblem(ProblemKind.ONLINE_FAILED)
            } finally {
                loads.remove(videoId, this)
                synchronized(lock) {
                    over = true
                    lock.notifyAll()
                }
            }
        }

        fun reader(): Growing = object : Growing() {
            private val file = RandomAccessFile(finished ?: part, "r")
            private var at = 0L
            @Volatile private var closed = false
            override val problem: IOException? get() = this@Load.problem

            override fun read(): Int = throw UnsupportedOperationException()

            override fun read(to: ByteArray, offset: Int, count: Int): Int {
                val ready = synchronized(lock) {
                    while (size <= at && !over && !closed) lock.wait()
                    size - at
                }
                if (closed || ready <= 0) return -1
                val got = file.read(to, offset, minOf(ready, count.toLong()).toInt())
                if (got > 0) at += got
                return got
            }

            override fun close() {
                closed = true
                synchronized(lock) { lock.notifyAll() }
                file.close()
            }
        }
    }

    private fun trim() {
        val files = dir.listFiles()?.filter { it.extension != PART }?.sortedByDescending { it.lastModified() }.orEmpty()
        var kept = 0L
        files.forEach {
            kept += it.length()
            if (kept > MOST_BYTES) it.delete()
        }
    }

    /** Uygulama kapanırken yarım kalanlar. Açılışta çağrılır. */
    fun clean() {
        dir.listFiles()?.filter { it.extension == PART }?.forEach { it.delete() }
    }

    private companion object {
        const val PART = "yarim"
        const val CHUNK = 10L * 1024 * 1024
        const val MOST_BYTES = 2_000_000_000L
    }
}
