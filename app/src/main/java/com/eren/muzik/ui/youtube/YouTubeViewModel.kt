package com.eren.muzik.ui.youtube

import com.eren.muzik.radio.RadioState
import com.eren.muzik.radio.RadioSeed
import com.eren.muzik.data.db.FollowedArtistEntity
import com.eren.muzik.data.ArtistShelf
import com.eren.muzik.data.DownloadState
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.eren.muzik.MuzikApp
import com.eren.muzik.core.TextKey
import com.eren.muzik.core.TitleRules
import com.eren.muzik.data.CatalogList
import com.eren.muzik.data.CatalogTrack
import com.eren.muzik.data.DownloadItem
import com.eren.muzik.data.DownloadRequest
import com.eren.muzik.data.EnqueueResult
import com.eren.muzik.data.OnlineUri
import com.eren.muzik.download.ActiveDownload
import com.eren.muzik.player.PlayContext
import com.eren.muzik.stream.SearchBlend
import com.eren.muzik.stream.SearchException
import com.eren.muzik.stream.toVideo
import com.eren.muzik.youtube.ApiKeyStore
import com.eren.muzik.youtube.YouTubeException
import com.eren.muzik.youtube.YouTubePage
import com.eren.muzik.youtube.YouTubeProblem
import com.eren.muzik.youtube.YouTubeVideo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import java.time.LocalTime

/** Katalog ve YouTube sonuçları; ekranda [shown] tek liste olarak durur. */
data class OnlineResults(
    val query: String = "",
    val tracks: List<CatalogTrack> = emptyList(),
    val videos: List<YouTubeVideo> = emptyList(),
    val artists: List<CatalogList> = emptyList(),
    val albums: List<CatalogList> = emptyList(),
    /** YouTube'daki herkese açık listeler. */
    val lists: List<CatalogList> = emptyList(),
    val next: Int? = null,
    val searching: Boolean = false,
    val searchingVideos: Boolean = false,
    val offline: Boolean = false,
) {
    val shown: List<YouTubeVideo> by lazy { SearchBlend.merge(query, tracks, videos) }
}

/** Bir YouTube listesi; "Daha fazla" sona ekler. */
data class VideoList(
    /** Liste kimliği; boşsa henüz bir şey istenmedi. */
    val source: String = "",
    val videos: List<YouTubeVideo> = emptyList(),
    val nextPage: String? = null,
    val loading: Boolean = false,
    val problem: YouTubeProblem? = null,
)

class YouTubeViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as MuzikApp).container
    private val repo = container.youTubeRepo
    private val _results = MutableStateFlow(OnlineResults())
    private val _playlist = MutableStateFlow(VideoList())
    private var searchJob: Job? = null
    private var playlistJob: Job? = null

    val results: StateFlow<OnlineResults> = _results
    val playlist: StateFlow<VideoList> = _playlist
    val hasKey: StateFlow<Boolean?> = container.apiKeys.hasKey.shared(null)
    val known: StateFlow<Set<String>> = container.downloadRepo.known.shared(emptySet())

    /** Telefondaki şarkıların adları; katalog satırında "zaten var" demek için. */
    private val owned: StateFlow<Set<String>> = container.libraryRepo.songs("").map { list -> list.mapTo(HashSet()) { nameKey(it.title, it.artist) } }
        .flowOn(Dispatchers.Default).shared(emptySet())

    /** İndirilmiş, sırada ya da telefonda. */
    val have: StateFlow<(YouTubeVideo) -> Boolean> = combine(known, owned) { ids, names ->
        { video: YouTubeVideo -> video.id in ids || OnlineUri.isCatalog(video.id) && nameKey(video.title, video.channel) in names }
    }.shared { false }

    private fun nameKey(title: String, artist: String?) = TextKey.norm(title) + "|" + TextKey.norm(artist.orEmpty())
    val queue: StateFlow<List<DownloadItem>?> = container.downloadRepo.items.shared(null)

    /** Her ekran açılışında yeniden sorulur ki gün dönünce yenilensin. */
    fun searchesLeft(): Flow<Int> = container.quota.searchesLeft()

    fun resetTime(): LocalTime = container.quota.resetTime()

    /**
     * Yazdıkça çağrılır. Katalog 300 ms sonra sorulur, sınırı yoktur. YouTube yalnız yazı durunca ya da [now] ise
     * aranır: motoru çalıştırmak birkaç saniye sürer.
     */
    fun type(query: String, now: Boolean = false) {
        val text = query.trim()
        if (text == _results.value.query && !now) return
        searchJob?.cancel()
        if (text.length < 2) {
            _results.value = OnlineResults()
            return
        }
        // Eski sonuç yenisi gelene dek durur; liste her harfte boşalmasın.
        _results.update { it.copy(query = text, searching = true, searchingVideos = false, offline = false) }
        searchJob = viewModelScope.launch {
            if (!now) delay(300)
            val page = try {
                container.catalogRepo.search(text)
            } catch (_: IOException) {
                null
            }
            _results.update { it.copy(tracks = page?.tracks.orEmpty(), videos = emptyList(), lists = emptyList(), next = page?.next, searching = false, searchingVideos = true, offline = page == null) }
            // Şarkılar önce; sanatçı ve albümler arkalarından gelir.
            launch {
                val artists = orEmpty { container.catalogRepo.artists(text) }
                val albums = orEmpty { container.catalogRepo.albums(text) }
                _results.update { it.copy(artists = artists, albums = albums.filter { album -> SearchBlend.matches(text, album.title, album.subtitle) }) }
            }
            if (!now) delay(900)
            launch {
                val lists = try {
                    container.youTubeSearch.lists(text)
                } catch (_: SearchException) {
                    emptyList()
                }
                _results.update { it.copy(lists = lists) }
            }
            val videos = findVideos(text)
            _results.update { it.copy(videos = videos.orEmpty(), searchingVideos = false, offline = it.offline && videos == null) }
        }
    }

    private suspend fun orEmpty(load: suspend () -> List<CatalogList>): List<CatalogList> = try {
        load()
    } catch (_: IOException) {
        emptyList()
    }

    /** Motor olmazsa ve kullanıcının anahtarı varsa onunla; ikisi de olmazsa null. */
    private suspend fun findVideos(text: String): List<YouTubeVideo>? = try {
        container.youTubeSearch.search(text, 15)
    } catch (_: SearchException) {
        try {
            repo.search(text).videos
        } catch (_: YouTubeException) {
            null
        } catch (_: IOException) {
            null
        }
    }

    fun moreResults() {
        val current = _results.value
        val next = current.next ?: return
        if (current.searching) return
        _results.update { it.copy(searching = true) }
        viewModelScope.launch {
            val page = try {
                container.catalogRepo.search(current.query, next)
            } catch (_: IOException) {
                null
            }
            _results.update {
                if (it.query != current.query) it
                else it.copy(tracks = (it.tracks + page?.tracks.orEmpty()).distinctBy { track -> track.key }, next = if (page == null) next else page.next, searching = false)
            }
        }
    }

    /** Hazır liste; önce kayıtlı olan, çevrimiçiyse yenisi. */
    suspend fun chart(id: String): Pair<CatalogList, List<YouTubeVideo>>? =
        // Bağlantı sorulmaz, denenir; olmazsa kayıtlısı gelir.
        container.catalogRepo.load(id, online = true)?.let { (list, tracks) -> list to tracks.map { it.toVideo() } }

    /** Takip edilenlerin [TextKey.norm] adları. */
    val followed: StateFlow<Set<String>> = container.followedArtists.observe().map { list -> list.mapTo(HashSet()) { it.nameKey } }.shared(emptySet())

    /** [number] katalogdaki numarası, biliniyorsa. */
    fun setFollowed(name: String, number: String?, on: Boolean) {
        viewModelScope.launch {
            if (on) container.followedArtists.add(FollowedArtistEntity(TextKey.norm(name), name, number, container.clock.wallMs()))
            else container.followedArtists.remove(TextKey.norm(name))
        }
    }

    suspend fun artistShelf(artist: String): ArtistShelf? = container.catalogRepo.artistShelf(artist)

    fun openPlaylist(id: String) {
        if (_playlist.value.source == id && _playlist.value.problem == null) return
        playlistJob?.cancel()
        _playlist.value = VideoList(id, loading = true)
        warmUp()
        playlistJob = load(_playlist) {
            try {
                repo.playlist(id)
            } catch (e: YouTubeException) {
                // Anahtar yoksa ya da hakkı bittiyse listeyi motor okur.
                if (e.problem == YouTubeProblem.OFFLINE || e.problem == YouTubeProblem.NOT_FOUND) throw e
                try {
                    YouTubePage(container.youTubeSearch.playlist(id), null)
                } catch (_: SearchException) {
                    throw e
                }
            }
        }
    }

    fun morePlaylist() {
        val current = _playlist.value
        if (current.loading || current.nextPage == null) return
        _playlist.update { it.copy(loading = true, problem = null) }
        playlistJob = load(_playlist) { repo.playlist(current.source, current.nextPage) }
    }

    suspend fun video(id: String): YouTubeVideo = repo.video(id)

    fun mix(video: YouTubeVideo) = container.radio.start(RadioSeed.Video(video))

    fun mix(songId: Long, title: String) = container.radio.start(RadioSeed.Song(songId, title))

    val mixState: StateFlow<RadioState> = container.radio.state

    suspend fun thumbnail(url: String): File? = container.thumbnails.file(url)

    /** Listeyi çevrimiçi çalar; [tapped] ile başlar, liste bitince durur. */
    fun play(videos: List<YouTubeVideo>, tapped: YouTubeVideo, source: String?) = withSongs(videos) { ids, playable ->
        val first = ids[playable.indexOf(tapped)]
        container.playerConnection.play(ids, first, PlayContext("youtube", source))
    }

    fun shuffle(videos: List<YouTubeVideo>, source: String?) = withSongs(videos) { ids, _ -> container.playerConnection.shuffleAll(ids, PlayContext("youtube", source)) }

    /** Kuyrukta bekleyen ya da inen şarkıların anahtarları. */
    val pending: StateFlow<Set<String>> = container.downloadRepo.items.map { list ->
        list.filter { it.state != DownloadState.DONE && it.state != DownloadState.FAILED }.mapTo(HashSet()) { it.videoId }
    }.shared(emptySet())

    fun like(video: YouTubeVideo) = withSongs(listOf(video)) { ids, _ -> viewModelScope.launch { container.libraryRepo.toggleLiked(ids.single()) } }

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
            // Katalog şarkısının satırı indirmeden önce açılır; temiz adı ve kapağı oradan gelir.
            val ids = container.onlineSongs.save(videos)
            val results = videos.mapIndexed { i, video ->
                val catalog = OnlineUri.isCatalog(video.id)
                if (catalog && container.libraryRepo.song(ids[i]).first()?.online == false) return@mapIndexed EnqueueResult.ALREADY_OWNED
                container.downloadRepo.enqueue(DownloadRequest(video.id, if (catalog) video.title else TitleRules.clean(video.title), video.channel, video.thumbnail))
            }
            if (EnqueueResult.ADDED in results) container.startDownloads()
            onDone(results.count { it == EnqueueResult.ADDED }, results.lastOrNull())
        }
    }

    fun removeFromQueue(id: String) {
        viewModelScope.launch { container.downloadEngine.cancel(id) }
    }

    val active: StateFlow<List<ActiveDownload>> = container.downloadEngine.active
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
