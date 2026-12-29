package com.eren.muzik.backup

import com.eren.muzik.core.TextKey
import com.eren.muzik.net.Json
import com.eren.muzik.net.JsonException
import com.eren.muzik.net.JsonObject
import kotlin.math.abs

/** Şarkının kendisi değil izi; geri yüklerken önce [key], sonra ad ve süreyle bulunur. */
data class BackupSong(
    val title: String,
    /** Dosyanın etiketindeki ad; elle düzeltilmiş ad yeni telefonda bununla bulunur. */
    val rawTitle: String,
    val artist: String?,
    val album: String?,
    val durationMs: Long,
    /** YouTube video kimliği ya da katalog anahtarı. */
    val key: String?,
    val liked: Boolean = false,
    val neverPlay: Boolean = false,
    val plays: Int = 0,
    val lastPlayedAt: Long? = null,
    val edited: Boolean = false,
)

/** [songs] yedekteki şarkıların sıra numaraları. */
data class BackupList(val name: String, val createdAt: Long, val songs: List<Int>, val mix: Boolean = false, val choices: List<BackupMix> = emptyList())

/** Elle kurulan geçiş; [from] ve [to] yedekteki sıra numaraları. */
data class BackupMix(val from: Int, val to: Int, val style: String, val length: Int, val leave: Double, val enter: Double)
data class BackupPlay(val song: Int, val startedAt: Long, val listenedMs: Long, val reason: String, val signals: Int = 0, val device: String? = null)
data class BackupFollow(val name: String, val number: String?, val at: Long)

/** Tek dosyalık yedek. Müzik dosyaları, kapaklar ve API anahtarları içinde yoktur. */
data class Backup(
    val createdAt: Long,
    val songs: List<BackupSong>,
    val lists: List<BackupList>,
    val plays: List<BackupPlay>,
    val follows: List<BackupFollow>,
    /** Değerler Boolean, Long ya da String. */
    val settings: Map<String, Any>,
) {
    fun toJson(): String = buildString {
        append("""{"app":"muzik","version":$VERSION,"created":$createdAt,"songs":[""")
        songs.joinTo(this, ",") {
            """{"t":${Json.quote(it.title)},"r":${Json.quote(it.rawTitle)},"a":${Json.quote(it.artist)},"b":${Json.quote(it.album)},"ms":${it.durationMs},"k":${Json.quote(it.key)},"like":${it.liked},"never":${it.neverPlay},"n":${it.plays},"last":${it.lastPlayedAt},"edit":${it.edited}}"""
        }
        append("""],"lists":[""")
        lists.joinTo(this, ",") { """{"name":${Json.quote(it.name)},"at":${it.createdAt},"songs":${it.songs},"mix":${it.mix},"mixes":${it.choices.joinToString(",", "[", "]") { one -> """[${one.from},${one.to},${Json.quote(one.style)},${one.length},${one.leave},${one.enter}]""" }}}""" }
        append("""],"plays":[""")
        plays.joinTo(this, ",") { """[${it.song},${it.startedAt},${it.listenedMs},${Json.quote(it.reason)},${it.signals},${Json.quote(it.device)}]""" }
        append("""],"follows":[""")
        follows.joinTo(this, ",") { """{"name":${Json.quote(it.name)},"no":${Json.quote(it.number)},"at":${it.at}}""" }
        append("""],"settings":{""")
        settings.entries.joinTo(this, ",") { (name, value) -> Json.quote(name) + ":" + if (value is String) Json.quote(value) else value.toString() }
        append("}}")
    }

    companion object {
        private const val VERSION = 1
        private val REASONS = setOf("completed", "skipped", "stopped")

        /** Bu uygulamanın yedeği değilse JsonException. Bozuk satır atlanır, kalanı okunur. */
        fun parse(text: String): Backup {
            val json = Json.parse(text)
            if (json.text("app") != "muzik" || (json.int("version") ?: 0) !in 1..VERSION) throw JsonException("Müzik yedeği değil")
            val songs = json.objects("songs").map {
                val title = it.text("t") ?: throw JsonException("Adsız şarkı")
                BackupSong(
                    title, it.text("r") ?: title, it.text("a"), it.text("b"), it.long("ms") ?: 0, it.text("k"), it.bool("like"), it.bool("never"), (it.int("n") ?: 0).coerceAtLeast(0), it.long("last"), it.bool("edit"),
                )
            }
            fun List<Any?>.places() = mapNotNull { (it as? Double)?.toInt()?.takeIf(songs.indices::contains) }
            return Backup(
                json.long("created") ?: 0, songs,
                json.objects("lists").mapNotNull { list -> list.text("name")?.let { BackupList(it, list.long("at") ?: 0, list.list("songs").places(), list.bool("mix"), list.list("mixes").mapNotNull { row -> mix(row, songs.size) }) } },
                json.list("plays").mapNotNull { row ->
                    val (song, at, ms, reason) = (row as? List<*>)?.takeIf { it.size in 4..6 } ?: return@mapNotNull null
                    if (song !is Double || at !is Double || ms !is Double || reason !in REASONS || song.toInt() !in songs.indices) null else BackupPlay(song.toInt(), at.toLong(), ms.toLong(), reason as String, ((row as List<*>).getOrNull(4) as? Double)?.toInt() ?: 0, row.getOrNull(5) as? String)
                },
                json.objects("follows").mapNotNull { follow -> follow.text("name")?.let { BackupFollow(it, follow.text("no"), follow.long("at") ?: 0) } },
                json.obj("settings")?.let(::settings).orEmpty(),
            )
        }

        private fun mix(row: Any?, songs: Int): BackupMix? {
            val parts = (row as? List<*>)?.takeIf { it.size == 6 } ?: return null
            val style = parts[2] as? String ?: return null
            val (from, to, length, leave, enter) = listOf(0, 1, 3, 4, 5).map { parts[it] as? Double ?: return null }
            return BackupMix(from.toInt(), to.toInt(), style, length.toInt(), leave, enter).takeIf { it.from in 0 until songs && it.to in 0 until songs }
        }

        private fun settings(json: JsonObject): Map<String, Any> = buildMap {
            json.names.forEach { name -> (json.text(name) ?: json.long(name) ?: json.bool(name)).let { put(name, it) } }
        }
    }
}

/** Kitaplıktaki şarkı; eşleştirmek için. */
data class HaveSong(val id: Long, val title: String, val rawTitle: String, val artist: String?, val durationMs: Long, val key: String?)

/** Yedekteki şarkıları kitaplıktakilerle eşler. */
class BackupMatcher(have: List<HaveSong>) {
    private val byKey = have.filter { it.key != null }.associateBy { it.key }
    private val byTitle = have.groupBy { TextKey.norm(it.title) }
    private val byRaw = have.groupBy { TextKey.norm(it.rawTitle) }

    fun find(song: BackupSong): Long? {
        song.key?.let { key -> byKey[key]?.let { return it.id } }
        val same = byTitle[TextKey.norm(song.title)].orEmpty() + byRaw[TextKey.norm(song.rawTitle)].orEmpty()
        val near = same.filter { abs(it.durationMs - song.durationMs) < 3_000 }
        val artist = TextKey.norm(song.artist.orEmpty())
        // Sanatçı da tutuyorsa o; tutmuyorsa ancak tek aday varsa.
        return (near.find { TextKey.norm(it.artist.orEmpty()) == artist } ?: near.distinctBy { it.id }.singleOrNull()?.takeIf { it.artist == null || song.artist == null || song.edited })?.id
    }
}
