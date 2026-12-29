package com.eren.muzik.dj

import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Dinlemenin sebebi: "sonraki"ye mi basıldı, yoksa başka bir liste mi açıldı? İkisinde de şarkı yarım kalır ama yalnız ilki
 * şarkı hakkında bir şey söyler.
 */
object DjSignal {
    /** Bu satır işaretleri bilen bir sürümde yazıldı; eskilerde 0'dır. */
    const val KNOWN = 1

    /** Kullanıcı sonrakine ya da başka bir sıraya geçti. */
    const val NEXT = 2

    /** Bitmeden başa sardı. */
    const val REPLAYED = 4

    /** Çalarken sesi açtı. */
    const val LOUDER = 8

    /** Sözlerini açtı. */
    const val LYRICS = 16

    /** Yalnız nakaratı çalınıyordu. */
    const val HOOK = 32
}

/** Bir dinlemeden anlaşılan, -1 (istemedi) ile 1 (bayıldı) arası; bir şey anlaşılmıyorsa null. */
fun DjPlay.value(durationMs: Long): Double? {
    // Nakarat setinde şarkının kendisi dinlenmiş sayılmaz; yalnız hemen geçilen bir şey söyler.
    if (signals and DjSignal.HOOK != 0) return if (signals and DjSignal.NEXT != 0 && listenedMs < 20_000) -0.5 else 0.2
    val part = if (completed) 1.0 else if (durationMs > 0) (listenedMs.toDouble() / durationMs).coerceIn(0.0, 1.0) else 0.5
    val known = signals and DjSignal.KNOWN != 0
    val left = signals and DjSignal.NEXT != 0
    val heard = when {
        completed -> 0.7
        // Eski satırda neden bırakıldığı yazmaz: yalnız erken geçilen sayılır.
        !known -> if (skipped) -0.9 else if (part > 0.6) 0.4 else 0.1
        !left -> if (part > 0.5) 0.4 else null
        listenedMs < 8_000 -> -1.0
        listenedMs < 30_000 -> -0.75
        part < 0.35 -> -0.45
        part < 0.6 -> -0.15
        part < 0.85 -> 0.25
        // Son nakaratı da dinleyip geçti: beğendi, yalnız bitmesini beklemedi.
        else -> 0.55
    }
    val more = (if (signals and DjSignal.REPLAYED != 0) 0.4 else 0.0) + (if (signals and DjSignal.LOUDER != 0) 0.15 else 0.0) + if (signals and DjSignal.LYRICS != 0) 0.15 else 0.0
    if (heard == null) return more.takeIf { it > 0 }
    return (heard + more).coerceIn(-1.0, 1.0)
}

/** Kullanıcının dönemi: son üç haftada öncekinden belirgin biçimde çok dinlediği. */
data class DjPeriod(val artist: String? = null, val decade: Int? = null, /** Hareketliliğin değişimi; belirgin değilse 0. */ val energy: Double = 0.0)

/** Haftanın bu saatinde genelde ne dinlendiği. */
data class DjHabit(val artist: String?, val energy: Double?, val plays: Int)

/**
 * Dinleme geçmişinden çıkarılan her şey: şarkıların birbiriyle, saatle, aygıtla ve son günlerle ilişkisi. Android'i ve
 * interneti bilmez. Bütün ölçüler -1 ile 1 arasındadır, bilinmeyen 0'dır.
 */
