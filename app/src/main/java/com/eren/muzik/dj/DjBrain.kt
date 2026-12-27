package com.eren.muzik.dj

import com.eren.muzik.core.TextKey
import com.eren.muzik.net.Json
import com.eren.muzik.net.JsonException
import java.time.Instant
import java.time.ZoneId
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.random.Random

/** DJ'in bölümleri. */
enum class DjKind {
    /** Günün bu saatinde dinlenenler. */
    NOW,

    /** Son iki haftada elden düşmeyenler. */
    REPEAT,

    /** Sevilip aylardır açılmayanlar. */
    THROWBACK,

    /** Tek sanatçı. */
    ARTIST,
    LIKED,

    /** Telefonda duran ama hiç çalınmayanlar. */
    UNHEARD,
    DECADE,

    /** İnternetten, hiç duyulmamış şarkılar. */
    DISCOVER,

    /** Sevilen sanatçının yeni yayını. */
    RELEASE,

    /** Kullanıcının isteği. */
    REQUEST;

    val online get() = this == DISCOVER || this == RELEASE
}

/** Ne kadar yeni şey çalsın? */
enum class DjTaste { FAMILIAR, BALANCED, NEW }

data class DjSong(
    val id: Long,
    val title: String,
    val artist: String?,
    val artistId: Long? = null,
    val durationMs: Long = 200_000,
    val liked: Boolean = false,
    val playCount: Int = 0,
    val year: Int? = null,
    /** Dosyası telefonda. */
    val local: Boolean = true,
    /** "Bir daha çalma" ya da dosyası yok. */
    val blocked: Boolean = false,
) {
    val key: String get() = TextKey.norm(title) + "|" + TextKey.norm(artist.orEmpty())
}

data class DjPlay(val songId: Long, val startedAt: Long, val listenedMs: Long, val completed: Boolean) {
    /** Yarım dakikadan önce geçildi. */
    val skipped get() = !completed && listenedMs < 30_000
}

/** Söylenecek cümlenin gerçekleri; cümleyi [DjLines] kurar. Bilinmeyen boş kalır, uydurulmaz. */
data class DjFacts(val name: String? = null, val title: String? = null, val number: Int? = null)

/** [songs] çalınacak sırada. */
data class DjBlock(val kind: DjKind, val songs: List<Long>, val facts: DjFacts = DjFacts())

/** Bölüm türlerinin tuttu/tutmadı sayıları; eskidikçe unutulur ki zevk değişince DJ de değişsin. */
data class DjMemory(val scores: Map<DjKind, Pair<Double, Double>> = emptyMap()) {
    fun heard(kind: DjKind, good: Boolean, weight: Double = 1.0): DjMemory {
        val (up, down) = scores[kind] ?: (0.0 to 0.0)
        return DjMemory(scores + (kind to if (good) up * FADE + weight to down * FADE else up * FADE to down * FADE + weight))
    }

    fun save(): String = scores.entries.joinToString(",", "{", "}") { (kind, score) -> "\"$kind\":[${score.first},${score.second}]" }

    companion object {
        private const val FADE = 0.95

        fun restore(text: String?): DjMemory = try {
            val json = text?.let(Json::parse)
            DjMemory(
                DjKind.entries.mapNotNull { kind ->
                    val (up, down) = json?.list(kind.name)?.map { (it as? Double)?.takeIf { value -> value in 0.0..1_000.0 } }?.takeIf { it.size == 2 } ?: return@mapNotNull null
                    if (up == null || down == null) null else kind to (up to down)
                }.toMap(),
            )
        } catch (_: JsonException) {
            DjMemory()
        }
    }
}

/**
 * Ne çalınacağına karar verir. Android'i ve interneti bilmez.
 *
 * Tür seçimi Thompson örneklemesidir: her türün tutma olasılığından bir örnek çekilir, en yükseği çalınır. Tutan tür sık
 * gelir ama ötekiler de ara sıra denenir. Şarkı seçimi zamanla eskiyen puanla: bitirilen ve beğenilen artırır, atlanan
 * düşürür, sanatçısının puanı da katılır. Dinlenmiş şarkı [restDays] gün, atlanan iki hafta dinlenir.
 */
