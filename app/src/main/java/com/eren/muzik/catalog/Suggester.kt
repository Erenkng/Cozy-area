package com.eren.muzik.catalog

import com.eren.muzik.data.db.ArtistInfoDao
import com.eren.muzik.radio.GenreTaste
import com.eren.muzik.radio.ArtistTaste
import com.eren.muzik.core.Clock
import com.eren.muzik.core.TextKey
import com.eren.muzik.stream.SearchTaste
import com.eren.muzik.data.CatalogTrack
import com.eren.muzik.data.LibraryRepo
import com.eren.muzik.data.db.FollowedArtistDao
import com.eren.muzik.data.db.PlaybackDao
import com.eren.muzik.dj.DjPlay
import com.eren.muzik.dj.DjSong
import java.time.Instant
import java.time.ZoneId
import kotlin.math.pow
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Önerilen şarkı ve hangi sanatçıyı dinlediğin için önerildiği. */
data class Suggestion(val track: CatalogTrack, val because: String)

/** [picks] "Senin için seçtiklerimiz", [near] "… dinlediğin için" rafları. */
data class Suggestions(val picks: List<Suggestion> = emptyList(), val near: List<Pair<String, List<CatalogTrack>>> = emptyList())

/**
 * Zevkin ölçülmesi ve adayların sıralanması; ağ yok, zar günden gelir: aynı gün hep aynı öneriler. Sevdiğin sanatçıların
 * çevresindeki şarkılar (dinleyicileri ortak olanlar) toplanır. Birden çok sevdiğinin çevresinde çıkan şarkı öne geçer.
 */
object TasteRank {
    private const val DAY_MS = 24 * 60 * 60 * 1000.0

    /** Zevk bir ayda yarıya iner: dün dinlenen, geçen yaz dinlenenden çok şey söyler. */
    private const val HALF_LIFE_DAYS = 30.0
    private const val SEEDS = 7

    /**
     * Sanatçı ([TextKey.norm]) başına puan. Bitirilen artırır, yarıda kalan az artırır, hemen geçilen düşürür; beğeni ve
     * takip kalıcıdır. Üssü birden küçüktür ki yüz kez dinlenen sanatçı ötekileri bütünüyle bastırmasın.
     */
    fun taste(songs: List<DjSong>, plays: List<DjPlay>, followed: Set<String>, now: Long): Map<String, Double> {
        val rows = plays.groupBy { it.songId }
        val scores = HashMap<String, Double>()
        for (song in songs) {
            val artist = TextKey.norm(song.artist ?: continue)
            val heard = rows[song.id].orEmpty().sumOf { play -> 0.5.pow((now - play.startedAt) / DAY_MS / HALF_LIFE_DAYS) * if (play.skipped) -1.0 else if (play.completed) 1.0 else 0.4 }
            scores.merge(artist, heard + (if (song.liked) 1.5 else 0.0) - (if (song.blocked && !song.local) 2.0 else 0.0), Double::plus)
        }
        for (artist in followed) scores.merge(artist, 3.0, Double::plus)
        return scores.mapValues { (_, score) -> if (score > 0) score.pow(0.6) else score }
    }

    /** Çevresine bakılacak sanatçılar: en sevilenler, son sırada da her gün değişen, daha az dinlediğin biri. */
    fun seeds(taste: Map<String, Double>, names: Map<String, String>, day: Long): List<Pair<String, Double>> {
        val loved = taste.entries.filter { it.value > 0 && it.key in names }.sortedWith(compareByDescending<Map.Entry<String, Double>> { it.value }.thenBy { it.key })
        val lucky = loved.drop(SEEDS).take(20).randomOrNull(Random(day))
        return (loved.take(SEEDS) + listOfNotNull(lucky)).map { names.getValue(it.key) to it.value }
    }

