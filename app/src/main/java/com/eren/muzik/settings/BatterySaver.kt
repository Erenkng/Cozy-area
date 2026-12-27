package com.eren.muzik.settings

/** Pil tasarrufunun derecesi. Her derece öncekinin yaptığını da yapar. Hiçbiri çalan müziği ve sesini değiştirmez. */
enum class BatterySaver {
    OFF,

    /** Efektler biraz hafif çizilir, zemin müziğin vuruşuyla kabarmaz. */
    LIGHT,

    /** Kendi kendine hareket eden her şey durur, ekran saniyede en çok 60 kare tazelenir. */
    MEDIUM,

    /** Geçişler sadeleşir; şarkılar karışmaz, bas titremez, sözler ekranı açık tutmaz. */
    STRONG,

    /** Zemin simsiyah; eksik kapak, söz ve sanatçı bilgisi de aranmaz. */
    MOST;

    /** Görsel efektlerin en çok hangi ağırlıkta çizileceği: 0 tam, 1 dengeli, 2 hafif. */
    val lightness: Int get() = when (this) { OFF -> 0; LIGHT -> 1; else -> 2 }

    /** Zemin vuruşla kabarır mı? Ses bunun için sürekli ölçülür. */
    val beats: Boolean get() = this == OFF

    /** Akan zeminler, hareketli kapaklar, kar. */
    val flows: Boolean get() = this < MEDIUM

    /** Ekranın saniyedeki karesi; sıfırsa telefonun seçimi. */
    val frames: Int get() = if (this < MEDIUM) 0 else 60

    /** Yaylı ve uzun geçişler; değilse kısa bir solma. */
    val transitions: Boolean get() = this < STRONG

    /** Sıradaki geçiş önceden dinlenip hazırlanır mı? */
    val mixes: Boolean get() = this < STRONG

    /** Bas titreşimi. */
    val shakes: Boolean get() = this < STRONG

    /** Sözler açıkken ekran açık kalır mı? */
    val holdsScreen: Boolean get() = this < STRONG

    /** OLED ekranda siyah nokta ışık harcamaz. */
    val black: Boolean get() = this == MOST

    /** Eksik kapak, söz ve sanatçı bilgisi arkada toplanır mı? */
    val fillsGaps: Boolean get() = this != MOST

    companion object {
        fun of(name: String?): BatterySaver = entries.find { it.name == name } ?: OFF
    }
}
