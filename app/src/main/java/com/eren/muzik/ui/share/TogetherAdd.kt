package com.eren.muzik.ui.share

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eren.muzik.R
import com.eren.muzik.ui.chart.RemoteImage
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.components.SongSheet
import com.eren.muzik.ui.gesture.rememberHaptics
import kotlinx.coroutines.delay

/** Ortak sıraya şarkı: telefondakiler, internet varsa katalogdakiler de. Panel açık kalır ki art arda eklenebilsin. */
@Composable
internal fun TogetherAdd(viewModel: ShareViewModel, leads: Boolean, onDismiss: () -> Unit) = SongSheet(onDismiss) {
    var text by remember { mutableStateOf("") }
    val haptics = rememberHaptics()
    val chosen = remember { mutableStateListOf<String>() }
    val picks by produceState<List<Pick>?>(null, text) {
        if (text.isNotEmpty()) delay(250)
        viewModel.picks(text) { value = it }
    }
    Column(Modifier.fillMaxHeight(0.86f).imePadding()) {
        Text(stringResource(R.string.together_add_title), Modifier.padding(20.dp, 0.dp, 20.dp, 10.dp), style = MaterialTheme.typography.titleLarge)
        OutlinedTextField(
            text, { text = it.take(80) }, Modifier.fillMaxWidth().padding(horizontal = 16.dp), placeholder = { Text(stringResource(R.string.together_add_hint)) }, singleLine = true, shape = CircleShape,
            leadingIcon = { Icon(painterResource(R.drawable.ic_search), null, Modifier.size(22.dp)) },
        )
        if (!leads) Text(stringResource(R.string.together_add_note), Modifier.padding(20.dp, 10.dp, 20.dp, 0.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(vertical = 10.dp)) {
            if (picks?.isEmpty() == true) item("none") { Text(stringResource(R.string.together_add_none), Modifier.padding(20.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            items(picks.orEmpty(), key = { it.id }) { pick ->
                val done = pick.id in chosen
                Row(
                    Modifier.fillMaxWidth().clickable(!done, stringResource(R.string.together_add), Role.Button) { haptics.confirm(); chosen += pick.id; viewModel.add(pick) }.heightIn(min = 60.dp).padding(20.dp, 5.dp, 10.dp, 5.dp),
                    Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
                ) {
                    if (pick.thumbnail != null) RemoteImage(pick.thumbnail, viewModel::thumbnail, Modifier.size(46.dp)) else Cover(pick.coverKey, pick.coverColor, Modifier.size(46.dp))
                    Column(Modifier.weight(1f)) {
                        Text(pick.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(pick.artist.orEmpty(), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Box(Modifier.size(44.dp), Alignment.Center) {
                        Icon(painterResource(if (done) R.drawable.ic_check else R.drawable.ic_add), if (done) stringResource(R.string.together_added_mark) else null, Modifier.size(24.dp))
                    }
                }
            }
        }
    }
}
