package com.eren.muzik.car

import com.eren.muzik.radio.GenreTaste
import android.content.Context
import android.os.Bundle
import androidx.annotation.DrawableRes
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaConstants
import com.eren.muzik.R
import com.eren.muzik.catalog.CatalogRepo
import com.eren.muzik.core.Clock
import com.eren.muzik.core.TextKey
import com.eren.muzik.data.CollectionRepo
import com.eren.muzik.data.CollectionRow
import com.eren.muzik.data.CollectionType
import com.eren.muzik.data.DailyMixes
import com.eren.muzik.data.LibraryRepo
import com.eren.muzik.data.Mix
import com.eren.muzik.data.PlayRow
import com.eren.muzik.data.SmartList
import com.eren.muzik.data.SongListItem
import com.eren.muzik.data.title
import com.eren.muzik.dj.Dj
import com.eren.muzik.player.PlayContext
import com.eren.muzik.player.PlayerConnection
import com.eren.muzik.radio.Radio
import com.eren.muzik.radio.RadioSeed
import com.eren.muzik.stream.OnlineSongs
import com.eren.muzik.stream.toVideo
import com.eren.muzik.youtube.YouTubeVideo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId

/** Araç ekranının uygulamadan istedikleri. */
class CarSources(
    val library: LibraryRepo,
    val collections: CollectionRepo,
    val plays: suspend () -> List<PlayRow>,
    val catalog: CatalogRepo,
    val onlineSongs: OnlineSongs,
    val connection: PlayerConnection,
    val dj: () -> Dj,
    val radio: () -> Radio,
    val online: suspend () -> Boolean,
    /** Türlerin sana göre sırası; henüz hesaplanmadıysa null. */
    val genres: () -> GenreTaste?,
    /** Uygulama kapalıysa DJ'in açtığı bağlantı bırakılır. */
    val settled: () -> Unit,
)

/**
 * Android Auto'daki uygulama. Araçta ekranı araç çizer; buradan dört sekme, kartlar ve resimleri verilir. Yolda az
 * dokunuşla çalsın diye karışımlar, türler ve DJ tek dokunuşla başlar, listelerin başında "Karışık çal" durur. Yerel
 * listeler internetsiz de açılır ve çalar.
 */
@OptIn(UnstableApi::class)
class CarLibrary(private val context: Context, private val from: CarSources, private val art: CarArt, private val scope: CoroutineScope, private val clock: Clock) {
    private val resources get() = context.resources
    private val queue get() = from.connection.queueState.value

    /** Aramada çıkan katalog şarkıları; dokununca çalınabilsin diye. */
    private var found = emptyMap<String, YouTubeVideo>()
    private var lastSearch = "" to emptyList<MediaItem>()

    fun root(): MediaItem = folder(ROOT, resources.getString(R.string.app_name), null, null, extras = Bundle())

    /** Bilinmeyen liste için null. */
    suspend fun children(parent: String): List<MediaItem>? = withContext(Dispatchers.IO) {
        when (val list = CarId.restore(parent)?.list ?: return@withContext null) {
            ROOT -> listOf(
                tab(HOME, R.string.tab_home, R.drawable.ic_home), tab(MIX, R.string.radio_name, R.drawable.ic_smart),
                tab(LISTS, R.string.section_playlists, R.drawable.ic_list), tab(LIBRARY, R.string.tab_library, R.drawable.ic_library),
            )
            HOME -> home()
            MIX -> genres()
            LISTS -> lists()
            LIBRARY -> library()
            ALBUMS -> from.collections.albums.first().take(MOST).map { row(CollectionType.ALBUM, it, R.drawable.ic_library) }
            ARTISTS -> from.collections.artists.first().take(MOST).map { row(CollectionType.ARTIST, it, R.drawable.ic_headphones) }
            FOLDERS -> from.collections.folders.first().take(MOST).map { row(CollectionType.FOLDER, it, R.drawable.ic_folder) }
            else -> {
                val songs = songs(list) ?: return@withContext null
                val shuffle = play(CarId(SHUFFLE + list), resources.getString(R.string.play_mixed), null, art.plain("karisik", R.drawable.ic_shuffle))
                if (songs.first.size < 2) songs.first.map { song(it, list) } else listOf(shuffle) + songs.first.take(MOST).map { song(it, list) }
            }
        }
    }

