package com.eren.muzik.data

import com.eren.muzik.core.TextKey
import com.eren.muzik.data.db.SongDao
import kotlinx.coroutines.flow.Flow

class LibraryRepo(private val dao: SongDao) : LibraryStore {
    /** [query] boşsa bütün şarkılar. */
    fun songs(query: String): Flow<List<SongListItem>> =
        TextKey.ftsQuery(query)?.let(dao::observeMatches) ?: dao.observeAll()

    override suspend fun known() = dao.known()

    override suspend fun save(drafts: List<SongDraft>) = dao.save(drafts)

    // SQLite'ın değişken sınırına takılmamak için parça parça.
    override suspend fun setMissing(ids: List<Long>, missing: Boolean) =
        ids.chunked(500).forEach { dao.setMissing(it, missing) }

    override suspend fun withoutCover() = dao.withoutCover().map { SongRef(it.id, it.mediaUri) }

    override suspend fun setCovers(covers: List<CoverResult>) = dao.setCovers(covers)
}
