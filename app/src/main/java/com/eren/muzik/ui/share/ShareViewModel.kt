package com.eren.muzik.ui.share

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
