package com.eren.muzik.dj

import com.eren.muzik.artist.ArtistInfoRepo
import com.eren.muzik.catalog.CatalogRepo
import com.eren.muzik.core.Clock
import com.eren.muzik.core.TextKey
import com.eren.muzik.data.CatalogTrack
import com.eren.muzik.data.LibraryRepo
import com.eren.muzik.data.db.FollowedArtistDao
import com.eren.muzik.data.db.PlaybackDao
import com.eren.muzik.data.SongMood
import com.eren.muzik.mix.MixPlan
import com.eren.muzik.story.SongStories
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.log2
import com.eren.muzik.stream.OnlineSongs
import com.eren.muzik.stream.toVideo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.Instant
import java.time.ZoneId

/** Seçim yapılırken bilinmesi gerekenler. [tonight] bu oturumda dinlenenler ve değerleri. */
class DjAsk(val restDays: Int, val blend: DjBlend, val guess: DjGuess = DjGuess(), val tonight: List<Pair<Long, Double>> = emptyList(), val rules: DjOrder = DjOrder(), /** Birlikte dinlenenin sevdiği sanatçılar, 1-100. */ val guest: Map<String, Int> = emptyMap())

/** DJ'in kitaplıktan ve katalogdan istedikleri. Testte sahtesi kullanılır. */
interface DjSource {
    suspend fun brain(ask: DjAsk): DjBrain
    suspend fun online(): Boolean

    /** İnternetten bölüm; olmuyorsa null. [heard] kitaplıktaki ve bu oturumdaki şarkıların anahtarları. */
    suspend fun discover(kind: DjKind, artists: List<String>, heard: Set<String>): DjBlock?
    suspend fun search(text: String, heard: Set<String>): DjBlock?

    /** Şartlı istek kitaplıkta karşılanamadı: "gibi" denen ya da istenen sanatçının çevresinden. */
    suspend fun around(artist: String, heard: Set<String>, itself: Boolean): DjBlock? = null

    /** İnternetten, seçilen duygulara uygun bölüm. */
    suspend fun feeling(blend: DjBlend, heard: Set<String>): DjBlock? = null

    /** Sanatçı bir grupsa kuruluş yılı ve yeri. */
    suspend fun about(artist: String): Pair<Int, String?>?

    /** Şarkının ansiklopediden kısa hikâyesi, biliniyorsa. */
    suspend fun story(songId: Long): String? = null
}