class DjBrain(songs: List<DjSong>, private val plays: List<DjPlay>, private val now: Long, private val zone: ZoneId, private val restDays: Int, private val random: Random = Random.Default,
    /** Seçilen duygular ve ölçülen şarkılar. */
    blend: DjBlend = DjBlend(), feels: Map<Long, DjFeel> = emptyMap(),
) {
    private val usable = songs.filter { !it.blocked && it.durationMs in 60_000..900_000 }

    /** Duyguya uyanlar; seçim yoksa hepsi. Az bulunursa en yakınlar, ki DJ susmasın. */
    private val suited: List<DjSong> = if (blend.parts.isEmpty()) usable else {
        val fits = usable.filter { it.local }.map { it to blend.fits(feels[it.id], it.year) }.sortedByDescending { it.second }
        fits.take(maxOf(LEAST_SUITED, minOf(fits.count { it.second >= SUITS }, fits.size / 2))).map { it.first }
    }
    private val byId = usable.associateBy { it.id }
    private val last = plays.groupBy { it.songId }.mapValues { (_, rows) -> rows.maxOf { it.startedAt } }

    /** Kitaplıktaki ve dinlenmiş bütün şarkılar; keşifte bunlar çıkmaz. */
    val knownKeys: Set<String> = songs.mapTo(HashSet()) { it.key }

    fun keysOf(ids: List<Long>): List<String> = ids.mapNotNull { byId[it]?.key }

    private val rested: Set<Long> = rested(suited)

    private fun rested(songs: List<DjSong>): Set<Long> {
        val skipped = plays.filter { it.skipped && now - it.startedAt < SKIP_REST_DAYS * DAY_MS }.mapTo(HashSet()) { it.songId }
        fun after(ms: Long) = songs.filter { it.id !in skipped && now - (last[it.id] ?: 0) > ms }.mapTo(HashSet()) { it.id }
        // Küçük kitaplıkta bu kadar dinlendirince çalacak şarkı kalmaz.
        return after(restDays * DAY_MS).takeIf { it.size >= LEAST_POOL } ?: after(DAY_MS / 2).takeIf { it.size >= LEAST_POOL } ?: songs.mapTo(HashSet()) { it.id }
    }

    private val songScore: Map<Long, Double> = plays.groupBy { it.songId }.mapValues { (_, rows) ->
        rows.sumOf { play -> 0.5.pow((now - play.startedAt).toDouble() / DAY_MS / HALF_LIFE_DAYS) * if (play.skipped) -1.2 else if (play.completed) 1.0 else 0.4 }
    }
    private val artistScore: Map<String, Double> = usable.filter { it.artist != null }.groupBy { it.artist!! }.mapValues { (_, own) -> own.sumOf { (songScore[it.id] ?: 0.0) + if (it.liked) 1.5 else 0.0 } / sqrt(own.size.toDouble()) }
    private val bestArtist = artistScore.values.maxOrNull()?.coerceAtLeast(1.0) ?: 1.0

    private fun score(song: DjSong): Double = (songScore[song.id] ?: 0.0).coerceIn(-3.0, 5.0) / 2 + (if (song.liked) 1.2 else 0.0) + 1.5 * (song.artist?.let(artistScore::get) ?: 0.0) / bestArtist + 1.4 * random.nextDouble()

    /** Puanda şans payı var; her şarkı bir kez puanlanır, yoksa sıralama kendiyle çelişir. */
    private fun ranked(songs: List<DjSong>) = songs.map { it to score(it) }.sortedByDescending { it.second }.map { it.first }

    /** Sevilen sanatçılar, en sevilenden. */
    val artists: List<String> = artistScore.entries.filter { it.value > 0 }.sortedByDescending { it.value }.map { it.key }

    /** Denenecek türler, öncelik sırasıyla. [recent] son bölümler; art arda aynısı gelmez. */
    fun order(memory: DjMemory, recent: List<DjKind>, taste: DjTaste, online: Boolean): List<DjKind> = DjKind.entries
        .filter { it != DjKind.REQUEST && (online || !it.online) && it != recent.lastOrNull() }
        .mapNotNull { kind ->
            val wish = wish(kind, taste)
            if (wish == 0.0) return@mapNotNull null
            val (up, down) = memory.scores[kind] ?: (0.0 to 0.0)
            // Bir önceki bölümden önce gelen de biraz beklesin.
            kind to beta(1 + up, 1 + down) * wish * if (kind == recent.getOrNull(recent.lastIndex - 1)) 0.4 else 1.0
        }.sortedByDescending { it.second }.map { it.first }

    private fun wish(kind: DjKind, taste: DjTaste): Double = when (taste) {
        DjTaste.FAMILIAR -> if (kind == DjKind.DISCOVER) 0.0 else if (kind == DjKind.RELEASE || kind == DjKind.UNHEARD) 0.35 else 1.0
        DjTaste.BALANCED -> if (kind == DjKind.DISCOVER) 1.3 else 1.0
        DjTaste.NEW -> when (kind) {
            DjKind.DISCOVER -> 3.0
            DjKind.RELEASE, DjKind.UNHEARD -> 1.6
            else -> 0.45
        }
    }

    /** Telefondakilerden bölüm; yeterli şarkı yoksa null. [used] bu oturumda çalanlar. [asked]: açıkça istendi, seçili duyguya bakılmaz. */
    fun block(kind: DjKind, used: Set<Long>, wanted: String? = null, asked: Boolean = false): DjBlock? {
        val from = if (asked) usable else suited
        val ready = if (asked) rested(usable) else rested
        val pool = from.filter { it.local && it.id in ready && it.id !in used }
        return when (kind) {
            DjKind.NOW -> {
                val part = part(hour(now))
                val counts = plays.filter { !it.skipped && part(hour(it.startedAt)) == part }.groupingBy { it.songId }.eachCount()
                val top = counts.entries.mapNotNull { (id, count) -> byId[id]?.artist?.let { it to count } }.groupBy({ it.first }, { it.second }).maxByOrNull { it.value.sum() }?.key
                // Söylenen sanatçıyla başlansın.
                val first = ranked(pool.filter { it.artist != null && it.artist == top }).firstOrNull()
                val rest = pick(pool.filter { it.id in counts && it.artist != first?.artist }).orEmpty()
                val songs = (listOfNotNull(first) + rest).take(SIZE)
                if (songs.size < LEAST) null else DjBlock(kind, songs.map { it.id }, DjFacts(first?.artist))
            }
            DjKind.REPEAT -> {
                val counts = plays.filter { !it.skipped && it.startedAt > now - 14 * DAY_MS }.groupingBy { it.songId }.eachCount().filterValues { it >= 2 }
                // Tam da sık çalınanlar: burada dinlenme süresi yarım gündür.
                val songs = from.filter { it.local && it.id in counts && it.id !in used && now - (last[it.id] ?: 0) > DAY_MS / 2 }
                val picked = pick(songs)?.sortedByDescending { counts.getValue(it.id) } ?: return null
                DjBlock(kind, picked.map { it.id }, DjFacts(picked[0].artist, picked[0].title, counts.getValue(picked[0].id)))
            }
            DjKind.THROWBACK -> {
                val songs = pool.filter { (it.liked || it.playCount >= 2) && last[it.id]?.let { at -> now - at > 45 * DAY_MS } == true }
                val picked = pick(songs) ?: return null
                DjBlock(kind, picked.map { it.id }, DjFacts(picked[0].artist, picked[0].title, ((now - last.getValue(picked[0].id)) / (30 * DAY_MS)).toInt()))
            }
            DjKind.ARTIST -> {
                val names = if (wanted != null) listOf(wanted) else artists.take(8).shuffled(random)
                val (name, songs) = names.map { name -> name to pool.filter { it.artist == name } }.firstOrNull { it.second.size >= LEAST } ?: return null
                DjBlock(kind, ranked(songs).take(SIZE).map { it.id }, DjFacts(name))
            }
            DjKind.LIKED -> pick(pool.filter { it.liked })?.let { DjBlock(kind, it.map(DjSong::id)) }
            DjKind.UNHEARD -> pick(pool.filter { it.playCount == 0 && it.id !in last })?.let { DjBlock(kind, it.map(DjSong::id), DjFacts(it[0].artist, it[0].title)) }
            DjKind.DECADE -> {
                val decades = pool.filter { it.year != null }.groupBy { it.year!! / 10 * 10 }.filter { (from, songs) -> songs.size >= SIZE && (wanted == null || from == wanted.toIntOrNull()) }
                val from = decades.keys.toList().ifEmpty { return null }.random(random)
                pick(decades.getValue(from))?.let { DjBlock(kind, it.map(DjSong::id), DjFacts(number = from)) }
            }
            DjKind.DISCOVER, DjKind.RELEASE, DjKind.REQUEST -> null
        }
    }

    /** Puanı yüksek olanlardan, sanatçı başına bir şarkı. Olmuyorsa iki. */
    private fun pick(songs: List<DjSong>): List<DjSong>? {
        val ranked = ranked(songs)
        val out = LinkedHashSet<DjSong>()
        for (most in 1..2) {
            for (song in ranked) if (out.size < SIZE && song !in out && (song.artist == null || out.count { it.artist == song.artist } < most)) out += song
        }
        return apart(out.toList()).takeIf { it.size >= LEAST }
    }

    private fun apart(songs: List<DjSong>): List<DjSong> {
        val left = songs.toMutableList()
        return buildList { while (left.isNotEmpty()) add(left.removeAt(left.indexOfFirst { it.artist == null || it.artist != lastOrNull()?.artist }.coerceAtLeast(0))) }
    }

    private fun hour(at: Long) = Instant.ofEpochMilli(at).atZone(zone).hour

    private fun part(hour: Int) = if (hour in 5..10) 0 else if (hour in 11..16) 1 else if (hour in 17..21) 2 else 3

    /** Beta dağılımından örnek: iki gamma örneğinin oranı (Marsaglia-Tsang; biçim en az 1). */
    private fun beta(a: Double, b: Double): Double = gamma(a).let { it / (it + gamma(b)) }

    private fun gamma(shape: Double): Double {
        val d = shape - 1.0 / 3
        val c = 1 / sqrt(9 * d)
        while (true) {
            val x = sqrt(-2 * ln(random.nextDouble().coerceAtLeast(1e-12))) * kotlin.math.cos(2 * Math.PI * random.nextDouble())
            val v = (1 + c * x).pow(3)
            if (v > 0 && ln(random.nextDouble().coerceAtLeast(1e-12)) < 0.5 * x * x + d - d * v + d * ln(v)) return d * v
        }
    }

    companion object {
        /** Bir bölümdeki şarkı. */
        const val SIZE = 4
        const val LEAST = 3
        private const val LEAST_POOL = 12

        /** Duyguya uyan en az şarkı ve uymuş sayılma sınırı. */
        private const val LEAST_SUITED = 24
        private const val SUITS = 0.5
        private const val SKIP_REST_DAYS = 14
        private const val HALF_LIFE_DAYS = 30.0
        private const val DAY_MS = 24 * 60 * 60 * 1000L
    }
}

