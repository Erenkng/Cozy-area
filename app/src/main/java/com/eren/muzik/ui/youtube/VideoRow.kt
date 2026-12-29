package com.eren.muzik.ui.youtube

import com.eren.muzik.ui.components.Cover
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.eren.muzik.ui.components.WaitingRing
import com.eren.muzik.ui.components.SwipeRow
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.eren.muzik.R
import com.eren.muzik.catalog.FreeSource
import com.eren.muzik.core.TitleRules
import com.eren.muzik.data.OnlineUri
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.player.formatTime
import com.eren.muzik.ui.theme.CoverShape
import com.eren.muzik.youtube.YouTubeProblem
import com.eren.muzik.youtube.YouTubeVideo
import java.io.File
import java.time.LocalTime

/** YouTube'dan geldiği yazan video satırı. Kütüphane satırı gibi kare kapaklıdır; sağda indirme düğmesi. */
@Composable
fun VideoRow(
    video: YouTubeVideo,
    loadThumbnail: suspend (String) -> File?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** Verilirse satır çekilebilir ve basılı tutulunca paneli açılır. */
    swipe: VideoSwipe? = null,
    /** Kitaplıktaki kapağı; verilirse küçük resmin yerine geçer. */
    cover: Pair<String, Int?>? = null,
    trailing: @Composable () -> Unit,
) = SwipeRow(swipe != null && swipe.enabled && video.available, liked = false, { swipe?.onQueue(video) }, { swipe?.onLike(video) }, modifier) { Row(
    Modifier.fillMaxWidth().combinedClickable(
        enabled = video.available,
        onLongClickLabel = stringResource(R.string.song_menu).takeIf { swipe != null },
        onLongClick = swipe?.let { { it.onMenu(video) } },
        onClick = onClick,
    ).heightIn(min = 64.dp).padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
        .alpha(if (video.available) 1f else 0.45f),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    if (cover == null) Thumbnail(video, loadThumbnail, Modifier.size(50.dp)) else Cover(cover.first, cover.second, Modifier.size(50.dp))
    Column(Modifier.weight(1f)) {
        Text(
            video.shownTitle(),
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            if (video.available) listOfNotNull(video.channel, video.durationMs?.let(::formatTime), sourceName(video.id)).joinToString(" · ") else stringResource(R.string.video_unavailable),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
    trailing()
} }

/** Sesin geldiği yer; katalog şarkısında yazılmaz. */
@Composable
internal fun sourceName(id: String): String? = when (FreeSource.of(id)) {
    FreeSource.AUDIUS -> stringResource(R.string.audius)
    FreeSource.JAMENDO -> stringResource(R.string.jamendo)
    null -> stringResource(R.string.youtube).takeIf { !OnlineUri.isCatalog(id) }
}

class VideoSwipe(val enabled: Boolean, val onQueue: (YouTubeVideo) -> Unit, val onLike: (YouTubeVideo) -> Unit, val onMenu: (YouTubeVideo) -> Unit)

@Composable
fun YouTubeVideo.shownTitle(): String = (if (OnlineUri.isCatalog(id)) title else TitleRules.clean(title)).ifEmpty { stringResource(R.string.video_untitled) }

/** Şarkı kapağı gibi kare. Şarkı videolarında albüm kapağı zaten karenin ortasındadır, yanları dolgudur. */
@Composable
fun Thumbnail(video: YouTubeVideo, load: suspend (String) -> File?, modifier: Modifier = Modifier) {
    val file by produceState<File?>(null, video.thumbnail) { value = video.thumbnail?.let { load(it) } }
    Box(modifier.aspectRatio(1f).clip(CoverShape).background(MaterialTheme.colorScheme.surfaceVariant)) {
        file?.let { AsyncImage(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}

/** İndir düğmesi; sırada ya da kütüphanede olan videoda tik. */
@Composable
fun DownloadButton(video: YouTubeVideo, isKnown: Boolean, isPending: Boolean = false, onClick: () -> Unit) {
    if (!video.available) return
    if (isPending) {
        val label = stringResource(R.string.song_downloading)
        return Box(Modifier.size(44.dp).semantics { contentDescription = label }, Alignment.Center) {
            WaitingRing(Modifier.size(22.dp), MaterialTheme.colorScheme.primary, 2.5.dp)
        }
    }
    IconAction(
        if (isKnown) R.drawable.ic_check else R.drawable.ic_download,
        stringResource(if (isKnown) R.string.already_queued else R.string.download_video, video.shownTitle()),
        onClick,
        size = 44.dp,
        tint = if (isKnown) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
    )
}

/** Her sorunun kendi metni; hiçbirinde adres ya da anahtar yok. */
@Composable
fun YouTubeProblem.text(reset: LocalTime): String = when (this) {
    YouTubeProblem.NO_KEY -> stringResource(R.string.yt_no_key)
    YouTubeProblem.BAD_KEY -> stringResource(R.string.yt_bad_key)
    YouTubeProblem.API_DISABLED -> stringResource(R.string.yt_api_disabled)
    YouTubeProblem.KEY_BLOCKED -> stringResource(R.string.yt_key_blocked)
    YouTubeProblem.QUOTA -> stringResource(R.string.yt_quota, "%02d.%02d".format(reset.hour, reset.minute))
    YouTubeProblem.BUSY -> stringResource(R.string.yt_busy)
    YouTubeProblem.NOT_FOUND -> stringResource(R.string.yt_not_found)
    YouTubeProblem.OFFLINE -> stringResource(R.string.yt_offline)
    YouTubeProblem.OTHER -> stringResource(R.string.yt_other)
}
