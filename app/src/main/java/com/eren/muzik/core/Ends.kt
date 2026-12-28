package com.eren.muzik.core

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** [ms] sonra saat kaç olur? "23:10". */
fun clockAfter(ms: Long, now: Long, zone: ZoneId = ZoneId.systemDefault()): String = CLOCK.format(Instant.ofEpochMilli(now + ms).atZone(zone))

private val CLOCK = DateTimeFormatter.ofPattern("HH:mm")

/** Listenin paylaşılacak yazısı: adı, altında numaralı şarkılar. */
fun listAsText(name: String, songs: List<Pair<String, String?>>): String =
    songs.withIndex().joinToString("\n", "$name\n\n") { (i, song) -> "${i + 1}. " + songAsText(song.first, song.second) }

fun songAsText(title: String, artist: String?): String = if (artist.isNullOrBlank()) title else "$title – $artist"

/** Saatin okunuşuna göre eki: 22:34'te, 22:10'da, 22:00'de. Son okunan sayıya bakılır. */
fun clockEnding(clock: String): String {
    val (hour, minute) = clock.split(':').map { it.toInt() }
    val last = if (minute != 0) minute else hour
    return when {
        last == 0 -> "da"
        last % 10 != 0 -> ONES[last % 10]
        else -> TENS[last / 10]
    }
}

private val ONES = arrayOf("", "de", "de", "te", "te", "te", "da", "de", "de", "da")
private val TENS = arrayOf("", "da", "de", "da", "ta", "de")