/** Yazıyla istek. */
sealed interface DjWish {
    data class Kind(val kind: DjKind, val wanted: String? = null) : DjWish

    /** Kitaplıkta yok; katalogda aranacak. */
    data class Search(val text: String) : DjWish

    companion object {
        private val DECADE = Regex("(?:^| )((?:19|20)?\\d0) ?(?:lar|ler|li|lu)?")

        fun of(text: String, artists: List<String>): DjWish {
            val asked = " " + TextKey.norm(text) + " "
            artists.filter { it.isNotBlank() && " ${TextKey.norm(it)} " in asked }.maxByOrNull { it.length }?.let { return Kind(DjKind.ARTIST, it) }
            DECADE.find(asked.trimEnd())?.groupValues?.get(1)?.toInt()?.let { year ->
                val from = if (year >= 1900) year else if (year >= 40) 1900 + year else 2000 + year
                return Kind(DjKind.DECADE, "$from")
            }
            fun says(vararg words: String) = words.any { " $it" in asked }
            return when {
                says("begendi", "begenil", "kalp") -> Kind(DjKind.LIKED)
                says("unuttu", "nostalji", "eskiden din") -> Kind(DjKind.THROWBACK)
                says("hic calma", "hic dinleme") -> Kind(DjKind.UNHEARD)
                says("yeni cikan", "yeni yayin") -> Kind(DjKind.RELEASE)
                says("yeni bir sey", "yeni seyler", "yeni sarki", "kesfet", "bilmedigim") -> Kind(DjKind.DISCOVER)
                else -> Search(text.trim().take(80))
            }
        }
    }
}
