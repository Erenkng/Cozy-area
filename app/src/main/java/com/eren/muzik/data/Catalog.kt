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
    /** Ne kadar dinlendiği, 0-1000000. Bilinmiyorsa 0. */
    val rank: Int = 0,
)

data class CatalogPage(val tracks: List<CatalogTrack>, val next: Int?)

/**
 * Açılınca şarkıları görünen her şey. [id]: "apple/songs", "deezer/123" (liste), "deezer/artist-1", "deezer/album-1",
 * "deezer/chart-132" (tür).
 */
data class CatalogList(val id: String, val title: String, val coverUrl: String?, val subtitle: String? = null)

enum class ReleaseKind { ALBUM, SINGLE, COLLECTION }

/** Sanatçının bir yayını. [id] "deezer/album-1". */
data class CatalogRelease(val id: String, val title: String, val coverUrl: String?, val year: Int?, val kind: ReleaseKind, val ep: Boolean = false, /** "2026-11-20"; bilinmiyorsa null. */ val date: String? = null)

/** Sanatçı sayfasının katalogdan gelen kısmı; yayınlar yeniden eskiye. */
data class ArtistShelf(val id: String, val popular: List<CatalogTrack>, val releases: List<CatalogRelease>, val related: List<CatalogList>)
