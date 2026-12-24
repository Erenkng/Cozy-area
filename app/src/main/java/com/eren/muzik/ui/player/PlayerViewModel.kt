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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.IOException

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

    private val lyricsStatus = MutableStateFlow(LyricsView())

    /** Çalan şarkının sözü; kayıtlı değilse ekran açıkken bir kez aranır. */
    val lyrics: StateFlow<LyricsView> = now.map { it.song?.id }.distinctUntilChanged().flatMapLatest { id ->
        if (id == null) flowOf(LyricsView())
        else combine(container.lyricsRepo.lyrics(id), lyricsStatus) { saved, status -> if (status.songId == id) status.copy(saved = saved) else LyricsView(id, saved) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LyricsView())

    /** Çalan ve sıradaki şarkının sözünü hazırlar; ekran görünürken çağrılır. */
    suspend fun prepareLyrics() = queueState.map { state -> state.items.drop(state.currentIndex.coerceAtLeast(0)).take(2).map { it.songId } }
        .distinctUntilChanged()
        .combine(container.online) { songs, online -> songs to online }
        .collectLatest { (songs, online) ->
            songs.forEachIndexed { i, id -> search(id, online, force = false, shown = i == 0) }
        }

    fun searchLyrics() {
        val id = now.value.song?.id ?: return
        viewModelScope.launch { search(id, online = true, force = true, shown = true) }
    }

    /** [onNone] başka sürüm yoksa ya da bağlantı kurulamazsa. */
    fun nextLyrics(onNone: () -> Unit) {
        val id = now.value.song?.id ?: return
        viewModelScope.launch {
            val changed = try {
                container.lyricsRepo.nextVersion(id)
            } catch (_: IOException) {
                false
            }
            if (!changed) onNone()
        }
    }

    fun shiftLyrics(deltaMs: Long) {
        val view = lyrics.value
        val id = view.songId ?: return
        val offset = ((view.saved?.offsetMs ?: 0) + deltaMs).coerceIn(-30_000, 30_000)
        viewModelScope.launch { container.lyricsRepo.setOffset(id, offset) }
    }

    fun hideLyrics() {
        val id = now.value.song?.id ?: return
        viewModelScope.launch { container.lyricsRepo.hide(id) }
    }

    private suspend fun search(id: Long, online: Boolean, force: Boolean, shown: Boolean) {
        if (!online) {
            if (shown) lyricsStatus.value = LyricsView(id, offline = true)
            return
        }
        // Süresi bilinmeyen şarkıda zamanlı söz seçilemez; çalmaya başlayınca öğrenilir.
        if (shown) {
            lyricsStatus.value = LyricsView(id, searching = true)
            container.libraryRepo.song(id).first { it == null || it.durationMs > 0 }
        }
        val failed = try {
            container.lyricsRepo.fetch(id, force)
            false
        } catch (_: IOException) {
            true
        }
        if (shown) lyricsStatus.value = LyricsView(id, offline = failed)
    }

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
