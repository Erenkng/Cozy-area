package com.eren.muzik.transfer

import com.eren.muzik.data.CatalogTrack
import java.io.IOException

/** Başka uygulamadaki listeden okunan şarkı. [track] doluysa katalogdaki karşılığı zaten belli (Deezer). */
data class TransferTrack(val title: String, val artist: String, val durationMs: Long = 0, val track: CatalogTrack? = null)

/** [partial]: servis listenin yalnız başını verdi. */
data class TransferList(val name: String, val tracks: List<TransferTrack>, val partial: Boolean = false)

enum class TransferProblem { UNKNOWN_LINK, PRIVATE, OFFLINE, EMPTY }

class TransferException(val problem: TransferProblem) : IOException(problem.name)

/** Tanınan liste bağlantısı. */
sealed interface TransferLink {
    data class Deezer(val number: String) : TransferLink
    data class Spotify(val id: String) : TransferLink
    data class Apple(val url: String) : TransferLink

    /** Kısaltılmış; gerçeği açılınca belli olur. */
    data class Short(val url: String) : TransferLink

    companion object {
        private val DEEZER = Regex("deezer\\.com/(?:[a-z]{2}/)?playlist/(\\d+)")
        private val SPOTIFY = Regex("(?:spotify\\.com/(?:intl-[a-z]+/)?(?:embed/)?(?:user/[^/\\s]+/)?playlist/|spotify:playlist:)([A-Za-z0-9]{16,})")
        private val APPLE = Regex("https://music\\.apple\\.com/[a-z]{2}/playlist/[^\\s?#]+")
        private val SHORT = Regex("https://(?:link\\.deezer\\.com|deezer\\.page\\.link|spotify\\.link|spotify\\.app\\.link)/[^\\s]+")

        private val SONG = Regex("(?:spotify\\.com/(?:intl-[a-z]+/)?(?:embed/)?track/|spotify:track:)([A-Za-z0-9]{16,})")
        private val WORD = Regex("\\S+")

        /** Metindeki bütün listeler, sırayla. */
        fun all(text: String): List<TransferLink> = WORD.findAll(text).mapNotNull { find(it.value) }.distinct().toList()

        /** Bilgisayardaki Spotify'da listenin tamamı kopyalanınca gelen şarkı bağlantıları. */
        fun songs(text: String): List<String> = SONG.findAll(text).map { it.groupValues[1] }.distinct().toList()

        fun find(text: String): TransferLink? = DEEZER.find(text)?.let { Deezer(it.groupValues[1]) }
            ?: SPOTIFY.find(text)?.let { Spotify(it.groupValues[1]) }
            ?: APPLE.find(text)?.let { Apple(it.value) }
            ?: SHORT.find(text)?.let { Short(it.value) }
    }
}
