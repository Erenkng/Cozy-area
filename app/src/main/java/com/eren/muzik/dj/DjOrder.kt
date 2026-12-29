package com.eren.muzik.dj

import com.eren.muzik.core.TextKey

/**
 * Kullanıcının koyduğu şartlar: "Duman gibi ama daha sakin, 2010 sonrası" ya da "bu gece yavaş şarkı yok". İstekte o
 * bölümlere, kural olarak konunca bütün oturuma uygulanır; oturum bitince unutulur. Boş alan "fark etmez"dir.
 */
data class DjOrder(
    /** Hareketlilik sınırları, [DjFeel.energy] ölçüsünde. */
    val least: Double? = null, val most: Double? = null,
    val years: IntRange? = null,
    /** Yalnız bu sanatçı. */
    val artist: String? = null,
    /** Bu sanatçıya benzeyen, kendisi değil. */
    val like: String? = null,
    val without: Set<String> = emptySet(),
    val topic: DjTopic? = null,
    /** true: yalnız bilinenler; false: yalnız hiç dinlenmeyenler. */
    val known: Boolean? = null,
    val liked: Boolean = false,
    /** true: Türkçe; false: yabancı. */
    val turkish: Boolean? = null,
    /** Konuşma. */
    val silent: Boolean = false,
    val minutes: Int? = null,
) {
    /** Hiç şart yok. */
    val empty get() = copy(minutes = null, silent = false) == DjOrder()

    /** Tek bir sanatçıdan, on yıldan ya da beğenilenlerden ibaret değil: hepsine birden bakılmalı. */
    val mixed get() = like != null || least != null || most != null || topic != null || turkish != null || known != null || without.isNotEmpty() || listOf(artist != null, years != null, liked).count { it } > 1

    /** Sanatçıdan başka şart yok; internetten gelen de uyar. */
    val only get() = copy(artist = null, like = null, silent = false) == DjOrder()

    /** İki şart birlikte; çelişirse sonra söylenen geçer. */
    fun with(next: DjOrder) = DjOrder(
        if (next.least != null || next.most != null) next.least else least, if (next.least != null || next.most != null) next.most else most,
        next.years ?: years, next.artist ?: artist.takeIf { next.like == null }, next.like ?: like.takeIf { next.artist == null }, without + next.without, next.topic ?: topic, next.known ?: known, liked || next.liked, next.turkish ?: turkish, silent || next.silent, next.minutes ?: minutes,
    )

    /** Şarkı şartlara uyuyor mu? Ölçülmemiş ya da yılı bilinmeyen şarkı uymuyor sayılır: istenen garanti olsun. */
    fun allows(song: DjSong, feel: DjFeel?, topics: Set<DjTopic>, turkish: Boolean?): Boolean {
        val name = song.artist?.let(TextKey::norm)
        return (least == null || feel != null && feel.energy >= least) && (most == null || feel != null && feel.energy <= most) &&
            (years == null || song.year != null && song.year in years) && (artist == null || name == TextKey.norm(artist)) && (like == null || name != TextKey.norm(like)) &&
            without.none { TextKey.norm(it) == name } && (topic == null || topic in topics) && (known == null || known == (song.playCount > 0)) && (!liked || song.liked) && (this.turkish == null || turkish == this.turkish)
    }

    companion object {
        private val YEARS = Regex("""\b((?:19|20)\d\d)\s*(?:ile|ve|den|dan)?\s*((?:19|20)\d\d)\b""")
        private val AFTER = Regex("""\b((?:19|20)\d\d)\s*(?:den|dan|yilindan)?\s*(?:sonra|sonrasi|itibaren|ustu|yeni)""")
        private val BEFORE = Regex("""\b((?:19|20)\d\d)\s*(?:den|dan|yilindan)?\s*(?:once|oncesi|eski)""")
        private val DECADE = Regex("""\b((?:19|20)?\d0)\s*(?:lar|ler|lari|leri|lardan|lerden|larin|lerin|yillar|yillari)\b""")
        private val TIME = Regex("""\b(\d{1,3})\s*(dakika|dk|saat)""")
        private val NOT = listOf("yok", "olmasin", "istemiyorum", "istemem", "calma", "haric", "disinda", "gelmesin")
        private val NOW = Regex("""\b(bu (gece|aksam|sabah)|bugun)\b""")
        private val APART = setOf("ama", "fakat", "ancak", "ve")
        private val CALM = listOf("sakin", "yavas", "hafif", "durgun", "dingin", "agir")
        private val LIVELY = listOf("hareketli", "hizli", "enerjik", "tempolu", "coskulu", "canli", "oynak")

        /**
         * Yazılanı ya da söyleneni anlar. Yalnız tanıdığı sözcüklere bakar; hiçbir şey tanımadıysa null döner ki istek eskisi gibi
         * aranabilsin. [artists] kitaplıktaki sanatçılar.
         */
        fun of(text: String, artists: List<String>): DjOrder? {
            // "Bu gece" bir konu değil, ne zaman istendiğidir.
            var left = " " + TextKey.norm(text).replace(NOW, " ") + " "
            var found = DjOrder()
            fun near(at: Int, words: List<String>, reach: Int = 26) = left.drop(at).take(reach).split(' ').take(4).any { word -> words.any(word::startsWith) }

            // Uzun ad önce: "Mor ve Ötesi" içindeki "Mor" ayrı sanatçı olabilir.
            for (name in artists.filter { it.length > 1 }.sortedByDescending { it.length }) {
                val key = TextKey.norm(name)
                if (key.isEmpty()) continue
                val at = left.indexOf(" $key ")
                if (at < 0) continue
                val rest = at + key.length + 1
                found = when {
                    near(rest, NOT) -> found.copy(without = found.without + name)
                    near(rest, listOf("gibi", "tarz", "benze", "havasi", "ayarinda")) -> found.copy(like = name)
                    found.artist == null && found.like == null -> found.copy(artist = name)
                    else -> found
                }
                left = left.replaceFirst(" $key ", " ")
            }
            YEARS.find(left)?.let { val (a, b) = it.destructured; found = found.copy(years = minOf(a.toInt(), b.toInt())..maxOf(a.toInt(), b.toInt())) }
            if (found.years == null) AFTER.find(left)?.let { found = found.copy(years = it.groupValues[1].toInt()..2100) }
            if (found.years == null) BEFORE.find(left)?.let { found = found.copy(years = 1900..it.groupValues[1].toInt()) }
            if (found.years == null) DECADE.find(left)?.let {
                val year = it.groupValues[1].toInt()
                val from = if (year >= 1900) year else if (year >= 40) 1900 + year else 2000 + year
                found = found.copy(years = from..from + 9)
            }
            TIME.find(left)?.let { val (count, unit) = it.destructured; found = found.copy(minutes = (count.toInt() * if (unit == "saat") 60 else 1).coerceIn(5, 600)) }
            val words = left.split(' ').filter { it.isNotEmpty() }
            words.forEachIndexed { i, word ->
                val denied = words.drop(i + 1).takeWhile { it !in APART }.take(3).any { next -> NOT.any(next::startsWith) }
                val slightly = words.getOrNull(i - 1) in setOf("daha", "biraz", "azicik")
                if (CALM.any(word::startsWith)) found = if (denied) found.copy(least = -0.2) else found.copy(least = null, most = if (slightly) 0.0 else -0.35)
                if (LIVELY.any(word::startsWith)) found = if (denied) found.copy(most = 0.2) else found.copy(least = if (slightly) 0.0 else 0.35, most = null)
                if (denied) return@forEachIndexed
                if (word.startsWith("begendi") || word.startsWith("kalpli")) found = found.copy(liked = true)
                if (word.startsWith("bildigim") || word.startsWith("tanidik")) found = found.copy(known = true)
                if (word.startsWith("bilmedigim") || word.startsWith("dinlemedigim") || word.startsWith("duymadigim")) found = found.copy(known = false)
                if (word.startsWith("turkce") || word.startsWith("yerli")) found = found.copy(turkish = true)
                if (word.startsWith("yabanci") || word.startsWith("ingilizce")) found = found.copy(turkish = false)
            }
            if (words.any { it.startsWith("konusma") || it == "sus" || it.startsWith("sessiz") }) found = found.copy(silent = true)
            TOPICS.entries.firstOrNull { (stem, _) -> words.any { it.startsWith(stem) } }?.let { found = found.copy(topic = it.value) }
            return found.takeIf { it != DjOrder() }
        }

        /** Konunun adı geçerse; sözün kendisindeki sözcüklerden ayrıdır. */
        private val TOPICS = linkedMapOf(
            "ayrilik" to DjTopic.BREAKUP, "ozlem" to DjTopic.LONGING, "hasret" to DjTopic.LONGING, "ask" to DjTopic.LOVE, "sevda" to DjTopic.LOVE, "gece" to DjTopic.NIGHT, "yol" to DjTopic.ROAD, "yaz" to DjTopic.SUMMER, "deniz" to DjTopic.SUMMER,
            "yagmur" to DjTopic.RAIN, "kis" to DjTopic.RAIN, "dans" to DjTopic.PARTY, "eglen" to DjTopic.PARTY, "isyan" to DjTopic.ANGER, "umut" to DjTopic.HOPE,
        )
    }
}
