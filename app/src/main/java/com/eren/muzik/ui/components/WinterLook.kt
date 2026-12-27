package com.eren.muzik.ui.components

import androidx.annotation.StringRes
import com.eren.muzik.R

/** Kışın ve yılbaşının ayrı ayrı kapatılabilen parçaları. */
enum class WinterItem(@param:StringRes val label: Int, @param:StringRes val note: Int, /** Yalnız yılbaşı zamanı görünür. */ val festive: Boolean = true) {
    SNOW(R.string.winter_snow, R.string.winter_snow_note, festive = false),
    PILES(R.string.winter_piles, R.string.winter_piles_note, festive = false),
    TREE(R.string.winter_tree, R.string.winter_tree_note),
    LIGHTS(R.string.winter_lights, R.string.winter_lights_note),
    COUNTDOWN(R.string.winter_countdown, R.string.winter_countdown_note),
    GIFT(R.string.winter_gift, R.string.winter_gift_note),
    CANE(R.string.winter_cane, R.string.winter_cane_note),
    MIXES(R.string.winter_mixes, R.string.winter_mixes_note),
    WORDS(R.string.winter_words, R.string.winter_words_note),
    SHOW(R.string.winter_show, R.string.winter_show_note),
}

/** Kullanıcının kışı: [off] kapattıkları, karın yoğunluğu ve hızı yüzde. */
data class WinterLook(val off: Set<WinterItem> = emptySet(), val amount: Int = AMOUNT, val speed: Int = SPEED) {
    fun has(item: WinterItem) = item !in off
    fun with(item: WinterItem, on: Boolean) = copy(off = if (on) off - item else off + item)

    /** Tane sayısının ve hızın katı; ilk değerlerde bir. */
    val share get() = amount.toFloat() / AMOUNT
    val pace get() = 0.3f + 0.7f * speed / SPEED

    fun save() = "$amount;$speed;${off.sorted().joinToString(",") { it.name }}"

    companion object {
        const val AMOUNT = 40
        const val SPEED = 35

        /** Tanınmayan ya da bozuk değerin yerine ilk değer geçer. */
        fun restore(text: String?): WinterLook {
            val parts = text?.split(';') ?: return WinterLook()
            fun percent(at: Int, first: Int) = parts.getOrNull(at)?.toIntOrNull()?.takeIf { it in 0..100 } ?: first
            return WinterLook(parts.getOrNull(2).orEmpty().split(',').mapNotNullTo(HashSet()) { name -> WinterItem.entries.find { it.name == name } }, percent(0, AMOUNT), percent(1, SPEED))
        }
    }
}