    private suspend fun home(): List<MediaItem> = buildList {
        val now = queue.current?.let { from.library.song(it.songId).first() }
        val start = resources.getString(R.string.car_start)
        add(play(CarId(DJ), resources.getString(R.string.dj), resources.getString(R.string.dj_card), art.dj(now?.coverColor), start))
        add(play(CarId(SHUFFLE + ALL), resources.getString(R.string.shuffle_everything), null, art.action("karistir", BLUE, R.drawable.ic_shuffle), start))
        if (now != null && from.online()) add(play(CarId(RADIO), resources.getString(R.string.radio_from_playing), now.title, art.stack(listOfNotNull(now.coverKey?.let { it to now.coverColor })) ?: art.action("mix", now.coverColor, R.drawable.ic_smart), start))
        mixes().forEach { mix -> add(play(CarId(MIX_OF + mix.id), mix.title(resources), null, art.stack(mix.songs.mapNotNull { song -> song.coverKey?.let { it to song.coverColor } }) ?: art.action("mix", null, R.drawable.ic_smart), resources.getString(R.string.for_you))) }
        from.library.recentlyPlayed().first().take(SHELF).forEach { add(song(it, PLAYED, resources.getString(R.string.context_played))) }
    }

    private fun genres(): List<MediaItem> = resources.getStringArray(R.array.radio_genres).let { names -> (from.genres()?.order ?: names.indices.toList()).map { i -> play(CarId("$GENRE$i"), names[i], null, art.genre(i)) } }

    private suspend fun lists(): List<MediaItem> = buildList {
        val own = resources.getString(R.string.section_playlists)
        val smart = resources.getString(R.string.kind_smart)
        val liked = from.collections.likedCount.first()
        add(folder(COLLECTION + CollectionType.LIKED.dbName + "|", resources.getString(R.string.liked_songs), count(liked), art.liked(), own))
        from.collections.playlists.first().take(MOST).forEach { list ->
            add(folder("$COLLECTION${CollectionType.PLAYLIST.dbName}|${list.id}", list.name, count(list.count), art.collage(list.covers.map { it.coverKey }) ?: art.plain("liste", R.drawable.ic_list), own))
        }
        SmartList.entries.forEach { list ->
            val songs = from.collections.songs(CollectionType.SMART, list.name).first()
            if (songs.isNotEmpty()) add(folder("$COLLECTION${CollectionType.SMART.dbName}|${list.name}", resources.getString(list.title), count(songs.size), art.collage(songs.mapNotNull { it.coverKey }) ?: art.plain("akilli", R.drawable.ic_smart), smart))
        }
    }

    private fun library(): List<MediaItem> = listOf(
        folder(ALL, resources.getString(R.string.context_all), null, art.icon(R.drawable.ic_note)),
        folder(ALBUMS, resources.getString(R.string.section_albums), null, art.icon(R.drawable.ic_grid), browse = GRID),
        folder(ARTISTS, resources.getString(R.string.section_artists), null, art.icon(R.drawable.ic_headphones), browse = GRID),
        folder(FOLDERS, resources.getString(R.string.section_folders), null, art.icon(R.drawable.ic_folder)),
        folder(PLAYED, resources.getString(R.string.context_played), null, art.icon(R.drawable.ic_refresh)),
    )

    /** Listenin şarkıları ve sıranın bağlamı; liste bilinmiyorsa null. */
    private suspend fun songs(list: String): Pair<List<SongListItem>, PlayContext>? = when {
        list == ALL -> from.library.songs("").first() to PlayContext("all")
        list == PLAYED -> from.library.recentlyPlayed().first() to PlayContext("played")
        list.startsWith(SEARCH) -> from.library.songs(list.removePrefix(SEARCH)).first() to PlayContext("search", list.removePrefix(SEARCH))
        list.startsWith(MIX_OF) -> mixes().find { it.id == list.removePrefix(MIX_OF) }?.let { it.songs to PlayContext("mix") }
        list.startsWith(COLLECTION) -> {
            val (type, id) = list.removePrefix(COLLECTION).let { it.substringBefore('|') to it.substringAfter('|') }
            CollectionType.of(type)?.let { from.collections.songs(it, id).first() to PlayContext(type, id.ifEmpty { null }) }
        }
        else -> null
    }?.let { (songs, context) -> songs.filter { !it.missing } to context }

