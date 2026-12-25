package com.eren.muzik.pc.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.eren.muzik.R
import com.eren.muzik.data.CollectionType
import com.eren.muzik.data.DownloadRequest
import com.eren.muzik.data.EnqueueResult
import com.eren.muzik.data.OnlineUri
import com.eren.muzik.data.SongListItem
import com.eren.muzik.pc.PcContainer
import com.eren.muzik.pc.audio.fileOf
import com.eren.muzik.player.PlayContext
import com.eren.muzik.player.PlaybackProblem
import com.eren.muzik.player.ProblemKind
import com.eren.muzik.radio.RadioSeed
import com.eren.muzik.core.TitleRules
import com.eren.muzik.youtube.YouTubeVideo
import java.awt.Desktop
import java.io.File
import java.io.IOException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Açılabilen sayfalar. */
sealed interface Place {
    /** Kitaplık: yan yana sütunlar. Uygulama burada açılır. */
    data object Columns : Place
    data object Home : Place

    /** Albümlerin kapak akışı. */
    data object Flow : Place
    data object Map : Place
    data object Search : Place
    data object Radio : Place
    data object Dj : Place
    data object Downloads : Place
    data object Phone : Place
    data object Settings : Place
    data class Collection(val type: CollectionType, val id: String) : Place

    /** Katalogdaki liste, albüm ya da sanatçı. */
    data class Chart(val id: String) : Place
    data class YouTubeList(val id: String, val title: String) : Place

    /** Günün karışımlarından biri. */
    data class Mix(val id: String) : Place
}

/** Kısa bildirim; [action] varsa düğmesi de olur. */
class Notice(val text: String, val label: String? = null, val action: (() -> Unit)? = null)

/** Pencerenin durumu ve sayfaların ortak işleri. */
class Shell(val app: PcContainer) {
    private val stack = mutableStateListOf<Place>(Place.Columns)
    private var at by mutableIntStateOf(0)
    val place: Place get() = stack[at]
    val canBack get() = at > 0
    val canForward get() = at < stack.lastIndex

    val columns = ColumnsState()

    /** Kapak akışında karşıda duran albümün yeri. */
    var flowAt = -1

    /** Her yerin üstünde açılan arama kutusu. */
    var finding by mutableStateOf(false)

    /** Dar yan pencere. */
    var mini by mutableStateOf(false)

    /** Yan pencere öteki pencerelerin üstünde dursun mu? */
    var onTop by mutableStateOf(false)

    /** Şarkı bütün pencerede: kapak ve akan sözler. */
    var stage by mutableStateOf(false)
    var queueOpen by mutableStateOf(false)
    var notice by mutableStateOf<Notice?>(null)
        private set

    /** Listeye eklenecek şarkılar; doluysa sorusu ekrandadır. */
    var adding by mutableStateOf<List<Long>?>(null)
    var query by mutableStateOf("")

    fun open(to: Place) {
        stage = false
        if (to == place) return
        while (stack.lastIndex > at) stack.removeAt(stack.lastIndex)
        stack.add(to)
        if (stack.size > 60) stack.removeAt(0)
        at = stack.lastIndex
    }

    fun back() {
        if (stage) stage = false else if (canBack) at--
    }

    fun forward() {
        if (canForward) at++
    }

    fun find() {
        finding = true
    }

    fun tell(text: String, label: String? = null, action: (() -> Unit)? = null) {
        val fresh = Notice(text, label, action)
        notice = fresh
        app.scope.launch {
            delay(if (action == null) 3_500 else 6_000)
            if (notice === fresh) notice = null
        }
    }

    fun dismiss() {
        notice = null
    }

    fun text(id: Int, vararg args: Any?): String = app.resources.getString(id, *args)

    fun explain(problem: PlaybackProblem) = tell(
        text(
            when (problem.kind) {
                ProblemKind.MISSING -> R.string.problem_missing
                ProblemKind.UNSUPPORTED -> R.string.pc_problem_unsupported
                ProblemKind.BROKEN -> R.string.problem_broken
                ProblemKind.OFFLINE -> R.string.problem_offline
                ProblemKind.ONLINE_BUSY -> R.string.problem_online_busy
                ProblemKind.ONLINE_GONE -> R.string.problem_online_gone
                ProblemKind.ONLINE_NO_MATCH -> R.string.problem_online_no_match
                ProblemKind.ONLINE_ENGINE -> R.string.problem_online_engine
                ProblemKind.ONLINE_FAILED -> R.string.problem_online_failed
            },
            problem.title,
        ),
    )

    // Kitaplıktaki şarkılar

