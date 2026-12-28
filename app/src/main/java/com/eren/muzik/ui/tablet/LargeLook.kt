package com.eren.muzik.ui.tablet

import androidx.annotation.StringRes
import com.eren.muzik.R

/** Açık katlanabilirin ve tabletin düzeni. Eren'in isteğiyle beşi de var; seçim güncellemeden sonra sorulur, ayarlardan değişir. */
enum class LargeLook(@param:StringRes val label: Int, @param:StringRes val note: Int) {
    /** Yan yana iki sayfa: geldiğin yer ve açtığın yer. Çalan şarkı kenarda bir sırt. */
    PAGES(R.string.look_pages, R.string.look_pages_note),

    /** Çalan kapak ekranın tamamı; gezinirken altta bir şerit. */
    SLEEVE(R.string.look_sleeve, R.string.look_sleeve_note),

    /** Ayrı oynatıcı yok: çalan satır listenin içinde açılır. */
    ROW(R.string.look_row, R.string.look_row_note),

    /** Sıra saatle durur; müziğin kaçta biteceği görünür. */
    EVENING(R.string.look_evening, R.string.look_evening_note),

    /** Şarkı iki sayfa boyunca bir cetvel. */
    RULER(R.string.look_ruler, R.string.look_ruler_note);

    companion object {
        val USUAL = PAGES
        fun of(name: String?): LargeLook? = entries.find { it.name == name }
    }
}
