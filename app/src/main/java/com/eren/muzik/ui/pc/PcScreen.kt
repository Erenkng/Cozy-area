package com.eren.muzik.ui.pc

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.eren.muzik.MuzikApp
import com.eren.muzik.R
import com.eren.muzik.link.LinkCommand
import com.eren.muzik.link.PairProblem
import com.eren.muzik.link.PairedPc
import com.eren.muzik.link.PcView
import com.eren.muzik.share.Invite
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.components.PercentSlider
import com.eren.muzik.ui.components.PlayButton
import com.eren.muzik.ui.components.ToggleIcon
import com.eren.muzik.ui.components.WaitingRing
import com.eren.muzik.ui.gesture.rememberHaptics
import com.eren.muzik.ui.player.ProgressLine
import com.eren.muzik.ui.settings.PageColumn
import com.eren.muzik.ui.theme.BrandInk
import com.eren.muzik.ui.theme.ReadableColor
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class PcViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as MuzikApp).container
    private val link = container.pcLink
    val view: StateFlow<PcView> = link.view
    val paired: StateFlow<PairedPc?> = container.settings.pairedPc.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun pair(code: String) {
        container.pairPc(code)
    }

    fun command(command: LinkCommand) {
        viewModelScope.launch { link.command(command) }
    }

    fun position() = link.position()

    fun sync() {
        viewModelScope.launch { link.sync() }
    }

    fun forget() {
        viewModelScope.launch { link.forget() }
    }
}

/** Bilgisayar: eşleşmeden önce kod, sonra kumanda. */
@Composable
fun PcScreen(onBack: () -> Unit, viewModel: PcViewModel = viewModel()) = PageColumn(stringResource(R.string.pc_title), onBack) {
    val paired by viewModel.paired.collectAsStateWithLifecycle()
    val view by viewModel.view.collectAsStateWithLifecycle()
    Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(16.dp)) {
        val pc = paired
        if (pc == null) Pairing(view, viewModel::pair)
        else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (view.connected) Icon(painterResource(R.drawable.ic_computer), null, Modifier.size(24.dp)) else WaitingRing(Modifier.size(24.dp), Color.White, 2.5.dp)
                Column {
                    Text(stringResource(if (view.connected) R.string.pc_on else R.string.pc_off, pc.name), style = MaterialTheme.typography.titleMedium)
                    if (!view.connected) Text(stringResource(R.string.pc_off_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (view.connected) Remote(view, viewModel)
            Sync(view, viewModel)
        }
    }
}

@Composable
private fun Pairing(view: PcView, onPair: (String) -> Unit) {
    val context = LocalContext.current
    var code by rememberSaveable { mutableStateOf("") }
    val ready = code.length == Invite.CODE_LENGTH && !view.pairing
    val ask = rememberLauncherForActivityResult(RequestPermission()) { onPair(code) }
    fun pair() {
        if (!ready) return
        // Android 17 ev ağındaki cihazlara bağlanmayı izne bağlar; 16'da böyle bir izin yok.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN && context.checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) != PackageManager.PERMISSION_GRANTED) ask.launch(Manifest.permission.ACCESS_LOCAL_NETWORK) else onPair(code)
    }
    Text(stringResource(R.string.pc_intro), style = MaterialTheme.typography.bodyLarge)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        listOf(R.string.pc_step_same, R.string.pc_step_open, R.string.pc_step_code).forEachIndexed { i, step ->
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(32.dp).background(Color.White.copy(alpha = 0.12f), CircleShape), Alignment.Center) { Text("${i + 1}", style = MaterialTheme.typography.labelLarge) }
                Text(stringResource(step), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
    OutlinedTextField(
        code, { code = Invite.cleanCode(it) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.pc_code)) }, singleLine = true, shape = RoundedCornerShape(24.dp),
        textStyle = MaterialTheme.typography.titleLarge.copy(letterSpacing = 4.sp, textAlign = TextAlign.Center),
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Characters, autoCorrectEnabled = false, imeAction = ImeAction.Go), keyboardActions = KeyboardActions { pair() },
    )
    view.problem?.let {
        Text(
            stringResource(
                when (it) {
                    PairProblem.NOT_FOUND -> R.string.pc_not_found
                    PairProblem.WRONG_CODE -> R.string.pc_wrong_code
                    PairProblem.NO_NETWORK -> R.string.pc_no_network
                    PairProblem.FAILED -> R.string.pc_failed
                },
            ),
            color = MaterialTheme.colorScheme.error,
        )
    }
    Button(::pair, Modifier.fillMaxWidth().heightIn(min = 56.dp), ready, CircleShape, ButtonDefaults.buttonColors(Color.White, BrandInk)) {
        Text(stringResource(if (view.pairing) R.string.pc_pairing else R.string.pc_pair), style = MaterialTheme.typography.titleMedium)
    }
}

