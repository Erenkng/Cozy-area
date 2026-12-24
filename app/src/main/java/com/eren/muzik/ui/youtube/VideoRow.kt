package com.eren.muzik.ui.youtube

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.eren.muzik.R
import com.eren.muzik.core.TitleRules
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.player.formatTime
import com.eren.muzik.ui.theme.CoverShape
import com.eren.muzik.youtube.YouTubeProblem
import com.eren.muzik.youtube.YouTubeVideo
import java.io.File
import java.time.LocalTime

/** YouTube'dan geldiği yazan video satırı. Kütüphane satırına benzemez: resmi yatay, sağda indirme düğmesi. */
@Composable
fun VideoRow(
    video: YouTubeVideo,
    loadThumbnail: suspend (String) -> File?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit,
) = Row(
    modifier.fillMaxWidth().clickable(enabled = video.available, onClick = onClick).heightIn(min = 76.dp).padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
        .alpha(if (video.available) 1f else 0.45f),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Thumbnail(video, loadThumbnail, Modifier.width(104.dp))
    Column(Modifier.weight(1f)) {
        Text(
            video.shownTitle(),
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            if (video.available) video.channel.orEmpty() else stringResource(R.string.video_unavailable),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
    trailing()
}

@Composable
fun YouTubeVideo.shownTitle(): String = TitleRules.clean(title).ifEmpty { stringResource(R.string.video_untitled) }

@Composable
fun Thumbnail(video: YouTubeVideo, load: suspend (String) -> File?, modifier: Modifier = Modifier) {
    val file by produceState<File?>(null, video.thumbnail) { value = video.thumbnail?.let { load(it) } }
    Box(modifier.aspectRatio(16f / 9).clip(CoverShape).background(MaterialTheme.colorScheme.surfaceVariant)) {
        file?.let { AsyncImage(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        video.durationMs?.let { duration ->
            Text(
                formatTime(duration),
                Modifier.align(Alignment.BottomEnd).padding(5.dp).background(Color.Black.copy(alpha = 0.75f), RoundedCornerShape(5.dp)).padding(horizontal = 5.dp, vertical = 1.dp),
                color = Color.White,
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
            )
        }
    }
}

/** İndir düğmesi; sırada ya da kütüphanede olan videoda tik. */
@Composable
fun DownloadButton(video: YouTubeVideo, isKnown: Boolean, onClick: () -> Unit) {
    if (!video.available) return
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
