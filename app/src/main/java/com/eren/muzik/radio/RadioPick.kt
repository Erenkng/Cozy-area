package com.eren.muzik.radio

import com.eren.muzik.core.TextKey
import com.eren.muzik.core.TitleRules
import com.eren.muzik.youtube.YouTubeVideo
import kotlin.random.Random

/** YouTube'dan gelen videolardan çalınacak şarkıları seçer. */
object RadioPick {
    /** Şarkının kendisi değil; mix'te kimse duymak istemez. */
    private val UNWANTED = listOf("karaoke", "reaction", "8d", "sped up", "slowed", "nightcore", "tutorial", "fragman", "trailer", "full album", "best of", "1 saat", "1 hour", "megamix", "nonstop")

    /** Aynı şarkının klibi, söz videosu ve canlısı tek sayılır. */
    fun key(video: YouTubeVideo): String = TitleRules.split(video.title, video.channel.orEmpty()).let { key(it.title, it.artist) }

    fun key(title: String, artist: String?): String = TextKey.norm(title) + "|" + TextKey.norm(artist.orEmpty().split(',', '&').first())

    /** [heard] daha önce verilenlerin anahtarları; aynısı ikinci kez gelmez. */
    fun songs(videos: List<YouTubeVideo>, heard: Set<String>): List<YouTubeVideo> {
        val seen = HashSet(heard)
        return apart(
            videos.filter { video ->
                val name = " " + TextKey.norm(video.title) + " "
                video.available && (video.durationMs ?: 200_000) in 60_000..720_000 && UNWANTED.none { " $it " in name } && seen.add(key(video))
            },
        )
    }

    /** Birkaç listeden sırayla birer birer; her seferinde başka sırayla. */
    fun blend(lists: List<List<YouTubeVideo>>, heard: Set<String>, random: Random = Random.Default): List<YouTubeVideo> {
        val rows = lists.map { it.shuffled(random) }
        val mixed = (0 until (rows.maxOfOrNull { it.size } ?: 0)).flatMap { i -> rows.mapNotNull { it.getOrNull(i) } }
        return songs(mixed, heard)
    }

    /** Aynı sanatçı üst üste gelmesin; olmuyorsa zorlanmaz. */
    private fun apart(songs: List<YouTubeVideo>): List<YouTubeVideo> {
        fun artist(video: YouTubeVideo) = key(video).substringAfterLast('|')
        val left = songs.toMutableList()
        return buildList {
            while (left.isNotEmpty()) {
                val last = lastOrNull()?.let(::artist)
                add(left.removeAt(left.indexOfFirst { artist(it) != last }.coerceAtLeast(0)))
            }
        }
    }
}
