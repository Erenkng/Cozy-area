package com.eren.muzik.link

import com.eren.muzik.net.Json
import com.eren.muzik.net.JsonException
import com.eren.muzik.net.JsonObject
import java.io.IOException
import java.util.Base64

/** Sıradaki bir şarkı; kumandada görünür. */
data class LinkSong(val item: Long, val title: String, val artist: String?)

/** Bilgisayarda şu an ne çaldığı. [positionMs] iletinin gönderildiği ana ait. */
data class LinkState(
    val title: String? = null,
    val artist: String? = null,
    val playing: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val volume: Float = 1f,
    val shuffle: Boolean = false,
    /** 0 kapalı, 1 liste, 2 şarkı. */
    val repeat: Int = 0,
    val liked: Boolean = false,
    /** Kapağın anahtarı; telefonda yoksa [LinkMessage.WantCover] ile istenir. */
    val cover: String? = null,
    val color: Int? = null,
    /** Çalandan başlayarak sıra. */
    val queue: List<LinkSong> = emptyList(),
)

/** Telefondan verilen buyruk. */
sealed interface LinkCommand {
    data object Toggle : LinkCommand
    data object Next : LinkCommand
    data object Previous : LinkCommand
    data object Shuffle : LinkCommand
    data object Repeat : LinkCommand
    data object Like : LinkCommand
    data class Seek(val ms: Long) : LinkCommand
    data class Volume(val value: Float) : LinkCommand
    data class Jump(val item: Long) : LinkCommand
}

sealed interface LinkMessage {
    /** İlk söz. Bilgisayar ilk eşleşmede [secret] ile kalıcı sırrı da verir. */
    data class Hello(val name: String, val secret: String? = null) : LinkMessage
    data class State(val state: LinkState) : LinkMessage
    data class Do(val command: LinkCommand) : LinkMessage
    data class WantCover(val key: String) : LinkMessage
    class CoverIs(val key: String, val image: ByteArray) : LinkMessage

    /** Beğeniler, listeler ve geçmiş; yedek dosyasıyla aynı biçim. */
    data class Sync(val backup: String) : LinkMessage
    data class Synced(val songs: Int, val lists: Int) : LinkMessage

    /** Bilgisayar yeniden eşitlemek istiyor. */
    data object WantSync : LinkMessage

    /** Eşleşme karşıda kaldırıldı. */
    data object Forget : LinkMessage

    /** "Buradayım"; telefon ağdan çıkınca bilgisayar bunun gelmemesinden anlar. */
    data object Ping : LinkMessage

    fun encode(): String = when (this) {
        is Hello -> """{"t":"hello","name":${Json.quote(name)},"secret":${Json.quote(secret)}}"""
        is State -> with(state) {
            """{"t":"state","title":${Json.quote(title)},"artist":${Json.quote(artist)},"playing":$playing,"at":$positionMs,"ms":$durationMs,"volume":$volume,"shuffle":$shuffle,"repeat":$repeat,"liked":$liked,"cover":${Json.quote(cover)},"color":$color,"queue":[""" +
                queue.joinToString(",") { """{"i":${it.item},"t":${Json.quote(it.title)},"a":${Json.quote(it.artist)}}""" } + "]}"
        }
        is Do -> when (command) {
            LinkCommand.Toggle -> """{"t":"do","c":"toggle"}"""
            LinkCommand.Next -> """{"t":"do","c":"next"}"""
            LinkCommand.Previous -> """{"t":"do","c":"previous"}"""
            LinkCommand.Shuffle -> """{"t":"do","c":"shuffle"}"""
            LinkCommand.Repeat -> """{"t":"do","c":"repeat"}"""
            LinkCommand.Like -> """{"t":"do","c":"like"}"""
            is LinkCommand.Seek -> """{"t":"do","c":"seek","v":${command.ms}}"""
            is LinkCommand.Volume -> """{"t":"do","c":"volume","v":${command.value}}"""
            is LinkCommand.Jump -> """{"t":"do","c":"jump","v":${command.item}}"""
        }
        is WantCover -> """{"t":"cover?","key":${Json.quote(key)}}"""
        is CoverIs -> """{"t":"cover","key":${Json.quote(key)},"image":${Json.quote(Base64.getEncoder().encodeToString(image))}}"""
        is Sync -> """{"t":"sync","backup":${Json.quote(backup)}}"""
        is Synced -> """{"t":"synced","songs":$songs,"lists":$lists}"""
        WantSync -> """{"t":"sync?"}"""
        Forget -> """{"t":"forget"}"""
        Ping -> """{"t":"ping"}"""
    }

    companion object {
        private val KEY = Regex("[0-9a-f]{8,64}")

        /** Tanınmayan ileti null: yeni sürüm yeni söz söyleyebilir. Bozuk olan IOException. */
        fun decode(text: String): LinkMessage? {
            val json = try {
                Json.parse(text)
            } catch (_: JsonException) {
                throw IOException("Anlaşılmayan ileti")
            }
            return when (json.text("t")) {
                "hello" -> Hello(json.text("name")?.clean() ?: throw IOException("Adsız"), json.text("secret")?.takeIf { it.length in 24..128 })
                "state" -> State(
                    LinkState(
                        json.text("title")?.clean(), json.text("artist")?.clean(), json.bool("playing"), (json.long("at") ?: 0).coerceAtLeast(0), (json.long("ms") ?: 0).coerceAtLeast(0),
                        (json.double("volume") ?: 1.0).toFloat().coerceIn(0f, 1f), json.bool("shuffle"), (json.int("repeat") ?: 0).coerceIn(0, 2), json.bool("liked"), json.text("cover")?.takeIf(KEY::matches), json.int("color"),
                        json.objects("queue").take(200).mapNotNull { row -> LinkSong(row.long("i") ?: return@mapNotNull null, row.text("t")?.clean() ?: return@mapNotNull null, row.text("a")?.clean()) },
                    ),
                )
                "do" -> command(json)?.let(::Do)
                "cover?" -> json.text("key")?.takeIf(KEY::matches)?.let(::WantCover)
                "cover" -> {
                    val image = try {
                        Base64.getDecoder().decode(json.text("image").orEmpty())
                    } catch (_: IllegalArgumentException) {
                        throw IOException("Bozuk kapak")
                    }
                    json.text("key")?.takeIf(KEY::matches)?.let { CoverIs(it, image) }
                }
                "sync" -> json.text("backup")?.let(::Sync)
                "synced" -> Synced(json.int("songs") ?: 0, json.int("lists") ?: 0)
                "sync?" -> WantSync
                "forget" -> Forget
                "ping" -> Ping
                else -> null
            }
        }

        private fun command(json: JsonObject): LinkCommand? = when (json.text("c")) {
            "toggle" -> LinkCommand.Toggle
            "next" -> LinkCommand.Next
            "previous" -> LinkCommand.Previous
            "shuffle" -> LinkCommand.Shuffle
            "repeat" -> LinkCommand.Repeat
            "like" -> LinkCommand.Like
            "seek" -> json.long("v")?.let { LinkCommand.Seek(it.coerceAtLeast(0)) }
            "volume" -> json.double("v")?.let { LinkCommand.Volume(it.toFloat().coerceIn(0f, 1f)) }
            "jump" -> json.long("v")?.let(LinkCommand::Jump)
            else -> null
        }

        private fun String.clean(): String? = filter { it >= ' ' }.trim().take(300).ifEmpty { null }
    }
}