    private var mixesOf: Pair<LocalDate, List<Mix>>? = null

    /** Gün içinde bir kez kurulur; telefondaki karışımların aynısı. */
    private suspend fun mixes(): List<Mix> {
        val today = LocalDate.now(ZoneId.systemDefault())
        mixesOf?.takeIf { it.first == today && it.second.isNotEmpty() }?.let { return it.second }
        return DailyMixes.of(from.library.songs("").first(), from.plays(), clock.wallMs(), ZoneId.systemDefault(), from.library.years(), from.library.moods()).also { mixesOf = today to it }
    }

    /** Telefondakiler, internet varsa arkasından katalogdakiler. */
    suspend fun search(text: String): List<MediaItem> = withContext(Dispatchers.IO) {
        val query = text.trim()
        if (query.isEmpty()) return@withContext emptyList()
        if (lastSearch.first == query) return@withContext lastSearch.second
        val local = from.library.songs(query).first().filter { !it.missing }.take(SHELF * 2)
        val videos = if (!from.online()) emptyList() else try {
            from.catalog.search(query).tracks.take(SHELF * 2).map { it.toVideo() }
        } catch (_: IOException) {
            emptyList()
        }
        found = videos.associateBy { it.id }
        val phone = resources.getString(R.string.search_local)
        val web = resources.getString(R.string.online)
        val items = local.map { song(it, SEARCH + query, phone) } +
            videos.map { video -> play(CarId(ONLINE + video.id), video.title, video.channel, art.plain("cevrimici", R.drawable.ic_cloud), web) }
        lastSearch = query to items
        items
    }

    /**
     * Araçta dokunulan öğe ya da söylenen söz. Listeyse oynatıcıya yüklenecekler ve başlangıç yeri; DJ ve mix kendi
     * sırasını kurar, o zaman null.
     */
    suspend fun open(item: MediaItem): Pair<List<MediaItem>, Int>? {
        item.requestMetadata.searchQuery?.let { return say(it) }
        val id = CarId.restore(item.mediaId) ?: return null
        val list = id.list
        return when {
            list == DJ -> null.also { scope.launch { from.dj().start(); delay(SETTLE_MS); from.settled() } }
            list == RADIO -> null.also { queue.current?.let { now -> from.radio().start(RadioSeed.Song(now.songId, from.library.song(now.songId).first()?.title.orEmpty())) } }
            list.startsWith(GENRE) -> null.also {
                val at = list.removePrefix(GENRE).toIntOrNull() ?: return null
                val name = resources.getStringArray(R.array.radio_genres).getOrNull(at) ?: return null
                from.radio().start(RadioSeed.Text(name, resources.getStringArray(R.array.radio_genre_searches)[at]))
            }
            list.startsWith(ONLINE) -> {
                val video = found[list.removePrefix(ONLINE)] ?: return null
                from.onlineSongs.save(listOf(video)).let { from.connection.arrange(it, it.single(), PlayContext("youtube"), shuffle = false) }
            }
            list.startsWith(SHUFFLE) -> songs(list.removePrefix(SHUFFLE))?.let { (songs, context) -> from.connection.arrange(songs.map { it.id }, null, context, shuffle = true) }
            // Karışım zaten dizilidir, baştan sırayla çalar.
            list.startsWith(MIX_OF) -> songs(list)?.let { (songs, context) -> from.connection.arrange(songs.map { it.id }, songs.firstOrNull()?.id ?: return null, context, shuffle = false) }
            else -> songs(list)?.let { (songs, context) -> from.connection.arrange(songs.map { it.id }, id.song, context, shuffle = id.song == null || queue.shuffle) }
        }
    }

