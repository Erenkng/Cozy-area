package com.eren.muzik.ui.transfer

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.eren.muzik.R
import com.eren.muzik.stream.SpotifyProgress
import com.eren.muzik.transfer.SpotifyAccount
import com.eren.muzik.transfer.SpotifyList
import com.eren.muzik.transfer.SpotifyProblem
import com.eren.muzik.ui.settings.PageColumn
import com.eren.muzik.ui.theme.BrandInk
import com.eren.muzik.ui.chart.RemoteImage

/** Spotify hesabını bağlama ve listeleri topluca getirme. */
@Composable
fun SpotifyScreen(onBack: () -> Unit, viewModel: SpotifyViewModel = viewModel()) = PageColumn(stringResource(R.string.spotify_title), onBack) {
    val connected by viewModel.connected.collectAsStateWithLifecycle()
    val progress by viewModel.progress.collectAsStateWithLifecycle()
    val problem by viewModel.problem.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    Column(Modifier.padding(horizontal = 20.dp), Arrangement.spacedBy(18.dp)) {
        val now = progress
        when {
            now != null -> Running(now, viewModel)
            connected == true -> Lists(viewModel, busy, problem)
            connected == false -> Connect(viewModel, busy, problem)
        }
    }
}

@Composable
private fun Connect(viewModel: SpotifyViewModel, busy: Boolean, problem: SpotifyProblem?) {
    val browser = LocalUriHandler.current
    val clipboard = LocalContext.current.getSystemService(ClipboardManager::class.java)
    var client by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(Unit) { if (client.isEmpty()) client = viewModel.clientId() }
    Text(stringResource(R.string.spotify_intro), style = MaterialTheme.typography.bodyLarge)
    Step(1, stringResource(R.string.spotify_step_1), stringResource(R.string.open_page)) { browser.openUri("https://developer.spotify.com/dashboard") }
    Step(2, stringResource(R.string.spotify_step_2, SpotifyAccount.REDIRECT), stringResource(R.string.spotify_copy)) { clipboard.setPrimaryClip(ClipData.newPlainText(null, SpotifyAccount.REDIRECT)) }
    Step(3, stringResource(R.string.spotify_step_3), null) {}
    OutlinedTextField(client, { client = it.trim().take(64) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.spotify_field)) }, singleLine = true, isError = problem == SpotifyProblem.BAD_ID, shape = MaterialTheme.shapes.large)
    problem?.let { Text(stringResource(it.message), color = MaterialTheme.colorScheme.error) }
    Button(
        { viewModel.connect(client) { browser.openUri(it) } }, Modifier.fillMaxWidth().heightIn(min = 54.dp), client.isNotBlank() && !busy, CircleShape, ButtonDefaults.buttonColors(Color.White, BrandInk),
    ) { Text(stringResource(if (busy) R.string.spotify_busy else R.string.spotify_connect), style = MaterialTheme.typography.titleMedium) }
    Text(stringResource(R.string.spotify_privacy), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun Step(number: Int, text: String, action: String?, onAction: () -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
    Box(Modifier.size(28.dp).background(Color.White.copy(alpha = 0.1f), CircleShape), Alignment.Center) { Text("$number", style = MaterialTheme.typography.labelLarge) }
    Column(Modifier.weight(1f)) {
        Text(text)
        if (action != null) TextButton(onAction) { Text(action) }
    }
}

@Composable
private fun Lists(viewModel: SpotifyViewModel, busy: Boolean, problem: SpotifyProblem?) {
    LaunchedEffect(Unit) { viewModel.load() }
    val lists by viewModel.lists.collectAsStateWithLifecycle()
    problem?.let {
        Text(stringResource(it.message), color = MaterialTheme.colorScheme.error)
        TextButton(viewModel::load) { Text(stringResource(R.string.spotify_again)) }
    }
    val all = lists
    if (all == null) {
        if (busy) Box(Modifier.fillMaxWidth().padding(40.dp), Alignment.Center) { CircularProgressIndicator(color = Color.White) }
    } else {
        // Anahtar kimliktir; Beğenilen Şarkılar'ınki boş metin.
        var chosen by remember(all) { mutableStateOf(emptySet<String>()) }
        val keys = all.map { it.id.orEmpty() }
        Text(stringResource(R.string.spotify_choose), style = MaterialTheme.typography.bodyLarge)
        TextButton({ chosen = if (chosen.size == all.size) emptySet() else keys.toSet() }) { Text(stringResource(if (chosen.size == all.size) R.string.spotify_none else R.string.spotify_all)) }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            all.forEach { list -> ListRow(list, list.id.orEmpty() in chosen, viewModel) { on -> chosen = if (on) chosen + list.id.orEmpty() else chosen - list.id.orEmpty() } }
        }
        Button(
            { viewModel.start(all.filter { it.id.orEmpty() in chosen }) }, Modifier.fillMaxWidth().heightIn(min = 54.dp), chosen.isNotEmpty(), CircleShape, ButtonDefaults.buttonColors(Color.White, BrandInk),
        ) { Text(if (chosen.isEmpty()) stringResource(R.string.spotify_fetch_none) else pluralStringResource(R.plurals.spotify_fetch, chosen.size, chosen.size), style = MaterialTheme.typography.titleMedium) }
    }
    TextButton(viewModel::forget) { Text(stringResource(R.string.spotify_forget)) }
}

