package com.eren.muzik.ui.transfer

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.eren.muzik.MuzikApp
import com.eren.muzik.data.SongListItem
import com.eren.muzik.stream.toVideo
import com.eren.muzik.transfer.TransferException
import com.eren.muzik.transfer.TransferList
import com.eren.muzik.transfer.TransferMatcher
import com.eren.muzik.transfer.TransferProblem
import com.eren.muzik.transfer.TransferTrack
import com.eren.muzik.youtube.YouTubeVideo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** Aktarılacak şarkı: telefondaki ([owned]) ya da katalogdaki ([online]) karşılığı; ikisi de yoksa bulunamadı. */
data class TransferRow(val wanted: TransferTrack, val owned: SongListItem? = null, val online: YouTubeVideo? = null) {
    val found get() = owned != null || online != null
}

sealed interface TransferState {
    data object Idle : TransferState
    /** [total] sıfırsa ne kadar süreceği belli değil. */
    data class Reading(val done: Int = 0, val total: Int = 0) : TransferState
    data class Matching(val done: Int, val total: Int) : TransferState
    data class Failed(val problem: TransferProblem) : TransferState
    data class Ready(val name: String, val rows: List<TransferRow>, val partial: Boolean, val saving: Boolean = false) : TransferState
}

/** Sayfa kapansa da ekran yeniden kurulsa da süren aktarma. */
class TransferViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as MuzikApp).container
    private val _state = MutableStateFlow<TransferState>(TransferState.Idle)
    val state: StateFlow<TransferState> = _state
    private var job: Job? = null

    fun read(text: String) = start { container.playlistReader.read(text, ::reading) }

    /** Seçilen CSV ya da metin dosyası; adı listenin adı olur. */
    fun readFile(uri: Uri, name: String) = start {
        val text = withContext(Dispatchers.IO) {
            try {
                getApplication<Application>().contentResolver.openInputStream(uri)?.use { it.readNBytes(MOST_BYTES).decodeToString() }
            } catch (_: SecurityException) {
                null
            }
        }
        val list = container.playlistReader.read(text ?: throw TransferException(TransferProblem.EMPTY), ::reading)
        list.copy(name = list.name.ifEmpty { name.substringBeforeLast('.').replace('_', ' ') })
    }

    private fun reading(done: Int, total: Int) {
        _state.value = TransferState.Reading(done, total)
    }

    fun reset() {
        job?.cancel()
        _state.value = TransferState.Idle
    }

    private fun start(load: suspend () -> TransferList) {
        job?.cancel()
        job = viewModelScope.launch {
            _state.value = TransferState.Reading()
            _state.value = try {
                val list = load()
                TransferState.Ready(list.name, match(list.tracks), list.partial)
            } catch (e: TransferException) {
                TransferState.Failed(e.problem)
            } catch (_: IOException) {
                TransferState.Failed(TransferProblem.OFFLINE)
            }
        }
    }

    private suspend fun match(tracks: List<TransferTrack>): List<TransferRow> {
        val mine = container.libraryRepo.songs("").first().filter { !it.online && !it.missing }.associateBy { TransferMatcher.key(it.title, it.artist.orEmpty()) }
        val rows = ArrayList<TransferRow>(tracks.size)
        _state.value = TransferState.Matching(0, tracks.size)
        tracks.chunked(TOGETHER).forEach { some ->
            var asked = false
            rows += coroutineScope {
                some.map { wanted ->
                    val owned = mine[TransferMatcher.key(wanted.title, wanted.artist)]
                    if (owned == null && wanted.track == null) asked = true
                    async {
                        when {
                            owned != null -> TransferRow(wanted, owned = owned)
                            wanted.track != null -> TransferRow(wanted, online = wanted.track.toVideo())
                            else -> TransferRow(wanted, online = find(wanted))
                        }
                    }
                }.awaitAll()
            }
            _state.value = TransferState.Matching(rows.size, tracks.size)
            // Kataloğun sınırı 5 saniyede 50 istek.
            if (asked) delay(700)
        }
        return rows
    }

    /** Bulunamazsa null; bağlantı koparsa IOException, yoksa bütün liste "bulunamadı" görünürdü. */
    private suspend fun find(wanted: TransferTrack): YouTubeVideo? {
        val query = "${TransferMatcher.base(wanted.title)} ${wanted.artist.substringBefore(',')}".trim()
        val first = container.catalogRepo.search(query).tracks
        return TransferMatcher.pick(wanted, first)?.toVideo()
    }

    /** Bulunanlar aynı sırayla yeni listeye girer. Telefonda olmayanlar çevrimiçi çalınır, istenirse listeden indirilir. */
    fun save(name: String, onDone: (Long) -> Unit) {
        val ready = _state.value as? TransferState.Ready ?: return
        if (ready.saving) return
        _state.value = ready.copy(saving = true)
        viewModelScope.launch {
            val videos = ready.rows.mapNotNull { it.online }
            val saved = videos.zip(container.onlineSongs.save(videos)).toMap()
            val ids = ready.rows.mapNotNull { row -> row.owned?.id ?: row.online?.let(saved::get) }.distinct()
            val list = container.collectionRepo.create(name)
            container.collectionRepo.add(list, ids)
            _state.value = TransferState.Idle
            onDone(list)
            container.onlineSongs.smallCovers(videos, videos.map(saved::getValue))
        }
    }

    suspend fun thumbnail(url: String): File? = container.thumbnails.file(url)

    private companion object {
        const val TOGETHER = 5
        const val MOST_BYTES = 6_000_000
    }
}
