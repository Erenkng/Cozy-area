package com.eren.muzik.share

import com.eren.muzik.net.Json
import com.eren.muzik.net.JsonObject
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** [onlineKey] doluysa dosyası yoktur, karşıda da internetten çalınır. */
data class ShareSong(
    val title: String,
    val artist: String?,
    val album: String?,
    val durationMs: Long,
    val size: Long,
    val extension: String,
    val onlineKey: String? = null,
)

/** [songs] teklifteki şarkıların sıra numaraları. */
data class ShareList(val name: String, val songs: List<Int>)

data class ShareOffer(val lists: List<ShareList>, val songs: List<ShareSong>) {
    val bytes: Long get() = songs.sumOf { it.size }
}

sealed interface ShareMessage {
    /** "Al" dedi, gönderilmesini bekliyor. */
    data object Want : ShareMessage

    /** Kodla buluşunca telefonlar birbirinin adını bilmez; bağlanınca söyler. */
    data class Me(val name: String, val color: Int?) : ShareMessage
    data class Offer(val offer: ShareOffer) : ShareMessage

    /** Teklif kabul; yalnız bunlar gelsin, ötekiler zaten var. */
    data class Need(val songs: List<Int>) : ShareMessage
    data object Refuse : ShareMessage

    /** Ardından [size] bayt ses ve [cover] bayt kapak gelir. */
    data class File(val song: Int, val size: Long, val cover: Int) : ShareMessage
    data object Done : ShareMessage
    data class Got(val saved: Int, val owned: Int, val failed: Int) : ShareMessage
}

/**
 * Bağlanan iki telefonun konuşması. Önce ikisi de NFC'de paylaşılan gizli değeri bildiğini kanıtlar; değerin kendisi
 * gönderilmez. Sonra uzunluğu başında yazan JSON iletiler, dosyalar iletinin hemen arkasında ham olarak. Karşıdan gelen
 * her şey sınırlıdır; bozuk ileti IOException.
 */
class ShareTalk(input: InputStream, output: OutputStream, private val secret: String, private val host: Boolean) {
    private val input = DataInputStream(input.buffered(BUFFER))
    private val output = DataOutputStream(output.buffered(BUFFER))

    fun greet() {
        val mine = ByteArray(16).also(SecureRandom()::nextBytes)
        output.write(MAGIC)
        output.write(mine)
        output.flush()
        val magic = ByteArray(MAGIC.size).also(input::readFully)
        if (!magic.contentEquals(MAGIC)) throw IOException("Başka bir uygulama")
        val theirs = ByteArray(16).also(input::readFully)
        output.write(proof(host, mine, theirs))
        output.flush()
        val proof = ByteArray(32).also(input::readFully)
        if (!MessageDigest.isEqual(proof, proof(!host, theirs, mine))) throw IOException("Başka bir telefon")
    }

    private fun proof(host: Boolean, own: ByteArray, other: ByteArray): ByteArray = Mac.getInstance("HmacSHA256").run {
        init(SecretKeySpec(secret.encodeToByteArray(), "HmacSHA256"))
        update(if (host) 1 else 2)
        update(own)
        doFinal(other)
    }

    fun send(message: ShareMessage) = synchronized(output) {
        write(message)
        output.flush()
    }

    /** [audio] tam [ShareMessage.File.size] bayt vermeli. */
    fun sendFile(file: ShareMessage.File, audio: InputStream, cover: ByteArray?, onBytes: (Int) -> Unit) = synchronized(output) {
        write(file)
        copy(audio, output, file.size, onBytes)
        cover?.let(output::write)
        output.flush()
    }

    fun read(): ShareMessage {
        val length = input.readInt()
        if (length !in 2..MOST_JSON) throw IOException("Bozuk ileti")
        return decode(Json.parse(ByteArray(length).also(input::readFully).decodeToString()))
    }

    /** [read] bir dosya döndürdüyse hemen ardından çağrılır. Kapağı döndürür. */
    fun readFile(file: ShareMessage.File, to: OutputStream, onBytes: (Int) -> Unit): ByteArray? {
        copy(input, to, file.size, onBytes)
        return if (file.cover == 0) null else ByteArray(file.cover).also(input::readFully)
    }

