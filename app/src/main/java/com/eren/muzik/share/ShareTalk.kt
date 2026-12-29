package com.eren.muzik.share

import java.util.Base64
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
    data class Me(val name: String, val color: Int?, /** Konuştuğu dilin sürümü; eskiler söylemez. */ val version: Int = 1) : ShareMessage
    data class Offer(val offer: ShareOffer) : ShareMessage

    /** Teklif kabul; yalnız bunlar gelsin, ötekiler zaten var. */
    data class Need(val songs: List<Int>) : ShareMessage
    data object Refuse : ShareMessage

    /** Ardından [size] bayt ses ve [cover] bayt kapak gelir. */
    data class File(val song: Int, val size: Long, val cover: Int) : ShareMessage
    data object Done : ShareMessage
    data class Got(val saved: Int, val owned: Int, val failed: Int) : ShareMessage

    /** "Birlikte dinleyelim": söyleyen önderdir, onun çaldığı ikisinde çalar. */
    data object Together : ShareMessage
    data object Join : ShareMessage
    data object Leave : ShareMessage

    /** Önderin çalan ya da sıradaki şarkısı. [file]: dosyası istenirse gönderilebilir. */
    data class Track(val number: Int, val song: ShareSong, val file: Boolean) : ShareMessage
    data class Fetch(val number: Int) : ShareMessage

    /** Ardından [size] bayt gelir. Şarkı parça parça gider ki arada öteki iletiler beklemesin. */
    data class Chunk(val number: Int, val size: Int, val total: Long, val cover: Boolean) : ShareMessage

    /** Önderin o anki yeri; [atUs] onun saatinde. */
    data class Beat(val number: Int, val positionMs: Long, val playing: Boolean, val speed: Float, val atUs: Long) : ShareMessage
    data class Ping(val id: Int) : ShareMessage
    data class Pong(val id: Int, val atUs: Long) : ShareMessage

    /** Konuk bir düğmeye bastı. */
    data class Press(val key: TogetherKey) : ShareMessage

    /** Konuk aynı anda mı çalıyor? */
    data class Tuned(val on: Boolean) : ShareMessage

    /** Önderin sıradakileri; konuk da görsün. */
    data class Line(val songs: List<NextSong>) : ShareMessage

    /** Konuk sıraya şarkı ekletir. Dosyası gitmez; önder kendi kitaplığında ya da katalogda bulur. */
    data class Add(val song: ShareSong) : ShareMessage

    /** Eklenmek istenen bulundu mu? */
    data class Added(val title: String, val found: Boolean) : ShareMessage

    /** İki ekranda birden uçuşan tepki; [kind] tepkilerdeki yeri. */
    data class React(val kind: Int) : ShareMessage

    /** Konuk çalma düğmelerini kullanabilir mi? */
    data class Rules(val keys: Boolean) : ShareMessage

    /** Konuk kendi isteğiyle zevkini verir: en sevdiği sanatçılar, 1-100. Dinleme geçmişi gitmez. [on] false: geri aldı. */
    data class Taste(val artists: Map<String, Int>, val on: Boolean = true) : ShareMessage {
        companion object {
            const val MOST = 60
        }
    }

    /** Daha yeni bir sürümün dediği; anlaşılmaz ama konuşmayı bozmaz. */
    data object Unknown : ShareMessage

    /** Birlikte dinlemeye başlayınca iki taraf da kendini tanıtır; bundan sonra yakındayken birbirlerini bulurlar. [half] ortak anahtarın yarısı. */
    class Card(val id: String, val name: String, val color: Int, val presence: String, val half: String, val photo: ByteArray?) : ShareMessage {
        companion object {
            const val MOST_PHOTO = 60_000
        }
    }
}

/** Ortak sıradaki şarkı. [guest]: konuk ekledi. [art] küçük kapak. */
class NextSong(val title: String, val artist: String?, val durationMs: Long, val guest: Boolean, val art: ByteArray? = null) {
    companion object {
        const val MOST = 25
        const val MOST_ART = 24_000
    }
}

