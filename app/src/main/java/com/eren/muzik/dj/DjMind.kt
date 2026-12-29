package com.eren.muzik.dj

import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId

/** Sözün kurulacağı an. [hour] doluysa oturumun ilk sözü, [apology] önceki bölüm tutmadı, [from] sanatçının kuruluşu. */
data class DjCue(val hour: Int? = null, val apology: Boolean = false, val from: Pair<Int, String?>? = null, val remark: DjRemark? = null,
    /** Seçili duygular; [freshMood] yeni seçildi. */
    val moods: List<DjMood> = emptyList(), val freshMood: Boolean = false,
    /** Kurulan setin parçasıysa; [opening] ilki, [closing] sonuncusu. */
    val set: DjSet? = null, val opening: Boolean = false, val closing: Boolean = false,
    /** Şartlı istek. */
    val order: DjOrder? = null,
)

/** DJ'in fark ettiği şey ve sayısı. */
data class DjRemark(val kind: Kind, val number: Int = 0, val name: String? = null) {
    enum class Kind {
        /** Günler sonra dönüldü; [number] gün. */
        BACK,

        /** Cuma akşamı ya da cumartesi. */
        WEEKEND,

        /** Gecenin bir yarısı. */
        LATE,

        /** Yılın son haftası. */
        YEAR_END,

        /** Yeni yılın ilk günleri. */
        NEW_YEAR,

        /** "Havayı değiştir" denildi. */
        CHANGED,

        /** Bu oturumda [number] kez değiştirildi. */
        RESTLESS,

        /** "Bundan az çal" denildi. */
        REFUSED,

        /** [number] şarkıdır hiçbir şey atlanmadı. */
        STREAK,

        /** Haftanın bu saatinde hep [name] dinleniyor. */
        HABIT,

        /** Son haftalarda [name] öne çıktı. */
        PERIOD,

        /** Yeni bir şey denendi, tutmadı; tanıdığa dönülüyor. */
        TRIED,

        /** Kendi fikri; araya sıkıştırır. */
        ASIDE,
    }
}

/**
 * DJ'in kişiliği: oturumda olanları görür, uygun anda söyler. Yalnız gerçekten olmuş şeyleri söyler ve aynı gözlemi üst
 * üste yapmaz; her bölümde konuşan DJ yorar.
 */
internal class DjMind {
    private var changes = 0
    private var pending: DjRemark? = null
    private var streak = 0
    private var told = 0
    private var quiet = 0

    /** Oturum başlıyor. [seen] öncekinin saati; [festive] yılbaşı sözleri açık mı. */
    fun open(seen: Long, now: Long, zone: ZoneId, festive: Boolean = false) {
        changes = 0
        streak = 0
        told = 0
        quiet = 0
        val at = Instant.ofEpochMilli(now).atZone(zone)
        val days = if (seen <= 0) 0 else (at.toLocalDate().toEpochDay() - Instant.ofEpochMilli(seen).atZone(zone).toLocalDate().toEpochDay()).toInt()
        pending = when {
            festive && at.dayOfYear <= 3 && (days > 0 || seen <= 0) -> DjRemark(DjRemark.Kind.NEW_YEAR)
            days >= 3 -> DjRemark(DjRemark.Kind.BACK, days)
            // Günde bir kez, o gün ilk açılışta.
            festive && at.monthValue == 12 && at.dayOfMonth >= 24 && (days > 0 || seen <= 0) -> DjRemark(DjRemark.Kind.YEAR_END)
            at.hour in 1..4 -> DjRemark(DjRemark.Kind.LATE)
            at.dayOfWeek == DayOfWeek.FRIDAY && at.hour >= 17 || at.dayOfWeek == DayOfWeek.SATURDAY && at.hour >= 11 -> DjRemark(DjRemark.Kind.WEEKEND)
            else -> null
        }
    }

    fun changed() {
        changes++
        streak = 0
        pending = if (changes >= 3) DjRemark(DjRemark.Kind.RESTLESS, changes) else DjRemark(DjRemark.Kind.CHANGED)
    }

    /** Denenen yeni şarkı geçildi. */
    fun tried() {
        streak = 0
        pending = DjRemark(DjRemark.Kind.TRIED)
    }

    /** Oturumun başında, söylenecek başka bir şey yoksa: bu saatin alışkanlığı ya da dönem. Aynı şey iki oturum üst üste söylenmez. [block] söylenene uyan bölüm; yoksa söylenmez. */
    fun knows(habit: String?, period: String?, block: (DjRemark) -> DjBlock?): DjBlock? {
        if (pending != null) return null
        val turn = lastKnown
        val remark = (if (period != null && turn != period) DjRemark(DjRemark.Kind.PERIOD, name = period) else if (habit != null && turn != habit) DjRemark(DjRemark.Kind.HABIT, name = habit) else null) ?: return null
        val found = block(remark) ?: return null
        pending = remark
        lastKnown = remark.name
        return found
    }
    private var lastKnown: String? = null

    fun refused() {
        streak = 0
        pending = DjRemark(DjRemark.Kind.REFUSED)
    }

    /** Şarkı bitti ya da geçildi. */
    fun heard(good: Boolean) {
        streak = if (good) streak + 1 else 0
        if (!good) told = 0
    }

    /** Yeni bölümün başında söylenecek; yoksa null. */
    fun remark(opening: Boolean, apology: Boolean): DjRemark? {
        val asked = pending
        pending = null
        if (asked != null) return asked.also { quiet = 0 }
        if (opening || apology) return null
        // Sekiz, on altı, yirmi dört: her sekizde bir.
        if (streak >= told + 8) return DjRemark(DjRemark.Kind.STREAK, streak).also { told = streak; quiet = 0 }
        return if (++quiet >= 3) DjRemark(DjRemark.Kind.ASIDE).also { quiet = 0 } else null
    }
}