class DjLibrary(
    private val library: LibraryRepo,
    private val playback: PlaybackDao,
    private val catalog: CatalogRepo,
    private val onlineSongs: OnlineSongs,
    private val artists: ArtistInfoRepo,
    private val followed: FollowedArtistDao,
    private val connected: suspend () -> Boolean,
    /** Sesin şimdi çıktığı aygıt. */
    private val device: () -> String?,
    private val clock: Clock,
    private val stories: SongStories? = null,
    /** Usta gibi çalarken şarkıların bırakılacağı yer, ms. */
    private val leaves: suspend () -> Map<Long, Long> = { emptyMap() },
) : DjSource {
    override suspend fun online() = connected()

    override suspend fun brain(ask: DjAsk): DjBrain {
        val sounding = library.sounding()
        val feels = library.moods().mapValues { (id, energy) -> sounding[id].let { DjFeel(energy, it?.musicKey?.let { key -> key >= 12 }, it?.bpm) } }
        val events = playback.events(clock.wallMs() - 200L * DAY_MS)
        val sounds = DjSounds(library.sounds())
        val words = words()
        val topics = words.mapValues { it.value.topics }
        val turkish = words.mapNotNull { (id, one) -> one.turkish?.let { id to it } }.toMap()
        val lists = playback.listCounts().associate { it.songId to it.lists }
        val local = library.songs("").first()
        val years = library.years()
        val leaving = leaves()
        // İnternetten dinlenenler de zevki anlatır.
        val others = library.playable((events.mapTo(HashSet()) { it.songId } - local.mapTo(HashSet()) { it.id }).toList())
        return withContext(Dispatchers.Default) {
            val blocked = library.playable(local.map { it.id }).filter { it.neverPlay }.mapTo(HashSet()) { it.id }
            val songs = local.map { DjSong(it.id, it.title, it.artist, null, it.durationMs, it.liked, it.playCount, years[it.id], leaveMs = leaving[it.id] ?: 0, local = !it.online, blocked = it.missing || it.id in blocked) } +
                others.map { DjSong(it.id, it.title, it.artist, it.artistId, it.durationMs, it.liked, it.playCount, null, local = !it.online, blocked = it.missing || it.neverPlay) }
            val plays = events.map { DjPlay(it.songId, it.startedAt, it.listenedMs, it.endReason == "completed", it.signals, it.device) }
            val now = clock.wallMs()
            val know = DjKnow(songs, plays, now, ZoneId.systemDefault(), feels, sounds, topics, lists, device())
            DjBrain(songs, plays, now, ZoneId.systemDefault(), ask.restDays, blend = ask.blend, feels = feels, know = know, guess = ask.guess, tonight = ask.tonight, rules = ask.rules, guest = ask.guest, topics = topics, turkish = turkish, apart = { a, b -> apart(sounding[a], sounding[b]) })
        }
    }

    /** Sözler değişmedikçe yeniden okunmaz: şarkı başına bir kez. */
    private suspend fun words(): Map<Long, Words> {
        val now = playback.stamps()
        val new = now.filter { read[it.songId]?.first != it.fetchedAt }.map { it.songId }
        for (part in new.chunked(100)) {
            val rows = playback.contents(part)
            withContext(Dispatchers.Default) { rows.forEach { read[it.songId] = it.fetchedAt to it.content.orEmpty().let { text -> Words(DjTopics.of(text), DjTopics.turkish(text)) } } }
        }
        return read.mapValues { it.value.second }
    }
    private val read = ConcurrentHashMap<Long, Pair<Long, Words>>()

    private class Words(val topics: Set<DjTopic>, val turkish: Boolean?)

    /** Hız ve ton farkı; ölçülmemişse orta karar. */
    private fun apart(a: SongMood?, b: SongMood?): Double {
        val key = if (a == null || b == null || MixPlan.fits(a.musicKey, b.musicKey)) 0.0 else 0.25
        val x = a?.bpm ?: return 0.5 + key
        val y = b?.bpm ?: return 0.5 + key
        val steps = log2(y / x)
        return (abs(steps - Math.round(steps)) / 0.14).coerceAtMost(0.75) + key
    }

    override suspend fun discover(kind: DjKind, artists: List<String>, heard: Set<String>): DjBlock? = quietly {
        if (kind == DjKind.RELEASE) release(artists, heard) else artists.take(8).shuffled().take(3).firstNotNullOfOrNull { name ->
            val number = catalog.artistShelf(name)?.id?.substringAfterLast('-') ?: return@firstNotNullOfOrNull null
            val tracks = catalog.load("deezer/radio-$number", online = true)?.second.orEmpty()
            // Sanatçının kendisi değil, çevresi; her sanatçıdan bir şarkı.
            pick(tracks.filter { TextKey.norm(it.artist) != TextKey.norm(name) }.shuffled(), heard)?.let { DjBlock(kind, it, DjFacts(name)) }
        }
    }

    private suspend fun release(artists: List<String>, heard: Set<String>): DjBlock? {
        val today = Instant.ofEpochMilli(clock.wallMs()).atZone(ZoneId.systemDefault()).toLocalDate()
        val names = (followed.observe().first().map { it.name }.shuffled() + artists.take(12)).distinct().take(12)
        val fresh = names.mapNotNull { name -> catalog.artistShelf(name)?.releases?.firstOrNull { (it.date ?: "") in today.minusDays(90).toString()..today.toString() }?.let { name to it.id } }
        val tracks = fresh.shuffled().take(4).flatMap { (_, id) -> catalog.load(id, online = true)?.second.orEmpty().filter { key(it) !in heard }.take(2) }
        val songs = pick(tracks, heard) ?: return null
        val first = library.song(songs[0]).first()?.artist ?: return null
        return DjBlock(DjKind.RELEASE, songs, DjFacts(first))
    }

    /** Önce sanatçı adı mı diye bakılır, değilse insanların o adla yaptığı bir liste. */
    override suspend fun search(text: String, heard: Set<String>): DjBlock? = quietly {
        val wanted = TextKey.norm(text)
        val artist = catalog.artists(text).firstOrNull { TextKey.norm(it.title) == wanted }
        val sources = if (artist != null) listOf("deezer/radio-${artist.id.substringAfterLast('-')}") else catalog.playlists(text).take(3).map { it.id }
        // İstekte bilinen şarkı da olur; yalnız bu oturumda çalanlar tekrar gelmez.
        sources.firstNotNullOfOrNull { id -> pick(catalog.load(id, online = true)?.second.orEmpty().shuffled(), heard) }?.let { DjBlock(DjKind.REQUEST, it, DjFacts(artist?.title ?: text)) }
    }

    override suspend fun around(artist: String, heard: Set<String>, itself: Boolean): DjBlock? = quietly {
        val number = catalog.artistShelf(artist)?.id?.substringAfterLast('-') ?: return@quietly null
        val tracks = catalog.load("deezer/radio-$number", online = true)?.second.orEmpty()
        pick(tracks.filter { itself || TextKey.norm(it.artist) != TextKey.norm(artist) }.shuffled(), heard)?.let { DjBlock(DjKind.REQUEST, it) }
    }

    /** Her duygunun listelerinden; birden çoğunda geçen şarkı öne alınır, gerisi paylarına göre karışır. */
    override suspend fun feeling(blend: DjBlend, heard: Set<String>): DjBlock? = quietly {
        val lists = blend.parts.map { (mood, share) ->
            val tracks = catalog.playlists(mood.words.random()).take(6).shuffled().take(2).flatMap { catalog.load(it.id, online = true)?.second.orEmpty() }.distinctBy(::key).shuffled()
            tracks.take(share * 3 / 5)
        }
        val times = lists.flatten().groupingBy(::key).eachCount()
        val mixed = lists.flatMap { list -> list.mapIndexed { i, track -> track to i.toDouble() / list.size } }.sortedBy { (track, place) -> place - (times.getValue(key(track)) - 1) * 2 }.map { it.first }
        pick(mixed.distinctBy(::key), heard)?.let { DjBlock(DjKind.REQUEST, it) }
    }

    private suspend fun pick(tracks: List<CatalogTrack>, heard: Set<String>): List<Long>? {
        val picked = tracks.filter { it.durationMs in 60_000..900_000 && key(it) !in heard }.distinctBy { TextKey.norm(it.artist) }.take(DjBrain.SIZE)
        if (picked.size < DjBrain.LEAST) return null
        val videos = picked.map { it.toVideo() }
        val ids = onlineSongs.save(videos)
        onlineSongs.smallCovers(videos, ids)
        return ids
    }

    private fun key(track: CatalogTrack) = TextKey.norm(track.title) + "|" + TextKey.norm(track.artist)

    /** Bölüm kurulurken bakılır; ağ gecikirse DJ beklemez, hikâye bir dahaki sefere kalır. */
    override suspend fun story(songId: Long): String? {
        val stories = stories ?: return null
        stories.known(songId)?.let { return it.text }
        val song = library.playable(listOf(songId)).firstOrNull() ?: return null
        withTimeoutOrNull(STORY_MS) { stories.look(songId, song.title, song.artist) }
        return stories.known(songId)?.text
    }

    override suspend fun about(artist: String): Pair<Int, String?>? {
        val id = library.playable(library.songs(artist).first().take(5).map { it.id }).firstOrNull { it.artist == artist }?.artistId ?: return null
        return artists.info(id).first()?.takeIf { it.isGroup == true }?.let { info -> info.beginYear?.let { it to info.place } }
    }

    private suspend fun <T> quietly(run: suspend () -> T?): T? = try {
        run()
    } catch (_: IOException) {
        null
    }

    private companion object {
        const val DAY_MS = 24 * 60 * 60 * 1000L
        const val STORY_MS = 5_000L
    }
}
