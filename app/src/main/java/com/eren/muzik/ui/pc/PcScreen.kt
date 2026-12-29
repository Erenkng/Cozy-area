package com.eren.muzik.ui.pc

import com.eren.muzik.ui.theme.OnSolid
import com.eren.muzik.ui.theme.Solid
import com.eren.muzik.ui.theme.Ink
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.eren.muzik.R
import com.eren.muzik.ui.friends.FriendsViewModel
import com.eren.muzik.ui.friends.PcBadge
import com.eren.muzik.ui.settings.Section
import com.eren.muzik.ui.settings.SwitchItem

/** Bilgisayarla bağ: eşleşilen bilgisayar, bulunma ayarı ve bağı kaldırma. */
@Composable
internal fun PcPart(viewModel: FriendsViewModel = viewModel()) {
    val view by viewModel.pc.view.collectAsStateWithLifecycle()
    val visible by viewModel.pcVisible.collectAsStateWithLifecycle()
    val paired = view.paired
    var leaving by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(24.dp, 18.dp, 24.dp, 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
        PcBadge(84.dp)
        Text(paired?.name ?: stringResource(R.string.pc_none), Modifier.padding(top = 8.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.headlineSmall)
        val context = LocalContext.current
        val synced = view.syncedAt?.let { DateUtils.formatDateTime(context, it, DateUtils.FORMAT_SHOW_TIME) }
        Text(
            when {
                paired == null -> stringResource(R.string.pc_how)
                view.connected && synced != null -> stringResource(R.string.pc_synced, synced)
                view.connected -> stringResource(R.string.pc_connected)
                else -> stringResource(R.string.pc_away)
            },
            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
        )
    }
    Allow()
    Section(null) {
        SwitchItem(stringResource(R.string.pc_visible), stringResource(R.string.pc_visible_note), visible, viewModel::setPcVisible)
    }
    Text(stringResource(R.string.pc_note), Modifier.padding(24.dp, 6.dp), MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    if (paired != null) Button({ leaving = true }, Modifier.fillMaxWidth().padding(16.dp, 10.dp).heightIn(min = 52.dp), shape = CircleShape, colors = ButtonDefaults.buttonColors(Ink.copy(alpha = 0.14f), Ink)) {
        Text(stringResource(R.string.pc_forget))
    }
    if (leaving) AlertDialog(
        onDismissRequest = { leaving = false },
        title = { Text(stringResource(R.string.pc_forget)) },
        text = { Text(stringResource(R.string.pc_forget_text)) },
        confirmButton = { TextButton({ leaving = false; viewModel.pc.forget() }) { Text(stringResource(R.string.pc_forget_yes)) } },
        dismissButton = { TextButton({ leaving = false }) { Text(stringResource(R.string.dismiss)) } },
    )
}

/** Ev ağına erişim Android 17'de izinle; bildirim izni uygulama arkadayken sorabilmek için. */
@Composable
private fun Allow() {
    val context = LocalContext.current
    var asked by remember { mutableIntStateOf(0) }
    val ask = rememberLauncherForActivityResult(RequestMultiplePermissions()) { asked++ }
    val network = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN) Manifest.permission.ACCESS_LOCAL_NETWORK else null
    val missing = remember(asked) { listOfNotNull(Manifest.permission.POST_NOTIFICATIONS, network).filter { context.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED } }
    if (missing.isEmpty()) return
    Column(Modifier.fillMaxWidth().padding(16.dp, 6.dp), Arrangement.spacedBy(10.dp)) {
        Text(stringResource(if (network in missing) R.string.pc_permission else R.string.pc_permission_note), Modifier.padding(horizontal = 8.dp), MaterialTheme.colorScheme.onSurfaceVariant)
        Button({ ask.launch(missing.toTypedArray()) }, Modifier.fillMaxWidth().heightIn(min = 52.dp), shape = CircleShape, colors = ButtonDefaults.buttonColors(Solid, OnSolid)) { Text(stringResource(R.string.friends_find)) }
    }
}