enum class TogetherKey { TOGGLE, NEXT, PREVIOUS }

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

    /** [bytes] içinden [ShareMessage.Chunk.size] bayt. */
    fun sendChunk(chunk: ShareMessage.Chunk, bytes: ByteArray) = synchronized(output) {
        write(chunk)
        output.write(bytes, 0, chunk.size)
        output.flush()
    }

    /** [read] bir parça döndürdüyse hemen ardından çağrılır. */
    fun readChunk(chunk: ShareMessage.Chunk): ByteArray = ByteArray(chunk.size).also(input::readFully)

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
        const val CHUNK = 128 * 1024

        /** 2: birlikte dinleme. 3: ortak sıra, tepkiler, düğme izni. 4: ortak DJ. */
        const val VERSION = 4
        const val REACTIONS = 6
        private const val MOST_SONGS = 5_000
        private const val MOST_SIZE = 2_000_000_000L
        private const val MOST_JSON = 8_000_000
        private const val BUFFER = 256 * 1024
        private val MAGIC = "MUZIK/1\n".encodeToByteArray()

        internal fun encode(message: ShareMessage): String = when (message) {
            ShareMessage.Want -> """{"t":"want"}"""
            is ShareMessage.Me -> """{"t":"me","name":${Json.quote(message.name)},"color":${message.color},"v":${message.version}}"""
            ShareMessage.Refuse -> """{"t":"refuse"}"""
            ShareMessage.Done -> """{"t":"done"}"""
            is ShareMessage.Need -> """{"t":"need","songs":${message.songs}}"""
            is ShareMessage.File -> """{"t":"file","song":${message.song},"size":${message.size},"cover":${message.cover}}"""
            is ShareMessage.Got -> """{"t":"got","saved":${message.saved},"owned":${message.owned},"failed":${message.failed}}"""
            is ShareMessage.Offer -> message.offer.lists.joinToString(",", """{"t":"offer","lists":[""", "],") { """{"name":${Json.quote(it.name)},"songs":${it.songs}}""" } +
                message.offer.songs.joinToString(",", """"songs":[""", "]}", transform = ::encode)
            ShareMessage.Together -> """{"t":"together"}"""
            ShareMessage.Join -> """{"t":"join"}"""
            ShareMessage.Leave -> """{"t":"leave"}"""
            is ShareMessage.Track -> """{"t":"track","n":${message.number},"file":${if (message.file) 1 else 0},"song":${encode(message.song)}}"""
            is ShareMessage.Fetch -> """{"t":"fetch","n":${message.number}}"""
            is ShareMessage.Chunk -> """{"t":"chunk","n":${message.number},"size":${message.size},"total":${message.total},"cover":${if (message.cover) 1 else 0}}"""
            is ShareMessage.Beat -> """{"t":"beat","n":${message.number},"at":${message.positionMs},"play":${if (message.playing) 1 else 0},"speed":${(message.speed * 1_000).toInt()},"us":${message.atUs}}"""
            is ShareMessage.Ping -> """{"t":"ping","id":${message.id}}"""
            is ShareMessage.Pong -> """{"t":"pong","id":${message.id},"us":${message.atUs}}"""
            is ShareMessage.Press -> """{"t":"press","key":${Json.quote(message.key.name)}}"""
            is ShareMessage.Card -> """{"t":"card","id":${Json.quote(message.id)},"name":${Json.quote(message.name)},"color":${message.color},"key":${Json.quote(message.presence)},"half":${Json.quote(message.half)},"photo":${Json.quote(message.photo?.let(Base64.getEncoder()::encodeToString))}}"""
            is ShareMessage.Line -> message.songs.joinToString(",", """{"t":"line","songs":[""", "]}") {
                """{"title":${Json.quote(it.title)},"artist":${Json.quote(it.artist)},"ms":${it.durationMs},"guest":${if (it.guest) 1 else 0},"art":${Json.quote(it.art?.let(Base64.getEncoder()::encodeToString))}}"""
            }
            is ShareMessage.Add -> """{"t":"add","song":${encode(message.song)}}"""
            is ShareMessage.Added -> """{"t":"added","title":${Json.quote(message.title)},"ok":${if (message.found) 1 else 0}}"""
            is ShareMessage.React -> """{"t":"react","k":${message.kind}}"""
            is ShareMessage.Rules -> """{"t":"rules","keys":${if (message.keys) 1 else 0}}"""
            is ShareMessage.Taste -> message.artists.entries.joinToString(",", """{"t":"taste","on":${if (message.on) 1 else 0},"artists":[""", "]}") { (name, love) -> """{"name":${Json.quote(name)},"love":$love}""" }
            ShareMessage.Unknown -> """{"t":"?"}"""
            is ShareMessage.Tuned -> """{"t":"tuned","on":${if (message.on) 1 else 0}}"""
        }

        private fun encode(song: ShareSong) =
            """{"title":${Json.quote(song.title)},"artist":${Json.quote(song.artist)},"album":${Json.quote(song.album)},"ms":${song.durationMs},"size":${song.size},"ext":${Json.quote(song.extension)},"key":${Json.quote(song.onlineKey)}}"""

        internal fun decode(json: JsonObject): ShareMessage = when (json.text("t")) {
            "want" -> ShareMessage.Want
            "me" -> ShareMessage.Me(json.text("name")?.clean()?.take(40) ?: bad(), json.int("color"), json.int("v") ?: 1)
            "refuse" -> ShareMessage.Refuse
            "done" -> ShareMessage.Done
            "need" -> ShareMessage.Need(json.numbers("songs"))
            "file" -> ShareMessage.File(
                json.int("song") ?: bad(), json.long("size")?.takeIf { it in 1..MOST_SIZE } ?: bad(), json.int("cover")?.takeIf { it in 0..MOST_COVER } ?: bad(),
            )
            "got" -> ShareMessage.Got(json.int("saved") ?: 0, json.int("owned") ?: 0, json.int("failed") ?: 0)
            "offer" -> offer(json)
            "together" -> ShareMessage.Together
            "join" -> ShareMessage.Join
            "leave" -> ShareMessage.Leave
            "track" -> ShareMessage.Track(json.number(), song(json.obj("song") ?: bad(), least = 0), json.int("file") == 1)
            "fetch" -> ShareMessage.Fetch(json.number())
            "chunk" -> ShareMessage.Chunk(
                json.number(), json.int("size")?.takeIf { it in 1..CHUNK } ?: bad(), json.long("total")?.takeIf { it in 1..MOST_SIZE } ?: bad(), json.int("cover") == 1,
            )
            "beat" -> ShareMessage.Beat(
                json.number(), json.long("at")?.takeIf { it in 0..86_400_000 } ?: bad(), json.int("play") == 1, (json.int("speed")?.takeIf { it in 200..4_000 } ?: bad()) / 1_000f, json.long("us") ?: bad(),
            )
            "ping" -> ShareMessage.Ping(json.int("id") ?: bad())
            "pong" -> ShareMessage.Pong(json.int("id") ?: bad(), json.long("us") ?: bad())
            "press" -> ShareMessage.Press(TogetherKey.entries.find { it.name == json.text("key") } ?: bad())
            "card" -> ShareMessage.Card(
                json.hex("id", 16), json.text("name")?.clean()?.take(24) ?: bad(), json.int("color") ?: bad(), json.hex("key", 64), json.hex("half", 64),
                json.bytes("photo", ShareMessage.Card.MOST_PHOTO),
            )
            "tuned" -> ShareMessage.Tuned(json.int("on") == 1)
            "line" -> ShareMessage.Line(
                json.objects("songs").take(NextSong.MOST).map {
                    NextSong(it.text("title")?.clean() ?: bad(), it.text("artist")?.clean(), it.long("ms")?.coerceIn(0, 86_400_000) ?: 0, it.int("guest") == 1, it.bytes("art", NextSong.MOST_ART))
                },
            )
            "add" -> ShareMessage.Add(song(json.obj("song") ?: bad(), least = 0))
            "added" -> ShareMessage.Added(json.text("title")?.clean() ?: bad(), json.int("ok") == 1)
            "react" -> ShareMessage.React(json.int("k")?.takeIf { it in 0 until REACTIONS } ?: bad())
            "rules" -> ShareMessage.Rules(json.int("keys") == 1)
            "taste" -> ShareMessage.Taste(json.objects("artists").take(ShareMessage.Taste.MOST).associate { (it.text("name")?.clean() ?: bad()) to (it.int("love")?.coerceIn(1, 100) ?: bad()) }, json.int("on") == 1)
            null -> bad()
            else -> ShareMessage.Unknown
        }

        private fun offer(json: JsonObject): ShareMessage {
            val songs = json.objects("songs").map { song(it, least = 1) }
            val lists = json.objects("lists").map { ShareList(it.text("name")?.clean() ?: bad(), it.numbers("songs")) }
            if (songs.isEmpty() || songs.size > MOST_SONGS || lists.size > 500 || lists.any { list -> list.songs.any { it !in songs.indices } }) bad()
            return ShareMessage.Offer(ShareOffer(lists, songs))
        }

        private fun song(json: JsonObject, least: Long): ShareSong {
            val key = json.text("key")?.take(80)
            return ShareSong(
                json.text("title")?.clean() ?: bad(), json.text("artist")?.clean(), json.text("album")?.clean(), json.long("ms")?.coerceIn(0, 86_400_000) ?: 0,
                if (key != null && least > 0) 0 else json.long("size")?.takeIf { it in least..MOST_SIZE } ?: bad(),
                json.text("ext").orEmpty().lowercase(), key,
            )
        }

        /** Çok büyükse null, bozuksa hata. */
        private fun JsonObject.bytes(name: String, most: Int): ByteArray? = text(name)?.let { text ->
            try {
                Base64.getDecoder().decode(text).takeIf { it.size <= most }
            } catch (_: IllegalArgumentException) {
                bad()
            }
        }

        private fun JsonObject.hex(name: String, length: Int): String = text(name)?.takeIf { it.length == length && it.all { c -> c in '0'..'9' || c in 'a'..'f' } } ?: bad()

        private fun JsonObject.number(): Int = int("n")?.takeIf { it >= 0 } ?: bad()

        private fun JsonObject.numbers(name: String): List<Int> = list(name).map { (it as? Double)?.toInt()?.takeIf { at -> at in 0 until MOST_SONGS } ?: bad() }

        private fun String.clean(): String = filter { it >= ' ' }.trim().take(300).ifEmpty { bad() }

        private fun bad(): Nothing = throw IOException("Anlaşılmayan ileti")
    }
}
