package com.eren.muzik.ui.youtube

import androidx.compose.runtime.CompositionLocalProvider
import com.eren.muzik.ui.components.LocalSongColor
import com.eren.muzik.ui.components.MeshColors
import com.eren.muzik.ui.components.SheetLine
import com.eren.muzik.ui.components.SongSheetBody
import com.eren.muzik.ui.player.formatTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.eren.muzik.ui.components.SongSheet
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eren.muzik.R
import com.eren.muzik.catalog.FreeSource
import com.eren.muzik.data.OnlineUri
import com.eren.muzik.net.Http
import com.eren.muzik.youtube.YouTubeVideo

/** Tek video: ne olduğu, nereden geldiği, indir. [video] verilmişse sorulmaz; bağlantıdan geldiyse ayrıntısı getirilir. */
@Composable
fun VideoSheet(
    videoId: String,
    video: YouTubeVideo?,
    playlistId: String?,
    viewModel: YouTubeViewModel,
    onPlay: (YouTubeVideo) -> Unit,
    onQueue: (YouTubeVideo) -> Unit,
    onMix: (YouTubeVideo) -> Unit,
    onCovers: (YouTubeVideo) -> Unit,
    onDownload: (YouTubeVideo) -> Unit,
    onLike: (YouTubeVideo) -> Unit,
    onPlaylist: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val loaded by produceState(video, videoId) {
        viewModel.warmUp()
        if (value == null) value = viewModel.video(videoId)
    }
    val browser = LocalUriHandler.current
    val have by viewModel.have.collectAsStateWithLifecycle()
    val pending by viewModel.pending.collectAsStateWithLifecycle()
    // Panel şarkının kendi resminin renginde.
    val color by produceState<Int?>(null, loaded?.thumbnail) {
        value = loaded?.thumbnail?.let { viewModel.thumbnail(it) }?.let { file -> withContext(Dispatchers.IO) { MeshColors.read(file, 4)?.first() } }
    }
    CompositionLocalProvider(LocalSongColor provides (color ?: LocalSongColor.current)) {
        SongSheet(onDismiss) {
            val shown = loaded
            if (shown == null) {
                Column(Modifier.navigationBarsPadding().padding(20.dp, 0.dp, 20.dp, 24.dp), Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.video_loading))
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                return@SongSheet
            }
            val waiting = videoId in pending
            val free = FreeSource.of(videoId)
            val owned = have(shown) && !waiting
            SongSheetBody(
                title = shown.shownTitle(),
                subtitle = shown.channel.orEmpty(),
                note = listOfNotNull(sourceName(videoId)?.takeIf { free != null } ?: shown.album ?: stringResource(R.string.youtube), shown.durationMs?.let(::formatTime)).joinToString(" · "),
                lines = listOfNotNull(
                    SheetLine(R.drawable.ic_play, stringResource(if (shown.available) R.string.listen else R.string.video_unavailable), shown.available) { onPlay(shown) },
                    SheetLine(R.drawable.ic_queue_add, stringResource(R.string.queue_video), shown.available) { onQueue(shown) },
                    SheetLine(R.drawable.ic_smart, stringResource(R.string.radio_from_song), shown.available) { onMix(shown) },
                    // Video adı şarkı adı değildir; katalogdaki öyledir.
                    if (OnlineUri.isCatalog(videoId)) SheetLine(R.drawable.ic_search, stringResource(R.string.covers_find)) { onCovers(shown) } else null,
                    SheetLine(
                        if (owned) R.drawable.ic_check else R.drawable.ic_download,
                        stringResource(if (owned) R.string.on_phone else if (waiting) R.string.song_downloading else R.string.download), shown.available && !owned && !waiting,
                    ) { onDownload(shown) },
                    SheetLine(R.drawable.ic_heart, stringResource(R.string.like_toggle), shown.available) { onLike(shown) },
                    if (playlistId == null) null else SheetLine(R.drawable.ic_playlist_add, stringResource(R.string.open_whole_list)) { onPlaylist(playlistId) },
                    SheetLine(R.drawable.ic_forward, stringResource(if (free == FreeSource.AUDIUS) R.string.open_audius else if (free == FreeSource.JAMENDO) R.string.open_jamendo else R.string.open_youtube)) {
                        browser.openUri(
                            if (free == FreeSource.AUDIUS) "https://audius.co/search?query=" + Http.encode("${shown.channel.orEmpty()} ${shown.title}")
                            else if (free == FreeSource.JAMENDO) "https://www.jamendo.com/track/${videoId.substringAfter('/')}"
                            else if (OnlineUri.isCatalog(videoId)) "https://www.youtube.com/results?search_query=" + Http.encode("${shown.channel.orEmpty()} ${shown.title}")
                            else "https://www.youtube.com/watch?v=$videoId",
                        )
                    },
                ),
                facts = emptyList(), factsOpen = false,
                cover = { Thumbnail(shown, viewModel::thumbnail, it) },
            )
        }
    }
}
