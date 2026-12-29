package com.eren.muzik.data

import androidx.room.ColumnInfo

/** YouTube'dan çalınan, telefona inmemiş şarkı. Kütüphanede görünmez; sıraya, beğenilere ve listelere girebilir. */
data class OnlineSong(
    /** Video kimliği ya da katalog anahtarı ("deezer/123"). */
    val key: String,
    val title: String,
    val titleRaw: String,
    val artist: String?,
    val channel: String?,
    val durationMs: Long,
    val album: String? = null,
)

/** Çevrimiçi satırın eşleştirme ve indirme için gerekenleri. */
data class OnlineRow(
    val id: Long,
    val title: String,
    val artist: String?,
    val album: String?,
    @ColumnInfo(name = "duration_ms") val durationMs: Long,
    @ColumnInfo(name = "video_id") val videoId: String?,
    @ColumnInfo(name = "cover_key") val coverKey: String?,
    @ColumnInfo(name = "cover_color") val coverColor: Int?,
)

/** Çevrimiçi şarkının `media_uri` değeri: "youtube:KIMLIK" ya da katalogdan geldiyse "youtube:deezer/123". İndirilince yerini dosya adresi alır, satır aynı kalır. */
object OnlineUri {
    const val SCHEME = "youtube"

    fun of(key: String) = "$SCHEME:$key"

    /** Çevrimiçi değilse null. */
    fun key(uri: String): String? = uri.takeIf { it.startsWith("$SCHEME:") }?.substring(SCHEME.length + 1)

    /** Katalog şarkısının videosu çalınca bulunur. Audius ve Jamendo şarkısı da böyle yazılır ama videosu aranmaz (FreeSource). */
    fun isCatalog(key: String) = '/' in key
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
