package com.eren.muzik.data

import com.eren.muzik.mix.MixSong
import com.eren.muzik.data.db.MixChoiceEntity
import com.eren.muzik.mix.MixChoice
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import androidx.room.ColumnInfo
import com.eren.muzik.core.Clock
import com.eren.muzik.data.db.CollectionDao
import com.eren.muzik.data.db.PlaylistEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.flowOf

/** [dbName] sıranın nereden geldiği olarak player_state'e de yazılır. */
enum class CollectionType(val dbName: String) {
    PLAYLIST("playlist"), LIKED("liked"), ALBUM("album"), ARTIST("artist"), FOLDER("folder"),

    /** Kendini güncelleyen liste; kimliği [SmartList] adı. */
    SMART("smart");

    companion object {
        fun of(dbName: String?): CollectionType? = entries.find { it.dbName == dbName }
    }
}

/** İçeriği dinledikçe değişen hazır listeler; elle düzenlenmez. [DOWNLOADED] uygulamanın indirdikleri, yenisi üstte. */
enum class SmartList { DOWNLOADED, TOP, MONTH, UNHEARD, FORGOTTEN, LOSSLESS }

/** Akıllı listenin raftaki hali; [covers] birbirinden farklı ilk dört kapak. */
data class SmartShelf(val count: Int = 0, val covers: List<Pair<String, Int?>> = emptyList()) {
    companion object {
        /** [most] listenin en çok kaç şarkı aldığı. */
        fun of(rows: List<SmartRow>, most: Int = Int.MAX_VALUE) = SmartShelf(minOf(rows.firstOrNull()?.count ?: 0, most), rows.mapNotNull { row -> row.coverKey?.let { it to row.coverColor } }.distinctBy { it.first }.take(4))
    }
}

/** Akıllı listenin baştan bir şarkısının kapağı ve listenin bütün sayısı. */
data class SmartRow(@ColumnInfo(name = "cover_key") val coverKey: String?, @ColumnInfo(name = "cover_color") val coverColor: Int?, val count: Int)

data class CollectionRow(
    val id: String,
    val title: String,
    val subtitle: String?,
    val count: Int,
    @ColumnInfo(name = "cover_key") val coverKey: String?,
    @ColumnInfo(name = "cover_color") val coverColor: Int?,
)

data class CollectionUse(val type: String, val id: String, @ColumnInfo(name = "used_at") val usedAt: Long)

/** Kitaplığın karışık listesindeki bir satır. */
data class ShelfEntry(
    val type: CollectionType,
    val id: String,
    val title: String,
    /** Albümde sanatçının adı. */
    val owner: String?,
    val count: Int,
    val covers: List<Pair<String, Int?>>,
    val usedAt: Long,
)

data class PlaylistRow(val id: Long, val name: String, val count: Int, @ColumnInfo(name = "cover_key") val coverKey: String?, @ColumnInfo(name = "cover_color") val coverColor: Int?)

/** [id] şarkı, [at] listeye eklendiği an. */
data class ListAdded(val id: Long, val at: Long)

data class PlaylistCover(
    @ColumnInfo(name = "playlist_id") val playlistId: Long,
    @ColumnInfo(name = "cover_key") val coverKey: String,
    @ColumnInfo(name = "cover_color") val coverColor: Int?,
)

data class Playlist(val id: Long, val name: String, val count: Int, val covers: List<PlaylistCover>)

/** İnen şarkıların klasörü. */
const val FOLDER = "Music/Muzik"

private const val DAY_MS = 24 * 60 * 60 * 1000L

/** [choices] art arda gelen iki şarkının kimlikleriyle. */
data class ListMix(val on: Boolean = false, val choices: Map<Pair<Long, Long>, MixChoice> = emptyMap())

