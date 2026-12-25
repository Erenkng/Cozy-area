package com.eren.muzik.pc.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.eren.muzik.R
import java.io.File
import javax.swing.JFileChooser
import kotlinx.coroutines.launch

/** Tek satırlık yazı kutusu. */
@Composable
fun Field(text: String, onText: (String) -> Unit, hint: String, modifier: Modifier = Modifier, icon: Int? = R.drawable.ic_search, focus: FocusRequester? = null, onDone: () -> Unit = {}) = Row(
    modifier.height(42.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.10f)).padding(horizontal = 16.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
) {
    if (icon != null) Icon(painterResource(icon), null, Modifier.size(18.dp), Quiet)
    Box(Modifier.weight(1f), Alignment.CenterStart) {
        if (text.isEmpty()) Text(hint, color = Quiet, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
        BasicTextField(
            text, onText, Modifier.fillMaxWidth().then(if (focus != null) Modifier.focusRequester(focus) else Modifier).named(hint), singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = Color.White), cursorBrush = SolidColor(Color.White),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions { onDone() },
        )
    }
}

@Composable
private fun Sheet(onDismiss: () -> Unit, content: @Composable () -> Unit) = Dialog(onDismissRequest = onDismiss) {
    Column(Modifier.width(420.dp).clip(RoundedCornerShape(28.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(24.dp), Arrangement.spacedBy(16.dp)) { content() }
}

@Composable
fun Ask(title: String, text: String, yes: String, onDismiss: () -> Unit, onYes: () -> Unit) = Sheet(onDismiss) {
    Text(title, style = MaterialTheme.typography.titleMedium)
    Text(text, color = Quiet, style = MaterialTheme.typography.bodyMedium)
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp, Alignment.End)) {
        SideButton(stringResource(R.string.dismiss), onClick = onDismiss)
        MainButton(yes) { onDismiss(); onYes() }
    }
}

@Composable
fun AskName(title: String, start: String, onDismiss: () -> Unit, onDone: (String) -> Unit) = Sheet(onDismiss) {
    var name by remember { mutableStateOf(start) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    fun done() {
        if (name.isBlank()) return
        onDismiss()
        onDone(name.trim())
    }
    Text(title, style = MaterialTheme.typography.titleMedium)
    Field(name, { name = it.take(100) }, stringResource(R.string.playlist_name), Modifier.fillMaxWidth(), null, focus, ::done)
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp, Alignment.End)) {
        SideButton(stringResource(R.string.dismiss), onClick = onDismiss)
        MainButton(stringResource(R.string.pc_save), enabled = name.isNotBlank(), onClick = ::done)
    }
}

/** Hangi listeye eklensin? İlk satır yeni liste açar. */
@Composable
fun ChooseList(songs: List<Long>, onDismiss: () -> Unit) {
    val shell = LocalShell.current
    val app = shell.app
    val lists by app.collections.playlists.collectAsState(emptyList())
    var naming by remember { mutableStateOf(false) }
    fun add(id: Long, name: String) {
        app.scope.launch {
            app.collections.add(id, songs)
            shell.tell(shell.text(R.string.added_to_playlist, name))
        }
        onDismiss()
    }
    if (naming) return AskName(stringResource(R.string.new_playlist), "", onDismiss) { name -> app.scope.launch { add(app.collections.create(name), name) } }
    Sheet(onDismiss) {
        Text(stringResource(R.string.add_to_playlist), style = MaterialTheme.typography.titleMedium)
        LazyColumn(Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            item {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button) { naming = true }.padding(8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                    Box(Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(Faint), Alignment.Center) { Icon(painterResource(R.drawable.ic_add), null, Modifier.size(20.dp)) }
                    Text(stringResource(R.string.new_playlist), style = MaterialTheme.typography.bodyLarge)
                }
            }
            items(lists, key = { it.id }) { list ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button) { add(list.id, list.name) }.padding(8.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                    Collage(list.covers.map { it.coverKey to it.coverColor }, Modifier.size(44.dp))
                    Text(list.name, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

/** Windows'un kendi klasör penceresi. */
fun pickFolder(title: String): File? = JFileChooser().run {
    dialogTitle = title
    fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
    if (showOpenDialog(null) == JFileChooser.APPROVE_OPTION) selectedFile else null
}

@Composable
fun ChooseFolder() {
    val shell = LocalShell.current
    val title = stringResource(R.string.pc_choose_folder)
    MainButton(title, R.drawable.ic_folder) { pickFolder(title)?.let(shell::addFolder) }
}
