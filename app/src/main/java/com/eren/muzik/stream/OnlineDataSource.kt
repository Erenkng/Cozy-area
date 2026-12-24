package com.eren.muzik.stream

import android.net.Uri
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import com.eren.muzik.player.OnlineAudioException
import com.eren.muzik.player.ProblemKind
import kotlinx.coroutines.runBlocking
import java.io.InterruptedIOException

/**
 * YouTube sesini parça parça okur: sunucu tek istekte bütün dosyayı isteyeni yavaşlatıyor, yt-dlp de 10 MB'lık
 * parçalar kullanıyor. Adres geri çevrilirse (403) bir kez yenisi bulunur. Oynatıcının yükleme iş parçacığında çalışır.
 */
@OptIn(UnstableApi::class)
class OnlineDataSource(
    private val videoId: String,
    private val http: HttpDataSource,
    private val resolve: suspend (videoId: String, rejected: AudioAddress?) -> AudioAddress,
    private val chunk: Long = 10L * 1024 * 1024,
) : DataSource {
    private var address: AudioAddress? = null
    private var spec: DataSpec? = null
    private var position = 0L

    /** İstenen son konum; bilinmiyorsa C.LENGTH_UNSET. */
    private var end = C.LENGTH_UNSET.toLong()
    private var open = false
    private var readInChunk = 0L

    override fun addTransferListener(transferListener: TransferListener) = http.addTransferListener(transferListener)

    override fun open(dataSpec: DataSpec): Long {
        spec = dataSpec
        position = dataSpec.position
        end = if (dataSpec.length == C.LENGTH_UNSET.toLong()) C.LENGTH_UNSET.toLong() else position + dataSpec.length
        openChunk()
        return if (end == C.LENGTH_UNSET.toLong()) end else end - dataSpec.position
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        while (true) {
            if (end != C.LENGTH_UNSET.toLong() && position >= end) return C.RESULT_END_OF_INPUT
            val count = http.read(buffer, offset, length)
            if (count != C.RESULT_END_OF_INPUT) {
                position += count
                readInChunk += count
                return count
            }
            // Boş parça: dosya bitti ya da sunucu vermiyor; dönüp durma.
            if (readInChunk == 0L || end == C.LENGTH_UNSET.toLong()) return C.RESULT_END_OF_INPUT
            closeChunk()
            openChunk()
        }
    }

    override fun getUri(): Uri? = spec?.uri

    override fun close() = closeChunk()

    private fun openChunk() {
        val current = address ?: find(null)
        try {
            request(current)
        } catch (e: HttpDataSource.InvalidResponseCodeException) {
            if (e.responseCode != 403 && e.responseCode != 410) throw e
            closeChunk()
            try {
                request(find(rejected = current))
            } catch (_: HttpDataSource.InvalidResponseCodeException) {
                // Yeni adres de olmadı; oynatıcı aynı şeyi üç kez daha denemesin.
                throw OnlineAudioException(ProblemKind.ONLINE_FAILED)
            }
        }
    }

    private fun find(rejected: AudioAddress?): AudioAddress = try {
        runBlocking { resolve(videoId, rejected) }.also { address = it }
    } catch (_: InterruptedException) {
        // Kullanıcı başka şarkıya geçti.
        throw InterruptedIOException()
    }

    private fun request(from: AudioAddress) {
        val last = position + chunk
        val length = if (end == C.LENGTH_UNSET.toLong()) chunk else minOf(last, end) - position
        open = true
        readInChunk = 0
        http.open(
            DataSpec.Builder()
                .setUri(from.url.toUri())
                .setPosition(position)
                .setLength(length)
                .setHttpRequestHeaders(from.userAgent?.let { mapOf("User-Agent" to it) }.orEmpty())
                .build(),
        )
        if (end == C.LENGTH_UNSET.toLong()) totalSize()?.let { end = it }
    }

    /** "Content-Range: bytes 0-99/1234" içindeki 1234. */
    private fun totalSize(): Long? = http.responseHeaders.entries
        .firstOrNull { it.key.equals("Content-Range", ignoreCase = true) }
        ?.value?.firstOrNull()?.substringAfterLast('/')?.toLongOrNull()

    private fun closeChunk() {
        if (!open) return
        open = false
        http.close()
    }
}