class DjKnow(
    private val songs: List<DjSong>,
    private val plays: List<DjPlay>,
    private val now: Long,
    private val zone: ZoneId,
    private val feels: Map<Long, DjFeel> = emptyMap(),
    /** Sesin tınısı; [DjSounds]. */
    private val sounds: DjSounds = DjSounds(emptyMap()),
    private val topics: Map<Long, Set<DjTopic>> = emptyMap(),
    /** Şarkının kaç listede olduğu. */
    private val lists: Map<Long, Int> = emptyMap(),
    /** Sesin şimdi çıktığı aygıt. */
    private val device: String? = null,
) {
    private val byId = songs.associateBy { it.id }

    /** Anlam taşıyan dinlemeler, eskiden yeniye. */
    private val heard: List<Heard> = plays.mapNotNull { play -> byId[play.songId]?.let { song -> play.value(song.durationMs)?.let { Heard(play, song, it) } } }.sortedBy { it.play.startedAt }

    private class Heard(val play: DjPlay, val song: DjSong, val value: Double)

    private fun faded(at: Long, halfDays: Double) = 0.5.pow((now - at).coerceAtLeast(0).toDouble() / DAY_MS / halfDays)

    // Şarkının ve sanatçının kendisi.

    private val songLove: Map<Long, Double> = heard.groupBy { it.song.id }.mapValues { (_, rows) -> rows.sumOf { faded(it.play.startedAt, 30.0) * it.value } }
    val artistLove: Map<String, Double> = songs.filter { it.artist != null }.groupBy { it.artist!! }.mapValues { (_, own) -> own.sumOf { (songLove[it.id] ?: 0.0) + if (it.liked) 1.5 else 0.0 } / sqrt(own.size.toDouble()) }
    private val bestArtist = artistLove.values.maxOrNull()?.coerceAtLeast(1.0) ?: 1.0

    fun love(song: DjSong): Double = squash((songLove[song.id] ?: 0.0) / 2)
    fun artist(song: DjSong): Double = song.artist?.let(artistLove::get)?.let { (it / bestArtist).coerceIn(-1.0, 1.0) } ?: 0.0

    /** Beğeni ve listeye konması; el ile yapılmış en açık işaretler. */
    fun chosen(song: DjSong): Double = ((if (song.liked) 0.7 else 0.0) + (0.25 * (lists[song.id] ?: 0)).coerceAtMost(0.5)).coerceAtMost(1.0)

    // Bıkkınlık.

    /**
     * Çok sevilen ama son zamanlarda hep erken geçilen şarkı: üç hafta dinlenir, sonra yeniden denenir. Yine tutmazsa süre
     * katlanır, çünkü son deneme de geçilenlere eklenmiştir.
     */
    val tired: Set<Long> = heard.groupBy { it.song.id }.filterValues { rows ->
        val bad = rows.reversed().takeWhile { it.value < 0 }.size
        val before = rows.dropLast(bad)
        bad >= 2 && before.size >= 4 && before.takeLast(8).map { it.value }.average() > 0.35 && now - rows.last().play.startedAt < 21 * DAY_MS * (bad - 1).coerceAtMost(4)
    }.keys

    /** Son on günde kendi ortalamasından ne kadar çok çalındığı: sevilen şarkı da peş peşe gelince yorar. */
    fun worn(song: DjSong): Double {
        val rows = heardBy[song.id] ?: return 0.0
        val recent = rows.count { now - it.play.startedAt < 10 * DAY_MS }
        return squash((recent - 3).coerceAtLeast(0) / 3.0)
    }
    private val heardBy = heard.groupBy { it.song.id }

    // Yan yana dinlenenler.

    /** Otuz dakikadan uzun ara yeni oturumdur. */
    val sessions: List<List<DjPlay>> = plays.sortedBy { it.startedAt }.fold(ArrayList<ArrayList<DjPlay>>()) { all, play ->
        val last = all.lastOrNull()?.lastOrNull()
        if (last != null && play.startedAt - (last.startedAt + last.listenedMs) < SESSION_GAP_MS) all.last() += play else all += arrayListOf(play)
        all
    }

    private val pairs = HashMap<Long, HashMap<Long, Double>>()
    private val after = HashMap<Long, HashMap<Long, Pair<Double, Double>>>()
    private val seen = HashMap<Long, Double>()

    init {
        val value = heard.associate { it.play to it.value }
        for (session in sessions) {
            val rows = session.mapNotNull { play -> value[play]?.let { play.songId to it } }
            rows.forEachIndexed { i, (a, va) ->
                if (va > 0) seen.merge(a, 1.0, Double::plus)
                for (far in 1..REACH) {
                    val (b, vb) = rows.getOrNull(i + far) ?: break
                    if (a == b) continue
                    if (va > 0 && vb > 0) {
                        val weight = 1.0 / far
                        pairs.getOrPut(a) { HashMap() }.merge(b, weight, Double::plus)
                        pairs.getOrPut(b) { HashMap() }.merge(a, weight, Double::plus)
                    }
                    // Sıradaki şarkı neden geçildi? Önceki seviliyorsa ikisi yan yana yakışmamıştır.
                    if (far == 1 && va > 0) after.getOrPut(a) { HashMap() }.merge(b, vb to 1.0) { x, y -> x.first + y.first to x.second + y.second }
                }
            }
        }
    }

    /** İkisi aynı oturumlarda ne kadar sık seviliyor, 0-1. Az görülen çiftin sözü az geçer. */
    fun together(a: Long, b: Long): Double {
        val both = pairs[a]?.get(b) ?: return 0.0
        return (both / sqrt(((seen[a] ?: 0.0) + 2) * ((seen[b] ?: 0.0) + 2)) * 1.6).coerceAtMost(1.0)
    }

    /** En sık birlikte dinlenen şarkı ve gücü; belirgin değilse null. */
    fun companion(song: DjSong): Pair<DjSong, Double>? = pairs[song.id]?.keys?.mapNotNull(byId::get)?.map { it to together(song.id, it.id) }?.maxByOrNull { it.second }?.takeIf { it.second > 0.35 }

    /** [b], [a]'dan hemen sonra gelince ne oldu? */
    fun follows(a: Long, b: Long): Double = after[a]?.get(b)?.let { (sum, count) -> (sum / (count + 1)).coerceIn(-1.0, 1.0) } ?: 0.0

    /** İki şarkının benzerliği, 0-1: birlikte dinlenmesi, tınısı, hareketliliği, sanatçısı ve konusu. */
    fun near(a: DjSong, b: DjSong): Double {
        if (a.id == b.id) return 1.0
        val parts = ArrayList<Pair<Double, Double>>(5)
        together(a.id, b.id).takeIf { it > 0 }?.let { parts += it to 1.2 }
        sounds.near(a.id, b.id)?.let { parts += it to 1.0 }
        val x = feels[a.id]
        val y = feels[b.id]
        if (x != null && y != null) parts += exp(-(x.energy - y.energy).let { it * it } / 0.7) to 0.6
        if (a.artist != null && b.artist != null) parts += (if (a.artist == b.artist) 1.0 else 0.0) to 0.5
        if (a.year != null && b.year != null) parts += exp(-abs(a.year - b.year) / 8.0) to 0.25
        val topicsA = topics[a.id].orEmpty()
        val topicsB = topics[b.id].orEmpty()
        if (topicsA.isNotEmpty() && topicsB.isNotEmpty()) parts += (if (topicsA.any(topicsB::contains)) 1.0 else 0.0) to 0.35
        return if (parts.isEmpty()) 0.0 else parts.sumOf { it.first * it.second } / parts.sumOf { it.second }
    }

    /** Sevilen şarkılardan en yakın olanı. */
    fun nearestLoved(song: DjSong): Pair<DjSong, Double>? = loved.filter { it.id != song.id }.map { it to near(song, it) }.maxByOrNull { it.second }
    private val loved: List<DjSong> = songs.map { it to (songLove[it.id] ?: 0.0) + chosen(it) }.filter { it.second > 0.6 }.sortedByDescending { it.second }.take(60).map { it.first }

    /** Hiç dinlenmemiş şarkının, sevilenlere benzerliğinden tahmini: en yakın beş sevilenin ortalaması. */
    fun kin(song: DjSong): Double = kin.getOrPut(song.id) {
        val close = loved.filter { it.id != song.id }.map { near(song, it) }.sortedDescending().take(5)
        if (close.isEmpty()) 0.0 else (close.average() * 2 - 0.8).coerceIn(-1.0, 1.0)
    }
    private val kin = HashMap<Long, Double>()

    // Zaman ve yer.

    private fun likeness(rows: List<Pair<Heard, Double>>): Likeness {
        val total = rows.sumOf { it.second }
        val artists = rows.filter { it.first.song.artist != null }.groupBy { it.first.song.artist!! }.mapValues { (_, own) -> own.sumOf { it.second } }
        val energies = rows.mapNotNull { (row, weight) -> feels[row.song.id]?.let { it.energy to weight } }
        val weight = energies.sumOf { it.second }
        return Likeness(total, artists, if (weight < 3) null else energies.sumOf { it.first * it.second } / weight)
    }

    private inner class Likeness(val total: Double, val artists: Map<String, Double>, val energy: Double?) {
        /** Sanatçının buradaki payı, her zamanki payından ne kadar çok? Hareketliliği buranınkine yakın mı? */
        fun fits(song: DjSong): Double {
            if (total < 6) return 0.0
            // Az dinlenen yerde pay, her zamanki paya çekilir: iki dinlemeyle alışkanlık olmaz.
            val usual = ((song.artist?.let(always.artists::get) ?: 0.0) + 0.3) / (always.total + 0.3 * (always.artists.size + 1))
            val here = ((song.artist?.let(artists::get) ?: 0.0) + 4 * usual) / (total + 4)
            val lift = (ln(here / usual) / 1.1).coerceIn(-1.0, 1.0)
            val feel = feels[song.id]?.let { own -> energy?.let { (1 - abs(own.energy - it) / 0.9).coerceIn(-1.0, 1.0) } }
            val sure = (total / 25).coerceAtMost(1.0)
            return sure * if (feel == null) lift * 0.7 else 0.5 * lift + 0.5 * feel
        }
    }

    private val good = heard.filter { it.value > 0 }
    private val always = likeness(good.map { it to faded(it.play.startedAt, 90.0) })

    private val moment = Instant.ofEpochMilli(now).atZone(zone)

    /** Haftanın bu anına yakınlık, 0-1: saat farkı ve günün türü. Salı sabahı en çok salı sabahına, sonra öteki iş günlerine benzer. */
    private fun sameTime(at: Long, moment: ZonedDateTime = this.moment): Double {
        val then = Instant.ofEpochMilli(at).atZone(zone)
        val gap = abs((then.hour + then.minute / 60.0) - (moment.hour + moment.minute / 60.0)).let { minOf(it, 24 - it) }
        val day = if (then.dayOfWeek == moment.dayOfWeek) 1.0 else if ((then.dayOfWeek.value >= 6) == (moment.dayOfWeek.value >= 6)) 0.65 else 0.2
        return exp(-gap * gap / 6) * day
    }
    private val here = likeness(good.map { it to sameTime(it.play.startedAt) * faded(it.play.startedAt, 60.0) })

    /** Haftanın bu saatinde dinlenenlere uyumu. */
    fun time(song: DjSong): Double = here.fits(song)

    val habit: DjHabit? = habit(here)

    private fun habit(of: Likeness): DjHabit? = of.takeIf { it.total >= 6 }?.let { likeness ->
        val top = likeness.artists.maxByOrNull { it.value }?.takeIf { it.value / likeness.total > 0.12 }?.key
        DjHabit(top, likeness.energy, likeness.total.toInt())
    }

    /** DJ'in öğrendikleri, bir sayfada. */
    fun portrait(guess: DjGuess): DjPortrait {
        val slots = DjPortrait.Slot.entries.mapNotNull { slot ->
            val at = moment.with(TemporalAdjusters.previousOrSame(DayOfWeek.of(slot.day))).withHour(slot.hour).withMinute(0)
            habit(likeness(good.map { it to sameTime(it.play.startedAt, at) * faded(it.play.startedAt, 60.0) }))?.takeIf { it.artist != null || it.energy != null }?.let { slot to it }
        }
        val best = pairs.entries.flatMap { (a, mates) -> mates.filter { a < it.key && it.value >= 2 }.map { Triple(a, it.key, together(a, it.key)) } }.maxByOrNull { it.third }
        val told = good.filter { now - it.play.startedAt < 60 * DAY_MS }.flatMap { topics[it.song.id].orEmpty() }.groupingBy { it }.eachCount().filterValues { it >= 5 }.entries.sortedByDescending { it.value }.take(2).map { it.key }
        return DjPortrait(
            slots, period, guess.score, tired.mapNotNull { byId[it]?.title }.take(3), best?.let { (a, b, _) -> byId.getValue(a).title to byId.getValue(b).title }, told, usualMinutes, heard.size,
        )
    }

    private val outlet = device?.let { place -> likeness(good.filter { it.play.device == place }.map { it to faded(it.play.startedAt, 90.0) }) }

    /** Bu aygıtta dinlenenlere uyumu. */
    fun place(song: DjSong): Double = outlet?.fits(song) ?: 0.0

    // Dönem.

    private val lately = likeness(good.filter { now - it.play.startedAt < 21 * DAY_MS }.map { it to 1.0 })
    private val earlier = likeness(good.filter { now - it.play.startedAt >= 21 * DAY_MS }.map { it to 1.0 })
    val period: DjPeriod = if (lately.total < 25 || earlier.total < 40) DjPeriod() else {
        fun share(of: Likeness, name: String) = (of.artists[name] ?: 0.0) / of.total
        val artist = lately.artists.keys.map { it to share(lately, it) - share(earlier, it) }.maxByOrNull { it.second }?.takeIf { it.second > 0.10 }?.first
        fun decades(from: (Long) -> Boolean) = good.filter { from(now - it.play.startedAt) }.mapNotNull { row -> row.song.year?.let { it / 10 * 10 } }.groupingBy { it }.eachCount().let { all -> all.values.sum().toDouble().let { sum -> all.mapValues { it.value / sum } to sum } }
        val (new, count) = decades { it < 21 * DAY_MS }
        val (old, before) = decades { it >= 21 * DAY_MS }
        val decade = if (count < 15 || before < 25) null else new.keys.map { it to new.getValue(it) - (old[it] ?: 0.0) }.maxByOrNull { it.second }?.takeIf { it.second > 0.18 }?.first
        val change = if (lately.energy == null || earlier.energy == null) 0.0 else lately.energy - earlier.energy
        DjPeriod(artist, decade, if (abs(change) > 0.3) change else 0.0)
    }

    /** Son haftaların eğilimine uyumu. */
    fun period(song: DjSong): Double = if (lately.total < 15) 0.0 else lately.fits(song)

    // Bu oturum.

    /** [tonight] bu oturumda dinlenenler ve değerleri, eskiden yeniye: tutanlara benzeyen artı, geçilenlere benzeyen eksi alır. */
    fun tonight(song: DjSong, tonight: List<Pair<Long, Double>>): Double {
        val recent = tonight.takeLast(8).mapNotNull { (id, value) -> byId[id]?.let { it to value } }
        if (recent.isEmpty()) return 0.0
        var top = 0.0
        var sum = 0.0
        recent.asReversed().forEachIndexed { i, (other, value) ->
            val weight = 0.8.pow(i) * near(song, other)
            top += weight * value
            sum += 0.8.pow(i) * 0.6
        }
        return (top / sum).coerceIn(-1.0, 1.0)
    }

    // Oturumun boyu.

    /** Haftanın bu saatindeki oturumların ortancası, dakika; azsa null. */
    val usualMinutes: Int? = sessions.filter { it.size >= 2 }.map { rows -> (rows.sumOf { it.listenedMs } / 60_000).toInt() to sameTime(rows.first().startedAt) }.filter { it.second > 0.25 && it.first >= 5 }.map { it.first }.sorted().takeIf { it.size >= 5 }?.let { it[it.size / 2] }

    /** Son dinlenenle bugün arasındaki gün; hiç dinlenmediyse null. */
    fun daysSince(id: Long): Double? = lastAt[id]?.let { (now - it).toDouble() / DAY_MS }
    private val lastAt = plays.groupBy { it.songId }.mapValues { (_, rows) -> rows.maxOf { it.startedAt } }
    fun finished(id: Long): Int = plays.count { it.songId == id && it.completed }
    fun recentCount(id: Long, days: Int): Int = heardBy[id].orEmpty().count { it.value > 0 && now - it.play.startedAt < days * DAY_MS }

    private fun squash(x: Double) = x / sqrt(1 + x * x)

    private companion object {
        const val DAY_MS = 24 * 60 * 60 * 1000L
        const val SESSION_GAP_MS = 30 * 60_000L

        /** Oturumda bu kadar uzaktakiler de yan yana sayılır, uzaklaştıkça az. */
        const val REACH = 4
    }
}

