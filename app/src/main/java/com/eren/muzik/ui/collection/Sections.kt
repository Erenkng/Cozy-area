package com.eren.muzik.ui.collection

import com.eren.muzik.ui.components.LocalBottomSpace
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eren.muzik.R
import com.eren.muzik.data.CollectionRow
import com.eren.muzik.data.CollectionType
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.components.pressScale

/** Üstte "Beğendiklerim" bandı, altında iki sütun liste. */
@Composable
fun PlaylistsSection(viewModel: CollectionViewModel, onOpen: (CollectionRef) -> Unit) {
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val liked by viewModel.likedCount.collectAsStateWithLifecycle()
    var naming by remember { mutableStateOf(false) }
    TileGrid {
        item("liked", span = { GridItemSpan(maxLineSpan) }) { LikedBanner(liked ?: 0) { onOpen(CollectionRef(CollectionType.LIKED)) } }
        items(playlists.orEmpty(), key = { it.id }) { playlist ->
            Tile(
                { Collage(playlist.covers.map { it.coverKey to it.coverColor }, it, large = true, MaterialTheme.shapes.medium) },
                playlist.name,
                pluralStringResource(R.plurals.song_count, playlist.count, playlist.count),
                Modifier.animateItem(),
            ) { onOpen(CollectionRef(CollectionType.PLAYLIST, playlist.id.toString())) }
        }
        item("new") { NewPlaylistTile { naming = true } }
    }
    if (naming) {
        NameDialog(
            stringResource(R.string.new_playlist),
            "",
            onDone = { name ->
                naming = false
                viewModel.create(name) { onOpen(CollectionRef(CollectionType.PLAYLIST, it.toString())) }
            },
            onDismiss = { naming = false },
        )
    }
}

@Composable
private fun LikedBanner(count: Int, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    Row(
        Modifier
            .fillMaxWidth()
            .pressScale(source, 0.98f)
            .clip(MaterialTheme.shapes.large)
            // Beyaz yazı en açık yerinde bile okunur.
            .background(Brush.linearGradient(listOf(colors.inversePrimary, Color(0xFF6A3FA0))))
            .clickable(source, LocalIndication.current, onClick = onClick)
            .padding(18.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_heart_filled), null, Modifier.size(36.dp), tint = Color.White)
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.liked_songs), color = Color.White, style = MaterialTheme.typography.titleMedium)
            Text(pluralStringResource(R.plurals.song_count, count, count), color = Color.White, style = MaterialTheme.typography.bodyMedium)
        }
        Icon(painterResource(R.drawable.ic_forward), null, Modifier.size(22.dp), tint = Color.White)
    }
}

@Composable
private fun NewPlaylistTile(onClick: () -> Unit) {
    val line = MaterialTheme.colorScheme.onSurfaceVariant
    Tile(
        { modifier ->
            Box(
                modifier.drawBehind {
                    val stroke = 1.5.dp.toPx()
                    drawRoundRect(
                        line.copy(alpha = 0.6f),
                        Offset(stroke / 2, stroke / 2),
                        Size(size.width - stroke, size.height - stroke),
                        CornerRadius(14.dp.toPx()),
                        Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))),
                    )
                },
                contentAlignment = Alignment.Center,
            ) { Icon(painterResource(R.drawable.ic_add), null, Modifier.size(34.dp), tint = line) }
        },
        stringResource(R.string.new_playlist),
        null,
        onClick = onClick,
    )
}

/** İki sütun kapaklı kutular; liste, albüm. */
@Composable
private fun TileGrid(content: LazyGridScope.() -> Unit) = LazyVerticalGrid(
    GridCells.Adaptive(150.dp),
    Modifier.fillMaxSize(),
    contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 28.dp + LocalBottomSpace.current),
    horizontalArrangement = Arrangement.spacedBy(14.dp),
    verticalArrangement = Arrangement.spacedBy(18.dp),
    content = content,
)

@Composable
private fun Tile(cover: @Composable (Modifier) -> Unit, title: String, subtitle: String?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Column(modifier.pressScale(source).clickable(source, null, onClick = onClick)) {
        cover(Modifier.fillMaxWidth().aspectRatio(1f))
        Text(title, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (subtitle != null) {
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun AlbumsSection(viewModel: CollectionViewModel, onOpen: (CollectionRef) -> Unit) {
    val albums by viewModel.albums.collectAsStateWithLifecycle()
    if (albums?.isEmpty() == true) return EmptySection()
    TileGrid {
        items(albums.orEmpty(), key = { it.id }) { album ->
            AlbumTile(album, Modifier.animateItem()) { onOpen(CollectionRef(CollectionType.ALBUM, album.id)) }
        }
    }
}

@Composable
fun AlbumTile(album: CollectionRow, modifier: Modifier = Modifier, onClick: () -> Unit) = Tile(
    { Cover(album.coverKey, album.coverColor, it, large = true, shape = MaterialTheme.shapes.medium) },
    album.title,
    album.subtitle ?: pluralStringResource(R.plurals.song_count, album.count, album.count),
    modifier,
    onClick,
)

/** Üç sütun yuvarlak. */
@Composable
fun ArtistsSection(viewModel: CollectionViewModel, onOpen: (CollectionRef) -> Unit) {
    val artists by viewModel.artists.collectAsStateWithLifecycle()
    if (artists?.isEmpty() == true) return EmptySection()
    LazyVerticalGrid(
        GridCells.Adaptive(104.dp),
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 28.dp + LocalBottomSpace.current),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        items(artists.orEmpty(), key = { it.id }) { artist ->
            val source = remember { MutableInteractionSource() }
            Column(
                Modifier.animateItem().pressScale(source).clickable(source, null) { onOpen(CollectionRef(CollectionType.ARTIST, artist.id)) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Cover(artist.coverKey, artist.coverColor, Modifier.fillMaxWidth().aspectRatio(1f), shape = CircleShape, crop = true)
                Text(
                    artist.title,
                    Modifier.padding(top = 8.dp),
                    style = MaterialTheme.typography.labelLarge,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    pluralStringResource(R.plurals.song_count, artist.count, artist.count),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun FoldersSection(viewModel: CollectionViewModel, onOpen: (CollectionRef) -> Unit) {
    val folders by viewModel.folders.collectAsStateWithLifecycle()
    if (folders?.isEmpty() == true) return EmptySection()
    val colors = MaterialTheme.colorScheme
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 8.dp, bottom = 28.dp + LocalBottomSpace.current)) {
        items(folders.orEmpty(), key = { it.id }) { folder ->
            val count = pluralStringResource(R.plurals.song_count, folder.count, folder.count)
            val parent = folder.title.substringBeforeLast('/', "")
            CollectionItemRow(
                cover = {
                    Box(Modifier.size(56.dp).clip(MaterialTheme.shapes.medium).background(colors.primary.copy(alpha = 0.16f)), Alignment.Center) {
                        Icon(painterResource(R.drawable.ic_folder), null, Modifier.size(26.dp), tint = colors.primary)
                    }
                },
                title = folder.title.substringAfterLast('/').ifEmpty { stringResource(R.string.root_folder) },
                subtitle = listOf(count, parent).filter { it.isNotEmpty() }.joinToString(" · "),
                onClick = { onOpen(CollectionRef(CollectionType.FOLDER, folder.id)) },
                modifier = Modifier.animateItem(),
            )
        }
    }
}

@Composable
private fun EmptySection() = Text(
    stringResource(R.string.section_empty),
    Modifier.padding(16.dp, 24.dp),
    color = MaterialTheme.colorScheme.onSurfaceVariant,
)
