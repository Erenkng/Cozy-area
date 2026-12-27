package com.eren.muzik.ui.care

import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted
import com.eren.muzik.data.CollectionRow
import com.eren.muzik.data.AlbumMark
import android.app.Application
import android.content.IntentSender
import android.net.Uri
import android.provider.MediaStore
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.eren.muzik.MuzikApp
import com.eren.muzik.backup.Backup
import com.eren.muzik.backup.RestoreResult
import com.eren.muzik.data.TwinGroup
import com.eren.muzik.net.JsonException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

sealed interface BackupState {
    data object Idle : BackupState
    data object Working : BackupState
    data object Saved : BackupState
    data class Restored(val result: RestoreResult) : BackupState

    /** Seçilen dosya yedek değil. */
    data object NotBackup : BackupState
    data object Failed : BackupState
}

class Tidied(val albums: Int, val songs: List<AlbumMark>)

/** Yedek, kopya şarkılar, silme ve elle düzenleme. */
class CareViewModel(private val app: Application) : AndroidViewModel(app) {
    private val container = (app as MuzikApp).container
    private val _backup = MutableStateFlow<BackupState>(BackupState.Idle)
    val backup: StateFlow<BackupState> = _backup

    /** null: aranıyor. */
    private val _twins = MutableStateFlow<List<TwinGroup>?>(null)
    val twins: StateFlow<List<TwinGroup>?> = _twins

    fun save(to: Uri) = work {
        val text = container.backupRepo.make().toJson()
        withContext(Dispatchers.IO) { app.contentResolver.openOutputStream(to, "wt")?.use { it.write(text.encodeToByteArray()) } ?: throw IOException("Açılamadı") }
        BackupState.Saved
    }

    fun restore(from: Uri) = work {
        val text = withContext(Dispatchers.IO) { app.contentResolver.openInputStream(from)?.use { it.readNBytes(MOST_BYTES).decodeToString() } ?: throw IOException("Açılamadı") }
        BackupState.Restored(container.backupRepo.restore(withContext(Dispatchers.Default) { Backup.parse(text) }))
    }

    private fun work(run: suspend () -> BackupState) {
        if (_backup.value == BackupState.Working) return
        _backup.value = BackupState.Working
        viewModelScope.launch {
            _backup.value = try {
                run()
            } catch (_: JsonException) {
                BackupState.NotBackup
            } catch (_: IOException) {
                BackupState.Failed
            } catch (_: SecurityException) {
                BackupState.Failed
            }
        }
    }

    val albums: StateFlow<List<CollectionRow>?> = container.collectionRepo.albums.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Son toplu albüm düzenlemesi; sayfadan çıkınca unutulur. */
    private val _tidied = MutableStateFlow<Tidied?>(null)
    val tidied: StateFlow<Tidied?> = _tidied

    private fun tidy(albums: List<String>, change: suspend (List<AlbumMark>) -> Unit) {
        viewModelScope.launch {
            val songs = container.libraryRepo.albumSongs(albums.map(String::toLong))
            change(songs)
            _tidied.value = Tidied(albums.size, songs)
        }
    }

    fun mergeAlbums(albums: List<String>, name: String) = tidy(albums) { container.libraryRepo.mergeAlbums(it, name) }

    fun clearAlbums(albums: List<String>) = tidy(albums) { songs -> container.libraryRepo.dropAlbums(songs.map { it.id }) }

    /** Şarkılar tek çalma listesinde toplanır, albümler kalkar. */
    fun albumsToList(albums: List<String>, name: String) = tidy(albums) { songs ->
        container.collectionRepo.run { add(create(name), songs.map { it.id }) }
        container.libraryRepo.dropAlbums(songs.map { it.id })
    }

    /** Albümler eski haline döner; açılmış çalma listesi kalır. */
    fun undoTidy() {
        val last = _tidied.value ?: return
        _tidied.value = null
        viewModelScope.launch { container.libraryRepo.undoAlbums(last.songs) }
    }

    fun forgetTidy() { _tidied.value = null }

    fun findTwins() {
        viewModelScope.launch { _twins.value = container.careRepo.twins() }
    }

    /** Android sorarken ekran yenilense de ne silindiği unutulmaz. */
    private var askedTwins = emptyList<TwinGroup>()
    private var askedSong: Long? = null

    /** Dosyaları Android siler ve kendisi sorar. */
    private fun deleteRequest(uris: List<String>): IntentSender = MediaStore.createDeleteRequest(app.contentResolver, uris.map(String::toUri)).intentSender

    fun askTwins(groups: List<TwinGroup>): IntentSender {
        askedTwins = groups
        return deleteRequest(groups.flatMap { it.extras }.map { it.mediaUri })
    }

    fun askSong(songId: Long, uri: String): IntentSender {
        askedSong = songId
        return deleteRequest(listOf(uri))
    }

    /** Onaylandı; fazlalıkların dosyası artık yok. */
    fun twinsDeleted() {
        val groups = askedTwins
        askedTwins = emptyList()
        viewModelScope.launch {
            groups.flatMap { group -> group.extras.map { it.id to group.keep.id } }.also { pairs ->
                leaveQueue(pairs.map { it.first })
                container.careRepo.merged(pairs)
            }
            _twins.value = container.careRepo.twins()
        }
    }

    fun songDeleted() {
        val songId = askedSong ?: return
        askedSong = null
        viewModelScope.launch {
            leaveQueue(listOf(songId))
            container.careRepo.forget(listOf(songId))
        }
    }

    /** Silinen dosya sırada kalıp hata vermesin. */
    private fun leaveQueue(songs: List<Long>) =
        container.playbackQueue.state.value.items.filter { it.songId in songs }.forEach { container.playerConnection.removeFromQueue(it.id) }

    fun edit(songId: Long, title: String, artist: String, album: String) {
        viewModelScope.launch { container.libraryRepo.edit(songId, title.trim(), artist.trim().ifEmpty { null }, album.trim().ifEmpty { null }) }
    }

    private companion object {
        const val MOST_BYTES = 60_000_000
    }
}