    fun play(list: List<SongListItem>, tapped: SongListItem, from: PlayContext) = app.player.play(list.map { it.id }, tapped.id, from)

    fun queue(ids: List<Long>) {
        app.player.addToQueue(ids)
        tell(if (ids.size == 1) text(R.string.added_to_queue) else text(R.string.added_count_to_queue, ids.size))
    }

    fun like(id: Long) {
        app.scope.launch { app.library.toggleLiked(id) }
    }

    fun mixFrom(id: Long, title: String) {
        app.radio.start(RadioSeed.Song(id, title))
        tell(text(R.string.radio_working, title))
    }

    fun openArtistOf(songId: Long) = go(songId) { it.artistId?.let { id -> Place.Collection(CollectionType.ARTIST, id.toString()) } }
    fun openAlbumOf(songId: Long) = go(songId) { it.albumId?.let { id -> Place.Collection(CollectionType.ALBUM, id.toString()) } }

    private fun go(songId: Long, to: (com.eren.muzik.data.PlayableSong) -> Place?) {
        app.scope.launch { app.library.song(songId).first()?.let(to)?.let(::open) }
    }

    /** Dosyanın durduğu klasörü açar. */
    fun showFile(songId: Long) {
        app.scope.launch {
            val file = app.library.song(songId).first()?.let { fileOf(it.mediaUri) } ?: return@launch
            try {
                if (com.eren.muzik.pc.audio.Tools.WINDOWS) ProcessBuilder("explorer.exe", "/select,${file.path}").start() else Desktop.getDesktop().open(file.parentFile)
            } catch (_: IOException) {
            } catch (_: UnsupportedOperationException) {
            }
        }
    }

    // Çevrimiçi şarkılar

    private fun withSongs(videos: List<YouTubeVideo>, action: suspend (List<Long>, List<YouTubeVideo>) -> Unit) {
        val playable = videos.filter { it.available }.ifEmpty { return }
        app.scope.launch {
            val ids = app.onlineSongs.save(playable)
            action(ids, playable)
            app.onlineSongs.smallCovers(playable, ids)
        }
    }

    fun playOnline(videos: List<YouTubeVideo>, tapped: YouTubeVideo, source: String?) = withSongs(videos) { ids, playable -> app.player.play(ids, ids[playable.indexOf(tapped)], PlayContext("youtube", source)) }
    fun shuffleOnline(videos: List<YouTubeVideo>, source: String?) = withSongs(videos) { ids, _ -> app.player.shuffleAll(ids, PlayContext("youtube", source)) }
    fun queueOnline(videos: List<YouTubeVideo>) = withSongs(videos) { ids, _ -> queue(ids) }
    fun likeOnline(video: YouTubeVideo) = withSongs(listOf(video)) { ids, _ -> app.library.toggleLiked(ids.single()); tell(text(R.string.liked_done)) }
    fun listOnline(video: YouTubeVideo) = withSongs(listOf(video)) { ids, _ -> adding = ids }
    fun mixOnline(video: YouTubeVideo) {
        app.radio.start(RadioSeed.Video(video))
        tell(text(R.string.radio_working, video.title))
    }

    fun download(videos: List<YouTubeVideo>) {
        if (videos.isEmpty()) return
        app.scope.launch {
            // Katalog şarkısının satırı indirmeden önce açılır; temiz adı ve kapağı oradan gelir.
            val ids = app.onlineSongs.save(videos)
            val results = videos.mapIndexed { i, video ->
                val catalog = OnlineUri.isCatalog(video.id)
                if (catalog && app.library.song(ids[i]).first()?.online == false) EnqueueResult.ALREADY_OWNED
                else app.downloads.enqueue(DownloadRequest(video.id, if (catalog) video.title else TitleRules.clean(video.title), video.channel, video.thumbnail))
            }
            if (EnqueueResult.ADDED in results) app.startDownloads()
            tell(text(if (EnqueueResult.ADDED in results) R.string.added_to_downloads else R.string.pc_already))
        }
    }

    /** Çevrimiçi satırın indirilebilir hali. */
    fun downloadSongs(songs: List<SongListItem>) = download(songs.mapNotNull { song ->
        song.onlineKey?.let { key -> YouTubeVideo(key, song.title, song.artist, if (OnlineUri.isCatalog(key)) null else "https://i.ytimg.com/vi/$key/mqdefault.jpg", song.durationMs, album = song.album) }
    })

    fun addFolder(folder: File) {
        app.scope.launch {
            app.pc.setFolders((app.pc.folders.first().filter { it != com.eren.muzik.pc.PcSettings.DEFAULT || it.isDirectory } + folder).distinct())
            app.rescan()
        }
    }
}
