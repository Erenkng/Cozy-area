package com.eren.muzik.data

import androidx.room.ColumnInfo
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random

/** Bir dinleme. */
data class PlayRow(
    @ColumnInfo(name = "song_id") val songId: Long,
    val title: String,
    val artist: String?,
    @ColumnInfo(name = "cover_key") val coverKey: String?,
    @ColumnInfo(name = "cover_color") val coverColor: Int?,
    @ColumnInfo(name = "started_at") val startedAt: Long,
    @ColumnInfo(name = "listened_ms") val listenedMs: Long,
)

data class TopItem(val name: String, val detail: String?, val coverKey: String?, val coverColor: Int?, val minutes: Int)

/** Yıl aylara, ötekiler günlere bölünür. */
enum class StatsRange(val days: Int) { WEEK(7), MONTH(30), YEAR(365) }

/** Son günlerin özeti. [days] eskiden yeniye, sonuncusu bugün; yılda ayların ilk günü. */
data class ListeningSummary(
    val days: List<Pair<LocalDate, Int>>,
    val minutes: Int,
    /** Önceki aynı uzunluktaki dönemin dakikası. */
    val before: Int,
    /** Üst üste dinlenen gün; bugün henüz dinlenmediyse dün biten dizi. */
    val streak: Int,
    val artists: List<TopItem>,
    val songs: List<TopItem>,
    val range: StatsRange = StatsRange.WEEK,
    /** Kaç dinleme ve kaç ayrı şarkı. */
    val plays: Int = 0,
    val different: Int = 0,
    /** Günün en çok dinlenen saati; az dinlenmişse null. */
    val hour: Int? = null,
) {
    companion object {
        fun of(plays: List<PlayRow>, now: Long, zone: ZoneId, range: StatsRange = StatsRange.WEEK): ListeningSummary {
            val dated = plays.map { it to Instant.ofEpochMilli(it.startedAt).atZone(zone) }
            val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
            val byDay = dated.groupBy({ it.second.toLocalDate() }, { it.first.listenedMs }).mapValues { it.value.sum() }
            fun minutes(ms: Long) = (ms / 60_000).toInt()
            fun minutes(day: LocalDate) = minutes(byDay[day] ?: 0)
            // Yıl, bu ayla birlikte on iki tam aydır.
            val first = if (range == StatsRange.YEAR) today.withDayOfMonth(1).minusMonths(11) else today.minusDays(range.days - 1L)
            val earlier = if (range == StatsRange.YEAR) first.minusYears(1) else first.minusDays(range.days.toLong())
            fun total(from: LocalDate, until: LocalDate) = minutes(byDay.entries.sumOf { (day, ms) -> if (day >= from && day < until) ms else 0 })
            val bars = if (range == StatsRange.YEAR) List(12) { first.plusMonths(it.toLong()) }.map { it to total(it, it.plusMonths(1)) } else List(range.days) { first.plusDays(it.toLong()) }.map { it to minutes(it) }
            val heard = dated.filter { it.second.toLocalDate() in first..today }
            val rows = heard.map { it.first }
            var day = if (minutes(today) > 0) today else today.minusDays(1)
            var streak = 0
            while (minutes(day) > 0) {
                streak++
                day = day.minusDays(1)
            }
            fun top(groups: Map<*, List<PlayRow>>, name: (PlayRow) -> String, detail: (PlayRow) -> String?) = groups.values
                .map { some -> some.maxBy { it.listenedMs }.let { TopItem(name(it), detail(it), some.firstNotNullOfOrNull(PlayRow::coverKey), some.firstNotNullOfOrNull(PlayRow::coverColor), minutes(some.sumOf(PlayRow::listenedMs))) } }
                .filter { it.minutes > 0 }.sortedByDescending { it.minutes }.take(if (range == StatsRange.WEEK) 5 else 10)
            return ListeningSummary(
                bars, total(first, today.plusDays(1)), total(earlier, first), streak,
                artists = top(rows.filter { it.artist != null }.groupBy { it.artist }, { it.artist.orEmpty() }, { null }),
                songs = top(rows.groupBy { it.songId }, PlayRow::title, PlayRow::artist),
                range, rows.size, rows.distinctBy { it.songId }.size,
                heard.groupBy({ it.second.hour }, { it.first.listenedMs }).maxByOrNull { it.value.sum() }?.takeIf { rows.size >= 20 }?.key,
            )
        }
    }
}

enum class MixKind {
    DAILY, HOURS, REPEAT, ARTIST, LIKED,

    /** Temposu ve yüksekliği düşük olanlar, yüksek olanlar. */
    CHILL, ENERGY,

