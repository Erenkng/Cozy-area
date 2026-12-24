package com.eren.muzik.artist

import com.eren.muzik.core.Clock
import com.eren.muzik.data.ArtistInfo
import com.eren.muzik.data.ArtistRef
import com.eren.muzik.data.ReleaseInfo
import com.eren.muzik.data.SongListItem
import com.eren.muzik.data.db.ArtistInfoDao
import com.eren.muzik.data.db.ArtistInfoEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException

/** Resmi saklayıp anahtarını ve baskın rengini verir. */
fun interface ArtistImageStore {
    suspend fun save(bytes: ByteArray): Pair<String, Int?>?
}

/**
 * Sanatçı bilgisi hep veritabanından gösterilir; internet yalnız onu tazeler. Bağlantı yoksa ya da yarıda
 * kesilirse eldeki bilgi olduğu gibi kalır.
 */
class ArtistInfoRepo(
    private val dao: ArtistInfoDao,
    private val source: ArtistSource,
    private val images: ArtistImageStore,
    private val clock: Clock,
) {
    private val busy = Mutex()

    fun info(artistId: Long): Flow<ArtistInfo?> = dao.observe(artistId).map { row -> row?.takeIf { it.state == FOUND }?.toInfo() }

    fun mostPlayed(artistId: Long): Flow<List<SongListItem>> = dao.mostPlayed(artistId)

    /** Sayfa açılınca: bilgi yoksa ya da bir günden eskiyse tazeler. Çevrimdışıysa IOException. */
    suspend fun refresh(artistId: Long, force: Boolean = false) {
        val artist = dao.artist(artistId) ?: return
        busy.withLock {
            val row = dao.get(artistId)
            if (force || row == null || (row.state != HIDDEN && row.fetchedAt < clock.wallMs() - DAY)) fetch(artist)
        }
    }

    /**
     * Uygulama çevrimiçi açılınca: eskiyenler ve hiç bakılmayanlar, çok dinlenenden başlayarak. Bir girişte en çok
     * [limit] sanatçı; kalanlar sonraki girişte. Sunucu yavaşlatırsa ya da bağlantı giderse durur.
     */
    suspend fun refreshStale(limit: Int) {
        val now = clock.wallMs()
        for (artist in dao.stale(foundBefore = now - WEEK, missingBefore = now - 4 * WEEK, limit)) {
            try {
                busy.withLock { fetch(artist) }
            } catch (_: IOException) {
                return
            }
        }
    }

    /** "Bu bilgi yanlış": gösterilmez, bir daha kendiliğinden sorulmaz. */
    suspend fun hide(artistId: Long) = dao.save(ArtistInfoEntity(artistId, HIDDEN, fetchedAt = clock.wallMs()))

    private suspend fun fetch(artist: ArtistRef) {
        val match = ArtistMatcher.queries(artist.name).firstNotNullOfOrNull { query -> ArtistMatcher.pick(query, source.search(query)) }
        if (match == null) {
            dao.save(ArtistInfoEntity(artist.id, NONE, fetchedAt = clock.wallMs()))
            return
        }
        val facts = source.facts(match.id)
        val albums = source.albums(match.id)
        val bio = facts.wikidataId?.let { source.bio(it) }
        val old = dao.get(artist.id)
        // Fotoğraf inmezse eskisi kalır; metin için bütün bilgiyi atma.
        val image = bio?.imageUrl?.let { url ->
            try {
                images.save(source.image(url))
            } catch (_: IOException) {
                null
            }
        } ?: old?.imageKey?.let { it to old.imageColor }
        dao.save(
            ArtistInfoEntity(
                artistId = artist.id,
                state = FOUND,
                mbid = match.id,
                bio = bio?.text,
                bioUrl = bio?.url,
                isGroup = facts.isGroup,
                place = facts.place,
                beginYear = facts.beginYear,
                endYear = facts.endYear,
                genres = facts.genres.joinToString("\n").ifEmpty { null },
                discography = albums.joinToString("\n") { "${it.year ?: ""}\t${it.title}" }.ifEmpty { null },
                imageKey = image?.first,
                imageColor = image?.second,
                fetchedAt = clock.wallMs(),
            ),
        )
    }

    private fun ArtistInfoEntity.toInfo() = ArtistInfo(
        bio, bioUrl, isGroup, place, beginYear, endYear,
        genres = genres?.lines().orEmpty(),
        discography = discography?.lines().orEmpty().map { line -> ReleaseInfo(line.substringBefore('\t').toIntOrNull(), line.substringAfter('\t')) },
        imageKey, imageColor, fetchedAt,
    )

    companion object {
        const val FOUND = "found"
        const val NONE = "none"
        const val HIDDEN = "hidden"
        private const val DAY = 24 * 60 * 60 * 1000L
        private const val WEEK = 7 * DAY
    }
}
