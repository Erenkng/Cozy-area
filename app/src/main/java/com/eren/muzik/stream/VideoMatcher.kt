package com.eren.muzik.stream

import com.eren.muzik.core.TextKey
import com.eren.muzik.youtube.YouTubeVideo
import kotlin.math.abs

/** Katalog şarkısının YouTube'daki karşılığını seçer. Emin değilse hiçbiri: yanlış şarkı çalmaktan iyidir. */
object VideoMatcher {
    private val BRACKETS = Regex("[(\\[][^)\\]]*[)\\]]")

    /** Aynı şarkı değildir; adında yazmıyorsa hiç seçilmez. */
    private val OTHER_SONGS = listOf(
        "karaoke", "cover", "sped up", "slowed", "reverb", "nightcore", "8d", "enstrumantal", "instrumental", "reaction", "tribute", "mashup", "piano",
    )

    /** Aynı şarkının başka hali; daha iyisi yoksa olur. */
    private val OTHER_VERSIONS = listOf("remix", "live", "canli", "konser", "akustik", "acoustic")

    fun pick(title: String, artist: String?, durationMs: Long, videos: List<YouTubeVideo>): YouTubeVideo? = videos
        .mapIndexedNotNull { i, video -> score(title, artist, durationMs, video)?.let { video to it - i * 0.2 } }
        .maxByOrNull { it.second }
        ?.takeIf { it.second >= MINIMUM }
        ?.first

    private fun score(title: String, artist: String?, durationMs: Long, video: YouTubeVideo): Double? {
        if (!video.available) return null
        val wanted = TextKey.norm(title)
        val base = TextKey.norm(title.replace(BRACKETS, " ")).ifEmpty { wanted }
        val shown = TextKey.norm(video.title)
        val words = base.split(' ').filter { it.isNotEmpty() }
        val found = words.count { " $it " in " $shown " }
        if (words.isEmpty() || found < words.size * 0.7) return null
        var score = 2.0 * found / words.size
        val owner = TextKey.norm(video.channel.orEmpty())
        val names = artist.orEmpty().split(Regex(",|&| feat\\.? | ft\\.? | x ", RegexOption.IGNORE_CASE)).map(TextKey::norm).filter { it.isNotEmpty() }
        // Kanal adları bitişik yazılabilir: "BarışMançoVEVO".
        val everything = " $shown $owner "
        val joined = everything.replace(" ", "")
        score += if (names.any { " $it " in everything || it.length > 4 && it.replace(" ", "") in joined }) 3.0 else -6.0
        fun adds(word: String) = " $word " in " $shown " && " $word " !in " $wanted "
        if (OTHER_SONGS.any(::adds)) return null
        if (OTHER_VERSIONS.any(::adds)) score -= 4.0
        if (video.channel?.endsWith(" - Topic") == true) score += 2.0
        val length = video.durationMs
        if (length != null) {
            val gap = abs(length - durationMs)
            score += when {
                durationMs <= 0 -> if (length in 60_000..600_000) 0.0 else -4.0
                gap <= 3_000 -> 4.0
                gap <= 10_000 -> 2.0
                gap <= 30_000 -> 0.0
                gap <= 90_000 -> -2.0
                else -> return null
            }
        }
        return score
    }

    private const val MINIMUM = 2.5
}
