package com.eren.muzik.stream

import com.eren.muzik.core.TextKey

/**
 * Aynı adı taşıyan sonuçlar arasında kullanıcının sevdiği öne geçer. [artists] sanatçının [TextKey.norm] adı ve ne kadar
 * sevildiği (0-1), [songs] beğenilen ya da çok dinlenen şarkıların [key]'leri. Yalnız telefonda hesaplanır ve kullanılır.
 */
data class SearchTaste(val artists: Map<String, Double> = emptyMap(), val songs: Set<String> = emptySet()) {
    /** Puana eklenecek; adı tutmayanı öne geçirecek kadar büyük değildir. */
    fun bonus(title: String, artist: String): Double {
        if (artists.isEmpty() && songs.isEmpty()) return 0.0
        val whole = artists[TextKey.norm(artist)]
        val loved = whole ?: artist.split(SEVERAL).maxOfOrNull { artists[TextKey.norm(it)] ?: 0.0 } ?: 0.0
        return ARTIST * loved + if (key(title, artist) in songs) SONG else 0.0
    }

    companion object {
        private const val ARTIST = 22.0
        private const val SONG = 8.0
        private val SEVERAL = Regex("\\s*(?:,|&|/|\\bfeat\\.?|\\bft\\.?|\\bx\\b)\\s*", RegexOption.IGNORE_CASE)
        fun key(title: String, artist: String?) = TextKey.norm(title) + "|" + TextKey.norm(artist.orEmpty())
    }
}