    /**
     * [around] sanatçının çevresindeki şarkılar, yakından uzağa. [known] kitaplıkta olan ya da dinlenmiş şarkıların
     * anahtarları; öneri yeni şeydir. Aynı sanatçıdan en çok iki şarkı, yan yana değil.
     */
    fun rank(seeds: List<Pair<String, Double>>, around: Map<String, List<CatalogTrack>>, taste: Map<String, Double>, known: Set<String>, day: Long, most: Int = 24): Suggestions {
        class Candidate(val track: CatalogTrack) {
            var score = 0.0
            var times = 0
            var best = 0.0
            var from = ""
        }
        val all = LinkedHashMap<String, Candidate>()
        for ((name, weight) in seeds) around[name].orEmpty().filter { it.durationMs == 0L || it.durationMs in 60_000..900_000 }.forEachIndexed { place, track ->
            val key = key(track)
            val artist = TextKey.norm(track.artist)
            if (key in known || (taste[artist] ?: 0.0) < -1) return@forEachIndexed
            val gain = weight / (place + 12)
            val one = all.getOrPut(key) { Candidate(track) }
            one.score += gain
            one.times++
            if (gain > one.best) { one.best = gain; one.from = name }
        }
        val random = Random(day)
        val top = all.values.maxOfOrNull { it.score } ?: return Suggestions()
        val left = all.values.map { one ->
            val artist = TextKey.norm(one.track.artist)
            one to (one.score / top * (1 + 0.35 * (one.times - 1)) + (if ((taste[artist] ?: 0.0) > 0) 0.12 else 0.0) + 0.22 * random.nextDouble())
        }.sortedByDescending { it.second }.map { it.first }.toMutableList()
        val counts = HashMap<String, Int>()
        val picks = ArrayList<Suggestion>()
        while (picks.size < most && left.isNotEmpty()) {
            // Sıradaki en iyi, ama son ikisinin ne sanatçısı ne de geldiği yer: raf tek renk olmasın.
            val recent = picks.takeLast(2)
            val at = left.indexOfFirst { one -> (counts[TextKey.norm(one.track.artist)] ?: 0) < 2 && recent.none { it.track.artist == one.track.artist } && (recent.size < 2 || recent.any { it.because != one.from }) }
                .takeIf { it >= 0 } ?: left.indexOfFirst { (counts[TextKey.norm(it.track.artist)] ?: 0) < 2 }
            if (at < 0) break
            val one = left.removeAt(at)
            counts.merge(TextKey.norm(one.track.artist), 1, Int::plus)
            picks += Suggestion(one.track, one.from)
        }
        val shown = picks.mapTo(HashSet()) { key(it.track) }
        val near = seeds.take(5).shuffled(Random(day + 1)).mapNotNull { (name, _) ->
            around[name].orEmpty().filter { TextKey.norm(it.artist) != TextKey.norm(name) && key(it) !in known && key(it) !in shown }.distinctBy { TextKey.norm(it.artist) }.take(12)
                .takeIf { it.size >= 6 }?.also { tracks -> tracks.mapTo(shown, ::key) }?.let { name to it }
        }.take(2)
        return Suggestions(picks, near)
    }

    fun key(track: CatalogTrack) = key(track.title, track.artist)
    fun key(title: String, artist: String?) = TextKey.norm(title.replace(EXTRA, "")) + "|" + TextKey.norm(artist.orEmpty().split(',', '&').first())

    /** "(feat. …)", "- Remastered 2011": aynı şarkının başka yazılışı yeni sayılmasın. */
    private val EXTRA = Regex("\\s*[(\\[].*?[)\\]]|\\s+-\\s+.*(remaster|version|edit|mix|live).*$", RegexOption.IGNORE_CASE)
}

/** Türlerin sırası: indirdiklerin, kitaplığın, dinlediklerin ve sanatçıların bilinen türleri. İnternet gerekmez. */
suspend fun genreTaste(library: LibraryRepo, playback: PlaybackDao, info: ArtistInfoDao, follows: FollowedArtistDao, now: Long): GenreTaste {
    val plays = playback.events(now - 200L * 24 * 60 * 60 * 1000).map { DjPlay(it.songId, it.startedAt, it.listenedMs, it.endReason == "completed") }
    val local = library.songs("").first()
    val others = library.playable((plays.mapTo(HashSet()) { it.songId } - local.mapTo(HashSet()) { it.id }).toList())
    val songs = local.map { DjSong(it.id, it.title, it.artist, liked = it.liked, local = !it.online) } + others.map { DjSong(it.id, it.title, it.artist, liked = it.liked, local = !it.online) }
    val traits = info.traits().associateBy { TextKey.norm(it.name) }
    return withContext(Dispatchers.Default) {
        val taste = TasteRank.taste(songs, plays, follows.observe().first().mapTo(HashSet()) { it.nameKey }, now)
        GenreTaste.of(
            songs.filter { it.artist != null }.groupBy { TextKey.norm(it.artist!!) }.map { (key, own) ->
                // İndirilen şarkı bilerek seçilmiştir; çok şarkısı olan sanatçı ötekileri ezmesin.
                val weight = own.count { it.local }.toDouble().pow(0.7) + 1.4 * (taste[key] ?: 0.0).coerceAtLeast(0.0)
                ArtistTaste(own.first().artist!!, weight, traits[key]?.place, traits[key]?.genres?.lines().orEmpty(), own.take(8).map { it.title })
            },
        )
    }
}

