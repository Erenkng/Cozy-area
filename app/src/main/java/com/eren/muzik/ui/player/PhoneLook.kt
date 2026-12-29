package com.eren.muzik.ui.player

import androidx.annotation.StringRes
import com.eren.muzik.R

/** Telefonda tam ekran oynatıcının tasarımı: ilk hali ve açık katlanabilirdeki beş düzenin telefona uyarlanmışı. */
enum class PhoneLook(@param:StringRes val label: Int, @param:StringRes val note: Int) {
    USUAL(R.string.phone_look_usual, R.string.phone_look_usual_note),

    /** Sözler ve sıra sağ kenarda bekler; açılınca oynatıcı sola kayar, kenarı görünür kalır. */
    PAGES(R.string.phone_look_pages, R.string.phone_look_pages_note),

    /** Kapak bütün ekran. */
    SLEEVE(R.string.phone_look_sleeve, R.string.phone_look_sleeve_note),

    /** Çalan satır listenin içinde açılır. */
    ROW(R.string.phone_look_row, R.string.phone_look_row_note),

    /** Sıra saatle durur, müziğin biteceği an yazar. */
    EVENING(R.string.phone_look_evening, R.string.phone_look_evening_note),

    /** Şarkının dalgası bütün ende. */
    RULER(R.string.phone_look_ruler, R.string.phone_look_ruler_note);

    companion object {
        fun of(name: String?): PhoneLook? = entries.find { it.name == name }
    }
}
