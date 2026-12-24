package com.eren.muzik.ui.collection

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eren.muzik.R
import com.eren.muzik.data.CollectionRow
import com.eren.muzik.data.CollectionType
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.components.pressScale

@Composable
fun PlaylistsSection(viewModel: CollectionViewModel, onOpen: (CollectionRef) -> Unit) {
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val liked by viewModel.likedCount.collectAsStateWithLifecycle()
    var naming by remember { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 6.dp)) {
        item("new") { NewPlaylistRow { naming = true } }
        item("liked") {
            val count = liked ?: 0
            CollectionItemRow(
                cover = { LikedCover(Modifier.size(56.dp)) },
                title = stringResource(R.string.liked_songs),
                subtitle = pluralStringResource(R.plurals.song_count, count, count),
                onClick = { onOpen(CollectionRef(CollectionType.LIKED)) },
            )
        }
        items(playlists.orEmpty(), key = { it.id }) { playlist ->
            PlaylistItem(playlist, { onOpen(CollectionRef(CollectionType.PLAYLIST, playlist.id.toString())) }, Modifier.animateItem())
        }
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
fun AlbumsSection(viewModel: CollectionViewModel, onOpen: (CollectionRef) -> Unit) {
    val albums by viewModel.albums.collectAsStateWithLifecycle()
    if (albums?.isEmpty() == true) return EmptySection()
    LazyVerticalGrid(
        GridCells.Adaptive(150.dp),
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 24.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        items(albums.orEmpty(), key = { it.id }) { album ->
            AlbumCard(album, Modifier.animateItem()) { onOpen(CollectionRef(CollectionType.ALBUM, album.id)) }
        }
    }
}

@Composable
fun AlbumCard(album: CollectionRow, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Column(modifier.pressScale(source).clickable(source, LocalIndication.current, onClick = onClick)) {
        Cover(album.coverKey, album.coverColor, Modifier.fillMaxWidth().aspectRatio(1f), large = true, shape = MaterialTheme.shapes.medium)
        Text(album.title, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            album.subtitle ?: pluralStringResource(R.plurals.song_count, album.count, album.count),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun ArtistsSection(viewModel: CollectionViewModel, onOpen: (CollectionRef) -> Unit) {
    val artists by viewModel.artists.collectAsStateWithLifecycle()
    RowSection(artists, { Cover(it.coverKey, it.coverColor, Modifier.size(56.dp), shape = CircleShape) }, { it.title }) {
        onOpen(CollectionRef(CollectionType.ARTIST, it.id))
    }
}

@Composable
fun FoldersSection(viewModel: CollectionViewModel, onOpen: (CollectionRef) -> Unit) {
    val folders by viewModel.folders.collectAsStateWithLifecycle()
    RowSection(
        folders,
        { Icon(painterResource(R.drawable.ic_folder), null, Modifier.size(56.dp).padding(12.dp), tint = MaterialTheme.colorScheme.primary) },
        { it.title.substringAfterLast('/').ifEmpty { it.title } },
    ) { onOpen(CollectionRef(CollectionType.FOLDER, it.id)) }
}

@Composable
private fun RowSection(
    rows: List<CollectionRow>?,
    cover: @Composable (CollectionRow) -> Unit,
    title: (CollectionRow) -> String,
    onClick: (CollectionRow) -> Unit,
) {
    if (rows?.isEmpty() == true) return EmptySection()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp)) {
        items(rows.orEmpty(), key = { it.id }) { row ->
            CollectionItemRow(
                { cover(row) }, title(row), pluralStringResource(R.plurals.song_count, row.count, row.count), { onClick(row) }, Modifier.animateItem(),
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
