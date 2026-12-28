package com.eren.muzik.transfer

import com.eren.muzik.core.TextKey
import com.eren.muzik.data.CatalogTrack
import kotlin.math.abs

/** Aktarılan şarkının katalogdaki karşılığı. Emin değilse hiçbiri; bulunamayan ekranda ayrıca gösterilir. */
object TransferMatcher {
    private val BRACKETS = Regex("[(\\[][^)\\]]*[)\\]]")
    private val TAIL = Regex("\\s+-\\s+.*$")
    private val SPLIT = Regex(",|;|&| feat\\.? | ft\\.? | x ", RegexOption.IGNORE_CASE)

    /** Adında yazmıyorsa istenen şarkı değildir. */
    private val OTHERS = listOf("karaoke", "cover", "tribute", "instrumental", "sped up", "slowed", "live", "remix", "acoustic", "akustik", "canli")

    /** Parantezsiz ve " - Remastered 2011" gibi eksiz. */
    fun base(title: String): String = title.replace(BRACKETS, " ").replace(TAIL, " ").trim().ifEmpty { title }

    fun pick(wanted: TransferTrack, found: List<CatalogTrack>): CatalogTrack? {
        val title = TextKey.norm(base(wanted.title))
        val whole = " ${TextKey.norm(wanted.title)} "
        val names = names(wanted.artist)
        return found.mapIndexedNotNull { i, track ->
            val shown = " ${TextKey.norm(track.title)} "
            if (TextKey.norm(base(track.title)) != title) return@mapIndexedNotNull null
            if (names.isNotEmpty() && names(track.artist).none { it in names }) return@mapIndexedNotNull null
            val gap = if (wanted.durationMs > 0 && track.durationMs > 0) abs(wanted.durationMs - track.durationMs) else 0
            if (gap > 30_000) return@mapIndexedNotNull null
            val other = OTHERS.count { " $it " in shown != " $it " in whole }
            track to gap / 1000.0 + other * 12 + i * 0.5
        }.minByOrNull { it.second }?.first
    }

    /** İkisi de aynı türden mi: biri remix ya da canlı kayıtsa öteki de öyle olmalı. */
    fun sameVersion(a: String, b: String): Boolean {
        val first = " ${TextKey.norm(a)} "
        val second = " ${TextKey.norm(b)} "
        return OTHERS.all { " $it " in first == " $it " in second }
    }

    fun key(title: String, artist: String): String = TextKey.norm(base(title)) + "|" + names(artist).firstOrNull().orEmpty()

    /** Aynı kişi mi: ortak çalışmalarda biri tutsa yeter. */
    fun sameArtist(a: String, b: String): Boolean = names(b).let { other -> names(a).any { it in other } }

    private fun names(artist: String): List<String> = artist.split(SPLIT).map(TextKey::norm).filter { it.isNotEmpty() }
}
