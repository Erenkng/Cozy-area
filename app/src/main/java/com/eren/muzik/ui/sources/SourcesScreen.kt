package com.eren.muzik.ui.sources

import com.eren.muzik.ui.theme.OnSolid
import com.eren.muzik.ui.theme.Solid
import com.eren.muzik.ui.theme.Ink
import android.os.Build
import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.eren.muzik.MuzikApp
import com.eren.muzik.R
import java.io.IOException
import com.eren.muzik.ui.settings.SwitchItem
import com.eren.muzik.ui.settings.Section
import androidx.compose.ui.platform.LocalUriHandler
import com.eren.muzik.catalog.FreeMusic
import com.eren.muzik.download.OwnSource
import com.eren.muzik.download.SourceException
import com.eren.muzik.download.SourceKind
import com.eren.muzik.download.SourceProblem
import com.eren.muzik.net.Http
import com.eren.muzik.ui.settings.PageColumn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.net.URI
import java.util.UUID

sealed interface AddState {
    data object Idle : AddState
    data object Testing : AddState
    data object Added : AddState
    data class Failed(val problem: SourceProblem) : AddState
}

enum class ClientState { IDLE, TESTING, WRONG, OFFLINE }

class SourcesViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as MuzikApp).container
    val sources: StateFlow<List<OwnSource>> = container.settings.ownSources.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    private val _adding = MutableStateFlow<AddState>(AddState.Idle)
    val adding: StateFlow<AddState> = _adding
    val audius: StateFlow<Boolean> = container.settings.audius.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)
    val jamendo: StateFlow<Boolean> = container.jamendoClient.hasKey.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
    private val _client = MutableStateFlow<ClientState>(ClientState.IDLE)
    val client: StateFlow<ClientState> = _client

    fun setAudius(value: Boolean) { viewModelScope.launch { container.settings.setAudius(value) } }

    fun clientEdited() { if (_client.value != ClientState.TESTING) _client.value = ClientState.IDLE }

    /** Çalıştığı görülmeden saklanmaz. */
    fun saveClient(typed: String) {
        if (_client.value == ClientState.TESTING) return
        val id = FreeMusic.client(typed)
        if (id == null) {
            _client.value = ClientState.WRONG
            return
        }
        _client.value = ClientState.TESTING
        viewModelScope.launch {
            _client.value = try {
                if (container.freeMusic.accepts(id)) {
                    container.jamendoClient.save(id)
                    ClientState.IDLE
                } else ClientState.WRONG
            } catch (_: IOException) {
                ClientState.OFFLINE
            }
        }
    }

    fun dropClient() { viewModelScope.launch { container.jamendoClient.delete() } }

    fun edited() {
        if (_adding.value != AddState.Testing) _adding.value = AddState.Idle
    }

    /** Çalıştığı görülmeden kaydedilmez. */
    fun add(kind: SourceKind, typed: String, user: String, password: String) {
        if (_adding.value == AddState.Testing) return
        val url = OwnSource.address(typed)
        if (url == null) {
            _adding.value = AddState.Failed(SourceProblem.ADDRESS)
            return
        }
        _adding.value = AddState.Testing
        viewModelScope.launch {
            val source = OwnSource(UUID.randomUUID().toString().take(8), kind, url, user.trim())
            _adding.value = try {
                container.ownSources.test(source, password)
                if (password.isNotEmpty()) container.sourcePassword(source.id).save(password)
                // Aynı adres yeniden eklenirse eskisinin yerini alır.
                val (old, others) = container.settings.ownSources.first().partition { it.url == source.url && it.kind == kind }
                container.settings.setOwnSources(others + source)
                old.forEach { container.sourcePassword(it.id).delete() }
                AddState.Added
            } catch (e: SourceException) {
                AddState.Failed(e.problem)
            }
        }
    }

    fun remove(source: OwnSource) {
        viewModelScope.launch {
            container.settings.setOwnSources(container.settings.ownSources.first().filter { it.id != source.id })
            container.sourcePassword(source.id).delete()
        }
    }
}