    /** Buradan sonrakiler dinlediğinden çok kitaplığından: ayrı rafta durur. */
    CAPSULE, UNHEARD, ADDED, DECADE, SHORT, LONG;

    val fromLibrary get() = this >= CAPSULE
}

/** Telefondaki şarkılardan o güne özel karışım. [name] sanatçı karışımında sanatçının adı, on yıl karışımında "1990". */
data class Mix(val id: String, val kind: MixKind, val name: String?, val songs: List<SongListItem>)

/** Şarkının ölçümlerinden ne kadar hareketli olduğu. [bpm] güvenilmiyorsa null. */
data class SongMood(val id: Long, val lufs: Double, val bpm: Double?, /** 0-11 majör, 12-23 minör. */ val musicKey: Int? = null)

object Mood {
    /** Kitaplığın kendi ortalamasına göre; büyük olan hareketli. Yükseklik ve tempo birlikte, yükseklik biraz önde: yavaş ama sert şarkı sakin değildir. */
    fun of(rows: List<SongMood>): Map<Long, Double> {
        if (rows.isEmpty()) return emptyMap()
        fun scale(values: List<Double>): (Double) -> Double {
            val mean = values.average()
            val wide = kotlin.math.sqrt(values.sumOf { (it - mean) * (it - mean) } / values.size).coerceAtLeast(1e-3)
            return { ((it - mean) / wide).coerceIn(-2.5, 2.5) }
        }
        // 75 ile 150 aynı nabız sayılabilir; ikisi de 70-140 arasına getirilir.
        fun fold(bpm: Double): Double { var b = bpm; while (b < 70) b *= 2; while (b >= 140) b /= 2; return b }
        val loud = scale(rows.map { it.lufs })
        val beats = rows.mapNotNull { it.bpm }.map(::fold)
        val fast = if (beats.size < 8) null else scale(beats)
        return rows.associate { row -> row.id to 0.65 * loud(row.lufs) + 0.45 * (row.bpm?.let { fast?.invoke(fold(it)) } ?: 0.0) }
    }
}

object DailyMixes {
    private const val DAY_MS = 24 * 60 * 60 * 1000L
    private const val LEAST = 8