@Composable
private fun ListRow(list: SpotifyList, chosen: Boolean, viewModel: SpotifyViewModel, onChange: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).toggleable(chosen, role = Role.Checkbox, onValueChange = onChange).padding(vertical = 6.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
) {
    if (list.id == null) Box(Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = 0.12f)), Alignment.Center) { Icon(painterResource(R.drawable.ic_heart_filled), null, Modifier.size(24.dp)) }
    else RemoteImage(list.coverUrl, viewModel::thumbnail, Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)))
    Column(Modifier.weight(1f)) {
        Text(list.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
        val about = listOfNotNull(list.count.takeIf { it >= 0 }?.let { pluralStringResource(R.plurals.song_count, it, it) }, list.owner).joinToString(" · ")
        if (about.isNotEmpty()) Text(about, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
    }
    Checkbox(chosen, null, colors = CheckboxDefaults.colors(checkedColor = Color.White, checkmarkColor = BrandInk))
}

@Composable
private fun Running(now: SpotifyProgress, viewModel: SpotifyViewModel) {
    if (!now.over) {
        Text(stringResource(R.string.spotify_at, now.at, now.lists), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(now.name, style = MaterialTheme.typography.headlineSmall)
        Text(if (now.total == 0) stringResource(R.string.transfer_reading) else stringResource(if (now.reading) R.string.transfer_reading_songs else R.string.transfer_matching, now.done, now.total), style = MaterialTheme.typography.labelLarge)
        if (now.total == 0) LinearProgressIndicator(Modifier.fillMaxWidth()) else LinearProgressIndicator({ now.done.toFloat() / now.total }, Modifier.fillMaxWidth())
        Text(stringResource(R.string.spotify_stay), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        TextButton(viewModel::stop) { Text(stringResource(R.string.spotify_stop)) }
    } else {
        now.problem?.let { Text(stringResource(it.message), color = MaterialTheme.colorScheme.error) }
        Text(pluralStringResource(R.plurals.spotify_done, now.finished.size, now.finished.size), style = MaterialTheme.typography.headlineSmall)
    }
    now.finished.asReversed().forEach { one ->
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_check), null, Modifier.size(20.dp))
            Text(one.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${one.found} / ${one.total}", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
        }
    }
    if (now.refused.isNotEmpty()) Text(stringResource(R.string.spotify_refused, now.refused.joinToString(", ")), color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (now.over) Button(viewModel::clear, Modifier.fillMaxWidth().heightIn(min = 54.dp), shape = CircleShape, colors = ButtonDefaults.buttonColors(Color.White, BrandInk)) { Text(stringResource(R.string.done), style = MaterialTheme.typography.titleMedium) }
}

private val SpotifyProblem.message: Int
    get() = when (this) {
        SpotifyProblem.BAD_ID -> R.string.spotify_bad_id
        SpotifyProblem.REFUSED -> R.string.spotify_refused_all
        SpotifyProblem.EXPIRED -> R.string.spotify_expired
        SpotifyProblem.FORBIDDEN -> R.string.spotify_forbidden
        SpotifyProblem.BUSY -> R.string.spotify_wait
        SpotifyProblem.OFFLINE -> R.string.transfer_offline
    }
