package com.eren.muzik.ui.collection

import com.eren.muzik.data.SmartList
import com.eren.muzik.R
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

val SmartList.title: Int
    get() = when (this) {
        SmartList.TOP -> R.string.smart_top
        SmartList.MONTH -> R.string.smart_month
        SmartList.UNHEARD -> R.string.smart_unheard
        SmartList.FORGOTTEN -> R.string.smart_forgotten
        SmartList.LOSSLESS -> R.string.smart_lossless
    }

class CollectionViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = (app as MuzikApp).container.collectionRepo
    private val covers = (app as MuzikApp).container.coverStore

    val playlists = repo.playlists.shared()
    val albums = repo.albums.shared()
    val artists = repo.artists.shared()
    val folders = repo.folders.shared()
    val likedCount = repo.likedCount.shared()
    val shelf = repo.shelf.shared()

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

    /** Galeriden seçilen resmi saklar; açılamazsa null. */
    suspend fun keepPhoto(uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            getApplication<Application>().contentResolver.openInputStream(uri)?.use { it.readBytes() }?.let { covers.makeFrom(it, square = true)?.key }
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
        val before = repo.songs(CollectionType.PLAYLIST, playlistId.toString()).first().map { it.id }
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
