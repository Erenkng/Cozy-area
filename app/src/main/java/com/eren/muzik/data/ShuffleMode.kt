package com.eren.muzik.data

/** Karıştırmanın sırayı nasıl kurduğu. Hepsinde listedeki her şarkı bir kez gelir, liste dışı şarkı gelmez. */
enum class ShuffleMode {
    /** Aynı sanatçı listeye eşit yayılır, az önce dinlenenler sona kalır. */
    SMART,

    /** Kural yok, saf rastgele. */
    PURE,

    /** Az dinlenenler öne çıkar. */
    DISCOVER,

    /** Beğenilenler ve çok dinlenenler öne çıkar. */
    FAVORITES,

    /** Son eklenenler öne çıkar. */
    FRESH;

    companion object {
        fun of(name: String?): ShuffleMode = entries.find { it.name == name } ?: SMART
    }
}
