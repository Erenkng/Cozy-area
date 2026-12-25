package com.eren.muzik.radio

import kotlinx.coroutines.delay
import com.eren.muzik.data.CatalogList
import com.eren.muzik.player.PlayContext
import com.eren.muzik.player.QueueState
import com.eren.muzik.stream.SearchException
import com.eren.muzik.youtube.YouTubeVideo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException

/** Mix'in kitaplıktan ve YouTube'dan istedikleri. Testte sahtesi kullanılır. Bağlantı sorunları [SearchException]. */
interface RadioSource {
    suspend fun online(): Boolean

    /** Şarkının YouTube videosu; bulunamazsa null. */
    suspend fun video(songId: Long): String?

    /** [RadioPick.key]; şarkı yoksa null. */
    suspend fun key(songId: Long): String?

    /** YouTube'un o videonun çevresine dizdikleri. */
    suspend fun around(videoId: String): List<YouTubeVideo>
    suspend fun lists(text: String): List<CatalogList>
    suspend fun list(id: String): List<YouTubeVideo>
    suspend fun search(text: String): List<YouTubeVideo>

    /** Çalınabilir şarkılara çevirir; kimlikler aynı sırada. */
    suspend fun save(videos: List<YouTubeVideo>): List<Long>
}

/** Mix'in oynatıcıdan istedikleri. */
interface RadioDeck {
    val queue: StateFlow<QueueState>

    /** Sıranın yerine geçer ve hemen çalar. */
    fun start(songs: List<Long>, from: PlayContext)

    /** Çalan şarkı kesilmez; arkasındaki liste atılır, sıra bundan böyle [from]'undur. */
    fun steer(from: PlayContext)

    /** Sona ekler. Bu arada başka liste açıldıysa eklenmez. */
    fun extend(songs: List<Long>, from: PlayContext)
}

/** Mix neyden yapılsın? */
sealed interface RadioSeed {
    val name: String

    /** Kitaplıktaki ya da sıradaki bir şarkı. */
    data class Song(val id: Long, override val name: String) : RadioSeed

    /** Arama sonucundaki bir şarkı. */
    data class Video(val video: YouTubeVideo) : RadioSeed {
        override val name get() = video.title
    }

    /** Tür, sanatçı, dönem: ne yazıldıysa. [search] YouTube'da aranan söz. */
    data class Text(override val name: String, val search: String = name) : RadioSeed
}

enum class RadioProblem { OFFLINE, NOT_FOUND }

/** [working] hazırlanan mix'in adı; hazırlanmıyorsa null. */
data class RadioState(val working: String? = null, val problem: RadioProblem? = null)

/**
 * Bitmeyen mix. Şarkıdan başlayınca o şarkı hemen çalar, arkasını YouTube'un o şarkıya yaptığı mix doldurur. Türden ya
 * da yazılan bir sözden başlayınca adı uyan birkaç YouTube listesi harmanlanır. Sona yaklaşınca son çalanlardan
 * yenileri eklenir; aynı şarkı bir mix'te iki kez gelmez.
 */
