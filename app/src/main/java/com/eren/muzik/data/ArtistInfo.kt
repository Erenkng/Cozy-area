package com.eren.muzik.data

data class ArtistRef(val id: Long, val name: String)

data class ReleaseInfo(val year: Int?, val title: String)

/** Ekranda gösterilen sanatçı bilgisi. */
data class ArtistInfo(
    val bio: String?,
    val bioUrl: String?,
    val isGroup: Boolean?,
    val place: String?,
    val beginYear: Int?,
    val endYear: Int?,
    val genres: List<String>,
    val discography: List<ReleaseInfo>,
    val imageKey: String?,
    val imageColor: Int?,
    val fetchedAt: Long,
)
