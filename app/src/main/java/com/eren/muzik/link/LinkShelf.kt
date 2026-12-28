package com.eren.muzik.link

import com.eren.muzik.data.db.CareDao
import com.eren.muzik.data.db.CollectionDao
import com.eren.muzik.data.db.PlaylistEntity
import com.eren.muzik.data.db.SongDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn

/** Eşitlenen kitaplık. */
interface LinkShelf {
    val state: Flow<LinkShelfState>
    suspend fun now(): LinkShelfState
    suspend fun songs(): List<LinkSong>

    /** Açılan listelerin kimliği: bilgisayardaki → telefondaki. */
    suspend fun apply(ops: List<LinkOp>): Map<Long, Long>
}

class PhoneLinkShelf(private val care: CareDao, private val collections: CollectionDao, private val songs: SongDao, private val wallMs: () -> Long) : LinkShelf {
    override val state: Flow<LinkShelfState> = combine(care.playlistsNow(), care.listedNow(), care.likedNow(), ::gather).distinctUntilChanged().flowOn(Dispatchers.Default)

    override suspend fun now() = gather(care.playlists(), care.listed(), care.likedIds())

    private fun gather(lists: List<PlaylistEntity>, listed: List<com.eren.muzik.data.db.ListedSong>, liked: List<Long>): LinkShelfState {
        val byList = listed.groupBy({ it.playlistId }, { it.songId })
        return LinkShelfState(lists.map { LinkList(it.id, it.name, byList[it.id].orEmpty()) }, liked)
    }

    override suspend fun songs() = care.songs().map { LinkSong(it.id, it.title, it.artist, it.album, it.durationMs) }

    override suspend fun apply(ops: List<LinkOp>): Map<Long, Long> {
        val have = care.songIds().toHashSet()
        val made = HashMap<Long, Long>()
        for (op in ops) when (op) {
            is LinkOp.New -> {
                val at = wallMs()
                val id = collections.insert(PlaylistEntity(name = op.name, createdAt = at, updatedAt = at))
                collections.replace(id, op.songs.filter(have::contains), at)
                made[op.ref] = id
            }
            is LinkOp.Name -> collections.rename(op.id, op.name, wallMs())
            is LinkOp.Songs -> collections.replace(op.id, op.songs.filter(have::contains), wallMs())
            is LinkOp.Drop -> collections.delete(op.id)
            is LinkOp.Like -> songs.setLiked(op.song, op.on)
        }
        return made
    }
}