/** Kumanda: bilgisayarda çalan, düğmeleri, sesi ve sırası. */
@Composable
private fun Remote(view: PcView, viewModel: PcViewModel) {
    val haptics = rememberHaptics()
    val state = view.state
    val ground = Color(ReadableColor.background(state.color ?: 0xFF4A4946.toInt()))
    fun tell(command: LinkCommand) {
        haptics.click()
        viewModel.command(command)
    }
    if (state.title == null) return Text(stringResource(R.string.pc_nothing), Modifier.padding(vertical = 24.dp), style = MaterialTheme.typography.titleMedium)
    var position by remember { mutableLongStateOf(0L) }
    LaunchedEffect(view.stateAt, state.playing) {
        while (true) {
            position = viewModel.position()
            delay(250)
        }
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(36.dp)).background(ground).padding(20.dp), Arrangement.spacedBy(14.dp)) {
        val picture = remember(view.cover) { view.cover?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }?.asImageBitmap() }
        Box(Modifier.fillMaxWidth().aspectRatio(1.35f).clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.10f)), Alignment.Center) {
            if (picture != null) Image(picture, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else Icon(painterResource(R.drawable.ic_note), null, Modifier.size(56.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(state.title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(state.artist ?: stringResource(R.string.unknown_artist), color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconAction(if (state.liked) R.drawable.ic_heart_filled else R.drawable.ic_heart, stringResource(if (state.liked) R.string.unlike else R.string.like), { tell(LinkCommand.Like) }, tint = Color.White)
        }
        ProgressLine({ position }, state.durationMs, Color.White, { viewModel.command(LinkCommand.Seek(it)) })
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            ToggleIcon(R.drawable.ic_shuffle, stringResource(if (state.shuffle) R.string.shuffle_on else R.string.shuffle_off), state.shuffle, Color.White) { tell(LinkCommand.Shuffle) }
            IconAction(R.drawable.ic_previous, stringResource(R.string.previous), { tell(LinkCommand.Previous) }, size = 60.dp, iconSize = 38.dp, tint = Color.White)
            PlayButton(state.playing, Color.White, ground, 72.dp, { tell(LinkCommand.Toggle) })
            IconAction(R.drawable.ic_next, stringResource(R.string.next), { tell(LinkCommand.Next) }, size = 60.dp, iconSize = 38.dp, tint = Color.White)
            ToggleIcon(
                if (state.repeat == 2) R.drawable.ic_repeat_one else R.drawable.ic_repeat,
                stringResource(when (state.repeat) { 0 -> R.string.repeat_off; 1 -> R.string.repeat_all; else -> R.string.repeat_one }), state.repeat > 0, Color.White,
            ) { tell(LinkCommand.Repeat) }
        }
        PercentSlider(stringResource(R.string.pc_sound_level), (state.volume * 100).roundToInt(), { viewModel.command(LinkCommand.Volume(it / 100f)) })
    }
    if (state.queue.size > 1) Column {
        Text(stringResource(R.string.pc_next), Modifier.padding(6.dp, 6.dp), style = MaterialTheme.typography.titleMedium)
        state.queue.drop(1).take(20).forEach { song ->
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button) { tell(LinkCommand.Jump(song.item)) }.padding(12.dp, 9.dp)) {
                Text(song.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(song.artist ?: stringResource(R.string.unknown_artist), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun Sync(view: PcView, viewModel: PcViewModel) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    var asking by remember { mutableStateOf(false) }
    view.synced?.let { Text(stringResource(R.string.pc_synced, it.songs, it.lists), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) }
    if (view.connected) Button(viewModel::sync, Modifier.fillMaxWidth().height(52.dp), !view.syncing, CircleShape, ButtonDefaults.buttonColors(Color.White.copy(alpha = 0.14f), Color.White)) {
        Text(stringResource(if (view.syncing) R.string.pc_syncing else R.string.pc_sync), style = MaterialTheme.typography.labelLarge)
    }
    TextButton({ asking = true }) { Text(stringResource(R.string.pc_forget)) }
    if (asking) AlertDialog(
        onDismissRequest = { asking = false }, title = { Text(stringResource(R.string.pc_forget)) }, text = { Text(stringResource(R.string.pc_forget_ask)) },
        confirmButton = { TextButton({ asking = false; viewModel.forget() }) { Text(stringResource(R.string.remove)) } }, dismissButton = { TextButton({ asking = false }) { Text(stringResource(R.string.dismiss)) } },
    )
}
