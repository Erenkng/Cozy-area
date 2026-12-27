package com.eren.muzik.dj

import com.eren.muzik.artist.ArtistInfoRepo
import com.eren.muzik.catalog.CatalogRepo
import com.eren.muzik.core.Clock
import com.eren.muzik.core.TextKey
import com.eren.muzik.data.CatalogTrack
import com.eren.muzik.data.LibraryRepo
import com.eren.muzik.data.db.FollowedArtistDao
import com.eren.muzik.data.db.PlaybackDao
import com.eren.muzik.stream.OnlineSongs
import com.eren.muzik.stream.toVideo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.Instant
import java.time.ZoneId

/** DJ'in kitaplıktan ve katalogdan istedikleri. Testte sahtesi kullanılır. */
interface DjSource {
    suspend fun brain(restDays: Int, blend: DjBlend): DjBrain
    suspend fun online(): Boolean

    /** İnternetten bölüm; olmuyorsa null. [heard] kitaplıktaki ve bu oturumdaki şarkıların anahtarları. */
    suspend fun discover(kind: DjKind, artists: List<String>, heard: Set<String>): DjBlock?
    suspend fun search(text: String, heard: Set<String>): DjBlock?

    /** İnternetten, seçilen duygulara uygun bölüm. */
    suspend fun feeling(blend: DjBlend, heard: Set<String>): DjBlock? = null

    /** Sanatçı bir grupsa kuruluş yılı ve yeri. */
    suspend fun about(artist: String): Pair<Int, String?>?
}

class DjLibrary(
    private val library: LibraryRepo,
    private val playback: PlaybackDao,
    private val catalog: CatalogRepo,
    private val onlineSongs: OnlineSongs,
    private val artists: ArtistInfoRepo,
    private val followed: FollowedArtistDao,
    private val connected: suspend () -> Boolean,
    private val clock: Clock,
) : DjSource {
    override suspend fun online() = connected()

    override suspend fun brain(restDays: Int, blend: DjBlend): DjBrain {
        val feels = if (blend.parts.isEmpty()) emptyMap() else library.minors().let { minors -> library.moods().mapValues { (id, energy) -> DjFeel(energy, minors[id]) } }
        val events = playback.events(clock.wallMs() - 200L * DAY_MS)
        val local = library.songs("").first()
        val years = library.years()
        // İnternetten dinlenenler de zevki anlatır.
        val others = library.playable((events.mapTo(HashSet()) { it.songId } - local.mapTo(HashSet()) { it.id }).toList())
        return withContext(Dispatchers.Default) {
            val blocked = library.playable(local.map { it.id }).filter { it.neverPlay }.mapTo(HashSet()) { it.id }
            val songs = local.map { DjSong(it.id, it.title, it.artist, null, it.durationMs, it.liked, it.playCount, years[it.id], local = !it.online, blocked = it.missing || it.id in blocked) } +
                others.map { DjSong(it.id, it.title, it.artist, it.artistId, it.durationMs, it.liked, it.playCount, null, local = !it.online, blocked = it.missing || it.neverPlay) }
            DjBrain(songs, events.map { DjPlay(it.songId, it.startedAt, it.listenedMs, it.endReason == "completed") }, clock.wallMs(), ZoneId.systemDefault(), restDays, blend = blend, feels = feels)
        }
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
    }
}
