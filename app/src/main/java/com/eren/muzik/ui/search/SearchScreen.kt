package com.eren.muzik.ui.search

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eren.muzik.R
import com.eren.muzik.player.PlayContext
import com.eren.muzik.ui.SongActions
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.components.SongRow
import com.eren.muzik.ui.library.LibraryViewModel
import com.eren.muzik.ui.motion.Motion

/** Yalnız telefondaki şarkılar; yazdıkça anında. YouTube bölümü Aşama 4'te ayrı eklenecek. */
@Composable
fun SearchScreen(viewModel: LibraryViewModel, songs: SongActions) {
    val query by viewModel.query.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()
    Column(Modifier.imePadding()) {
        Text(stringResource(R.string.tab_search), Modifier.padding(16.dp, 16.dp, 16.dp, 8.dp), style = MaterialTheme.typography.headlineLarge)
        OutlinedTextField(
            value = query,
            onValueChange = viewModel::setQuery,
            placeholder = { Text(stringResource(R.string.search_label)) },
            leadingIcon = { Icon(painterResource(R.drawable.ic_search), null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconAction(R.drawable.ic_close, stringResource(R.string.clear_search), { viewModel.setQuery("") })
                }
            },
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        )
        val list = results
        if (list != null && list.isEmpty() && query.isNotBlank()) {
            Text(stringResource(R.string.no_match), Modifier.padding(16.dp))
        }
        LazyColumn {
            items(list.orEmpty(), key = { it.id }) { song ->
                SongRow(
                    song,
                    songs,
                    { songs.play(list.orEmpty(), song, PlayContext("search", query.trim())) },
                    // Yazdıkça kalan sonuçlar yerine kayar.
                    Modifier.animateItem(Motion.fade(), Motion.defaultSpatial(), Motion.fade()),
                )
            }
        }
    }
}
