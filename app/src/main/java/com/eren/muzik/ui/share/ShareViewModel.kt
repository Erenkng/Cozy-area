package com.eren.muzik.ui.share

import java.io.IOException
import java.io.File
import com.eren.muzik.youtube.YouTubeVideo
import com.eren.muzik.stream.toVideo
import com.eren.muzik.transfer.TransferMatcher
import com.eren.muzik.share.ShareSong
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.eren.muzik.MuzikApp
import com.eren.muzik.data.CollectionType
import com.eren.muzik.data.Playlist
import com.eren.muzik.data.SongListItem
import com.eren.muzik.share.ShareChoice
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Seçim sayfasındaki satır; [playlist] boşsa beğenilenler. */
data class ShareRow(val name: String, val songs: List<SongListItem>, val playlist: Playlist?)

/** Ortak sıraya eklenebilecek şarkı: telefonda ([songId]) ya da katalogda ([video]). */
class Pick(val title: String, val artist: String?, val durationMs: Long, val coverKey: String?, val coverColor: Int?, val thumbnail: String?, val songId: Long?, val video: YouTubeVideo?, val onlineKey: String?) {
    val id = songId?.toString() ?: onlineKey.orEmpty()
}

class ShareViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as MuzikApp).container
    val meeting = container.shareMeeting
    val radar = container.shareRadar
    val together = container.together

    /** Kısayoldan ya da hızlı ayarlardan istenen. */
    val quickAsk = container.quickAsk
    val allowed: StateFlow<Boolean> = container.settings.nearShare.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    fun setAllowed(value: Boolean) {
        viewModelScope.launch { container.settings.setNearShare(value) }
    }

    /** Önce telefondakiler gelir, internet varsa katalogdakiler arkalarına eklenir. Yazı yoksa en çok dinlenenler. */
    suspend fun picks(text: String, onResult: (List<Pick>) -> Unit) {
        val query = text.trim()
        val mine = container.libraryRepo.songs(query).first().filter { !it.missing }.let { all -> if (query.isEmpty()) all.sortedByDescending { it.playCount } else all }
            .take(40).map { Pick(it.title, it.artist, it.durationMs, it.coverKey, it.coverColor, null, it.id, null, it.onlineKey) }
        val searches = query.length >= 2 && container.online.first()
        if (mine.isNotEmpty() || !searches) onResult(mine)
        if (!searches) return
        val here = mine.mapTo(HashSet()) { TransferMatcher.key(it.title, it.artist.orEmpty()) }
        val found = try {
            container.catalogRepo.search(query).tracks.map { it.toVideo() }.filter { TransferMatcher.key(it.title, it.channel.orEmpty()) !in here }.distinctBy { it.id }.take(20)
        } catch (_: IOException) {
            emptyList()
        }
        onResult(mine + found.map { Pick(it.title, it.channel, it.durationMs ?: 0, null, null, it.thumbnail, null, it, it.id) })
    }

    /** Müziği seçen telefonda doğrudan sıraya girer; konukta öndere sorulur. */
    fun add(pick: Pick) {
        if (together.state.value?.leads != true) return together.ask(ShareSong(pick.title, pick.artist, pick.video?.album, pick.durationMs, 0, "", pick.onlineKey))
        viewModelScope.launch {
            val id = pick.songId ?: pick.video?.let { container.onlineSongs.save(listOf(it)).single().also { id -> launch { container.onlineSongs.smallCovers(listOf(it), listOf(id)) } } } ?: return@launch
            container.playerConnection.addToQueue(id)
        }
    }

    suspend fun thumbnail(url: String): File? = container.thumbnails.file(url)

    fun showCode(unknown: String) = meeting.showCode(unknown)
    fun enterCode(code: String, unknown: String) = meeting.enterCode(code, unknown)

    /** Boş listeler gösterilmez. */
    suspend fun rows(liked: String): List<ShareRow> {
        val repo = container.collectionRepo
        val hearts = ShareRow(liked, repo.songs(CollectionType.LIKED, "").first(), null)
        val lists = repo.playlists.first().map { ShareRow(it.name, repo.songs(CollectionType.PLAYLIST, it.id.toString()).first(), it) }
        return (listOf(hearts) + lists).filter { it.songs.isNotEmpty() }
    }

    fun send(rows: List<ShareRow>, single: Pair<String, Long>?) =
        meeting.send(rows.map { row -> ShareChoice(row.name, row.songs.map { it.id }) } + listOfNotNull(single?.let { ShareChoice(it.first, listOf(it.second)) }))
}
