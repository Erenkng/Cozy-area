package com.eren.muzik.library

import com.eren.muzik.data.OnlineUri
import android.media.MediaDataSource
import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import androidx.core.net.toUri
import com.eren.muzik.mix.Pcm
import com.eren.muzik.mix.Resampler
import com.eren.muzik.mix.RhythmMeter
import com.eren.muzik.mix.SongShape
import com.eren.muzik.player.Loudness
import com.eren.muzik.player.LoudnessMeter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Baştan sona bir kez okunan dosyadan öğrenilenler. Kısa ya da sessizse [shape] null. */
data class SongMeasure(val loudness: Loudness, val shape: SongShape?)

/** Dosyanın sesi. Dosya bozuksa null, şimdi ulaşılamıyorsa [FileNotFoundException]. Testte sahtesi kullanılır. */
interface SongSound {
    /** Şimdi okunabilir mi? Telefondaki dosya hep okunur, çevrimiçi şarkı inince. */
    suspend fun ready(mediaUri: String): Boolean = true

    suspend fun measure(mediaUri: String): SongMeasure?

    /** [from]-[to] saniyeleri, 48 kHz iki kanal. Yüksek çözünürlüklü dosyada null: karıştırmak için düşürülmez. */
    suspend fun read(mediaUri: String, from: Double, to: Double): Pcm?
}

/** Dosyayı telefonun kendi çözücüsüyle çözer. Dosyaya yazmaz, internete çıkmaz: çevrimiçi şarkıyı ancak dinlerken indiyse okur. */
class SongDecoder(private val context: Context, private val saved: () -> SavedAudio) : SongSound {
    override suspend fun ready(mediaUri: String): Boolean = OnlineUri.key(mediaUri) == null || saved().ready(mediaUri)

    override suspend fun measure(mediaUri: String): SongMeasure? {
        var loudness: LoudnessMeter? = null
        var rhythm: RhythmMeter? = null
        var channels = 1
        val whole = decode(mediaUri, 0, { rate, count ->
            // Bazı AAC dosyalarında biçim ilk parçadan sonra netleşir; ölçüm o zaman yeniden başlar.
            channels = count
            loudness = LoudnessMeter(rate, count)
            rhythm = if (rate in 16_000..96_000) RhythmMeter(rate) else null
        }) { _, frames, sample ->
            loudness?.add(frames, sample)
            rhythm?.let { meter ->
                for (n in 0 until frames) {
                    var sum = 0.0
                    for (c in 0 until channels) sum += sample(n * channels + c)
                    meter.add(sum / channels)
                }
            }
            true
        }
        return if (whole) loudness?.result()?.let { SongMeasure(it, rhythm?.result()) } else null
    }

    override suspend fun read(mediaUri: String, from: Double, to: Double): Pcm? {
        val first = (from.coerceAtLeast(0.0) * Pcm.RATE).toLong()
        val frames = (to * Pcm.RATE).toLong().minus(first).toInt()
        val out = ShortArray(frames * 2)
        var resampler: Resampler? = null
        var channels = 1
        var place = -1L
        var filled = false
        var fits = true
        val fine = decode(mediaUri, (first * 1_000_000 / Pcm.RATE - LEAD_US).coerceAtLeast(0), { rate, count ->
            fits = rate <= Pcm.RATE && count <= 2
            channels = count
            resampler = if (fits) Resampler(rate, count) else null
        }) { atUs, count, sample ->
            val resample = resampler
            if (resample != null) {
                if (place < 0) place = Math.round(atUs * Pcm.RATE / 1_000_000.0)
                for (n in 0 until count) resample.add({ (sample(n * channels + it) * 32_768).toInt().coerceIn(-32_768, 32_767).toShort() }) { l, r ->
                    val i = place++ - first
                    if (i in 0 until frames) {
                        out[2 * i.toInt()] = l
                        out[2 * i.toInt() + 1] = r
                    }
                }
                filled = place - first >= frames
            }
            fits && !filled
        }
        // Dosya söylenenden biraz kısa olabilir; kalan sessizdir.
        return if ((fine || filled) && fits && place > first) Pcm(out, first) else null
    }

