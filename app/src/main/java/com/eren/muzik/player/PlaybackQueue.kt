package com.eren.muzik.player

import android.util.Log
import com.eren.muzik.data.QueueRepo
import com.eren.muzik.data.SavedQueue
import com.eren.muzik.data.db.QueueItemEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Sıranın bellekteki tek kopyası ve diske yazılması. Hem servis hem ekran bunu kullanır.
 * Yazmalar tek kuyruktan, verildiği sırayla geçer. Ana iş parçacığından çağrılır.
 */
class PlaybackQueue(private val repo: QueueRepo, scope: CoroutineScope) {
    private val _state = MutableStateFlow(QueueState())
    val state: StateFlow<QueueState> = _state

    private val _problems = MutableSharedFlow<PlaybackProblem>(extraBufferCapacity = 8)
    val problems: SharedFlow<PlaybackProblem> = _problems

    fun report(problem: PlaybackProblem) {
        _problems.tryEmit(problem)
    }

    /** Son bilinen konum; oynatıcı hazır değilken gösterilir. */
    var positionMs = 0L
        private set

    private val writes = Channel<suspend () -> Unit>(Channel.UNLIMITED)
    private val restoring = Mutex()
    private var restored = false

    init {
        scope.launch {
            for (write in writes) {
                try {
                    write()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Bir kayıt başarısız olursa çalma sürsün, sonraki kayıtlar da yazılsın.
                    Log.w("Sira", "Kaydedilemedi", e)
                }
            }
        }
    }

    /** İlk çağrıda diskten okur. */
    suspend fun restore(): QueueState = restoring.withLock {
        if (!restored) {
            val saved = repo.load()
            // Okurken kullanıcı bir şarkıya dokunduysa yeni sıra geçerlidir.
            if (saved != null && _state.value.items.isEmpty()) {
                _state.value = saved.toState()
                positionMs = saved.positionMs
            }
            restored = true
        }
        _state.value
    }

    fun update(state: QueueState, positionMs: Long) {
        _state.value = state
        this.positionMs = positionMs
        val saved = state.toSaved(positionMs)
        writes.trySend { repo.save(saved) }
    }

    /** Oynatıcı başka şarkıya geçti. Eski sıradan geç gelen bildirim yok sayılır. */
    fun onCurrentChanged(itemId: Long) {
        val state = _state.value
        if (state.current?.id == itemId || state.items.none { it.id == itemId }) return
        val index = state.items.indexOfFirst { it.id == itemId }
        _state.value = state.copy(currentIndex = index)
        savePosition(0)
    }

    fun savePosition(positionMs: Long) {
        val itemId = _state.value.current?.id ?: return
        this.positionMs = positionMs
        writes.trySend { repo.savePosition(itemId, positionMs) }
    }

    fun record(play: PlayResult, device: String? = null) {
        writes.trySend { repo.recordPlay(play.songId, play.startedAt, play.listenedMs, play.reason.dbName, play.counts, play.signals, device) }
    }

    private fun SavedQueue.toState(): QueueState {
        val items = items.map { row ->
            QueueItem(row.id, row.songId, row.position, Origin.entries.first { it.dbName == row.origin }, row.sourceIndex)
        }
        return QueueState(
            items = items,
            currentIndex = items.indexOfFirst { it.id == currentItemId }.let { if (it < 0 && items.isNotEmpty()) 0 else it },
            shuffle = shuffle,
            repeat = RepeatMode.entries.getOrElse(repeatMode) { RepeatMode.OFF },
            context = contextType?.let { PlayContext(it, contextId) },
        )
    }

    private fun QueueState.toSaved(positionMs: Long) = SavedQueue(
        items = items.map { QueueItemEntity(it.id, it.songId, it.position, it.origin.dbName, it.sourceIndex) },
        currentItemId = current?.id,
        positionMs = positionMs,
        shuffle = shuffle,
        repeatMode = repeat.ordinal,
        contextType = context?.type,
        contextId = context?.id,
    )
}
