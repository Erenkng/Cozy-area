package com.eren.muzik.dj

import android.content.res.Resources
import com.eren.muzik.R
import kotlin.random.Random

/** DJ'in cümleleri. Yalnız bilinen gerçekler söylenir; bilinmeyen varsa o cümle seçilmez. Kısa: en çok iki cümle. */
class DjLines(private val resources: Resources, private val random: Random = Random.Default) {
    private val last = HashMap<Int, Int>()
    private val decks = HashMap<Int, ArrayDeque<Int>>()

    /** [hour] doluysa oturumun ilk sözüdür. [apology]: önceki bölüm tutmadı. */
    fun of(block: DjBlock, hour: Int?, apology: Boolean, from: Pair<Int, String?>?): String {
        val facts = block.facts
        val main = when (block.kind) {
            DjKind.NOW -> facts.name?.let { one(R.array.dj_now, it) } ?: one(R.array.dj_now_plain)
            DjKind.REPEAT -> if (facts.title != null && facts.number != null) one(R.array.dj_repeat, facts.title, facts.number) else one(R.array.dj_repeat_plain)
            DjKind.THROWBACK -> if (facts.name != null && (facts.number ?: 0) >= 2) one(R.array.dj_throwback, facts.name, facts.number!!) else one(R.array.dj_throwback_plain)
            DjKind.ARTIST -> one(R.array.dj_artist, facts.name.orEmpty())
            DjKind.LIKED -> one(R.array.dj_liked)
            DjKind.UNHEARD -> one(R.array.dj_unheard)
            DjKind.DECADE -> one(R.array.dj_decade, facts.number ?: 0)
            DjKind.DISCOVER -> facts.name?.let { one(R.array.dj_discover, it) } ?: one(R.array.dj_discover_plain)
            DjKind.RELEASE -> one(R.array.dj_release, facts.name.orEmpty())
            DjKind.REQUEST -> one(R.array.dj_request, facts.name.orEmpty())
        }
        val before = when {
            hour != null -> one(if (hour in 5..10) R.array.dj_morning else if (hour in 11..17) R.array.dj_day else if (hour in 18..22) R.array.dj_evening else R.array.dj_night)
            apology -> one(R.array.dj_changed)
            else -> null
        }
        return listOfNotNull(before, main, from?.takeIf { before == null }?.let { about(facts.name.orEmpty(), it) }).joinToString(" ")
    }

    /** Grubun kuruluş yılı ve yeri. */
    private fun about(name: String, from: Pair<Int, String?>): String =
        from.second?.let { one(R.array.dj_about_place, name, from.first, it) } ?: one(R.array.dj_about_year, name, from.first)

    /** Ekrandaki kısa başlık. */
    fun title(block: DjBlock): String = when (block.kind) {
        DjKind.NOW -> resources.getString(R.string.dj_title_now)
        DjKind.REPEAT -> resources.getString(R.string.dj_title_repeat)
        DjKind.THROWBACK -> resources.getString(R.string.dj_title_throwback)
        DjKind.ARTIST -> block.facts.name.orEmpty()
        DjKind.LIKED -> resources.getString(R.string.dj_title_liked)
        DjKind.UNHEARD -> resources.getString(R.string.dj_title_unheard)
        DjKind.DECADE -> resources.getString(R.string.dj_title_decade, block.facts.number ?: 0)
        DjKind.DISCOVER -> resources.getString(R.string.dj_title_discover)
        DjKind.RELEASE -> resources.getString(R.string.dj_title_release)
        DjKind.REQUEST -> block.facts.name.orEmpty()
    }

    /** Kalıplar karılmış bir deste gibi çekilir: hepsi söylenmeden hiçbiri ikinci kez gelmez, yeni deste de son sözle başlamaz. */
    private fun one(array: Int, vararg args: Any): String {
        val all = resources.getStringArray(array)
        val deck = decks.getOrPut(array) { ArrayDeque() }
        if (deck.isEmpty()) {
            deck += all.indices.shuffled(random)
            if (all.size > 1 && deck.first() == last[array]) deck += deck.removeFirst()
        }
        val at = deck.removeFirst()
        last[array] = at
        return String.format(TURKISH, all[at], *args)
    }

    private companion object {
        val TURKISH: java.util.Locale = java.util.Locale.forLanguageTag("tr")
    }
}
