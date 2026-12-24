package com.eren.muzik.ui.youtube

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.eren.muzik.MuzikApp
import com.eren.muzik.core.TitleRules
import com.eren.muzik.data.DownloadItem
import com.eren.muzik.data.DownloadRequest
import com.eren.muzik.data.EnqueueResult
import com.eren.muzik.download.ActiveDownload
import com.eren.muzik.player.PlayContext
import com.eren.muzik.youtube.ApiKeyStore
import com.eren.muzik.youtube.YouTubeException
import com.eren.muzik.youtube.YouTubePage
import com.eren.muzik.youtube.YouTubeProblem
import com.eren.muzik.youtube.YouTubeVideo
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import java.time.LocalTime

/** Bir arama ya da liste; "Daha fazla" sona ekler. */
data class VideoList(
    /** Arama metni ya da liste kimliği; boşsa henüz bir şey istenmedi. */
    val source: String = "",
    val videos: List<YouTubeVideo> = emptyList(),
    val nextPage: String? = null,
    val loading: Boolean = false,
    val problem: YouTubeProblem? = null,
)

class YouTubeViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as MuzikApp).container
    private val repo = container.youTubeRepo
    private val _search = MutableStateFlow(VideoList())
    private val _playlist = MutableStateFlow(VideoList())
    private var searchJob: Job? = null
    private var playlistJob: Job? = null

    val search: StateFlow<VideoList> = _search
    val playlist: StateFlow<VideoList> = _playlist
    val hasKey: StateFlow<Boolean?> = container.apiKeys.hasKey.shared(null)
    val known: StateFlow<Set<String>> = container.downloadRepo.known.shared(emptySet())
    val queue: StateFlow<List<DownloadItem>?> = container.downloadRepo.items.shared(null)

    /** Her ekran açılışında yeniden sorulur ki gün dönünce yenilensin. */
    fun searchesLeft(): Flow<Int> = container.quota.searchesLeft()

    fun resetTime(): LocalTime = container.quota.resetTime()

    /** Yalnız düğmeyle ya da klavyedeki ara tuşuyla çağrılır; yazarken değil. */
    fun searchFor(query: String) {
        val text = query.trim()
        // Tek harfle arama hakkı harcanmasın.
        if (text.length < 2) return
        searchJob?.cancel()
        _search.value = VideoList(text, loading = true)
        warmUp()
        searchJob = load(_search) { repo.search(text) }
    }

    fun moreResults() {
        val current = _search.value
        if (current.loading || current.nextPage == null) return
        _search.update { it.copy(loading = true, problem = null) }
        searchJob = load(_search) { repo.search(current.source, current.nextPage) }
    }

    fun openPlaylist(id: String) {
        if (_playlist.value.source == id && _playlist.value.problem == null) return
        playlistJob?.cancel()
        _playlist.value = VideoList(id, loading = true)
        warmUp()
        playlistJob = load(_playlist) { repo.playlist(id) }
    }

    fun morePlaylist() {
        val current = _playlist.value
        if (current.loading || current.nextPage == null) return
        _playlist.update { it.copy(loading = true, problem = null) }
        playlistJob = load(_playlist) { repo.playlist(current.source, current.nextPage) }
    }

    suspend fun video(id: String): YouTubeVideo = repo.video(id)

    suspend fun thumbnail(url: String): File? = container.thumbnails.file(url)

    /** Listeyi çevrimiçi çalar; [tapped] ile başlar, liste bitince durur. */
    fun play(videos: List<YouTubeVideo>, tapped: YouTubeVideo, source: String?) = withSongs(videos) { ids, playable ->
        val first = ids[playable.indexOf(tapped)]
        container.playerConnection.play(ids, first, PlayContext("youtube", source))
    }

    fun addToQueue(video: YouTubeVideo) = withSongs(listOf(video)) { ids, _ -> container.playerConnection.addToQueue(ids.single()) }

    private fun withSongs(videos: List<YouTubeVideo>, action: (List<Long>, List<YouTubeVideo>) -> Unit) {
        val playable = videos.filter { it.available }
        if (playable.isEmpty()) return
        viewModelScope.launch {
            val ids = container.onlineSongs.save(playable)
            action(ids, playable)
            container.onlineSongs.smallCovers(playable, ids)
        }
    }

    /** İlk dinlemede motorun açılması uzun sürer; sonuçlara bakılırken hazırlansın. */
    fun warmUp() {
        viewModelScope.launch { container.audioResolver.warmUp() }
    }

    /** [onDone] eklenen sayısını ve tek videoysa sonucunu alır. */
    fun enqueue(videos: List<YouTubeVideo>, onDone: (added: Int, last: EnqueueResult?) -> Unit) {
        viewModelScope.launch {
            val results = videos.map { video ->
                container.downloadRepo.enqueue(DownloadRequest(video.id, TitleRules.clean(video.title), video.channel, video.thumbnail))
            }
            if (EnqueueResult.ADDED in results) container.startDownloads()
            onDone(results.count { it == EnqueueResult.ADDED }, results.lastOrNull())
        }
    }

    fun removeFromQueue(id: String) {
        viewModelScope.launch { container.downloadEngine.cancel(id) }
    }

    val active: StateFlow<ActiveDownload?> = container.downloadEngine.active
    val paused: StateFlow<Boolean> = container.settings.downloadsPaused.shared(false)
    val online: StateFlow<Boolean> = container.online.shared(true)
    val noticeSeen: StateFlow<Boolean?> = container.settings.downloadNoticeSeen.shared(null)

    fun markNoticeSeen() {
        viewModelScope.launch { container.settings.setDownloadNoticeSeen() }
    }

    fun setPaused(paused: Boolean) {
        viewModelScope.launch { container.pauseDownloads(paused) }
    }

    fun retry(id: String) {
        viewModelScope.launch {
            container.downloadRepo.retry(id)
            container.startDownloads()
        }
    }

    fun clearFinished() {
        viewModelScope.launch { container.downloadRepo.clearFinished() }
    }

    /** Videonun telefondaki şarkısını çalar. */
    fun playDownloaded(songIds: List<Long>, tapped: Long) = container.playerConnection.play(songIds, tapped, PlayContext("downloads"))

    fun playOwned(videoId: String) {
        viewModelScope.launch { container.downloadRepo.songOf(videoId)?.let { playDownloaded(listOf(it), it) } }
    }

    /** Dener, çalışıyorsa saklar. Sorun varsa hangisi olduğunu döner; anahtar hiçbir yere yazılmaz. */
    suspend fun saveKey(pasted: String): YouTubeProblem? {
        val key = ApiKeyStore.clean(pasted)
        if (key.isEmpty()) return YouTubeProblem.NO_KEY
        try {
            container.youTubeApi.test(key)
        } catch (e: YouTubeException) {
            // Hakkı bitmiş anahtar da doğru anahtardır.
            if (e.problem != YouTubeProblem.QUOTA) return e.problem
        }
        container.apiKeys.save(key)
        return null
    }

    suspend fun maskedKey(): String? = container.apiKeys.get()?.let(ApiKeyStore::mask)

    fun deleteKey() {
        viewModelScope.launch { container.apiKeys.delete() }
    }

    private fun load(target: MutableStateFlow<VideoList>, action: suspend () -> YouTubePage) = viewModelScope.launch {
        try {
            val page = action()
            target.update { list ->
                list.copy(videos = (list.videos + page.videos).distinctBy { it.id }, nextPage = page.nextPage, loading = false, problem = null)
            }
        } catch (e: YouTubeException) {
            target.update { it.copy(loading = false, problem = e.problem) }
        } catch (_: IOException) {
            // Anlaşılmayan cevap.
            target.update { it.copy(loading = false, problem = YouTubeProblem.OTHER) }
        }
    }

    private fun <T> Flow<T>.shared(initial: T): StateFlow<T> = stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)
}
