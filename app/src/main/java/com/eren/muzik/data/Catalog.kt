package com.eren.muzik.data

/** Müzik kataloğundaki şarkı. Sesi yoktur; çalarken YouTube'daki karşılığı bulunur. */
data class CatalogTrack(
    /** "deezer/123" ya da "apple/456": kataloğun adı ve oradaki kimliği. */
    val key: String,
    val title: String,
    val artist: String,
    val album: String?,
    /** Bilinmiyorsa 0. */
    val durationMs: Long,
    val coverUrl: String?,
)

data class CatalogPage(val tracks: List<CatalogTrack>, val next: Int?)

/**
 * Açılınca şarkıları görünen her şey. [id]: "apple/songs", "deezer/123" (liste), "deezer/artist-1", "deezer/album-1",
 * "deezer/chart-132" (tür).
 */
data class CatalogList(val id: String, val title: String, val coverUrl: String?, val subtitle: String? = null)
