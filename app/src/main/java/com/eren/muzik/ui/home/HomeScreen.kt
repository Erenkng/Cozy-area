package com.eren.muzik.ui.home

import android.app.Application
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.eren.muzik.MuzikApp
import com.eren.muzik.R
import com.eren.muzik.data.PlayableSong
import com.eren.muzik.data.SongListItem
import com.eren.muzik.player.PlayContext
import com.eren.muzik.ui.SongActions
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.components.SongRow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class HomeShelves(
    val played: List<SongListItem> = emptyList(),
    val forgotten: List<SongListItem> = emptyList(),
    val recent: List<SongListItem> = emptyList(),
    val loaded: Boolean = false,
)

class HomeViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as MuzikApp).container
    private val library = container.libraryRepo

    val shelves = combine(
        library.recentlyPlayed(),
        library.forgotten(container.clock.wallMs()),
        library.recentlyAdded(),
    ) { played, forgotten, recent -> HomeShelves(played, forgotten, recent, loaded = true) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeShelves())
}

@Composable
fun HomeScreen(current: PlayableSong?, songs: SongActions, onContinue: () -> Unit, viewModel: HomeViewModel = viewModel()) {
    val shelves by viewModel.shelves.collectAsStateWithLifecycle()
    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Text(stringResource(R.string.tab_home), Modifier.padding(16.dp), style = MaterialTheme.typography.headlineLarge)
        }
        if (current != null) item { ContinueCard(current, onContinue) }
        coverShelf(R.string.context_played, shelves.played, songs, PlayContext("played"))
        if (shelves.forgotten.isNotEmpty()) {
            item { ShelfTitle(R.string.context_forgotten) }
            items(shelves.forgotten.take(6), key = { "f${it.id}" }) { song ->
                SongRow(
                    song,
                    song.id == songs.currentId,
                    { songs.play(shelves.forgotten, song, PlayContext("forgotten")) },
                    { songs.addToQueue(song) },
                )
            }
        }
        coverShelf(R.string.context_recent, shelves.recent, songs, PlayContext("recent"))
        if (shelves.loaded && shelves.recent.isEmpty()) {
            item { Text(stringResource(R.string.home_empty), Modifier.padding(16.dp)) }
        }
    }
}

private fun LazyListScope.coverShelf(title: Int, list: List<SongListItem>, songs: SongActions, from: PlayContext) {
    if (list.isEmpty()) return
    item { ShelfTitle(title) }
    item {
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(list, key = { it.id }) { song ->
                Column(Modifier.width(120.dp).clickable { songs.play(list, song, from) }) {
                    Cover(song.coverKey, song.coverColor, Modifier.size(120.dp))
                    Text(
                        song.title,
                        Modifier.padding(top = 6.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        song.artist ?: stringResource(R.string.unknown_artist),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun ShelfTitle(title: Int) =
    Text(stringResource(title), Modifier.padding(16.dp, 20.dp, 16.dp, 8.dp), style = MaterialTheme.typography.titleMedium)

@Composable
private fun ContinueCard(song: PlayableSong, onContinue: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onContinue,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        shape = MaterialTheme.shapes.medium,
        color = colors.surfaceVariant,
    ) {
        Row(
            Modifier.padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Cover(song.coverKey, song.coverColor, Modifier.size(84.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.continue_listening), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                Text(song.title, style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                song.artist?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1) }
            }
            Surface(shape = CircleShape, color = colors.primary) {
                Icon(painterResource(R.drawable.ic_play), null, Modifier.padding(14.dp).size(24.dp))
            }
        }
    }
}
