package com.eren.muzik.ui.collection

import com.eren.muzik.data.ListSort
import com.eren.muzik.mix.MixSorter
import com.eren.muzik.mix.MixSong
import com.eren.muzik.data.ListMix
import com.eren.muzik.ui.cover.Artwork
import com.eren.muzik.ui.cover.DARK_INK
import com.eren.muzik.ui.cover.FULL
import com.eren.muzik.ui.cover.ImageShape
import com.eren.muzik.ui.cover.Layer
import com.eren.muzik.ui.cover.LayerKind
import com.eren.muzik.library.Cover
import kotlinx.coroutines.flow.combine
import com.eren.muzik.data.ShelfSort
import com.eren.muzik.data.ShelfEntry
import com.eren.muzik.data.ListOrder
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.Dispatchers
import java.io.IOException
import android.net.Uri
import kotlinx.coroutines.flow.first
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.eren.muzik.MuzikApp
import com.eren.muzik.data.CollectionType
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import com.eren.muzik.data.SmartShelf
import com.eren.muzik.data.SmartList
import com.eren.muzik.data.SongListItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Açık olan küme; ekran döndürülünce kaybolmasın diye metne çevrilebilir. */
data class CollectionRef(val type: CollectionType, val id: String = "") {
    fun save() = "${type.dbName}|$id"

    companion object {
        fun restore(text: String) = CollectionRef(checkNotNull(CollectionType.of(text.substringBefore('|'))), text.substringAfter('|'))
    }
}

class CollectionViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = (app as MuzikApp).container.collectionRepo
    private val covers = (app as MuzikApp).container.coverStore
    private val settings = (app as MuzikApp).container.settings
    private val scan by lazy { (app as MuzikApp).container.soundScan }

    val playlists = repo.playlists.shared()

    /** Çalan listenin sıradaki geçişi ne durumda. */
    val mixStatus = (app as MuzikApp).container.mixStatus
    val albums = repo.albums.shared()
    val artists = repo.artists.shared()
    val folders = repo.folders.shared()
    val likedCount = repo.likedCount.shared()
    val shelf = repo.shelf.shared()

    /** Akıllı listelerin sayısı ve kapakları; şarkılar değiştikçe kendileri de değişir. */
    val smart: StateFlow<Map<SmartList, SmartShelf>?> = combine(SmartList.entries.map { list -> repo.songs(CollectionType.SMART, list.name).map { list to SmartShelf.of(it) }.distinctUntilChanged() }) { it.toMap() }.flowOn(Dispatchers.Default).shared()

    val pullSearch: StateFlow<Boolean> = settings.pullSearch.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)
    val shelfSort: StateFlow<ShelfSort> = settings.shelfSort.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ShelfSort.RECENT)

    /** Kitaplıkta görünen sırasıyla çalma listeleri. */
    val lists: StateFlow<List<ShelfEntry>?> = combine(repo.shelf, settings.shelfSort, settings.shelfOwn) { all, sort, own -> sort.apply(all.filter { it.type == CollectionType.PLAYLIST }, own) }.shared()

    /** Özel sıraya geçince ilk diziliş ekrandakidir. */
    fun setShelfSort(sort: ShelfSort) = launch {
        if (sort == ShelfSort.OWN && settings.shelfOwn.first().none { it.isNotEmpty() }) settings.setShelfOwn(lists.value.orEmpty().map { it.id })
        settings.setShelfSort(sort)
    }

    fun setShelfOwn(ids: List<String>) = launch { settings.setShelfOwn(ids) }

    fun order(ref: CollectionRef): Flow<ListOrder?> = repo.order(ref.type, ref.id)
    fun setOrder(ref: CollectionRef, order: ListOrder) = launch { settings.setListOrder(repo.orderKey(ref.type, ref.id), order) }

    fun mix(playlistId: Long): Flow<ListMix> = repo.mix(playlistId)
    fun mixSongs(playlistId: Long): Flow<Map<Long, MixSong>> = repo.mixSongs(playlistId)
    fun setMix(playlistId: Long, on: Boolean) = launch { repo.setMix(playlistId, on) }

    /** Sayfa açıkken listenin ölçülmemiş şarkıları ölçülür ki hızları görünsün. */
    suspend fun measure(songs: List<Long>) = songs.chunked(500).forEach { scan.measure(it) }

    /** Komşular birbirine iyi karışsın diye dizer; [onDone] önceki sırayı alır. */
    fun sortForMix(playlistId: Long, songs: List<Long>, known: Map<Long, MixSong>, onDone: (before: List<Long>) -> Unit) = launch {
        val order = withContext(Dispatchers.Default) { MixSorter.arrange(songs.map { known[it] ?: MixSong(it, null, null) }) }
        apply(playlistId, order)
        onDone(songs)
    }

    fun setMixOrder(playlistId: Long, songs: List<Long>) = launch { apply(playlistId, songs) }

    private suspend fun apply(playlistId: Long, songs: List<Long>) {
        repo.reorder(playlistId, songs)
        settings.setListOrder(repo.orderKey(CollectionType.PLAYLIST, playlistId.toString()), ListOrder(ListSort.OWN))
    }

    /** Çalma listesinin elle dizilen sırası; düzenlerken görünen budur. */
    fun own(ref: CollectionRef): Flow<List<SongListItem>> = repo.own(ref.type, ref.id)

    /** Kapak olarak listedeki bir şarkınınki. */
    fun useSongCover(playlistId: Long, song: SongListItem) = launch { repo.setCover(playlistId, song.coverKey, song.coverColor, null) }

    /** Kapak olarak galeriden bir resim; düzenleyici de aynı resimle açılır. */
    fun usePhoto(playlistId: Long, uri: Uri, onDone: () -> Unit) = launch {
        val cover = keep(uri, square = true)
        val picture = Layer(0, LayerKind.IMAGE, ImageShape.PLAIN.name, cover?.key.orEmpty(), size = FULL)
        if (cover != null) repo.setCover(playlistId, cover.key, cover.color, Artwork.plain(cover.color ?: DARK_INK, "").add(picture).save())
        onDone()
    }

    fun songs(ref: CollectionRef): Flow<List<SongListItem>> = repo.songs(ref.type, ref.id)

    fun updatedDaysAgo(ref: CollectionRef): Flow<Int?> = repo.updatedDaysAgo(ref.type, ref.id)

    fun name(ref: CollectionRef): Flow<String?> = repo.name(ref.type, ref.id)

    /** Yeni listeyi açar ve [songIds]'yi içine koyar. */
    fun create(name: String, songIds: List<Long> = emptyList(), onDone: (Long) -> Unit = {}) = launch {
        val id = repo.create(name)
        if (songIds.isNotEmpty()) repo.add(id, songIds)
        onDone(id)
    }

    /** [onDone] eklenen şarkı sayısını alır; zaten listede olanlar sayılmaz. */
    fun add(playlistId: Long, songIds: List<Long>, onDone: (Int) -> Unit) = launch { onDone(repo.add(playlistId, songIds)) }

    fun ownCover(ref: CollectionRef): Flow<String?> = if (ref.type == CollectionType.PLAYLIST) repo.ownCover(ref.id.toLong()) else flowOf(null)

    suspend fun design(playlistId: Long): String? = repo.design(playlistId)

    /** Galeriden seçilen resmi oranını bozmadan saklar; açılamazsa null. */
    suspend fun keepPhoto(uri: Uri): String? = keep(uri, square = false)?.key

    private suspend fun keep(uri: Uri, square: Boolean): Cover? = withContext(Dispatchers.IO) {
        try {
            getApplication<Application>().contentResolver.openInputStream(uri)?.use { it.readBytes() }?.let { covers.makeFrom(it, square) }
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        }
    }

    /** [png] null ise tasarım kaldırılır. */
    fun saveCover(playlistId: Long, png: ByteArray?, design: String?, onDone: () -> Unit) = launch {
        val cover = png?.let { withContext(Dispatchers.IO) { covers.makeFrom(it) } }
        repo.setCover(playlistId, cover?.key, cover?.color, design.takeIf { cover != null })
        onDone()
    }

    fun rename(playlistId: Long, name: String) = launch { repo.rename(playlistId, name) }

    fun delete(playlistId: Long) = launch { repo.delete(playlistId) }

    fun remove(playlistId: Long, songIds: List<Long>) = launch { repo.remove(playlistId, songIds) }

    /** [onDone] çıkarmadan önceki sırayı alır. */
    fun removeWithUndo(playlistId: Long, songId: Long, onDone: (before: List<Long>) -> Unit) = launch {
        val before = repo.own(CollectionType.PLAYLIST, playlistId.toString()).first().map { it.id }
        repo.remove(playlistId, listOf(songId))
        onDone(before)
    }

    /** Çıkarmayı geri alır: şarkılar eski yerlerine döner. */
    fun restore(playlistId: Long, songIds: List<Long>) = launch {
        repo.add(playlistId, songIds)
        repo.reorder(playlistId, songIds)
    }

    fun reorder(playlistId: Long, songIds: List<Long>) = launch { repo.reorder(playlistId, songIds) }

    private fun launch(action: suspend () -> Unit) {
        viewModelScope.launch { action() }
    }

    private fun <T> Flow<T>.shared(): StateFlow<T?> = stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}
