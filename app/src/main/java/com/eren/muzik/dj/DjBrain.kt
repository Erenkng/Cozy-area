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
    REQUEST,

    /** Kurulan setin bir parçası. */
    SET;

    val online get() = this == DISCOVER || this == RELEASE

    /** Kullanıcının daha önce duymadığı şarkılar. */
    val daring get() = this == DISCOVER || this == UNHEARD || this == RELEASE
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
    /** DJ şarkıyı son nakaratından sonra bırakacaksa o yer; sonuna dek çalacaksa 0. */
    val leaveMs: Long = 0,
    /** Dosyası telefonda. */
    val local: Boolean = true,
    /** "Bir daha çalma" ya da dosyası yok. */
    val blocked: Boolean = false,
) {
    /** DJ çalarken duyulacak süre. */
    val heardMs: Long get() = if (leaveMs in 1 until durationMs) leaveMs else durationMs
    val key: String get() = TextKey.norm(title) + "|" + TextKey.norm(artist.orEmpty())
}

data class DjPlay(val songId: Long, val startedAt: Long, val listenedMs: Long, val completed: Boolean, /** [DjSignal] bitleri. */ val signals: Int = 0, /** Sesin çıktığı aygıt; eski satırda null. */ val device: String? = null) {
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
    blend: DjBlend = DjBlend(), private val feels: Map<Long, DjFeel> = emptyMap(),
    val know: DjKnow = DjKnow(songs, plays, now, zone, feels), private val guess: DjGuess = DjGuess(),
    /** Bu oturumda dinlenenler ve değerleri, eskiden yeniye. */
    private val tonight: List<Pair<Long, Double>> = emptyList(),
    /** Oturumun kuralları; hiçbir bölüm bunların dışına çıkmaz. */
    private val rules: DjOrder = DjOrder(),
    guest: Map<String, Int> = emptyMap(),
    private val topics: Map<Long, Set<DjTopic>> = emptyMap(),
    /** Sözü Türkçe olan şarkılar true, yabancı olanlar false. */
    private val turkish: Map<Long, Boolean> = emptyMap(),
    apart: (Long, Long) -> Double = { _, _ -> 0.0 },
) {
    private val usable = songs.filter { !it.blocked && it.durationMs in 60_000..900_000 && (rules.empty || meets(it, rules)) }
    private val path = DjPath(this, feels, apart)

    private val guest = guest.entries.associate { TextKey.norm(it.key) to it.value / 100.0 }

    /** Birlikte dinlenen bu sanatçıyı ne kadar seviyor, 0-1. */
    fun guestLoves(song: DjSong): Double = if (guest.isEmpty()) 0.0 else song.artist?.let { guest[TextKey.norm(it)] } ?: 0.0

    fun meets(song: DjSong, order: DjOrder) = order.allows(song, feels[song.id], topics[song.id].orEmpty(), turkish[song.id])

    /** Duyguya uyanlar; seçim yoksa hepsi. Az bulunursa en yakınlar, ki DJ susmasın. */
    private val suited: List<DjSong> = if (blend.parts.isEmpty()) usable else {
        val fits = usable.filter { it.local }.map { it to blend.fits(feels[it.id], it.year) }.sortedByDescending { it.second }
        fits.take(maxOf(LEAST_POOL, fits.count { it.second >= SUITS })).map { it.first }
    }
    private val byId = usable.associateBy { it.id }

    /** Kurallara uyan yeterli şarkı var. */
    val enough: Boolean get() = usable.count { it.local } >= 8

    /** Kitaplıktaki bütün sanatçılar; yazılan istekte aranır. */
    val names: List<String> = songs.mapNotNull { it.artist }.distinct()
    private val everyId = songs.associateBy { it.id }
    private val last = plays.groupBy { it.songId }.mapValues { (_, rows) -> rows.maxOf { it.startedAt } }

    /** Kitaplıktaki ve dinlenmiş bütün şarkılar; keşifte bunlar çıkmaz. */
    val knownKeys: Set<String> = songs.mapTo(HashSet()) { it.key }

    fun keysOf(ids: List<Long>): List<String> = ids.mapNotNull { byId[it]?.key }

    private val rested: Set<Long> = rested(suited)

    private fun rested(songs: List<DjSong>): Set<Long> {
        val skipped = plays.filter { it.skipped && now - it.startedAt < SKIP_REST_DAYS * DAY_MS }.mapTo(HashSet()) { it.songId } + know.tired
        fun after(ms: Long) = songs.filter { it.id !in skipped && now - (last[it.id] ?: 0) > ms }.mapTo(HashSet()) { it.id }
        // Küçük kitaplıkta bu kadar dinlendirince çalacak şarkı kalmaz.
        return after(restDays * DAY_MS).takeIf { it.size >= LEAST_POOL } ?: after(DAY_MS / 2).takeIf { it.size >= LEAST_POOL } ?: songs.mapTo(HashSet()) { it.id }
    }

    /** [previous] hemen önce çalan. */
    fun signs(song: DjSong, previous: Long? = null): DjSigns {
        val unknown = song.playCount == 0 && song.id !in last
        val before = previous?.let(everyId::get)
        return DjSigns(
            know.love(song), know.artist(song), know.chosen(song), know.worn(song), know.time(song), know.place(song), know.period(song), know.tonight(song, tonight),
            previous?.let { know.follows(it, song.id) } ?: 0.0, before?.let { know.near(it, song) * 2 - 0.8 } ?: 0.0, if (unknown) know.kin(song) else 0.0, if (unknown) 1.0 else 0.0,
        )
    }

    /** Bu şarkıyı bitirme olasılığı. */
    fun chance(song: DjSong, previous: Long? = null): Double = guess.of(signs(song, previous))
    fun song(id: Long): DjSong? = everyId[id]

    private fun score(song: DjSong): Double = appeal(song)

    /** Şarkının tek başına çekiciliği; biraz şans payıyla, ki her akşam aynı yol çıkmasın. */
    internal fun appeal(song: DjSong): Double {
        val chance = chance(song)
        // Konuğun sevdiği, ev sahibi de seviyorsa çok, sevmiyorsa az öne geçer: seçilen ikisinin ortağıdır.
        return DjPath.odds(chance) + 1.5 * random.nextDouble() + GUEST * guestLoves(song) * chance
    }

    /** Puanda şans payı var; her şarkı bir kez puanlanır, yoksa sıralama kendiyle çelişir. */
    private fun ranked(songs: List<DjSong>) = songs.map { it to score(it) }.sortedByDescending { it.second }.map { it.first }

    /** Sevilen sanatçılar, en sevilenden. */
    val artists: List<String> = know.artistLove.entries.filter { it.value > 0 }.sortedByDescending { it.value }.map { it.key }

    /**
     * Denenmemişe ne kadar yer var? Üst üste iki şarkı tuttuysa çok; son şarkı geçildiyse neredeyse hiç: önce tanıdık bir
     * şarkıyla güven tazelenir.
     */
    private val daring: Double = tonight.takeLast(2).map { it.second }.let { recent -> if (recent.isEmpty()) 0.7 else if (recent.last() < -0.2) 0.12 else if (recent.size == 2 && recent.all { it > 0.3 }) 1.3 else 0.8 }

    /** Son çalandan sonrası buna göre seçilir. */
    private val before: DjSong? get() = tonight.lastOrNull()?.first?.let(everyId::get)

    /**
     * [order] şartlarına uyanlardan bölüm; üçten az şarkı varsa null. "Gibi" denen sanatçının kendisi gelmez, sevilen
     * şarkılarına benzeyenler gelir.
     */
    fun fit(order: DjOrder, used: Set<Long>, size: Int = SIZE): DjBlock? {
        val pool = usable.filter { it.local && it.id !in used && meets(it, order) }
        val fresh = pool.filter { it.id in rested(usable) }.takeIf { it.size >= size } ?: pool
        val model = order.like?.let { name -> usable.filter { TextKey.norm(it.artist.orEmpty()) == TextKey.norm(name) }.sortedByDescending(::score).take(6) }.orEmpty()
        val close = if (model.isEmpty()) fresh else fresh.map { song -> song to model.map { know.near(song, it) }.average() }.sortedByDescending { it.second }.take(maxOf(size * 3, 14)).map { it.first }
        val picked = path.walk(close, List(size) { DjStop() }, before) ?: path.walk(close, List(LEAST) { DjStop() }, before) ?: return null
        return DjBlock(DjKind.REQUEST, picked.map { it.id })
    }

    /** Kurulan setin sıradaki parçası; [stops] duraklar. Dinlenmiş şarkı yetmezse az önce dinlenenler de girer, setin kendisi yinelenmez. */
    fun leg(stops: List<DjStop>, used: Set<Long>, from: Long?, goal: Long? = null, fillMs: Long? = null, pace: Int? = null): List<Long>? {
        val all = suited.filter { it.local && it.id !in used && it.id != goal }
        val pool = all.filter { it.id in rested }.takeIf { it.size >= stops.size * 3 } ?: all
        return path.walk(pool, stops, from?.let(everyId::get) ?: before, goal?.let(everyId::get), fillMs, pace)?.map { it.id }
    }

    /** İki şarkı ne kadar uzak? Yolculuğun kaç durak süreceğini belirler. */
    fun distance(a: Long?, b: Long): Double = if (a == null) 0.7 else everyId[a]?.let { x -> everyId[b]?.let { y -> 1 - know.near(x, y) } } ?: 0.7

    /** Denenecek türler, öncelik sırasıyla. [recent] son bölümler; art arda aynısı gelmez. */
    fun order(memory: DjMemory, recent: List<DjKind>, taste: DjTaste, online: Boolean): List<DjKind> = DjKind.entries
        .filter { it != DjKind.REQUEST && it != DjKind.SET && (online || !it.online) && it != recent.lastOrNull() }
        .mapNotNull { kind ->
            val wish = wish(kind, taste) * if (kind.daring) daring else 1.0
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
            DjKind.DISCOVER, DjKind.RELEASE, DjKind.REQUEST, DjKind.SET -> null
        }
    }

    /** Puanı yüksek olanlardan, sanatçı başına bir şarkı. Olmuyorsa iki. */
    private fun pick(songs: List<DjSong>): List<DjSong>? {
        val ranked = ranked(songs)
        val out = LinkedHashSet<DjSong>()
        for (most in 1..2) {
            for (song in ranked) if (out.size < SIZE && song !in out && (song.artist == null || out.count { it.artist == song.artist } < most)) out += song
        }
        // Aday, gerekenden çok: hangi dördünün hangi sırayla geleceğine birlikte bakılır.
        if (out.size < SIZE) return chained(out.toList()).takeIf { it.size >= LEAST }
        val wide = LinkedHashSet(out)
        for (song in ranked) if (wide.size < SIZE * 3 && song !in wide && (song.artist == null || wide.count { it.artist == song.artist } < 2)) wide += song
        return path.walk(wide.toList(), contour(), before) ?: chained(out.toList())
    }

    /**
     * Set kurulmamışken de akşamın bir gidişi vardır: bu saatte genelde ne kadar dinleniyorsa ona göre hafifçe yükselir, sona doğru
     * iner ve en sevilenler sona yakın gelir. Oturumun boyu bilinmiyorsa düz gider.
     */
    private fun contour(): List<DjStop> {
        val usual = know.usualMinutes ?: return List(SIZE) { DjStop() }
        val rest = know.habit?.energy ?: 0.0
        return List(SIZE) { i ->
            val part = ((tonight.size + i) * DjPath.USUAL_MS / 60_000.0 / usual).coerceIn(0.0, 1.0)
            DjStop(if (part >= 1.0) null else rest + 0.4 * kotlin.math.sin(Math.PI * part), close = part in 0.8..0.99)
        }
    }

    /** İlki yerinde kalır; sonrakiler bir öncekine en çok yakışan. Yan yana tutmayan ikili ve aynı sanatçı ayrılır. */
    private fun chained(songs: List<DjSong>): List<DjSong> {
        val left = songs.toMutableList()
        return buildList {
            while (left.isNotEmpty()) {
                val before = lastOrNull()
                val next = if (before == null) left.first() else left.maxBy { fits(before, it) - if (it.artist != null && it.artist == before.artist) 5 else 0 }
                left -= next
                add(next)
            }
        }
    }

    /** [b], [a]'nın ardından ne kadar yakışır; geçmişteki sonuç benzerlikten ağır basar. */
    fun fits(a: DjSong, b: DjSong): Double = 1.4 * know.follows(a.id, b.id) + 0.5 * know.near(a, b)

    /** [songs] sıradakiler; az önce olanlardan sonra umudu azalan varsa yerine aynı sayıda daha iyisi, yoksa null. */
    fun better(songs: List<Long>, used: Set<Long>): List<Long>? {
        val known = songs.mapNotNull(byId::get)
        if (known.size != songs.size || known.isEmpty()) return null
        val hope = known.map { chance(it) }.average()
        val pool = suited.filter { it.local && it.id in rested && it.id !in used && it.id !in songs && (it.playCount > 0 || it.liked) }
        val best = pick(pool)?.take(songs.size)?.takeIf { it.size == songs.size } ?: return null
        return best.map { it.id }.takeIf { best.map { chance(it) }.average() > hope + 0.12 }
    }

    /** Şarkının seçilme nedenleri, en güçlüsü başta; en çok [most]. [kind] ve [facts] içinde geldiği bölüm. */
    fun why(id: Long, previous: Long?, kind: DjKind?, facts: DjFacts?, most: Int = 3): List<DjWhy> {
        val song = everyId[id] ?: return listOfNotNull(facts?.name?.takeIf { kind == DjKind.DISCOVER }?.let { DjWhy(DjWhy.Kind.FOUND, it) })
        val signs = signs(song, previous)
        val found = ArrayList<Pair<DjWhy, Double>>()
        fun add(why: DjWhy, strength: Double) { if (strength > 0) found += why to strength }
        if (kind == DjKind.REQUEST) add(DjWhy(DjWhy.Kind.ASKED, facts?.name), 3.0)
        if (kind == DjKind.DISCOVER && facts?.name != null) add(DjWhy(DjWhy.Kind.FOUND, facts.name), 2.5)
        if (guestLoves(song) > 0.2) add(DjWhy(DjWhy.Kind.GUEST, song.artist), 1.0 + guestLoves(song))
        val good = tonight.lastOrNull { it.second > 0.3 && it.first != id }?.first?.let(everyId::get)
        if (good != null && signs.tonight > 0.25) add(DjWhy(DjWhy.Kind.TONIGHT, good.title), 1.4 * signs.tonight)
        val before = previous?.let(everyId::get)
        if (before != null && signs.follows > 0.3) add(DjWhy(DjWhy.Kind.AFTER, before.title), 1.6 * signs.follows)
        val mate = know.companion(song)
        if (mate != null) add(DjWhy(DjWhy.Kind.TOGETHER, mate.first.title), 0.9 * mate.second)
        val kin = know.nearestLoved(song)
        if (kin != null && kin.second > 0.6 && signs.unknown > 0) add(DjWhy(DjWhy.Kind.SOUNDS, kin.first.title), 1.3 * kin.second)
        if (signs.time > 0.35) add(DjWhy(DjWhy.Kind.TIME, song.artist.takeIf { it != null && it == know.habit?.artist }), signs.time)
        if (signs.place > 0.4) add(DjWhy(DjWhy.Kind.PLACE), 0.9 * signs.place)
        if (song.artist != null && song.artist == know.period.artist) add(DjWhy(DjWhy.Kind.PERIOD, song.artist), 1.1)
        else if (song.year != null && song.year / 10 * 10 == know.period.decade) add(DjWhy(DjWhy.Kind.PERIOD, number = song.year / 10 * 10), 1.0)
        val away = know.daysSince(id)
        if (away != null && away > 45 && (song.liked || song.playCount >= 2)) add(DjWhy(DjWhy.Kind.MISSED, number = (away / 30).toInt()), 1.2)
        know.recentCount(id, 14).let { if (it >= 2) add(DjWhy(DjWhy.Kind.OFTEN, number = it), 0.3 + 0.15 * it) }
        know.finished(id).let { if (it >= 3) add(DjWhy(DjWhy.Kind.FINISHED, number = it), 0.55) }
        if (song.liked) add(DjWhy(DjWhy.Kind.LIKED), 0.6)
        if (song.artist != null && song.artist in artists.take(5)) add(DjWhy(DjWhy.Kind.ARTIST, song.artist), 0.5)
        if (signs.unknown > 0 && song.local) add(DjWhy(DjWhy.Kind.UNHEARD), 0.4)
        return found.sortedByDescending { it.second }.map { it.first }.distinctBy { it.kind }.take(most)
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

        /** Birlikte dinlenenin sevdiğinin ağırlığı. */
        private const val GUEST = 0.7
        const val LEAST = 3
        private const val LEAST_POOL = 12

        /** Şarkının duyguya uymuş sayıldığı sınır. */
        private const val SUITS = 0.5
        private const val SKIP_REST_DAYS = 14
        private const val DAY_MS = 24 * 60 * 60 * 1000L
    }
}

/** Yazıyla istek. */
sealed interface DjWish {
    data class Kind(val kind: DjKind, val wanted: String? = null) : DjWish

    /** Birden çok şart bir arada; [text] yazılanın kendisi. */
    data class Order(val order: DjOrder, val text: String) : DjWish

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