/** Şarkıların tınısı: her sütun kitaplığın ortalamasına göre ölçeklenir, uzaklık benzerliğe çevrilir. */
class DjSounds(raw: Map<Long, FloatArray>) {
    private val scaled: Map<Long, FloatArray>

    /** Rastgele iki şarkının tipik uzaklığı; benzerlik ona göredir. */
    private val usual: Double

    init {
        val size = raw.values.firstOrNull()?.size ?: 0
        val rows = raw.filterValues { it.size == size && size > 0 }
        if (rows.size < LEAST) {
            scaled = emptyMap()
            usual = 1.0
        } else {
            val mean = DoubleArray(size) { i -> rows.values.sumOf { it[i].toDouble() } / rows.size }
            val swing = DoubleArray(size) { i -> sqrt(rows.values.sumOf { (it[i] - mean[i]).pow(2) } / rows.size) + 1e-6 }
            scaled = rows.mapValues { (_, row) -> FloatArray(size) { i -> ((row[i] - mean[i]) / swing[i]).toFloat().coerceIn(-3f, 3f) } }
            usual = sqrt(2.0 * size)
        }
    }

    /** 0-1; ikisinden biri ölçülmemişse null. Rastgele iki şarkı 0,3 dolayındadır. */
    fun near(a: Long, b: Long): Double? {
        val x = scaled[a] ?: return null
        val y = scaled[b] ?: return null
        var sum = 0.0
        for (i in x.indices) sum += (x[i] - y[i]).toDouble().let { it * it }
        val far = sqrt(sum) / usual
        return exp(-far * far * 1.2)
    }

    private companion object {
        const val LEAST = 12
    }
}
