package com.eren.muzik.dj

import android.content.res.Resources
import com.eren.muzik.R
import com.eren.muzik.story.WikiStorySource
import java.io.File
import java.io.IOException
import kotlin.random.Random

/**
 * Hangi cümleler söylendi: bir kümenin hepsi söylenmeden hiçbiri ikinci kez gelmez. [file] verilirse uygulama kapanıp
 * açılsa da unutulmaz. Metin değil, kümedeki yeri saklanır: "now:3,17;liked:0", eskiden yeniye.
 */
internal class SaidLines(private val file: File?, private val random: Random) {
    private val spoken: MutableMap<String, MutableList<Int>> by lazy {
        val text = try {
            file?.takeIf { it.isFile }?.readText().orEmpty()
        } catch (_: IOException) {
            ""
        }
        text.split(';').filter { ':' in it }.associateTo(HashMap()) { part -> part.substringBefore(':') to part.substringAfter(':').split(',').mapNotNull(String::toIntOrNull).toMutableList() }
    }

    fun next(name: String, size: Int): Int {
        val used = spoken.getOrPut(name) { mutableListOf() }
        used.removeAll { it >= size }
        // Küme bitince baştan başlar, ama en son söylenenler yine bekler.
        if (used.size >= size) used.subList(0, used.size - (size / 10).coerceIn(1, maxOf(1, size - 1)).coerceAtMost(size - 1)).clear()
        val at = ((0 until size) - used.toSet()).random(random)
        used += at
        try {
            file?.writeText(spoken.entries.joinToString(";") { (key, list) -> "$key:${list.joinToString(",")}" })
        } catch (_: IOException) {
            // Yer kalmamış; bu açılışta yine hatırlanır.
        }
        return at
    }
}

/**
 * DJ'in cümleleri, radyo sunucusu ağzıyla; iki bini aşkın. Yalnız bilinen gerçekler söylenir; bilinmeyen varsa o cümle
 * seçilmez. Söylenen, kümesi bitene dek yinelenmez ([SaidLines]).
 */
class DjLines(private val resources: Resources, file: File? = null, private val random: Random = Random.Default) {
    private val said = SaidLines(file, random)

