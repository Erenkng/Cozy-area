package com.eren.muzik.data

import android.content.res.Resources
import com.eren.muzik.R

/** Hazır listelerin adları; telefonda da araçta da aynı. */
fun Mix.title(resources: Resources): String = when (kind) {
    MixKind.DAILY -> resources.getString(R.string.mix_daily)
    MixKind.HOURS -> resources.getString(R.string.mix_hours)
    MixKind.UNHEARD -> resources.getString(R.string.mix_unheard)
    MixKind.ARTIST -> resources.getString(R.string.mix_artist, name.orEmpty())
    MixKind.REPEAT -> resources.getString(R.string.mix_repeat)
    MixKind.LIKED -> resources.getString(R.string.mix_liked)
    MixKind.CHILL -> resources.getString(R.string.mix_chill)
    MixKind.ENERGY -> resources.getString(R.string.mix_energy)
    MixKind.CAPSULE -> resources.getString(R.string.mix_capsule)
    MixKind.ADDED -> resources.getString(R.string.mix_added)
    MixKind.DECADE -> decadeName(name.orEmpty(), resources)
    MixKind.SHORT -> resources.getString(R.string.mix_short)
    MixKind.LONG -> resources.getString(R.string.mix_long)
}

/** "90'lar", "2010'lar": ek okunuşa göre değişir. */
private fun decadeName(from: String, resources: Resources): String {
    val short = if (from.startsWith("19")) from.drop(2) else from
    return resources.getString(if (from.endsWith("00") || from.takeLast(2) in setOf("10", "30", "40", "60", "90")) R.string.mix_decade_a else R.string.mix_decade_e, short)
}

fun Mix.about(resources: Resources): String = resources.getString(
    when (kind) {
        MixKind.DAILY -> R.string.mix_daily_about
        MixKind.HOURS -> R.string.mix_hours_about
        MixKind.UNHEARD -> R.string.mix_unheard_about
        MixKind.ARTIST -> R.string.mix_artist_about
        MixKind.REPEAT -> R.string.mix_repeat_about
        MixKind.LIKED -> R.string.mix_liked_about
        MixKind.CHILL -> R.string.mix_chill_about
        MixKind.ENERGY -> R.string.mix_energy_about
        MixKind.CAPSULE -> R.string.mix_capsule_about
        MixKind.ADDED -> R.string.mix_added_about
        MixKind.DECADE -> R.string.mix_decade_about
        MixKind.SHORT -> R.string.mix_short_about
        MixKind.LONG -> R.string.mix_long_about
    },
)

val SmartList.title: Int
    get() = when (this) {
        SmartList.TOP -> R.string.smart_top
        SmartList.MONTH -> R.string.smart_month
        SmartList.UNHEARD -> R.string.smart_unheard
        SmartList.FORGOTTEN -> R.string.smart_forgotten
        SmartList.LOSSLESS -> R.string.smart_lossless
        SmartList.DOWNLOADED -> R.string.smart_downloaded
    }
