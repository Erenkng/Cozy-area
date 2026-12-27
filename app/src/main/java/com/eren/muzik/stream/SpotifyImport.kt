package com.eren.muzik.stream

import com.eren.muzik.data.CollectionRepo
import com.eren.muzik.transfer.SpotifyAccount
import com.eren.muzik.transfer.SpotifyException
import com.eren.muzik.transfer.SpotifyList
import com.eren.muzik.transfer.SpotifyProblem
import com.eren.muzik.transfer.TransferTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.IOException

/** Biten liste: kaç şarkısı bulundu. */
data class SpotifyDone(val name: String, val found: Int, val total: Int)

/** Süren aktarma. [at] kaçıncı liste (1'den), [reading] şarkıların adı daha okunuyor. */
data class SpotifyProgress(
    val name: String, val at: Int, val lists: Int, val done: Int = 0, val total: Int = 0, val reading: Boolean = true,
    val finished: List<SpotifyDone> = emptyList(), /** Spotify'ın vermedikleri. */ val refused: List<String> = emptyList(),
    val over: Boolean = false, /** Aktarmayı yarıda kesen sorun; biten listeler kalır. */ val problem: SpotifyProblem? = null,
)

/** Seçilen Spotify listelerini sırayla getirir; sayfa kapansa da sürer. Aynı adlı liste varsa eksikleri tamamlanır. */
class SpotifyImport(private val account: SpotifyAccount, private val work: () -> TransferWork, private val collections: CollectionRepo, private val scope: CoroutineScope) {
    private val _progress = MutableStateFlow<SpotifyProgress?>(null)
    val progress: StateFlow<SpotifyProgress?> = _progress
    private var job: Job? = null

    fun start(chosen: List<SpotifyList>) {
        if (chosen.isEmpty() || job?.isActive == true) return
        job = scope.launch { run(chosen) }
    }

    fun stop() {
        job?.cancel()
        _progress.value = null
    }

    /** Sonuç görüldü. */
    fun clear() { if (job?.isActive != true) _progress.value = null }

    internal suspend fun run(chosen: List<SpotifyList>) {
        var now = SpotifyProgress(chosen.first().name, 1, chosen.size)
        fun show(next: SpotifyProgress) { now = next; _progress.value = next }
        chosen.forEachIndexed { i, list ->
            show(now.copy(name = list.name, at = i + 1, done = 0, total = list.count.coerceAtLeast(0), reading = true))
            try {
                val tracks: List<TransferTrack> = account.songs(list) { done, total -> show(now.copy(done = done, total = total)) }
                if (tracks.isEmpty()) return@forEachIndexed show(now.copy(finished = now.finished + SpotifyDone(list.name, 0, 0)))
                val rows = work().match(tracks) { done, total -> show(now.copy(done = done, total = total, reading = false)) }
                val same = collections.playlists.first().find { it.name == list.name }?.id
                if (rows.any { it.found }) work().save(list.name, rows, same)
                show(now.copy(finished = now.finished + SpotifyDone(list.name, rows.count { it.found }, rows.size)))
            } catch (e: SpotifyException) {
                // Bir listeye izin yoksa ötekiler sürer; bağlantı koptuysa durulur.
                if (e.problem != SpotifyProblem.FORBIDDEN) return show(now.copy(over = true, problem = e.problem))
                show(now.copy(refused = now.refused + list.name))
            } catch (_: IOException) {
                return show(now.copy(over = true, problem = SpotifyProblem.OFFLINE))
            }
        }
        show(now.copy(over = true))
    }
}
