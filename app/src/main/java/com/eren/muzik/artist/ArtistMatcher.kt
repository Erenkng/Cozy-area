package com.eren.muzik.artist

import com.eren.muzik.core.TextKey

/** MusicBrainz'in önerdiği sanatçı. */
data class ArtistCandidate(val id: String, val name: String, val aliases: List<String>, val score: Int, val country: String?)

/** Dosyadaki sanatçı adından aranacak adlar ve doğru adayın seçimi. Yanlış kişi göstermektense hiç göstermez. */
object ArtistMatcher {
    private const val MIN_SCORE = 85
    private val SEPARATORS = Regex("\\s*[,;/]\\s*|\\s+(?:feat\\.?|ft\\.?|featuring|x|&|ve|and)\\s+", RegexOption.IGNORE_CASE)

    /** Önce adın tamamı ("mor ve ötesi" bölünmesin), sonra ilk sanatçı ("Perma, netd müzik" -> "Perma"). */
    fun queries(name: String): List<String> =
        listOf(name.trim(), name.trim().split(SEPARATORS).first()).filter { TextKey.norm(it).isNotEmpty() }.distinct()

    /**
     * Yalnız adı ya da takma adı birebir aynı olan aday kabul edilir. Aynı adda birden çok sanatçı varsa Türkiye'den
     * olan yeğlenir; o da ayırmıyorsa belirsizdir ve null döner.
     */
    fun pick(query: String, candidates: List<ArtistCandidate>): ArtistCandidate? {
        val key = TextKey.norm(query)
        val same = candidates.filter { it.score >= MIN_SCORE && (listOf(it.name) + it.aliases).any { name -> TextKey.norm(name) == key } }
        val turkish = same.filter { it.country == "TR" }
        return same.singleOrNull() ?: turkish.singleOrNull()
    }
}
