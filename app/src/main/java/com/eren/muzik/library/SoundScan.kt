package com.eren.muzik.library

import kotlinx.coroutines.CancellationException
import java.io.IOException
import java.io.FileNotFoundException
import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import androidx.core.net.toUri
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.eren.muzik.MuzikApp
import com.eren.muzik.data.db.SongDao
import com.eren.muzik.player.Loudness
import com.eren.muzik.player.LoudnessMeter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.nio.ByteOrder
import java.util.concurrent.TimeUnit

/** Dosyanın ses yüksekliğini ölçer; dosya bozuksa null, şimdi ulaşılamıyorsa [FileNotFoundException]. Testte sahtesi kullanılır. */
fun interface LoudnessReader {
    suspend fun read(mediaUri: String): Loudness?
}

/** Dosyayı telefonun kendi çözücüsüyle baştan sona çözer. Dosyaya yazmaz, internete çıkmaz. */
class FileLoudness(private val context: Context) : LoudnessReader {
    override suspend fun read(mediaUri: String): Loudness? = withContext(Dispatchers.Default) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, mediaUri.toUri(), null)
            val track = (0 until extractor.trackCount).firstOrNull { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true } ?: return@withContext null
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            codec.configure(format, null, null, 0)
            codec.start()
            decode(extractor, codec)
        } catch (e: CancellationException) {
            // Bu da bir IllegalStateException'dır; yarıda kesilen ölçüm dosyayı bozuk göstermesin.
            throw e
        } catch (e: FileNotFoundException) {
            throw e
        } catch (e: SecurityException) {
            throw FileNotFoundException(e.message)
        } catch (_: IOException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        } catch (_: IllegalStateException) {
            // Çözücü bozuk dosyada böyle durur (MediaCodec.CodecException da bunun türüdür).
            null
        } finally {
            codec?.release()
            extractor.release()
        }
    }

    private suspend fun decode(extractor: MediaExtractor, codec: MediaCodec): Loudness? {
        val info = MediaCodec.BufferInfo()
        var meter: LoudnessMeter? = null
        var channels = 0
        var floats = false
        var ended = false
        var idle = 0
        while (true) {
            currentCoroutineContext().ensureActive()
            if (!ended) {
                val at = codec.dequeueInputBuffer(if (idle > 0) WAIT_US else 0)
                if (at >= 0) {
                    val size = extractor.readSampleData(codec.getInputBuffer(at)!!, 0)
                    if (size < 0) {
                        codec.queueInputBuffer(at, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        ended = true
                    } else {
                        codec.queueInputBuffer(at, 0, size, extractor.sampleTime, 0)
                        extractor.advance()
                    }
                }
            }
            val out = codec.dequeueOutputBuffer(info, WAIT_US)
            if (out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                val format = codec.outputFormat
                floats = when (if (format.containsKey(MediaFormat.KEY_PCM_ENCODING)) format.getInteger(MediaFormat.KEY_PCM_ENCODING) else AudioFormat.ENCODING_PCM_16BIT) {
                    AudioFormat.ENCODING_PCM_16BIT -> false
                    AudioFormat.ENCODING_PCM_FLOAT -> true
                    else -> return null
                }
                channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                // Bazı AAC dosyalarında biçim ilk parçadan sonra netleşir; ölçüm o zaman yeniden başlar.
                meter = LoudnessMeter(format.getInteger(MediaFormat.KEY_SAMPLE_RATE), channels)
            } else if (out >= 0) {
                idle = 0
                val buffer = codec.getOutputBuffer(out)!!.order(ByteOrder.nativeOrder())
                buffer.position(info.offset).limit(info.offset + info.size)
                val start = info.offset
                if (channels > 0) meter?.add(info.size / (if (floats) 4 else 2) / channels) { if (floats) buffer.getFloat(start + it * 4).toDouble() else buffer.getShort(start + it * 2) / 32_768.0 }
                codec.releaseOutputBuffer(out, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return meter?.result()
            } else if (++idle > MOST_IDLE) return null
        }
    }

    private companion object {
        const val WAIT_US = 5_000L

        /** On saniye boyunca hiçbir şey çıkmazsa çözücü takılmıştır. */
        const val MOST_IDLE = 1_000
    }
}

/** Kitaplığın ses ölçümü: sıradakiler hemen, gerisi şarjdayken ya da kullanıcı isteyince. */
class SoundScan(private val dao: SongDao, private val reader: LoudnessReader, private val scope: CoroutineScope) {
    private val turn = Mutex()
    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running
    val counts = dao.measuredCount()
    private var job: Job? = null

    /** Ölçülmemiş olanları ölçer; zaten ölçülene dokunmaz. */
    suspend fun measure(ids: List<Long>) = dao.unmeasured(ids).forEach { one(it.id, it.mediaUri) }

    /** Kalanların hepsi; yarıda kesilirse ölçülenler kalır. */
    suspend fun measureAll() {
        val away = HashSet<Long>()
        while (true) dao.unmeasured(BATCH + away.size).filter { it.id !in away }.ifEmpty { return }.forEach { if (!one(it.id, it.mediaUri)) away += it.id }
    }

    /** Dosyaya şimdi ulaşılamıyorsa false; sonra yeniden denenir. */
    private suspend fun one(id: Long, uri: String): Boolean = turn.withLock {
        // Beklerken başkası ölçmüş olabilir.
        if (dao.unmeasured(listOf(id)).isEmpty()) return@withLock true
        val sound = try {
            reader.read(uri) ?: Loudness(Loudness.UNKNOWN, 0.0)
        } catch (_: FileNotFoundException) {
            return@withLock false
        }
        dao.setLoudness(id, sound.lufs, sound.peakDb)
        true
    }

    fun toggle() {
        if (job?.isActive == true) {
            job?.cancel()
            return
        }
        job = scope.launch {
            _running.value = true
            try {
                measureAll()
            } finally {
                _running.value = false
            }
        }
    }

    private companion object {
        const val BATCH = 20
    }
}

/** Şarjdayken kalan şarkıları ölçer. Android bir işe en çok on dakika verir; bitmezse az sonra sürer. */
class SoundScanWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as MuzikApp).container
        return if (withTimeoutOrNull(TURN_MS) { container.soundScan.measureAll() } == null) Result.retry() else Result.success()
    }

    companion object {
        private const val TURN_MS = 9 * 60_000L

        fun schedule(context: Context) {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "ses-olcumu", ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<SoundScanWorker>(1, TimeUnit.DAYS).setConstraints(Constraints.Builder().setRequiresCharging(true).build()).build(),
            )
        }
    }
}
