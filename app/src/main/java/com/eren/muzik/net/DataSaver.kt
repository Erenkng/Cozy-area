package com.eren.muzik.net

import com.eren.muzik.data.OnlineQuality

/**
 * Veri tasarrufunun derecesi. Her derece öncekinin yaptığını da yapar. Yalnız internetten geleni azaltır; telefondaki müzik
 * hiçbirinden etkilenmez.
 */
enum class DataSaver {
    /** Her şey en iyi kalitede. */
    OFF,

    /** Kapaklar biraz küçülür, eksikleri tamamlama Wi-Fi'yi bekler. */
    LIGHT,

    /** Ses en çok normal kalitede, sıradaki şarkı erkenden inmez. */
    MEDIUM,

    /** Ses düşük kalitede, kapaklar küçük, öneriler yenilenmez, indirmeler Wi-Fi'yi bekler. */
    STRONG,

    /** Yalnız dokunduğun şarkının sesi: resim bile inmez. */
    MOST;

    /** İnternetten çalarken en çok bu kalite. */
    fun quality(chosen: OnlineQuality): OnlineQuality = maxOf(
        chosen,
        when (this) {
            OFF, LIGHT -> OnlineQuality.HIGH
            MEDIUM -> OnlineQuality.NORMAL
            STRONG, MOST -> OnlineQuality.LOW
        },
    )

    /** Çalan şarkının kapağı, piksel; sıfırsa inmez. */
    val coverSide: Int
        get() = when (this) {
            OFF -> 1_400
            LIGHT -> 800
            MEDIUM -> 500
            STRONG -> 250
            MOST -> 0
        }

    /** Raflardaki kapaklar, piksel; sıfırsa resim inmez, daha önce inmişler görünür. */
    val shelfSide: Int
        get() = when (this) {
            OFF -> 500
            LIGHT -> 400
            MEDIUM -> 250
            STRONG -> 120
            MOST -> 0
        }

    /** Eksik kapak, söz ve sanatçı bilgisi kendiliğinden toplanır mı? */
    val fillsGaps: Boolean get() = this == OFF

    /** Sıradaki şarkı çalan şarkı daha bitmeden baştan sona iner mi? */
    val readsAhead: Boolean get() = this < MEDIUM

    /** Öneriler, listeler ve yeni çıkanlar kendiliğinden yenilenir mi? */
    val findsNew: Boolean get() = this < STRONG

    /** İndirmeler Wi-Fi'yi bekler. */
    val downloadsWait: Boolean get() = this >= STRONG

    companion object {
        fun of(name: String?): DataSaver = entries.find { it.name == name } ?: OFF
    }
}

/** Kapak adresinin istenen boydaki hali. Deezer ve Apple boyu adresin içinde taşır; başka adres olduğu gibi kalır. */
object CoverSize {
    private val DEEZER = Regex("""/\d+x\d+-000000-\d+-0-0\.jpg$""")
    private val APPLE = Regex("""/\d+x\d+(bb|cc|sr)?(-\d+)?\.(jpg|png|webp)$""")

    /** Adresin kendi boyu; yazmıyorsa null. */
    fun own(url: String): Int? = (DEEZER.find(url) ?: APPLE.find(url))?.value?.drop(1)?.substringBefore('x')?.toIntOrNull()

    fun of(url: String, side: Int): String {
        val host = url.substringAfter("://").substringBefore('/')
        return when {
            side <= 0 -> url
            host.endsWith(".dzcdn.net") -> url.replace(DEEZER, "/${side}x$side-000000-${if (side >= 800) 95 else 85}-0-0.jpg")
            host.endsWith(".mzstatic.com") -> url.replace(APPLE, "/${side}x${side}bb.jpg")
            else -> url
        }
    }

    /** Önce istenen boy; sunucu onu vermezse adresin kendisi. */
    fun tries(url: String, side: Int): List<String> = listOf(of(url, side), url).distinct()
}
