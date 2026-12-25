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
    fun clean(title: String, artist: String?, known: Map<String, String>, sure: Set<String> = emptySet()): Names {
        val plain = TitleRules.clean(title.replace(TRACK_NUMBER, "")).ifEmpty { title }
        if (artist != null) return ofChannel(plain, artist, known, sure) ?: Names(without(plain, artist), artist)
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

    /**
     * Etikette sanatçı yerine videoyu yükleyen kanal yazıyorsa gerçek sanatçı: adın bir yanı kanalın kendisi
     * ("MaviKediVEVO") ya da kütüphanenin tanıdığı ([sure]) biridir. İnternetsiz anlaşılamıyorsa null; [SongIdentity] bakar.
     */
    private fun ofChannel(title: String, artist: String, known: Map<String, String>, sure: Set<String>): Names? {
        fun tight(text: String) = TextKey.norm(text).replace(" ", "")
        val owner = SongIdentity.owner(artist)!!
        val parts = title.split(SEPARATOR).map { it.trim(' ', '"', '“', '”') }.filter { it.any(Char::isLetterOrDigit) }
        if (parts.size == 2) {
            val (left, right) = parts
            if (tight(left) == tight(owner)) return Names(right, if (owner == artist) artist else left)
            if (tight(right) == tight(owner)) return Names(left, if (owner == artist) artist else right)
            val mine = TextKey.norm(owner) in sure
            if (!mine && TextKey.norm(left) in sure) return Names(right, known[TextKey.norm(left)] ?: left)
            if (!mine && TextKey.norm(right) in sure) return Names(left, known[TextKey.norm(right)] ?: right)
        }
        return if (owner == artist) null else Names(without(title, owner), owner)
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