    /** Aynı gün hep aynı karışımlar, ertesi gün yenileri. [plays] son dört ayın dinlemeleri, [years] şarkının albümünün yılı, [moods] ne kadar hareketli olduğu ([Mood]). */
    fun of(songs: List<SongListItem>, plays: List<PlayRow>, now: Long, zone: ZoneId, years: Map<Long, Int> = emptyMap(), moods: Map<Long, Double> = emptyMap()): List<Mix> {
        val today = Instant.ofEpochMilli(now).atZone(zone)
        val seed = today.toLocalDate().toEpochDay()
        val local = songs.filter { !it.online && !it.missing && it.durationMs in 60_000..900_000 }
        if (local.size < LEAST) return emptyList()
        // Sınırlar günün başına göre: karışım saat ilerledikçe değişmez.
        val start = today.toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli()
        val last = plays.groupBy { it.songId }.mapValues { (_, rows) -> rows.maxOf { it.startedAt } }
        fun fresh(song: SongListItem) = start - (last[song.id] ?: 0) > 2 * DAY_MS

        fun daily(): List<SongListItem> {
            val random = Random(seed)
            val loved = local.filter { (it.liked || it.playCount >= 3) && fresh(it) }.shuffled(random)
            val forgotten = local.filter { it.playCount >= 2 && start - (last[it.id] ?: 0) > 30 * DAY_MS }.shuffled(random)
            val unheard = local.filter { it.playCount == 0 }.shuffled(random)
            return (loved.take(12) + forgotten.take(9) + unheard.take(6) + local.shuffled(random)).distinctBy { it.id }.take(30).shuffled(random)
        }

        fun hours(): List<SongListItem> {
            val part = part(today.hour)
            val counts = plays.filter { part(Instant.ofEpochMilli(it.startedAt).atZone(zone).hour) == part }.groupingBy { it.songId }.eachCount()
            return local.filter { it.id in counts }.sortedByDescending { counts.getValue(it.id) }.take(50).shuffled(Random(seed + 1)).take(25)
        }

        fun artists(): List<Mix> {
            val byDay = plays.groupBy { it.startedAt / DAY_MS }.values
            val top = plays.filter { it.artist != null }.groupBy { it.artist!! }.mapValues { (_, rows) -> rows.sumOf { it.listenedMs } }
                .entries.sortedByDescending { it.value }.map { it.key }.filter { name -> local.count { it.artist == name } >= 3 }.take(6)
            // Her gün altısından üçü.
            return top.shuffled(Random(seed + 2)).take(3).mapNotNull { name ->
                // Birlikte dinlenenler: aynı günlerde çalan öteki sanatçılar.
                val friends = byDay.filter { rows -> rows.any { it.artist == name } }.flatten().mapNotNull { it.artist }.filter { it != name }
                    .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(6).map { it.key }.toSet()
                val random = Random(seed + name.hashCode())
                val own = local.filter { it.artist == name }.shuffled(random).take(12)
                val rest = local.filter { it.artist in friends }.shuffled(random).take(25 - own.size)
                Mix("sanatci-$name", MixKind.ARTIST, name, (own + rest).shuffled(random)).takeIf { it.songs.size >= LEAST }
            }
        }

        fun simple(id: String, kind: MixKind, songs: List<SongListItem>, most: Int, name: String? = null): Mix? {
            val some = songs.shuffled(Random(seed + id.hashCode())).take(most)
            return if (some.size < LEAST) null else Mix(id, kind, name, apart(some))
        }

        // Son iki haftada en az iki kez.
        val repeated = plays.filter { it.startedAt > start - 14 * DAY_MS }.groupingBy { it.songId }.eachCount().filterValues { it >= 2 }
        val repeat = local.filter { it.id in repeated }.sortedByDescending { repeated.getValue(it.id) }.take(25)
        val capsule = local.filter { (it.liked || it.playCount >= 2) && start - (last[it.id] ?: 0) > 60 * DAY_MS }
        // İlk kurulumda bütün kitaplık "yeni"dir; o zaman anlamı yok.
        val added = local.filter { it.addedAt > start - 45 * DAY_MS }.takeIf { it.size < local.size * 0.6 }.orEmpty()

        /** Yaklaşık [minutes] dakikalık, sevilenleri önde. */
        fun lasting(id: String, kind: MixKind, minutes: Int): Mix? {
            val random = Random(seed + id.hashCode())
            var left = minutes * 60_000L
            val picked = (local.filter { it.liked || it.playCount >= 2 }.shuffled(random) + local.shuffled(random)).distinctBy { it.id }
                .takeWhile { song -> (left > 60_000).also { left -= song.durationMs } }
            return Mix(id, kind, null, apart(picked)).takeIf { left <= 5 * 60_000 }
        }

        fun decades() = local.filter { it.id in years }.groupBy { years.getValue(it.id) / 10 * 10 }.filterValues { it.size >= 12 }
            .entries.sortedByDescending { it.value.size }.take(4).mapNotNull { (from, songs) -> simple("yil-$from", MixKind.DECADE, songs, 30, "$from") }

        // Kitaplığın üçte biri: hep aynı eşiği aşan olmayabilir ama her kitaplığın sakini ve hareketlisi vardır.
        val measured = local.filter { it.id in moods }.sortedBy { moods.getValue(it.id) }
        val third = if (measured.size < 24) emptyList() else measured
        fun mood(id: String, kind: MixKind, some: List<SongListItem>) = simple(id, kind, some.sortedByDescending { (if (it.liked) 4 else 0) + minOf(it.playCount, 6) }.take(60), 30)

        val yours = listOfNotNull(
            Mix("gun", MixKind.DAILY, null, apart(daily())),
            hours().takeIf { it.size >= LEAST }?.let { Mix("saat", MixKind.HOURS, null, apart(it)) },
            simple("tekrar", MixKind.REPEAT, repeat, 25),
        ) + artists().map { it.copy(songs = apart(it.songs)) } + listOfNotNull(simple("begeni", MixKind.LIKED, local.filter { it.liked }, 40),
            mood("sakin", MixKind.CHILL, third.take(measured.size / 3)),
            mood("hareketli", MixKind.ENERGY, third.takeLast(measured.size / 3)),
        )
        val library = listOfNotNull(
            simple("kapsul", MixKind.CAPSULE, capsule, 30),
            simple("yeni", MixKind.UNHEARD, local.filter { it.playCount == 0 }, 30),
            simple("gelen", MixKind.ADDED, added, 40),
        ) + decades() + listOfNotNull(lasting("yarim", MixKind.SHORT, 30), lasting("yol", MixKind.LONG, 150))
        return yours + library
    }

    private fun part(hour: Int) = when (hour) {
        in 5..10 -> 0
        in 11..16 -> 1
        in 17..21 -> 2
        else -> 3
    }

    /** Aynı sanatçı yan yana gelmesin; olmuyorsa zorlamaz. */
    private fun apart(songs: List<SongListItem>): List<SongListItem> {
        val left = songs.toMutableList()
        val out = ArrayList<SongListItem>(songs.size)
        while (left.isNotEmpty()) {
            val at = left.indexOfFirst { it.artist == null || it.artist != out.lastOrNull()?.artist }.coerceAtLeast(0)
            out += left.removeAt(at)
        }
        return out
    }
}