    private fun copy(from: InputStream, to: OutputStream, size: Long, onBytes: (Int) -> Unit) {
        val buffer = ByteArray(BUFFER)
        var left = size
        while (left > 0) {
            val count = from.read(buffer, 0, minOf(left, BUFFER.toLong()).toInt())
            if (count < 0) throw IOException("Dosya yarım kaldı")
            to.write(buffer, 0, count)
            left -= count
            onBytes(count)
        }
    }

    private fun write(message: ShareMessage) {
        val bytes = encode(message).encodeToByteArray()
        output.writeInt(bytes.size)
        output.write(bytes)
    }

    companion object {
        const val MOST_COVER = 4_000_000
        private const val MOST_SONGS = 5_000
        private const val MOST_SIZE = 2_000_000_000L
        private const val MOST_JSON = 8_000_000
        private const val BUFFER = 256 * 1024
        private val MAGIC = "MUZIK/1\n".encodeToByteArray()

        internal fun encode(message: ShareMessage): String = when (message) {
            ShareMessage.Want -> """{"t":"want"}"""
            is ShareMessage.Me -> """{"t":"me","name":${Json.quote(message.name)},"color":${message.color}}"""
            ShareMessage.Refuse -> """{"t":"refuse"}"""
            ShareMessage.Done -> """{"t":"done"}"""
            is ShareMessage.Need -> """{"t":"need","songs":${message.songs}}"""
            is ShareMessage.File -> """{"t":"file","song":${message.song},"size":${message.size},"cover":${message.cover}}"""
            is ShareMessage.Got -> """{"t":"got","saved":${message.saved},"owned":${message.owned},"failed":${message.failed}}"""
            is ShareMessage.Offer -> message.offer.lists.joinToString(",", """{"t":"offer","lists":[""", "],") { """{"name":${Json.quote(it.name)},"songs":${it.songs}}""" } +
                message.offer.songs.joinToString(",", """"songs":[""", "]}") {
                    """{"title":${Json.quote(it.title)},"artist":${Json.quote(it.artist)},"album":${Json.quote(it.album)},"ms":${it.durationMs},"size":${it.size},"ext":${Json.quote(it.extension)},"key":${Json.quote(it.onlineKey)}}"""
                }
        }

        internal fun decode(json: JsonObject): ShareMessage = when (json.text("t")) {
            "want" -> ShareMessage.Want
            "me" -> ShareMessage.Me(json.text("name")?.clean()?.take(40) ?: bad(), json.int("color"))
            "refuse" -> ShareMessage.Refuse
            "done" -> ShareMessage.Done
            "need" -> ShareMessage.Need(json.numbers("songs"))
            "file" -> ShareMessage.File(
                json.int("song") ?: bad(), json.long("size")?.takeIf { it in 1..MOST_SIZE } ?: bad(), json.int("cover")?.takeIf { it in 0..MOST_COVER } ?: bad(),
            )
            "got" -> ShareMessage.Got(json.int("saved") ?: 0, json.int("owned") ?: 0, json.int("failed") ?: 0)
            "offer" -> offer(json)
            else -> bad()
        }

        private fun offer(json: JsonObject): ShareMessage {
            val songs = json.objects("songs").map {
                val key = it.text("key")?.take(80)
                ShareSong(
                    it.text("title")?.clean() ?: bad(), it.text("artist")?.clean(), it.text("album")?.clean(), it.long("ms")?.coerceIn(0, 86_400_000) ?: 0,
                    if (key != null) 0 else it.long("size")?.takeIf { size -> size in 1..MOST_SIZE } ?: bad(),
                    it.text("ext").orEmpty().lowercase(), key,
                )
            }
            val lists = json.objects("lists").map { ShareList(it.text("name")?.clean() ?: bad(), it.numbers("songs")) }
            if (songs.isEmpty() || songs.size > MOST_SONGS || lists.size > 500 || lists.any { list -> list.songs.any { it !in songs.indices } }) bad()
            return ShareMessage.Offer(ShareOffer(lists, songs))
        }

        private fun JsonObject.numbers(name: String): List<Int> = list(name).map { (it as? Double)?.toInt()?.takeIf { at -> at in 0 until MOST_SONGS } ?: bad() }

        private fun String.clean(): String = filter { it >= ' ' }.trim().take(300).ifEmpty { bad() }

        private fun bad(): Nothing = throw IOException("Anlaşılmayan ileti")
    }
}