class Radio(
    private val source: RadioSource,
    private val deck: RadioDeck,
    private val scope: CoroutineScope,
    /** Sıra değişti ve oturdu; uygulama kapalıyken açılan bağlantı bırakılabilir. */
    private val settled: () -> Unit = {},
    /** Mix hazırlandı; "Son mixlerin" bundan dolar. */
    private val made: suspend (PastMix) -> Unit = {},
) {
    private val _state = MutableStateFlow(RadioState())
    val state: StateFlow<RadioState> = _state
    private val turn = Mutex()
    private var job: Job? = null

    /** Bu mix'te verilenler. */
    private val heard = HashSet<String>()

    fun start(seed: RadioSeed) {
        job?.cancel()
        job = scope.launch {
            _state.value = RadioState(working = seed.name)
            val problem = turn.withLock {
                if (!source.online()) RadioProblem.OFFLINE
                else try {
                    heard.clear()
                    if (begin(seed, PlayContext(TYPE, seed.name))) null.also { made(past(seed)) } else RadioProblem.NOT_FOUND
                } catch (_: SearchException) {
                    RadioProblem.NOT_FOUND
                } catch (_: IOException) {
                    RadioProblem.OFFLINE
                }
            }
            _state.value = RadioState(problem = problem)
            settle()
        }
    }

    fun forgetProblem() {
        if (_state.value.working == null) _state.value = RadioState()
    }

    private suspend fun past(seed: RadioSeed): PastMix = when (seed) {
        is RadioSeed.Text -> PastMix(seed.name, null, seed.search)
        is RadioSeed.Video -> PastMix(seed.name, source.save(listOf(seed.video)).single())
        is RadioSeed.Song -> PastMix(seed.name, seed.id)
    }

    private suspend fun begin(seed: RadioSeed, from: PlayContext): Boolean = when (seed) {
        is RadioSeed.Text -> fromText(seed.search, from)
        is RadioSeed.Video -> fromSong(source.save(listOf(seed.video)).single(), from)
        is RadioSeed.Song -> fromSong(seed.id, from)
    }

    /** Şarkı beklemeden çalar; çalıyorsa kesilmez. Mix gelince arkasına eklenir. */
    private suspend fun fromSong(songId: Long, from: PlayContext): Boolean {
        source.key(songId)?.let(heard::add)
        if (deck.queue.value.current?.songId == songId) deck.steer(from) else deck.start(listOf(songId), from)
        val video = source.video(songId) ?: return false
        return add(RadioPick.songs(source.around(video).filter { it.id != video }, heard), from)
    }

    private suspend fun fromText(text: String, from: PlayContext): Boolean {
        val lists = source.lists(text).take(LISTS)
        val songs = coroutineScope { lists.map { list -> async { quietly { source.list(list.id) } } }.awaitAll() }
        val picked = RadioPick.blend(songs, heard).take(FIRST)
        if (picked.size >= LEAST) {
            heard += picked.map(RadioPick::key)
            deck.start(source.save(picked), from)
            return true
        }
        // Böyle bir liste yok: yazılan bir şarkıdır.
        val song = source.search(text).firstOrNull { it.available } ?: return false
        return fromSong(source.save(listOf(song)).single(), from)
    }

    private suspend fun quietly(load: suspend () -> List<YouTubeVideo>): List<YouTubeVideo> = try {
        load()
    } catch (_: SearchException) {
        emptyList()
    }

    private suspend fun add(videos: List<YouTubeVideo>, from: PlayContext): Boolean {
        if (videos.isEmpty()) return false
        heard += videos.map(RadioPick::key)
        deck.extend(source.save(videos), from)
        return true
    }

    /** Oynatma servisi yaşadıkça çalışır: sonda az şarkı kalınca mix uzar. İnternet yoksa sessizce biter. */
    suspend fun watch() = deck.queue.map { state -> if (state.context?.type == TYPE) state.current?.id else null }.distinctUntilChanged().collectLatest { item ->
        if (item == null) return@collectLatest
        turn.withLock {
            val state = deck.queue.value
            val from = state.context?.takeIf { it.type == TYPE } ?: return@withLock
            if (state.items.lastIndex - state.currentIndex > NEAR_END || !source.online()) return@withLock
            // Uygulama yeniden açıldıysa neyin verildiği sıradan öğrenilir.
            state.items.forEach { queued -> source.key(queued.songId)?.let(heard::add) }
            for (seed in state.items.takeLast(SEEDS).reversed().map { it.songId }) {
                val more = quietly { source.video(seed)?.let { source.around(it) }.orEmpty() }
                if (add(RadioPick.songs(more, heard).take(FIRST), from)) return@withLock settle()
            }
        }
    }

    private fun settle() {
        scope.launch {
            delay(SETTLE_MS)
            settled()
        }
    }

    companion object {
        const val TYPE = "radio"
        private const val LISTS = 4
        private const val FIRST = 60
        private const val LEAST = 8
        private const val NEAR_END = 3
        private const val SEEDS = 3
        private const val SETTLE_MS = 2_500L
    }
}
