package com.eren.muzik.ui.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eren.muzik.R
import com.eren.muzik.data.PlayableSong
import com.eren.muzik.player.NowPlaying
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.components.IconAction

/** Zemini şarkı ilerledikçe dolan şerit. */
@Composable
fun MiniPlayer(
    song: PlayableSong,
    now: NowPlaying,
    positionMs: () -> Long,
    onOpen: () -> Unit,
    onToggle: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val filled = colors.primary.copy(alpha = 0.38f).compositeOver(colors.surfaceVariant)
    Row(
        modifier
            .fillMaxWidth()
            .drawBehind {
                drawRect(colors.surfaceVariant)
                val fraction = (positionMs().toFloat() / song.durationMs.coerceAtLeast(1)).coerceIn(0f, 1f)
                drawRect(filled, size = Size(size.width * fraction, size.height))
            }
            .clickable(onClickLabel = stringResource(R.string.open_player), onClick = onOpen)
            .heightIn(min = 64.dp)
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(song.coverKey, song.coverColor, Modifier.size(46.dp), shape = RoundedCornerShape(5.dp))
        Column(Modifier.weight(1f).padding(start = 4.dp)) {
            Text(song.title, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                if (now.waitingForTap) stringResource(R.string.tap_to_play) else song.artist ?: stringResource(R.string.unknown_artist),
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconAction(
            if (now.isPlaying) R.drawable.ic_pause else R.drawable.ic_play,
            stringResource(if (now.isPlaying) R.string.pause else R.string.play),
            onToggle,
        )
        IconAction(R.drawable.ic_next, stringResource(R.string.next), onNext)
    }
}
