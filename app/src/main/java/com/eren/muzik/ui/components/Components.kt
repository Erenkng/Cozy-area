package com.eren.muzik.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.eren.muzik.R
import com.eren.muzik.data.SongListItem
import com.eren.muzik.ui.SongActions
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.theme.CoverShape
import java.io.File

/** Kapak anahtarından dosya; ekranlar depoyu tanımasın. */
data class CoverFiles(val small: (String) -> File, val large: (String) -> File)

val LocalCovers = staticCompositionLocalOf<CoverFiles> { error("CoverFiles verilmedi") }

/** Kare kapak. Resim kırpılmaz; kare değilse çevresi kapağın rengiyle dolar. */
@Composable
fun Cover(
    coverKey: String?,
    color: Int?,
    modifier: Modifier = Modifier,
    large: Boolean = false,
    shape: Shape = CoverShape,
) {
    val covers = LocalCovers.current
    val background = color?.let(::Color) ?: MaterialTheme.colorScheme.surfaceVariant
    Box(modifier.clip(shape).background(background), contentAlignment = Alignment.Center) {
        if (coverKey != null) {
            AsyncImage(
                model = if (large) covers.large(coverKey) else covers.small(coverKey),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                painterResource(R.drawable.ic_notification),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxSize(0.45f),
            )
        }
    }
}

@Composable
fun IconAction(
    @DrawableRes icon: Int,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    iconSize: Dp = 24.dp,
    tint: Color = LocalContentColor.current,
) {
    IconButton(onClick = onClick, modifier = modifier.size(size)) {
        Icon(painterResource(icon), description, Modifier.size(iconSize), tint)
    }
}

/** Kapaklı şarkı satırı. Çalan şarkının adı vurgu renginde, kapağında oynayan çubuklar var. */
@Composable
fun SongRow(song: SongListItem, songs: SongActions, onPlay: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val isCurrent = song.id == songs.currentId
    val titleColor by animateColorAsState(if (isCurrent) colors.primary else colors.onSurface, Motion.defaultEffects(), label = "ad")
    val coverPlace = remember { arrayOfNulls<LayoutCoordinates>(1) }
    Row(
        modifier
            .fillMaxWidth()
            .clickable(onClick = onPlay)
            .heightIn(min = 64.dp)
            .padding(start = 16.dp, end = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(50.dp).onGloballyPositioned { coverPlace[0] = it }) {
            Cover(song.coverKey, song.coverColor, Modifier.fillMaxSize())
            androidx.compose.animation.AnimatedVisibility(isCurrent, enter = fadeIn(Motion.fade()), exit = fadeOut(Motion.fade())) {
                PlayingBars(songs.isPlaying, colors.primary, Modifier.fillMaxSize().clip(CoverShape))
            }
        }
        Column(Modifier.weight(1f)) {
            Text(
                song.title,
                color = titleColor,
                style = if (isCurrent) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (song.missing) stringResource(R.string.file_missing) else song.artist ?: stringResource(R.string.unknown_artist),
                style = MaterialTheme.typography.bodySmall,
                color = if (song.missing) colors.error else colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconAction(
            R.drawable.ic_add,
            stringResource(R.string.add_to_queue, song.title),
            { songs.addToQueue(song, coverPlace[0]?.takeIf { it.isAttached }?.positionInRoot()) },
            tint = colors.onSurfaceVariant,
        )
    }
}
