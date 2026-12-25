package com.eren.muzik.ui.update

import com.eren.muzik.ui.components.snowyCard
import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.eren.muzik.MuzikApp
import com.eren.muzik.R
import com.eren.muzik.ui.settings.Item
import com.eren.muzik.ui.settings.Section
import com.eren.muzik.ui.settings.SwitchItem
import com.eren.muzik.ui.theme.BrandInk
import com.eren.muzik.update.UpdateState
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class UpdateViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as MuzikApp).container
    private val updater = container.updater
    val installed get() = updater.installed
    val state = updater.state
    val automatic = container.settings.autoUpdate.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    fun setAutomatic(value: Boolean) {
        viewModelScope.launch { container.settings.setAutoUpdate(value) }
    }

    fun check() {
        viewModelScope.launch { updater.check() }
    }

    /** Android'in izni yoksa false. */
    fun install(): Boolean {
        if (!updater.mayInstall) return false
        viewModelScope.launch { updater.install() }
        return true
    }
}

@Composable
fun UpdateSection(viewModel: UpdateViewModel = viewModel()) = Section(null) {
    val automatic by viewModel.automatic.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    var asking by remember { mutableStateOf(false) }
    SwitchItem(stringResource(R.string.auto_update), stringResource(R.string.auto_update_note), automatic, viewModel::setAutomatic)
    when (val now = state) {
        is UpdateState.Ready -> Item(stringResource(R.string.update_ready, now.release.version), stringResource(R.string.update_install)) { if (!viewModel.install()) asking = true }
        is UpdateState.Found -> Item(stringResource(R.string.update_found, now.release.version), stringResource(R.string.update_download, now.release.megabytes)) { viewModel.check() }
        else -> Item(
            stringResource(if (now is UpdateState.Installing) R.string.update_installing else R.string.update_check),
            when (now) {
                UpdateState.Checking -> stringResource(R.string.update_checking)
                UpdateState.Latest -> stringResource(R.string.update_latest, viewModel.installed)
                is UpdateState.Loading -> stringResource(R.string.update_loading, now.version, (now.progress * 100).toInt())
                UpdateState.Offline -> stringResource(R.string.update_offline)
                UpdateState.Failed -> stringResource(R.string.update_failed)
                else -> stringResource(R.string.update_installed, viewModel.installed)
            },
        ) { if (now !is UpdateState.Loading && now !is UpdateState.Installing) viewModel.check() }
    }
    if (asking) AllowDialog { asking = false }
}

/** Ana ekranda, yeni sürüm indiyse ya da mobil veride bulunduysa. */
@Composable
fun UpdateCard(viewModel: UpdateViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val ready = state as? UpdateState.Ready
    val loading = state as? UpdateState.Loading
    val release = ready?.release ?: (state as? UpdateState.Found)?.release
    // Kullanıcının istediği indirme de burada izlenir; kendiliğinden inen sessizdir.
    var asked by remember { mutableStateOf(false) }
    if (release == null && !(asked && loading != null)) return
    var asking by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().padding(16.dp, 0.dp, 16.dp, 12.dp).snowyCard("güncelleme", 22.dp, 8.dp).clip(RoundedCornerShape(22.dp)).background(Color.White.copy(alpha = 0.1f)).padding(16.dp, 10.dp, 10.dp, 10.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                if (release == null) stringResource(R.string.update_loading, loading?.version.orEmpty(), ((loading?.progress ?: 0f) * 100).toInt()) else stringResource(if (ready != null) R.string.update_ready else R.string.update_found, release.version),
                style = MaterialTheme.typography.titleMedium,
            )
            if (release != null) Text(if (ready != null) stringResource(R.string.update_restart_note) else stringResource(R.string.update_download, release.megabytes), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (release != null) Button({ if (ready == null) { asked = true; viewModel.check() } else if (!viewModel.install()) asking = true }, colors = ButtonDefaults.buttonColors(Color.White, BrandInk)) {
            Text(stringResource(if (ready != null) R.string.update_install else R.string.download))
        }
    }
    if (asking) AllowDialog { asking = false }
}

@Composable
private fun AllowDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { Text(stringResource(R.string.update_allow)) },
        confirmButton = { TextButton({ onDismiss(); context.openInstallSettings() }) { Text(stringResource(R.string.share_open_settings)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.dismiss)) } },
    )
}

private fun Context.openInstallSettings() = startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.fromParts("package", packageName, null)))
