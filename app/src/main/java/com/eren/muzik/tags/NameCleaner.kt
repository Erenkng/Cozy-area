package com.eren.muzik.tags

import com.eren.muzik.core.TextKey
import com.eren.muzik.core.TitleRules

/** Şarkının adına karışmış sanatçıyı ayıklar. İnternet gerekmez. */
object NameCleaner {
    data class Names(val title: String, val artist: String?)

    /** "01 - ", "3." gibi sıra numaraları; "7 Yıl" gibi adlara dokunmaz. */
    private val TRACK_NUMBER = Regex("^\\s*\\d{1,3}\\s*(?:[-–._]\\s*|\\)\\s*)(?=.*\\p{L})")
    private val SEPARATOR = Regex("\\s+[-–—]\\s+|\\s*[|•]\\s*|:\\s+")
    private val BRACKET = Regex("\\s*[(\\[]([^)\\]]+)[)\\]]")

    /**
     * Sanatçı biliniyorsa addaki tekrarını siler. Bilinmiyorsa "Sanatçı - Şarkı" biçiminden, o da yoksa kütüphanede
     * zaten olan bir sanatçının adından bulur. [known]: norm edilmiş ad → sanatçının yazılışı.
     */
    fun clean(title: String, artist: String?, known: Map<String, String>): Names {
        val plain = TitleRules.clean(title.replace(TRACK_NUMBER, "")).ifEmpty { title }
        if (artist != null) return Names(without(plain, artist), artist)
        val split = TitleRules.split(plain, channel = "")
        if (split.artist.any(Char::isLetter)) {
            // "Şarkı - Sanatçı" sırası: yalnız sağdaki tanıdıksa ters yazılmıştır.
            val left = known[TextKey.norm(split.artist)]
            val right = known[TextKey.norm(split.title)]
            return if (left == null && right != null) Names(split.artist, right) else Names(split.title.ifEmpty { plain }, left ?: split.artist)
        }
        val key = TextKey.norm(plain)
        // Tek sözcüklü sanatçı adı şarkının adı da olabilir; yalnız iki ve daha çok sözcüklüler aranır.
        val found = known.entries.filter { ' ' in it.key && key.startsWith(it.key + " ") }.maxByOrNull { it.key.length } ?: return Names(plain, null)
        val rest = plain.split(Regex("\\s+")).drop(found.key.count { it == ' ' } + 1).joinToString(" ")
        return if (rest.any(Char::isLetter)) Names(rest, found.value) else Names(plain, null)
    }

    private fun without(title: String, artist: String): String {
        val names = (listOf(artist) + artist.split(Regex("\\s*[,&]\\s*|\\s+(?:feat\\.?|ft\\.?|x)\\s+", RegexOption.IGNORE_CASE))).map(TextKey::norm).filter { it.isNotEmpty() }.toSet()
        fun isArtist(text: String) = TextKey.norm(text) in names
        val bracketed = title.replace(BRACKET) { if (isArtist(it.groupValues[1])) "" else it.value }
        val parts = bracketed.split(SEPARATOR).filter { it.isNotBlank() }
        val kept = parts.filterNot(::isArtist)
        // Şarkının adı sanatçınınkiyle aynıysa ("Duman" - "Duman") elde bir şey kalmaz; dokunma.
        if (kept.isEmpty()) return title
        return if (kept.size == parts.size) bracketed.trim() else kept.joinToString(" - ").trim(' ', '"', '“', '”')
    }
}
