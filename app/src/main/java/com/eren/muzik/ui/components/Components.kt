package com.eren.muzik.ui.components

import androidx.annotation.DrawableRes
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
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.eren.muzik.R
import com.eren.muzik.data.SongListItem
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

/** Kapaklı şarkı satırı. Çalan şarkının adı vurgu renginde ve kalın. */
@Composable
fun SongRow(song: SongListItem, isCurrent: Boolean, onPlay: () -> Unit, onAddToQueue: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onPlay)
            .heightIn(min = 64.dp)
            .padding(start = 16.dp, end = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(song.coverKey, song.coverColor, Modifier.size(50.dp))
        Column(Modifier.weight(1f)) {
            Text(
                song.title,
                color = if (isCurrent) colors.primary else colors.onSurface,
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
        IconAction(R.drawable.ic_add, stringResource(R.string.add_to_queue, song.title), onAddToQueue, tint = colors.onSurfaceVariant)
    }
}
