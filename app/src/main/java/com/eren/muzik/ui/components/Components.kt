package com.eren.muzik.ui.components

import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.LaunchedEffect
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.ui.BiasAlignment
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
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.eren.muzik.R
import com.eren.muzik.data.SongListItem
import com.eren.muzik.ui.SongActions
import com.eren.muzik.ui.gesture.rememberHaptics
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
    /** Yalnız sanatçı fotoğrafında: alanı doldurur, kenarı kırpılabilir. */
    crop: Boolean = false,
    /** Resim çizilmeye hazır, ya da resim yok. */
    onReady: () -> Unit = {},
    /** Resmi yoksa adından çıkan hazır kapak çizilir; verilmezse nota simgesi. */
    name: String? = null,
) {
    val covers = LocalCovers.current
    val background = color?.let(::Color) ?: MaterialTheme.colorScheme.surfaceVariant
    Box(modifier.clip(shape).background(background), contentAlignment = Alignment.Center) {
        if (!coverKey.isNullOrEmpty()) {
            AsyncImage(
                model = if (large) covers.large(coverKey) else covers.small(coverKey),
                contentDescription = null,
                contentScale = if (crop) ContentScale.Crop else ContentScale.Fit,
                alignment = if (crop) BiasAlignment(0f, -0.5f) else Alignment.Center,
                onSuccess = { onReady() },
                onError = { onReady() },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            LaunchedEffect(Unit) { onReady() }
            if (name != null) ReadyArt(name, Modifier.fillMaxSize(), RectangleShape, moving = large) else Icon(
                painterResource(R.drawable.ic_note),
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

/**
 * Kapaklı şarkı satırı. Çalan şarkının adı vurgu renginde, kapağında oynayan çubuklar var. Üç nokta ya da basılı
 * tutmak şarkı panelini açar; sağa çekmek sıraya ekler, sola çekmek beğenir ([SwipeRow]). Seçim sürerken dokunmak seçer.
 * [playlist] satırın içinde durduğu çalma listesi.
 */
@Composable
fun SongRow(
    song: SongListItem,
    songs: SongActions,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
    playlist: Long? = null,
    /** Menü düğmesinin solunda küçük bilgi: mix açıkken hız ve ton. */
    badge: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val haptics = rememberHaptics()
    val selection = songs.selection
    val selected = song.id in selection.ids
    val tint by animateColorAsState(
        MaterialTheme.colorScheme.primary.copy(alpha = if (selected) 0.18f else 0f), Motion.defaultEffects(), label = "seçim",
    )
    val colors = MaterialTheme.colorScheme
    val isCurrent = song.id == songs.currentId
    val titleColor by animateColorAsState(if (isCurrent) colors.primary else colors.onSurface, Motion.defaultEffects(), label = "ad")
    val coverPlace = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val rowPlace = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val source = remember { MutableInteractionSource() }
    SwipeRow(
        enabled = songs.swipe && trailing == null && !selection.active,
        liked = song.liked,
        onQueue = { songs.addToQueue(song, coverPlace[0]?.takeIf { it.isAttached }?.positionInRoot()) },
        onLike = { songs.like(song) },
        modifier,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .onGloballyPositioned { rowPlace[0] = it }
                .pressScale(source, 0.975f)
                .background(tint)
                .combinedClickable(
                    source,
                    LocalIndication.current,
                    onLongClickLabel = stringResource(R.string.song_menu),
                    onLongClick = { haptics.longPress(); if (selection.active) selection.toggle(song.id) else if (trailing == null) songs.hold(song, playlist, rowPlace[0]?.takeIf { it.isAttached }?.boundsInRoot()) },
                    onClick = { if (selection.active) selection.toggle(song.id) else onPlay() },
                )
                .semantics { if (selection.active) this.selected = selected }
                .heightIn(min = 64.dp)
                .padding(start = 16.dp, end = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(50.dp).onGloballyPositioned { coverPlace[0] = it }) {
                Cover(song.coverKey, song.coverColor, Modifier.fillMaxSize(), name = song.title)
                androidx.compose.animation.AnimatedVisibility(isCurrent, enter = fadeIn(Motion.fade()), exit = fadeOut(Motion.fade())) {
                    PlayingBars(songs.isPlaying, colors.primary, Modifier.fillMaxSize().clip(CoverShape))
                }
                androidx.compose.animation.AnimatedVisibility(selected, enter = fadeIn(Motion.fade()), exit = fadeOut(Motion.fade())) {
                    Box(Modifier.fillMaxSize().clip(CoverShape).background(colors.primary), contentAlignment = Alignment.Center) {
                        Icon(painterResource(R.drawable.ic_check), null, tint = colors.onPrimary)
                    }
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
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (song.online) Icon(painterResource(R.drawable.ic_cloud), stringResource(R.string.online), Modifier.size(14.dp), tint = colors.onSurfaceVariant)
                    Text(
                        if (song.missing) stringResource(R.string.file_missing) else song.artist ?: stringResource(R.string.unknown_artist),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (song.missing) colors.error else colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (badge != null) Text(badge, color = colors.onSurfaceVariant, maxLines = 1, style = MaterialTheme.typography.labelMedium)
            if (trailing != null) {
                trailing()
            } else if (!selection.active) {
                IconAction(R.drawable.ic_more, stringResource(R.string.song_menu_of, song.title), { haptics.click(); songs.openMenu(song, playlist) }, tint = colors.onSurfaceVariant)
            }
        }
    }
}

/** Çekilen satırın kendi zemini; altındaki renk yazının arkasından görünmesin. */
@Composable
internal fun Modifier.rowGround(): Modifier = background(MaterialTheme.colorScheme.background)
