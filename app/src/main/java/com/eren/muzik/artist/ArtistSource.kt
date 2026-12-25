package com.eren.muzik.artist

import com.eren.muzik.data.ReleaseInfo
import java.io.IOException

data class ArtistFacts(
    val isGroup: Boolean?,
    val place: String?,
    val beginYear: Int?,
    val endYear: Int?,
    val genres: List<String>,
    val wikidataId: String?,
)

data class ArtistBio(val text: String, val url: String, val imageUrl: String?)

/** Sunucu "çok istek" dedi (429, 503); kalan işler sonraki girişe bırakılır. */
class TooManyRequests : IOException("Sunucu beklememizi istiyor")

/** İnternetteki sanatçı bilgisi. Testte sahtesi kullanılır. Bağlantı hatası IOException atar. */
interface ArtistSource {
    suspend fun search(name: String): List<ArtistCandidate>
    suspend fun facts(mbid: String): ArtistFacts
    suspend fun albums(mbid: String): List<ReleaseInfo>

    /** Türkçe Vikipedi, yoksa İngilizcesi; ikisinde de yoksa null. */
    suspend fun bio(wikidataId: String): ArtistBio?
    suspend fun image(url: String): ByteArray
}
