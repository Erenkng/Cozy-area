package com.eren.muzik.ui.player

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.eren.muzik.MuzikApp
import com.eren.muzik.data.CollectionType
import com.eren.muzik.data.PlayableSong
import com.eren.muzik.player.NowPlaying
import com.eren.muzik.player.PlayContext
import com.eren.muzik.player.QueueState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class QueueView(val current: QueueEntry? = null, val upcoming: List<QueueEntry> = emptyList())

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class PlayerViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as MuzikApp).container
    val connection = container.playerConnection

    val now: StateFlow<NowPlaying> =
        connection.nowPlaying.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NowPlaying())

    val sleepTimer = container.sleepTimer

    val playContext: StateFlow<PlayContext?> = connection.queueState.map { it.context }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Çalma listesi, albüm, sanatçı ya da klasörün adı; ötekilerin adı ekranda yazılı, null. */
    val contextTitle: StateFlow<String?> = playContext.flatMapLatest { from ->
        CollectionType.of(from?.type)?.let { container.collectionRepo.name(it, from?.id) } ?: flowOf(null)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Yalnız sıra ekranı açıkken hesaplanır. */
    val queue: StateFlow<QueueView> = connection.queueState.mapLatest(::view)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), QueueView())

    val queueState: StateFlow<QueueState> = connection.queueState

    fun song(id: Long): Flow<PlayableSong?> = container.libraryRepo.song(id)

    /** Yerler sıradakiler içinde; çalan şarkı sayılmaz. */
    fun moveUpcoming(from: Int, to: Int) {
        val first = queueState.value.currentIndex + 1
        connection.moveInQueue(first + from, first + to)
    }

    fun toggleLiked() {
        val id = now.value.song?.id ?: return
        viewModelScope.launch { container.libraryRepo.toggleLiked(id) }
    }

    fun toggleNeverPlay() {
        val id = now.value.song?.id ?: return
        viewModelScope.launch { container.libraryRepo.toggleNeverPlay(id) }
    }

    private suspend fun view(state: QueueState): QueueView {
        val shown = state.items.drop(state.currentIndex.coerceAtLeast(0))
        val songs: Map<Long, PlayableSong> = container.libraryRepo.playable(shown.map { it.songId }).associateBy { it.id }
        val entries = shown.mapNotNull { item -> songs[item.songId]?.let { QueueEntry(item, it) } }
        return QueueView(entries.firstOrNull(), entries.drop(1))
    }
}