    /**
     * [fromUs]'tan başlayarak çözer; başı kod çözmeden, sırayla atlar. Dosyada ileri sarmak bazı MP3'lerde yeri
     * şaşırtır. [take] zamanı, kare sayısını ve örnekleri alır; false derse durur. Dosya sonuna gelindiyse true.
     */
    private suspend fun decode(mediaUri: String, fromUs: Long, format: (rate: Int, channels: Int) -> Unit, take: (atUs: Long, frames: Int, sample: (Int) -> Double) -> Boolean): Boolean = withContext(Dispatchers.Default) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        var online: MediaDataSource? = null
        try {
            if (OnlineUri.key(mediaUri) == null) extractor.setDataSource(context, mediaUri.toUri(), null)
            else {
                online = saved().open(mediaUri) ?: throw FileNotFoundException()
                extractor.setDataSource(online)
            }
            val track = (0 until extractor.trackCount).firstOrNull { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true } ?: return@withContext false
            extractor.selectTrack(track)
            while (extractor.sampleTime in 0 until fromUs) {
                ensureActive()
                if (!extractor.advance()) return@withContext false
            }
            val input = extractor.getTrackFormat(track)
            codec = MediaCodec.createDecoderByType(input.getString(MediaFormat.KEY_MIME)!!)
            codec.configure(input, null, null, 0)
            codec.start()
            run(extractor, codec, format, take)
        } catch (e: CancellationException) {
            // Bu da bir IllegalStateException'dır; yarıda kesilen ölçüm dosyayı bozuk göstermesin.
            throw e
        } catch (e: FileNotFoundException) {
            throw e
        } catch (e: SecurityException) {
            throw FileNotFoundException(e.message)
        } catch (_: IOException) {
            false
        } catch (_: IllegalArgumentException) {
            false
        } catch (_: IllegalStateException) {
            // Çözücü bozuk dosyada böyle durur (MediaCodec.CodecException da bunun türüdür).
            false
        } finally {
            codec?.release()
            extractor.release()
            online?.close()
        }
    }

    private suspend fun run(extractor: MediaExtractor, codec: MediaCodec, format: (Int, Int) -> Unit, take: (Long, Int, (Int) -> Double) -> Boolean): Boolean {
        val info = MediaCodec.BufferInfo()
        var channels = 0
        var rate = 0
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
                val now = codec.outputFormat
                floats = when (if (now.containsKey(MediaFormat.KEY_PCM_ENCODING)) now.getInteger(MediaFormat.KEY_PCM_ENCODING) else AudioFormat.ENCODING_PCM_16BIT) {
                    AudioFormat.ENCODING_PCM_16BIT -> false
                    AudioFormat.ENCODING_PCM_FLOAT -> true
                    else -> return false
                }
                val nowChannels = now.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                val nowRate = now.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                if (nowChannels != channels || nowRate != rate) format(nowRate, nowChannels)
                channels = nowChannels
                rate = nowRate
            } else if (out >= 0) {
                idle = 0
                val buffer: ByteBuffer = codec.getOutputBuffer(out)!!.order(ByteOrder.nativeOrder())
                val start = info.offset
                val more = channels == 0 || info.size == 0 ||
                    take(info.presentationTimeUs, info.size / (if (floats) 4 else 2) / channels) { if (floats) buffer.getFloat(start + it * 4).toDouble() else buffer.getShort(start + it * 2) / 32_768.0 }
                codec.releaseOutputBuffer(out, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return true
                if (!more) return false
            } else if (++idle > MOST_IDLE) return false
        }
    }

    private companion object {
        const val WAIT_US = 5_000L

        /** On saniye boyunca hiçbir şey çıkmazsa çözücü takılmıştır. */
        const val MOST_IDLE = 1_000

        /** Çözücü otursun diye istenen yerden bu kadar önce başlanır. */
        const val LEAD_US = 300_000L
    }
}
