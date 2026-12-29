package com.eren.muzik.ui.transfer

import com.eren.muzik.ui.components.WorkLine
import com.eren.muzik.ui.theme.OnSolid
import com.eren.muzik.ui.theme.Solid
import com.eren.muzik.ui.theme.Ink
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.Icon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.eren.muzik.R
import com.eren.muzik.transfer.TransferProblem
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.components.LocalBottomSpace
import com.eren.muzik.ui.youtube.VideoRow
import com.eren.muzik.youtube.LinkParser
import com.eren.muzik.youtube.YouTubeVideo
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextOverflow

/**
 * Başka müzik uygulamasındaki listeyi getirme: bağlantı, yapıştırılan metin ya da CSV dosyası. Önce ne bulunduğu
 * gösterilir; kullanıcı onaylayınca kitaplıkta aynı sırayla yeni liste açılır.
 */
@Composable
fun TransferScreen(shared: String, onBack: () -> Unit, /** Karşılamada null: YouTube listesi uygulamanın içinde açılır. */ onYouTube: ((String) -> Unit)?, /** Hesapla getirme; karşılamada null. */ onSpotify: (() -> Unit)? = null, onDone: (Long) -> Unit, viewModel: TransferViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var text by rememberSaveable { mutableStateOf(shared) }
    fun go() {
        if (onYouTube != null && LinkParser.playlistId(text) != null) onYouTube(text) else if (text.isNotBlank()) viewModel.read(text)
    }
    var started by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        // Yarıda kalan eski aktarma yeni açılan sayfaya karışmasın.
        if (!started) viewModel.reset()
        if (!started && shared.isNotEmpty()) go()
        started = true
    }
    val ready = state as? TransferState.Ready
    val untitled = stringResource(R.string.transfer_default)
    var name by rememberSaveable(ready?.name) { mutableStateOf(ready?.name.orEmpty().ifEmpty { untitled }) }

    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding().padding(bottom = LocalBottomSpace.current)) {
        Box(Modifier.padding(6.dp, 4.dp)) {
            IconAction(R.drawable.ic_back, stringResource(R.string.back), { if (ready != null) viewModel.reset() else onBack() })
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 20.dp)) {
            item("title") { Text(stringResource(R.string.transfer_title), Modifier.padding(16.dp, 4.dp, 16.dp, 12.dp), style = MaterialTheme.typography.headlineLarge) }
            if (ready == null) {
                if (onSpotify != null) item("spotify") { SpotifyCard(onSpotify) }
                item("form") { Form(state, text, { text = it }, ::go, viewModel) }
            } else {
                item("head") {
                    Column(Modifier.padding(16.dp, 0.dp, 16.dp, 10.dp), Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.transfer_name)) }, singleLine = true, shape = RoundedCornerShape(20.dp))
                        Text(stringResource(R.string.transfer_found, ready.rows.count { it.found }, ready.rows.size), style = MaterialTheme.typography.titleMedium)
                        if (ready.partial) Text(stringResource(R.string.transfer_part, ready.rows.size), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                // Bulunamayanlar önce: listenin sonunda gözden kaçmasın.
                itemsIndexed(ready.rows.filter { !it.found }) { _, row ->
                    VideoRow(YouTubeVideo("", row.wanted.title, row.wanted.artist, null, null, available = false), viewModel::thumbnail, {}) {
                        Text(stringResource(R.string.transfer_missing), Modifier.padding(end = 12.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
                    }
                }
                itemsIndexed(ready.rows.filter { it.found }) { _, row ->
                    val owned = row.owned
                    if (owned == null) row.online?.let { VideoRow(it, viewModel::thumbnail, {}) {} }
                    else Row(Modifier.fillMaxWidth().padding(16.dp, 6.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                        Cover(owned.coverKey, owned.coverColor, Modifier.size(52.dp))
                        Column(Modifier.weight(1f)) {
                            Text(owned.title, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(owned.artist.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(stringResource(R.string.transfer_owned), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        if (ready != null && ready.rows.any { it.found }) {
            Button(
                { viewModel.save(name.trim().ifEmpty { untitled }, onDone) }, Modifier.fillMaxWidth().padding(16.dp, 10.dp).heightIn(min = 54.dp), !ready.saving, CircleShape,
                ButtonDefaults.buttonColors(Solid, OnSolid),
            ) { Text(stringResource(R.string.transfer_save), style = MaterialTheme.typography.titleMedium) }
        }
    }
}

/** Bağlantı yapıştırmadan önce: Premium'u olan hesabını bağlasın, bütün listeleri gelsin. */
@Composable
private fun SpotifyCard(onOpen: () -> Unit) = Row(
    Modifier.padding(16.dp, 0.dp, 16.dp, 20.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Ink.copy(alpha = 0.08f)).clickable(role = Role.Button, onClick = onOpen).padding(18.dp, 16.dp),
    Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
        Text(stringResource(R.string.spotify_card), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.spotify_card_note), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
    Icon(painterResource(R.drawable.ic_forward), null, Modifier.size(20.dp))
}

@Composable
private fun Form(state: TransferState, text: String, onText: (String) -> Unit, onGo: () -> Unit, viewModel: TransferViewModel) = Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(16.dp)) {
    val context = LocalContext.current
    val untitled = stringResource(R.string.transfer_default)
    val pick = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
        viewModel.readFile(uri, name ?: untitled)
    }
    val busy = state is TransferState.Reading || state is TransferState.Matching
    Text(stringResource(R.string.transfer_about), style = MaterialTheme.typography.bodyLarge)
    Text(stringResource(R.string.transfer_long), color = MaterialTheme.colorScheme.onSurfaceVariant)
    OutlinedTextField(
        text, onText, Modifier.fillMaxWidth(), !busy, label = { Text(stringResource(R.string.transfer_field)) }, minLines = 1, maxLines = 8, shape = RoundedCornerShape(24.dp),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go), keyboardActions = KeyboardActions { onGo() },
    )
    when (state) {
        is TransferState.Reading, is TransferState.Matching -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val (done, total) = if (state is TransferState.Matching) state.done to state.total else (state as TransferState.Reading).let { it.done to it.total }
            Text(
                when {
                    state is TransferState.Matching -> stringResource(R.string.transfer_matching, done, total)
                    total > 0 -> stringResource(R.string.transfer_reading_songs, done, total)
                    else -> stringResource(R.string.transfer_reading)
                },
                style = MaterialTheme.typography.labelLarge,
            )
            if (total == 0) WorkLine(Modifier.fillMaxWidth()) else WorkLine({ done.toFloat() / total }, Modifier.fillMaxWidth())
            TextButton(viewModel::reset) { Text(stringResource(R.string.dismiss)) }
        }
        else -> {
            if (state is TransferState.Failed) Text(stringResource(state.problem.message), color = MaterialTheme.colorScheme.error)
            Button(onGo, Modifier.fillMaxWidth().heightIn(min = 54.dp), text.isNotBlank(), CircleShape, ButtonDefaults.buttonColors(Solid, OnSolid)) {
                Text(stringResource(R.string.transfer_go), style = MaterialTheme.typography.titleMedium)
            }
            Text(stringResource(R.string.transfer_other), color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton({ pick.launch(arrayOf("text/*", "application/csv", "application/octet-stream")) }) { Text(stringResource(R.string.transfer_file)) }
        }
    }
}

private val TransferProblem.message: Int
    get() = when (this) {
        TransferProblem.UNKNOWN_LINK -> R.string.transfer_unknown
        TransferProblem.PRIVATE -> R.string.transfer_private
        TransferProblem.OFFLINE -> R.string.transfer_offline
        TransferProblem.EMPTY -> R.string.transfer_empty
    }
