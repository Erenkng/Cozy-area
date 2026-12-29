package com.eren.muzik.dj

import androidx.annotation.StringRes
import com.eren.muzik.R
import com.eren.muzik.core.TextKey

/** Sözün konusu. [stems] sözcüklerin başı, [TextKey.norm] biçiminde; "=" ile başlayan sözcüğün tamamıdır. */
enum class DjTopic(@param:StringRes val label: Int, stems: String) {
    LOVE(R.string.topic_love, "seviyor sevgili sevda seven askim =ask =aska =aski =askin =kalbim =kalbimi opuc sarilsan =love loving =kiss =baby =darling"),
    BREAKUP(R.string.topic_breakup, "ayril ayrilik gittin terk bitti unuttun unutam ihanet elveda goodbye =leave leaving =broken heartbreak =gone =over"),
    LONGING(R.string.topic_longing, "ozledim ozlem hasret beklerim bekliyor donsen yoklugun =miss missing waiting =remember"),
    NIGHT(R.string.topic_night, "gece karanlik yildiz =ayin uyku uykusuz ruya =night tonight midnight =dark =moon =stars =dream dreaming"),
    ROAD(R.string.topic_road, "=yol =yola yollar yolcu yolculuk uzaklar gidiyor =tren araba =road driving highway =away =car =train"),
    SUMMER(R.string.topic_summer, "=yaz =yazin gunes deniz =kum sahil plaj dalga =summer sunshine =sun =beach ocean =waves"),
    RAIN(R.string.topic_rain, "yagmur bulut firtina =kar =karlar =kis sonbahar =rain raining storm =winter =snow =cold"),
    PARTY(R.string.topic_party, "dans oyna eglen cosku parti =zil =dance dancing =party =club =dj =tonight"),
    ANGER(R.string.topic_anger, "isyan ofke yeter savas kavga =nefret yalan yalanci =hate fight =liar =war =burn"),
    HOPE(R.string.topic_hope, "umut yarin guzel gunler mutlu gulumse =sabah =hope happy =smile =tomorrow =bright");

    private val whole = stems.split(' ').filter { it.startsWith("=") }.map { it.drop(1) }.toSet()
    private val starts = stems.split(' ').filter { !it.startsWith("=") && it.isNotEmpty() }

    internal fun counts(word: String): Boolean = word in whole || starts.any { word.startsWith(it) }
}

/** Sözlerin konusunu sözcüklerden bulur; anlam çıkarmaz, sayar. */
object DjTopics {
    private val STAMP = Regex("""\[[^\]]*]|<[^>]*>""")

    /** En çok iki konu; belirgin değilse boş. Nakarat bir kez sayılır. */
    fun of(lyrics: String): Set<DjTopic> {
        val lines = lyrics.lineSequence().map { TextKey.norm(it.replace(STAMP, " ")) }.filter { it.length > 2 }.distinct().toList()
        if (lines.size < 6) return emptySet()
        val hits = DjTopic.entries.associateWith { topic -> lines.count { line -> line.split(' ').any(topic::counts) } }
        // Aşk sözcükleri her şarkıda geçer; ancak satırların çoğuna yayılınca konudur.
        fun enough(topic: DjTopic) = maxOf(2, (lines.size * if (topic == DjTopic.LOVE) 0.22 else 0.11).toInt())
        return hits.filter { (topic, count) -> count >= enough(topic) }.entries.sortedByDescending { it.value.toDouble() / enough(it.key) }.take(2).mapTo(LinkedHashSet()) { it.key }
    }
}