    fun of(block: DjBlock, cue: DjCue): String {
        val (hour, apology, from, remark) = cue
        val mood = feeling(cue.moods)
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
            DjKind.REQUEST -> one(R.array.dj_request, facts.name ?: cue.order?.let(::describe)?.ifEmpty { null } ?: mood.orEmpty())
            DjKind.SET -> {
                val goal = facts.name
                val left = facts.number
                when {
                    cue.set?.kind == DjSet.Kind.JOURNEY && goal != null -> one(if (cue.opening) R.array.dj_journey else if (cue.closing) R.array.dj_journey_near else R.array.dj_journey_on, goal)
                    cue.set?.kind == DjSet.Kind.RUN -> one(if (cue.opening) R.array.dj_run else R.array.dj_run_on)
                    cue.set?.kind == DjSet.Kind.HOOKS && !cue.closing -> one(R.array.dj_hooks)
                    cue.opening -> one(R.array.dj_set_open)
                    cue.closing -> one(R.array.dj_set_close)
                    left != null -> one(R.array.dj_set_on, left)
                    else -> one(R.array.dj_run_on)
                }
            }
        }
        val noticed = remark?.takeIf { it.kind != DjRemark.Kind.ASIDE }?.let {
            when (it.kind) {
                DjRemark.Kind.BACK -> one(R.array.dj_back, it.number)
                DjRemark.Kind.WEEKEND -> one(R.array.dj_weekend)
                DjRemark.Kind.LATE -> one(R.array.dj_late)
                DjRemark.Kind.YEAR_END -> one(R.array.dj_year_end)
                DjRemark.Kind.NEW_YEAR -> one(R.array.dj_new_year)
                DjRemark.Kind.CHANGED -> one(R.array.dj_change_said)
                DjRemark.Kind.RESTLESS -> one(R.array.dj_restless, it.number)
                DjRemark.Kind.REFUSED -> one(R.array.dj_refused)
                DjRemark.Kind.STREAK -> one(R.array.dj_streak, it.number)
                DjRemark.Kind.HABIT -> one(R.array.dj_habit, it.name.orEmpty())
                DjRemark.Kind.PERIOD -> one(R.array.dj_period, it.name.orEmpty())
                DjRemark.Kind.TRIED -> one(R.array.dj_tried)
                DjRemark.Kind.ASIDE -> null
            }
        }
        // Yeni seçilen duygu önce söylenir; bölümün kendisi zaten onu söylüyorsa yinelenmez.
        val felt = mood?.takeIf { cue.freshMood && !(block.kind == DjKind.REQUEST && facts.name == null) }?.let { one(R.array.dj_request, it) }
        val before = felt ?: noticed ?: when {
            hour != null -> one(if (hour in 5..10) R.array.dj_morning else if (hour in 11..17) R.array.dj_day else if (hour in 18..22) R.array.dj_evening else R.array.dj_night)
            apology -> one(R.array.dj_changed)
            else -> null
        }
        val more = from?.takeIf { before == null }?.let { about(facts.name.orEmpty(), it) }
        val text = listOfNotNull(before, main, more).joinToString(" ")
        // Kendi fikri: kısa sözün ardına, bölümün önüne geçmeden.
        if (remark?.kind == DjRemark.Kind.ASIDE && more == null && main.length <= 90) return "$text ${one(R.array.dj_aside)}"
        // Arada bir, kısa sözün ardına radyocu kapanışı.
        return if (before == null && more == null && main.length <= 80 && random.nextInt(3) == 0) "$text ${one(R.array.dj_sign)}" else text
    }

    /** Ansiklopedinin ilk cümlesi, kaynağıyla. Yalnız söylenir; ekranda kendi kartında yazar. */
    fun story(text: String): String? = WikiStorySource.first(text)?.let { one(R.array.dj_story, it) }

    /** Grubun kuruluş yılı ve yeri. */
    private fun about(name: String, from: Pair<Int, String?>): String =
        from.second?.let { one(R.array.dj_about_place, name, from.first, it) } ?: one(R.array.dj_about_year, name, from.first)

    /** Ekrandaki kısa başlık. */
    fun title(block: DjBlock, moods: List<DjMood> = emptyList()): String =
        listOfNotNull(name(block).ifEmpty { null }, feeling(moods)?.replaceFirstChar { it.titlecase(TURKISH) }).joinToString(" · ")

    /** "hüzünlü, gece"; seçim yoksa null. */
    private fun feeling(moods: List<DjMood>): String? = moods.takeIf { it.isNotEmpty() }?.joinToString(", ") { resources.getString(it.label).lowercase(TURKISH) }

    private fun name(block: DjBlock): String = when (block.kind) {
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
        DjKind.SET -> resources.getString(R.string.dj_title_set)
    }

    /** İsteğin şartları, kısa: "Duman havası, sakin, 2010 sonrası". */
    fun describe(order: DjOrder): String = parts(order).joinToString(", ") { it.second }

    /** Her şart ve onsuz kalan hali; ekranda tek tek kaldırılabilsin. */
    fun parts(order: DjOrder): List<Pair<DjOrder, String>> = buildList {
        fun say(id: Int, vararg args: Any) = resources.getString(id, *args)
        order.artist?.let { add(order.copy(artist = null) to it) }
        order.like?.let { add(order.copy(like = null) to say(R.string.order_like, it)) }
        order.without.forEach { add(order.copy(without = order.without - it) to say(R.string.order_without, it)) }
        val least = order.least
        val most = order.most
        if (least != null) add(order.copy(least = null) to say(if (least < 0) R.string.order_not_slow else R.string.order_lively))
        if (most != null) add(order.copy(most = null) to say(if (most > 0) R.string.order_not_fast else R.string.order_calm))
        order.years?.let { years ->
            add(order.copy(years = null) to (if (years.last >= 2100) say(R.string.order_after, years.first) else if (years.first <= 1900) say(R.string.order_before, years.last) else say(R.string.order_between, years.first, years.last)))
        }
        order.topic?.let { add(order.copy(topic = null) to say(R.string.order_topic, say(it.label))) }
        order.known?.let { add(order.copy(known = null) to say(if (it) R.string.order_known else R.string.order_unknown)) }
        if (order.liked) add(order.copy(liked = false) to say(R.string.order_liked))
        order.turkish?.let { add(order.copy(turkish = null) to say(if (it) R.string.order_turkish else R.string.order_foreign)) }
        if (order.silent) add(order.copy(silent = false) to say(R.string.order_silent))
    }

    private fun one(array: Int, vararg args: Any): String {
        val all = resources.getStringArray(array)
        return String.format(TURKISH, all[said.next(NAMES.getValue(array), all.size)], *args)
    }

    private companion object {
        val TURKISH: java.util.Locale = java.util.Locale.forLanguageTag("tr")

        /** Sayı kimlikleri sürümden sürüme değişir; saklanan ad değişmez. */
        val NAMES = mapOf(
            R.array.dj_morning to "morning", R.array.dj_day to "day", R.array.dj_evening to "evening", R.array.dj_night to "night",
            R.array.dj_now to "now", R.array.dj_now_plain to "now_plain", R.array.dj_repeat to "repeat", R.array.dj_repeat_plain to "repeat_plain",
            R.array.dj_throwback to "throwback", R.array.dj_throwback_plain to "throwback_plain", R.array.dj_artist to "artist", R.array.dj_liked to "liked",
            R.array.dj_unheard to "unheard", R.array.dj_decade to "decade", R.array.dj_discover to "discover", R.array.dj_discover_plain to "discover_plain",
            R.array.dj_release to "release", R.array.dj_request to "request", R.array.dj_changed to "changed", R.array.dj_about_place to "about_place",
            R.array.dj_about_year to "about_year", R.array.dj_sign to "sign",
            R.array.dj_back to "back", R.array.dj_weekend to "weekend", R.array.dj_late to "late", R.array.dj_change_said to "change_said", R.array.dj_restless to "restless",
            R.array.dj_refused to "refused", R.array.dj_streak to "streak", R.array.dj_aside to "aside", R.array.dj_year_end to "year_end", R.array.dj_new_year to "new_year",
            R.array.dj_habit to "habit", R.array.dj_period to "period", R.array.dj_tried to "tried",
            R.array.dj_set_open to "set_open", R.array.dj_hooks to "hooks", R.array.dj_story to "story", R.array.dj_set_on to "set_on", R.array.dj_set_close to "set_close", R.array.dj_journey to "journey", R.array.dj_journey_on to "journey_on",
            R.array.dj_journey_near to "journey_near", R.array.dj_run to "run", R.array.dj_run_on to "run_on",
        )
    }
}