/** Aramada sevilenleri öne almak için: sanatçıların payı ve bildiğin şarkılar. Yalnız telefondaki bilgiden. */
suspend fun searchTaste(library: LibraryRepo, playback: PlaybackDao, follows: FollowedArtistDao, now: Long): SearchTaste {
    val plays = playback.events(now - 200L * 24 * 60 * 60 * 1000).map { DjPlay(it.songId, it.startedAt, it.listenedMs, it.endReason == "completed") }
    val local = library.songs("").first()
    val others = library.playable((plays.mapTo(HashSet()) { it.songId } - local.mapTo(HashSet()) { it.id }).toList())
    val songs = local.map { DjSong(it.id, it.title, it.artist, liked = it.liked, playCount = it.playCount, local = !it.online) } +
        others.map { DjSong(it.id, it.title, it.artist, liked = it.liked, playCount = it.playCount, local = !it.online, blocked = it.neverPlay) }
    return withContext(Dispatchers.Default) {
        val taste = TasteRank.taste(songs, plays, follows.observe().first().mapTo(HashSet()) { it.nameKey }, now)
        // Kitaplıkta duran sanatçı hiç dinlenmemiş olsa da tanıdıktır.
        val have = songs.filter { it.local && it.artist != null }.groupingBy { TextKey.norm(it.artist!!) }.eachCount()
        val whole = (taste.keys + have.keys).associateWith { key -> (taste[key] ?: 0.0) + 0.5 * (have[key] ?: 0).toDouble().pow(0.5) }.filterValues { it > 0 }
        val most = whole.values.maxOrNull() ?: 1.0
        SearchTaste(
            whole.mapValues { (_, score) -> (score / most).pow(0.5) },
            songs.filter { !it.blocked && (it.liked || it.playCount >= 3) }.mapTo(HashSet()) { SearchTaste.key(it.title, it.artist) },
        )
    }
}

/** Ana sayfanın önerileri. Hesap telefondadır; katalogdan yalnız sanatçı adıyla o sanatçının çevresi istenir. */
class Suggester(private val library: LibraryRepo, private val playback: PlaybackDao, private val catalog: CatalogRepo, private val follows: FollowedArtistDao, private val clock: Clock) {
    private val _found = MutableStateFlow(Suggestions())
    val found: StateFlow<Suggestions> = _found
    private val turn = Mutex()
    private var doneDay = -1L

    /** Günde bir kez; gün değişince ya da hiç bulunamadıysa yeniden. */
    suspend fun find() = turn.withLock {
        val now = clock.wallMs()
        val day = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
        if (doneDay == day && _found.value.picks.isNotEmpty()) return@withLock
        val plays = playback.events(now - 200L * 24 * 60 * 60 * 1000).map { DjPlay(it.songId, it.startedAt, it.listenedMs, it.endReason == "completed") }
        val local = library.songs("").first()
        val others = library.playable((plays.mapTo(HashSet()) { it.songId } - local.mapTo(HashSet()) { it.id }).toList())
        val songs = local.map { DjSong(it.id, it.title, it.artist, liked = it.liked, local = !it.online) } + others.map { DjSong(it.id, it.title, it.artist, liked = it.liked, local = !it.online, blocked = it.neverPlay) }
        val followed = follows.observe().first()
        val names = songs.mapNotNull { it.artist }.associateBy(TextKey::norm) + followed.associate { it.nameKey to it.name }
        var taste = withContext(Dispatchers.Default) { TasteRank.taste(songs, plays, followed.mapTo(HashSet()) { it.nameKey }, now) }
        // Henüz geçmiş yok: kitaplıkta en çok şarkısı olanlar.
        if (taste.values.none { it > 0 }) taste = songs.mapNotNull { it.artist?.let(TextKey::norm) }.groupingBy { it }.eachCount().mapValues { it.value.toDouble().pow(0.6) }
        val seeds = TasteRank.seeds(taste, names, day)
        val around = seeds.mapNotNull { (name, _) ->
            val number = catalog.artistShelf(name)?.id?.substringAfterLast('-') ?: return@mapNotNull null
            catalog.load("deezer/${DeezerCatalog.RADIO}$number", online = true)?.second?.let { name to it }
        }.toMap()
        if (around.isEmpty()) return@withLock
        val known = songs.mapTo(HashSet()) { TasteRank.key(it.title, it.artist) }
        _found.value = withContext(Dispatchers.Default) { TasteRank.rank(seeds, around, taste, known, day) }
        doneDay = day
    }
}