/** Kullanıcının indirme kaynakları: liste ve yenisini ekleme. */
@Composable
fun SourcesScreen(onBack: () -> Unit, viewModel: SourcesViewModel = viewModel()) = PageColumn(stringResource(R.string.sources_title), onBack) {
    val sources by viewModel.sources.collectAsStateWithLifecycle()
    val state by viewModel.adding.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var kind by rememberSaveable { mutableStateOf(SourceKind.SUBSONIC) }
    var url by rememberSaveable { mutableStateOf("") }
    var user by rememberSaveable { mutableStateOf("") }
    // Parola ekran durumuyla birlikte diske yazılmasın.
    var password by remember { mutableStateOf("") }
    fun add() = viewModel.add(kind, url, user, password)
    val ask = rememberLauncherForActivityResult(RequestPermission()) { add() }
    fun tryAdd() {
        val home = OwnSource.address(url)?.let { Http.isHome(URI(it).host) } == true
        // Android 17 ev ağındaki cihazlara bağlanmayı izne bağlar; 16'da böyle bir izin yok.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN && home && context.checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) != PackageManager.PERMISSION_GRANTED) ask.launch(Manifest.permission.ACCESS_LOCAL_NETWORK) else add()
    }
    FreePart(viewModel)
    Text(stringResource(R.string.sources_own), Modifier.padding(16.dp, 22.dp, 16.dp, 8.dp), style = MaterialTheme.typography.titleLarge)
    Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(16.dp)) {
        Text(stringResource(R.string.sources_intro), style = MaterialTheme.typography.bodyLarge)
        if (sources.isNotEmpty()) {
            Column(Modifier.clip(RoundedCornerShape(24.dp)), Arrangement.spacedBy(2.dp)) {
                sources.forEach { source ->
                    Row(Modifier.fillMaxWidth().background(Ink.copy(alpha = 0.06f)).padding(16.dp, 10.dp, 6.dp, 10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                        Icon(painterResource(if (source.kind == SourceKind.SUBSONIC) R.drawable.ic_cloud else R.drawable.ic_folder), null, Modifier.size(22.dp))
                        Column(Modifier.weight(1f)) {
                            Text(source.name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(listOfNotNull(stringResource(source.kind.label), source.user.ifEmpty { null }).joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton({ viewModel.remove(source) }) { Text(stringResource(R.string.delete)) }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().selectableGroup(), Arrangement.spacedBy(8.dp)) {
            SourceKind.entries.forEach { option ->
                Box(
                    Modifier.weight(1f).clip(CircleShape).background(if (option == kind) Solid else Ink.copy(alpha = 0.10f))
                        .selectable(option == kind, role = Role.RadioButton) { kind = option; viewModel.edited() }.heightIn(min = 48.dp),
                    Alignment.Center,
                ) { Text(stringResource(option.label), style = MaterialTheme.typography.labelLarge, color = if (option == kind) OnSolid else Ink) }
            }
        }
        Text(stringResource(if (kind == SourceKind.SUBSONIC) R.string.sources_about_subsonic else R.string.sources_about_folder), color = MaterialTheme.colorScheme.onSurfaceVariant)
        val next = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next)
        OutlinedTextField(url, { url = it; viewModel.edited() }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.sources_url)) }, singleLine = true, shape = RoundedCornerShape(18.dp), keyboardOptions = next)
        OutlinedTextField(
            user, { user = it; viewModel.edited() }, Modifier.fillMaxWidth(), label = { Text(stringResource(if (kind == SourceKind.SUBSONIC) R.string.sources_user else R.string.sources_user_optional)) },
            singleLine = true, shape = RoundedCornerShape(18.dp), keyboardOptions = next.copy(keyboardType = KeyboardType.Text),
        )
        OutlinedTextField(
            password, { password = it; viewModel.edited() }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.sources_password)) }, singleLine = true, shape = RoundedCornerShape(18.dp),
            visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done), keyboardActions = KeyboardActions { tryAdd() },
        )
        when (val now = state) {
            is AddState.Failed -> Text(stringResource(now.problem.message), color = MaterialTheme.colorScheme.error)
            AddState.Added -> Text(stringResource(R.string.sources_added), style = MaterialTheme.typography.labelLarge)
            else -> Unit
        }
        Button(::tryAdd, Modifier.fillMaxWidth().height(54.dp), state != AddState.Testing && url.isNotBlank() && (kind == SourceKind.FOLDER || user.isNotBlank()), CircleShape, ButtonDefaults.buttonColors(Solid, OnSolid)) {
            Text(stringResource(if (state == AddState.Testing) R.string.sources_testing else R.string.sources_add), style = MaterialTheme.typography.titleMedium)
        }
        Text(stringResource(R.string.sources_privacy), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Audius anahtarı ve Jamendo kimliği. */
@Composable
private fun FreePart(viewModel: SourcesViewModel) {
    val audius by viewModel.audius.collectAsStateWithLifecycle()
    val joined by viewModel.jamendo.collectAsStateWithLifecycle()
    val state by viewModel.client.collectAsStateWithLifecycle()
    val browser = LocalUriHandler.current
    var typed by remember { mutableStateOf("") }
    Text(stringResource(R.string.free_title), Modifier.padding(16.dp, 4.dp), style = MaterialTheme.typography.titleLarge)
    Text(stringResource(R.string.free_intro), Modifier.padding(16.dp, 0.dp, 16.dp, 12.dp), MaterialTheme.colorScheme.onSurfaceVariant)
    Section(null) {
        SwitchItem(stringResource(R.string.audius), stringResource(R.string.audius_note), audius, viewModel::setAudius)
        Column(Modifier.fillMaxWidth().background(Ink.copy(alpha = 0.06f)).padding(18.dp, 14.dp), Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.jamendo), style = MaterialTheme.typography.bodyLarge)
            Text(stringResource(if (joined) R.string.jamendo_on else R.string.jamendo_note), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            if (joined) TextButton(viewModel::dropClient) { Text(stringResource(R.string.jamendo_drop)) }
            else {
                TextButton({ browser.openUri("https://devportal.jamendo.com") }) { Text(stringResource(R.string.jamendo_get)) }
                OutlinedTextField(
                    typed, { typed = it.take(80); viewModel.clientEdited() }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.jamendo_client)) }, singleLine = true, shape = RoundedCornerShape(18.dp),
                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Done), keyboardActions = KeyboardActions { viewModel.saveClient(typed) },
                )
                if (state == ClientState.WRONG || state == ClientState.OFFLINE) Text(stringResource(if (state == ClientState.WRONG) R.string.jamendo_wrong else R.string.jamendo_offline), color = MaterialTheme.colorScheme.error)
                Button({ viewModel.saveClient(typed) }, Modifier.fillMaxWidth().height(50.dp), typed.isNotBlank() && state != ClientState.TESTING, CircleShape, ButtonDefaults.buttonColors(Solid, OnSolid)) {
                    Text(stringResource(if (state == ClientState.TESTING) R.string.sources_testing else R.string.jamendo_save))
                }
            }
        }
    }
}

private val SourceKind.label: Int get() = if (this == SourceKind.SUBSONIC) R.string.sources_kind_subsonic else R.string.sources_kind_folder

private val SourceProblem.message: Int
    get() = when (this) {
        SourceProblem.ADDRESS -> R.string.sources_bad_address
        SourceProblem.INSECURE -> R.string.sources_insecure
        SourceProblem.OFFLINE -> R.string.sources_offline
        SourceProblem.LOGIN -> R.string.sources_login
        SourceProblem.WRONG_KIND -> R.string.sources_wrong_kind
        SourceProblem.EMPTY -> R.string.sources_empty
    }
