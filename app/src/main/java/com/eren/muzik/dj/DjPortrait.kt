package com.eren.muzik.dj

/** DJ'in kullanıcı hakkında öğrendikleri; kendi sayfasında gösterilir. Her satır ölçülmüştür, yeterince bilinmeyen yazılmaz. */
data class DjPortrait(
    val habits: List<Pair<Slot, DjHabit>> = emptyList(),
    val period: DjPeriod = DjPeriod(),
    /** Son şarkıların kaçını bildi, kaç şarkıda. */
    val score: Pair<Int, Int>? = null,
    /** Bıkılıp dinlendirilen şarkıların adı. */
    val tired: List<String> = emptyList(),
    /** En sık birlikte dinlenen iki şarkı. */
    val pair: Pair<String, String>? = null,
    val topics: List<DjTopic> = emptyList(),
    val minutes: Int? = null,
    val plays: Int = 0,
) {
    enum class Slot(val day: Int, val hour: Int) { WORKDAY_MORNING(3, 8), WORKDAY_EVENING(3, 19), NIGHT(3, 0), WEEKEND(6, 14) }

    val empty get() = habits.isEmpty() && period == DjPeriod() && score == null && pair == null && topics.isEmpty()
}
