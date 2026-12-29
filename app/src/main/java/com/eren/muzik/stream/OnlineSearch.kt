package com.eren.muzik.stream

import com.eren.muzik.data.CatalogList
import com.eren.muzik.data.CatalogTrack
import com.eren.muzik.stream.SearchBlend
import com.eren.muzik.stream.SearchException
import com.eren.muzik.youtube.YouTubeException
import com.eren.muzik.youtube.YouTubeVideo
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import com.eren.muzik.catalog.CatalogRepo
import com.eren.muzik.youtube.YouTubeRepo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import com.eren.muzik.core.TextKey
import com.eren.muzik.core.TitleRules
import com.eren.muzik.data.LyricsBook

/** Katalog ve YouTube sonuçları; ekranda [shown] tek liste olarak durur. */
data class OnlineResults(
    val query: String = "",
    val tracks: List<CatalogTrack> = emptyList(),
    val videos: List<YouTubeVideo> = emptyList(),
    /** Audius ve Jamendo. */
    val free: List<CatalogTrack> = emptyList(),
    val artists: List<CatalogList> = emptyList(),
    val albums: List<CatalogList> = emptyList(),
    /** YouTube'daki herkese açık listeler. */
    val lists: List<CatalogList> = emptyList(),
    val next: Int? = null,
    val searching: Boolean = false,
    val searchingVideos: Boolean = false,
    val offline: Boolean = false,
    /** Yazılan, sözünde geçen şarkılar ve geçtiği satır. */
    val spoken: List<Pair<YouTubeVideo, String>> = emptyList(),
    /** Kullanıcının sevdikleri. */
    val taste: SearchTaste = SearchTaste(),
) {
    val ranked: List<SearchBlend.Ranked> by lazy { SearchBlend.rank(query, tracks + free, videos, taste) }
    val shown: List<YouTubeVideo> by lazy { ranked.map { it.video } }
}

/** Çevrimiçi arama: katalog hemen, YouTube yazı durunca. Telefonda da bilgisayarda da aynıdır. */
class OnlineSearch(private val catalog: CatalogRepo, private val youTube: YouTubeSearch, /** Motor olmazsa, kullanıcının anahtarıyla. */ private val keyed: YouTubeRepo, private val scope: CoroutineScope, private val free: suspend (String) -> List<CatalogTrack> = { emptyList() },
    private val taste: () -> SearchTaste = { SearchTaste() },
    /** Şarkının sözü, satır satır; bulunamazsa boş. */
    private val lines: suspend (artist: String, title: String) -> List<String> = { _, _ -> emptyList() },
) {
    private val _results = MutableStateFlow(OnlineResults())
    val results: StateFlow<OnlineResults> = _results
    private var searchJob: Job? = null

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
        _results.update { it.copy(query = text, searching = true, searchingVideos = false, offline = false, taste = taste(), spoken = if (text.startsWith(it.query)) it.spoken else emptyList()) }
        searchJob = scope.launch {
            if (!now) delay(300)
            val page = try {
                catalog.search(text)
            } catch (_: IOException) {
                null
            }
            _results.update { it.copy(tracks = page?.tracks.orEmpty(), videos = emptyList(), free = emptyList(), lists = emptyList(), spoken = emptyList(), next = page?.next, searching = false, searchingVideos = true, offline = page == null) }
            // YouTube'dan da katalogdan da bağımsız: ikisi bozukken de sonuç gelir.
            launch {
                val more = free(text).filter { SearchBlend.matches(text, it.title, it.artist) }
                _results.update { it.copy(free = more, offline = it.offline && more.isEmpty()) }
            }
            // Şarkılar önce; sanatçı ve albümler arkalarından gelir.
            launch {
                val artists = orEmpty { catalog.artists(text) }
                // Aranan sanatçının kendi şarkıları; katalog aramasında geride kalmış ya da hiç gelmemiş olabilirler.
                val own = try { catalog.closer(text, artists) } catch (_: IOException) { emptyList() }
                if (own.isNotEmpty()) _results.update { it.copy(tracks = (own + it.tracks).distinctBy { track -> track.key }) }
                val albums = orEmpty { catalog.albums(text) }
                _results.update { it.copy(artists = artists, albums = albums.filter { album -> SearchBlend.matches(text, album.title, album.subtitle) }) }
            }
            if (!now) delay(900)
            launch {
                val lists = try {
                    youTube.lists(text)
                } catch (_: SearchException) {
                    emptyList()
                }
                _results.update { it.copy(lists = lists) }
            }
            val videos = findVideos(text)
            _results.update { it.copy(videos = videos.orEmpty(), searchingVideos = false, offline = it.offline && videos == null && it.free.isEmpty()) }
            if (videos != null) listen(text, videos)
        }
    }

    /**
     * Ad değil söz yazılmışsa: YouTube'un ilk bulduklarının sözüne bakılır, yazılan gerçekten geçiyorsa satırıyla gösterilir.
     * Söz servisine yalnız sanatçının ve şarkının adı gider.
     */
    private suspend fun listen(text: String, videos: List<YouTubeVideo>) {
        if (!SearchBlend.spoken(text, _results.value.ranked)) return
        val found = heard(text, videos, lines)
        _results.update { if (it.query == text) it.copy(spoken = found) else it }
    }

    private suspend fun orEmpty(load: suspend () -> List<CatalogList>): List<CatalogList> = try {
        load()
    } catch (_: IOException) {
        emptyList()
    }

    /** Motor olmazsa ve kullanıcının anahtarı varsa onunla; ikisi de olmazsa null. */
    private suspend fun findVideos(text: String): List<YouTubeVideo>? = try {
        youTube.search(text, 15)
    } catch (_: SearchException) {
        try {
            keyed.search(text).videos
        } catch (_: YouTubeException) {
            null
        } catch (_: IOException) {
            null
        }
    }

    fun more() {
        val current = _results.value
        val next = current.next ?: return
        if (current.searching) return
        _results.update { it.copy(searching = true) }
        scope.launch {
            val page = try {
                catalog.search(current.query, next)
            } catch (_: IOException) {
                null
            }
            _results.update {
                if (it.query != current.query) it
                else it.copy(tracks = (it.tracks + page?.tracks.orEmpty()).distinctBy { track -> track.key }, next = if (page == null) next else page.next, searching = false)
            }
        }
    }

    companion object {
        /** Sözüne bakılan video sayısı. */
        private const val LISTENED = 4

        /** [videos] içinden sözünde [text] geçenler ve geçtiği satır; [lines] şarkının sözü. */
        internal suspend fun heard(text: String, videos: List<YouTubeVideo>, lines: suspend (artist: String, title: String) -> List<String>): List<Pair<YouTubeVideo, String>> = coroutineScope {
            videos.filter { it.available && (it.durationMs ?: 200_000) in 60_000L..720_000L }.take(LISTENED).map { video ->
                async {
                    val names = TitleRules.split(video.title, video.channel.orEmpty())
                    val own = try { lines(names.artist, names.title) } catch (_: IOException) { emptyList() }
                    LyricsBook(listOf(0L to own)).find(text, 1).firstOrNull()?.let { video to it }
                }
            }.awaitAll()
        }.filterNotNull().sortedByDescending { it.second.sure }
            // Aynı şarkının klibi, sözlü videosu, canlısı: ilki yeter.
            .distinctBy { TextKey.norm(it.second.line) }.map { (video, hit) -> video to hit.line }
    }
}
