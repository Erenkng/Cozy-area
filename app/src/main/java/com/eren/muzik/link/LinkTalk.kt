package com.eren.muzik.link

import com.eren.muzik.net.Json
import com.eren.muzik.net.JsonObject
import java.security.MessageDigest
import java.util.Base64

/** Kitaplıktaki şarkının izi; bilgisayar kendi dosyasıyla bununla eşler. */
data class LinkSong(val id: Long, val title: String, val artist: String?, val album: String?, val durationMs: Long)
data class LinkList(val id: Long, val name: String, val songs: List<Long>)

/** Telefonun listeleri ve beğenileri. */
data class LinkShelfState(val lists: List<LinkList>, val likes: List<Long>) {
    private val body get() = """"lists":${lists.joinToString(",", "[", "]") { """{"id":${it.id},"name":${Json.quote(it.name)},"songs":${it.songs}}""" }},"likes":$likes"""

    /** Halin özeti; bilgisayarın istediği değişiklik eski bir hale göreyse uygulanmaz. */
    val rev: String by lazy { MessageDigest.getInstance("SHA-256").digest(body.encodeToByteArray()).joinToString("", limit = 12, truncated = "") { "%02x".format(it) } }

    /** [songs] null ise bilgisayardaki şarkı listesi hâlâ geçerlidir. */
    fun encode(songs: List<LinkSong>?): String {
        val all = songs?.joinToString(",", ""","songs":[""", "]") { "[${it.id},${Json.quote(it.title)},${Json.quote(it.artist)},${Json.quote(it.album)},${it.durationMs}]" }.orEmpty()
        return """{"t":"state","rev":"$rev",$body$all}"""
    }
}

/** Bilgisayarda yapılıp telefona da yazılacak tek değişiklik. */
sealed interface LinkOp {
    /** [ref] bilgisayardaki kimliği; cevapta telefondakiyle eşlenir. */
    data class New(val ref: Long, val name: String, val songs: List<Long>) : LinkOp
    data class Name(val id: Long, val name: String) : LinkOp
    data class Songs(val id: Long, val songs: List<Long>) : LinkOp

    /** Yalnız liste kalkar; şarkılar ve dosyaları kalır. */
    data class Drop(val id: Long) : LinkOp
    data class Like(val song: Long, val on: Boolean) : LinkOp

    companion object {
        fun read(message: JsonObject): List<LinkOp> = message.objects("ops").mapNotNull { op ->
            val id = op.long("id") ?: op.long("ref") ?: return@mapNotNull null
            val name = op.text("name")?.filter { it >= ' ' }?.trim()?.take(200)?.ifEmpty { null }
            val songs = op.list("songs").mapNotNull { (it as? Double)?.toLong() }
            when (op.text("k")) {
                "new" -> name?.let { New(id, it, songs) }
                "name" -> name?.let { Name(id, it) }
                "songs" -> Songs(id, songs)
                "drop" -> Drop(id)
                "like" -> Like(id, op.bool("on"))
                else -> null
            }
        }
    }
}

/** Telefonun kimliği: eşleşirken bilgisayarda görünür. */
class LinkMe(val name: String, val phone: String, val color: Int, val photo: ByteArray?) {
    fun encode() = """{"t":"me","name":${Json.quote(name)},"phone":${Json.quote(phone)},"color":$color,"photo":${Json.quote(photo?.let(Base64.getEncoder()::encodeToString))}}"""
}
