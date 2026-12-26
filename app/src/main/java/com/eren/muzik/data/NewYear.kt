package com.eren.muzik.data

import java.time.Duration
import java.time.ZonedDateTime
import kotlin.random.Random

/** Yeni yıla kalan süre ve gece yarısı gösterisinin zamanı. */
object NewYear {
    fun left(now: ZonedDateTime): Duration = Duration.between(now, now.toLocalDate().withDayOfYear(1).plusYears(1).atStartOfDay(now.zone))

    /** Yeni yılın ilk haftası; sayaç yerine yılın kendisi yazar. */
    fun fresh(now: ZonedDateTime) = now.dayOfYear <= 7

    /** Gösteri ilk üç günde, yılda bir kez kendiliğinden açılır; kutlanacak yıl ya da null. */
    fun due(now: ZonedDateTime, seen: Int): Int? = now.year.takeIf { now.dayOfYear <= 3 && seen < it }
}

/** Ağacın altındaki kutudan çıkan şarkı. [plays] eskiden kaç kez dinlendiği. */
data class Gift(val song: SongListItem, val reason: Reason, val plays: Int, val opened: Boolean) {
    enum class Reason { NEVER, LONG, PICKED }
}

/** Günün hediyesi: kitaplıktan, internetsiz. Aynı gün aynı şarkı; açılınca yazılır ki kitaplık değişse de değişmesin. */
object DailyGift {
    private const val DAY_MS = 24 * 60 * 60 * 1000L

    fun note(day: Long, song: Long) = "$day:$song"

    /** [last] şarkının en son çaldığı an; bilinen dönemde çalmadıysa yoktur. [opened] açılınca yazılan [note]. */
    fun of(songs: List<SongListItem>, last: Map<Long, Long>, now: Long, day: Long, opened: String?): Gift? {
        val mine = songs.filter { !it.missing && !it.online }.sortedBy { it.id }
        fun reason(song: SongListItem) = if (song.playCount == 0 && song.id !in last) Gift.Reason.NEVER else if (now - (last[song.id] ?: 0) > 30 * DAY_MS) Gift.Reason.LONG else Gift.Reason.PICKED
        opened?.split(':')?.mapNotNull { it.toLongOrNull() }?.takeIf { it.size == 2 && it[0] == day }?.let { (_, id) ->
            mine.find { it.id == id }?.let { return Gift(it, reason(it), it.playCount, opened = true) }
        }
        val dice = Random(day * 7919)
        val kinds = mine.groupBy(::reason)
        // Eskiden sevilenler: çok dinlenmiş ya da beğenilmiş yarısından.
        val long = kinds[Gift.Reason.LONG].orEmpty().sortedWith(compareByDescending<SongListItem> { it.playCount + if (it.liked) 5 else 0 }.thenBy { it.id }).let { it.take((it.size + 1) / 2) }
        val never = kinds[Gift.Reason.NEVER].orEmpty()
        val pool = when {
            long.isNotEmpty() && (never.isEmpty() || dice.nextInt(10) < 6) -> long
            never.isNotEmpty() -> never
            else -> mine.filter { now - (last[it.id] ?: 0) > 3 * DAY_MS }.ifEmpty { mine }
        }
        val song = pool.randomOrNull(dice) ?: return null
        return Gift(song, reason(song), song.playCount, opened = false)
    }
}
