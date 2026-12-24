package com.eren.muzik.data

/** YouTube'dan çalınan, telefona inmemiş şarkı. Kütüphanede görünmez; sıraya, beğenilere ve listelere girebilir. */
data class OnlineSong(val videoId: String, val title: String, val titleRaw: String, val artist: String?, val channel: String?, val durationMs: Long)

/** Çevrimiçi şarkının `media_uri` değeri: "youtube:KIMLIK". İndirilince yerini dosya adresi alır, satır aynı kalır. */
object OnlineUri {
    const val SCHEME = "youtube"

    fun of(videoId: String) = "$SCHEME:$videoId"

    fun videoId(uri: String): String? = uri.takeIf { it.startsWith("$SCHEME:") }?.substring(SCHEME.length + 1)
}

/** Çevrimiçi dinleme kalitesi. YouTube hesapsız en çok yaklaşık 160 kbps Opus verir; kayıpsız ses yoktur. */
enum class OnlineQuality {
    /** Videonun en iyi sesi. */
    HIGH,

    /** AAC, yaklaşık 128 kbps. */
    NORMAL,

    /** Yaklaşık 50-70 kbps. */
    LOW;

    companion object {
        fun of(name: String?): OnlineQuality = entries.find { it.name == name } ?: HIGH
    }
}