    /** "… çal": önce kendi listen, sonra sanatçı ve şarkı; telefonda yoksa YouTube'dan mix. Boş söz kitaplığı karıştırır. */
    private suspend fun say(text: String): Pair<List<MediaItem>, Int>? {
        val wanted = TextKey.norm(text)
        if (wanted.isEmpty()) return open(playing(CarId(SHUFFLE + ALL)))
        from.collections.playlists.first().find { TextKey.norm(it.name) == wanted }?.let { return open(playing(CarId("$SHUFFLE$COLLECTION${CollectionType.PLAYLIST.dbName}|${it.id}"))) }
        from.collections.artists.first().find { TextKey.norm(it.title) == wanted }?.let { return open(playing(CarId("$SHUFFLE$COLLECTION${CollectionType.ARTIST.dbName}|${it.id}"))) }
        val local = from.library.songs(text).first().filter { !it.missing }
        if (local.isNotEmpty()) return from.connection.arrange(local.map { it.id }, local.first().id, PlayContext("search", text), shuffle = false)
        from.radio().start(RadioSeed.Text(text))
        return null
    }

    private fun playing(id: CarId) = MediaItem.Builder().setMediaId(id.save()).build()

    private fun count(songs: Int) = resources.getQuantityString(R.plurals.song_count, songs, songs)

    private fun tab(id: String, name: Int, @DrawableRes icon: Int) = folder(
        id, resources.getString(name), null, art.icon(icon),
        browse = if (id == LIBRARY) ICON_LIST else if (id == LISTS) GRID else LIST, plays = if (id == HOME || id == MIX) GRID else LIST,
    )

    private fun row(type: CollectionType, row: CollectionRow, @DrawableRes icon: Int) =
        folder("$COLLECTION${type.dbName}|${row.id}", row.title, row.subtitle ?: count(row.count), art.cover(row.coverKey) ?: art.plain(type.dbName, icon))

    private fun folder(list: String, title: String, detail: String?, image: android.net.Uri?, group: String? = null, browse: Int = LIST, plays: Int = LIST, extras: Bundle = Bundle()): MediaItem {
        extras.putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_BROWSABLE, browse)
        extras.putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_PLAYABLE, plays)
        return item(CarId(list), title, detail, image, group, extras, opens = true)
    }

    private fun play(id: CarId, title: String, detail: String?, image: android.net.Uri?, group: String? = null) = item(id, title, detail, image, group, Bundle(), opens = false)

    private fun song(song: SongListItem, list: String, group: String? = null) =
        play(CarId(list, song.id), song.title, song.artist ?: resources.getString(R.string.unknown_artist), art.cover(song.coverKey) ?: art.plain("sarki", R.drawable.ic_note), group)

    private fun item(id: CarId, title: String, detail: String?, image: android.net.Uri?, group: String?, extras: Bundle, opens: Boolean): MediaItem {
        if (group != null) extras.putString(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_GROUP_TITLE, group)
        val about = MediaMetadata.Builder().setTitle(title).setSubtitle(detail).setArtist(detail).setArtworkUri(image).setIsBrowsable(opens).setIsPlayable(!opens).setExtras(extras).build()
        return MediaItem.Builder().setMediaId(id.save()).setMediaMetadata(about).build()
    }

    companion object {
        const val ROOT = "kok"
        internal const val HOME = "ana"
        internal const val MIX = "mix"
        internal const val LISTS = "listeler"
        internal const val LIBRARY = "kitaplik"
        internal const val ALL = "hepsi"
        internal const val PLAYED = "son"
        internal const val DJ = "dj"
        internal const val RADIO = "calandan"
        internal const val GENRE = "tur|"
        internal const val SHUFFLE = "karisik|"
        internal const val COLLECTION = "liste|"
        private const val ALBUMS = "albumler"
        private const val ARTISTS = "sanatcilar"
        private const val FOLDERS = "klasorler"
        private const val MIX_OF = "karisim|"
        private const val SEARCH = "ara|"
        private const val ONLINE = "ag|"

        private const val LIST = MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM
        private const val GRID = MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_GRID_ITEM
        private const val ICON_LIST = MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_CATEGORY_LIST_ITEM

        /** Araç uzun listeyi zaten yolda kısaltır; resimlerle birlikte hepsini taşımak ekranı bekletir. */
        private const val MOST = 300
        private const val SHELF = 8

        /** DJ kartı çalan şarkının renginde, yanındaki hep mavi: ikisi karışmasın. */
        private const val BLUE = 0xFF2B7FC4.toInt()
        private const val SETTLE_MS = 2_500L
    }
}
