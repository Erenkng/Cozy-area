package com.eren.muzik.ui.collection

import com.eren.muzik.ui.components.snowyCard
import com.eren.muzik.ui.components.EmptyState
import com.eren.muzik.ui.components.LocalBottomSpace
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
private fun Tile(cover: @Composable (Modifier) -> Unit, title: String, subtitle: String?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Column(modifier.pressScale(source).clickable(source, null, onClick = onClick)) {
        cover(Modifier.fillMaxWidth().snowyCard(title, 14.dp, 6.dp).aspectRatio(1f))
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
fun AlbumTile(album: CollectionRow, modifier: Modifier = Modifier, onClick: () -> Unit) = Tile(
    { Cover(album.coverKey, album.coverColor, it, large = true, shape = MaterialTheme.shapes.medium, name = album.title) },
    album.title,
    album.subtitle ?: pluralStringResource(R.plurals.song_count, album.count, album.count),
    modifier,
    onClick,
)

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
private fun EmptySection() = EmptyState(R.drawable.ic_folder, stringResource(R.string.section_empty))