class CollectionRepo(
    private val dao: CollectionDao,
    private val clock: Clock,
    /** Kümelerin seçilmiş dizilişleri, [orderKey] ile. */
    private val orders: Flow<Map<String, ListOrder>> = flowOf(emptyMap()),
) {
    val albums = dao.albums()
    val artists = dao.artists()
    val folders = dao.folders()
    val likedCount = dao.likedCount()

    /** Son değişen üstte; her birinin ilk dört kapağıyla. */
    val playlists: Flow<List<Playlist>> = combine(dao.playlists(), dao.playlistCovers()) { rows, covers ->
        val byList = covers.groupBy { it.playlistId }
        rows.map { row ->
            val own = row.coverKey?.let { listOf(PlaylistCover(row.id, it, row.coverColor)) }
            Playlist(row.id, row.name, row.count, own ?: byList[row.id].orEmpty().distinctBy(PlaylistCover::coverKey).take(4))
        }
    }

    /** Listeler, albümler ve sanatçılar bir arada; son çalınan üstte. */
    val shelf: Flow<List<ShelfEntry>> = combine(playlists, albums, artists, dao.uses()) { lists, albums, artists, uses ->
        val used = uses.associate { (it.type to it.id) to it.usedAt }
        fun row(type: CollectionType, row: CollectionRow) = ShelfEntry(
            type, row.id, row.title, row.subtitle, row.count, listOfNotNull(row.coverKey?.let { it to row.coverColor }), used[type.dbName to row.id] ?: 0,
        )
        val all = lists.map { list ->
            val id = list.id.toString()
            ShelfEntry(CollectionType.PLAYLIST, id, list.name, null, list.count, list.covers.map { it.coverKey to it.coverColor }, used["playlist" to id] ?: 0)
        } + albums.map { row(CollectionType.ALBUM, it) } + artists.map { row(CollectionType.ARTIST, it) }
        all.sortedByDescending { it.usedAt }
    }.flowOn(Dispatchers.Default)

    fun albumsOf(artistId: Long): Flow<List<CollectionRow>> = dao.albumsOf(artistId)

    /** Kümenin seçilmiş dizilişi; seçilmemişse kendisininki. Dizilişi değişmeyen kümede null. */
    fun order(type: CollectionType, id: String): Flow<ListOrder?> {
        val choices = ListSort.choices(type, id)
        return if (choices.isEmpty()) flowOf(null) else orders.map { all -> all[orderKey(type, id)]?.takeIf { it.sort in choices } ?: ListOrder(choices.first()) }.distinctUntilChanged()
    }

    /** Ekranda görünen ve çalan sıra; aynı olsun diye herkes buradan alır. */
    fun songs(type: CollectionType, id: String): Flow<List<SongListItem>> {
        if (ListSort.choices(type, id).isEmpty()) return own(type, id)
        val added = if (type == CollectionType.PLAYLIST) dao.playlistAdded(id.toLong()).map { rows -> rows.associate { it.id to it.at } } else flowOf(emptyMap())
        return combine(own(type, id), order(type, id), added) { songs, order, times -> order?.apply(songs, times) ?: songs }.flowOn(Dispatchers.Default)
    }

    /** Kümenin kendi sırası; çalma listesinde elle dizilen. */
    fun own(type: CollectionType, id: String): Flow<List<SongListItem>> = when (type) {
        CollectionType.PLAYLIST -> dao.playlistSongs(id.toLong())
        CollectionType.LIKED -> dao.likedSongs()
        CollectionType.ALBUM -> dao.albumSongs(id.toLong())
        CollectionType.ARTIST -> dao.artistSongs(id.toLong())
        CollectionType.FOLDER -> dao.folderSongs(id)
        CollectionType.SMART -> when (SmartList.entries.find { it.name == id }) {
            SmartList.DOWNLOADED -> dao.downloaded(FOLDER)
            SmartList.TOP -> dao.mostPlayed(100)
            SmartList.MONTH -> dao.addedSince(clock.wallMs() - 30 * DAY_MS)
            SmartList.UNHEARD -> dao.unheard()
            SmartList.FORGOTTEN -> dao.likedBefore(clock.wallMs() - 60 * DAY_MS)
            SmartList.LOSSLESS -> dao.lossless()
            null -> flowOf(emptyList())
        }
    }

    /** Akıllı listenin raftaki hali. */
    fun shelfOf(list: SmartList): Flow<SmartShelf> = when (list) {
        SmartList.DOWNLOADED -> dao.downloadedShelf(FOLDER)
        SmartList.TOP -> dao.mostPlayedShelf()
        SmartList.MONTH -> dao.addedSinceShelf(clock.wallMs() - 30 * DAY_MS)
        SmartList.UNHEARD -> dao.unheardShelf()
        SmartList.FORGOTTEN -> dao.likedBeforeShelf(clock.wallMs() - 60 * DAY_MS)
        SmartList.LOSSLESS -> dao.losslessShelf()
    }.map { SmartShelf.of(it, if (list == SmartList.TOP) 100 else Int.MAX_VALUE) }.distinctUntilChanged()

    /** Çalma listesinin en son kaç gün önce değiştiği; ötekilerde null. */
    fun updatedDaysAgo(type: CollectionType, id: String): Flow<Int?> =
        if (type != CollectionType.PLAYLIST) flowOf(null) else dao.playlistUpdated(id.toLong()).map { at -> at?.let { ((clock.wallMs() - it) / DAY_MS).toInt().coerceAtLeast(0) } }

    /** [orders] içindeki anahtar. */
    fun orderKey(type: CollectionType, id: String) = "${type.dbName}|$id"

    /** Beğenilenlerin adı ekranda yazılır; null döner. */
    fun name(type: CollectionType, id: String?): Flow<String?> = when (type) {
        CollectionType.PLAYLIST -> dao.playlistName(id?.toLongOrNull() ?: -1)
        CollectionType.ALBUM -> dao.albumName(id?.toLongOrNull() ?: -1)
        CollectionType.ARTIST -> dao.artistName(id?.toLongOrNull() ?: -1)
        CollectionType.FOLDER -> flowOf(id?.substringAfterLast('/'))
        CollectionType.LIKED, CollectionType.SMART -> flowOf(null)
    }

    suspend fun create(name: String): Long =
        clock.wallMs().let { now -> dao.insert(PlaylistEntity(name = name.trim(), createdAt = now, updatedAt = now)) }

    suspend fun rename(id: Long, name: String) = dao.rename(id, name.trim(), clock.wallMs())

    /** Tasarlanan kapağın anahtarı; yoksa null. */
    fun ownCover(id: Long): Flow<String?> = dao.playlistCover(id)

    suspend fun design(id: Long): String? = dao.playlistDesign(id)

    /** Hepsi null ise kapak yeniden şarkılardan oluşur. */
    suspend fun setCover(id: Long, key: String?, color: Int?, design: String?) = dao.setPlaylistCover(id, key, color, design)

    /** Çalma listesinin mix'i: açık mı ve elle kurulan geçişler. */
    fun mix(id: Long): Flow<ListMix> = combine(dao.mixes(id), dao.mixChoices(id)) { on, rows ->
        ListMix(on, rows.mapNotNull { row -> row.choice()?.let { (row.fromSong to row.toSong) to it } }.toMap())
    }.distinctUntilChanged()

    fun mixSongs(id: Long): Flow<Map<Long, MixSong>> = dao.mixSongs(id).map { rows -> rows.associateBy { it.id } }.distinctUntilChanged()

    suspend fun setMix(id: Long, on: Boolean) = dao.setMix(id, on)

    /** [choice] null ise geçişi yine uygulama seçer. */
    suspend fun setMixChoice(id: Long, from: Long, to: Long, choice: MixChoice?) =
        if (choice == null) dao.dropMixChoice(id, from, to) else dao.saveMixChoice(MixChoiceEntity.of(id, from, to, choice))

    /** Yalnız liste silinir; şarkılar ve dosyaları kalır. */
    suspend fun delete(id: Long) = dao.delete(id)

    suspend fun add(playlistId: Long, songIds: List<Long>): Int = dao.add(playlistId, songIds, clock.wallMs())

    suspend fun remove(playlistId: Long, songIds: List<Long>) = dao.remove(playlistId, songIds, clock.wallMs())

    suspend fun reorder(playlistId: Long, songIds: List<Long>) = dao.reorder(playlistId, songIds)
}
