package com.eren.muzik.ui.player

import com.eren.muzik.ui.theme.Solid
import com.eren.muzik.ui.theme.Ink
import android.Manifest
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.eren.muzik.R
import com.eren.muzik.data.PlayableSong
import com.eren.muzik.player.AudioQuality
import com.eren.muzik.player.QualityLabel
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.theme.LyricStyle
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private val Quiet get() = Ink.copy(alpha = 0.78f)

@get:DrawableRes
val OutputKind.icon
    get() = when (this) {
        OutputKind.HEADPHONES, OutputKind.WIRED -> R.drawable.ic_headphones
        else -> R.drawable.ic_speaker
    }

/** Ses çıkışı: ne bağlı, şarjı ne kadar, ses ne kadar açık; başka cihaza geçme. */
@Composable
fun OutputCard(output: Output, onPermission: () -> Unit, onSwitch: () -> Unit) {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(canReadBattery(context)) }
    val activity = LocalActivity.current
    var byButton by remember { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(RequestPermission()) {
        allowed = it
        onPermission()
        // Android iki kez reddedilen izni bir daha sormaz; o zaman düğme uygulama ayarını açar.
        if (!it && byButton && activity?.shouldShowRequestPermissionRationale(Manifest.permission.BLUETOOTH_CONNECT) == false) {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri()))
        }
    }
    // Kulaklık bağlıyken kart ilk açıldığında izin kendiliğinden istenir; reddedildiyse yalnız düğmeyle.
    LaunchedEffect(output.bluetooth) {
        val refused = activity?.shouldShowRequestPermissionRationale(Manifest.permission.BLUETOOTH_CONNECT) != false
        if (output.bluetooth && !allowed && !refused) request.launch(Manifest.permission.BLUETOOTH_CONNECT)
    }
    Column(Modifier.fillMaxWidth().padding(CardGap), Arrangement.spacedBy(16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).background(Ink.copy(alpha = 0.14f), CircleShape), Alignment.Center) { Icon(painterResource(output.kind.icon), null, Modifier.size(26.dp)) }
            Column(Modifier.weight(1f)) {
                Text(output.name ?: stringResource(R.string.audio_output), style = MaterialTheme.typography.headlineSmall)
                Text(stringResource(output.kind.label(output.bluetooth)), style = MaterialTheme.typography.bodyMedium, color = Quiet)
            }
        }
        if (output.bluetooth) {
            when {
                output.battery != null -> Battery(output.battery)
                allowed -> Text(stringResource(R.string.battery_unknown), color = Quiet, style = MaterialTheme.typography.bodyMedium)
                else -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.battery_permission), color = Quiet, style = MaterialTheme.typography.bodyMedium)
                    WhiteButton(R.string.battery_show) {
                        byButton = true
                        request.launch(Manifest.permission.BLUETOOTH_CONNECT)
                    }
                }
            }
        }
        Volume(context)
        WhiteButton(R.string.switch_output, onSwitch)
    }
}

/** Dolan kapsül; azaldıkça rengi uyarır. */
@Composable
private fun Battery(level: Int) {
    val filled by animateFloatAsState(level / 100f, Motion.slowSpatial(), label = "şarj")
    val color = when {
        level <= 15 -> Color(0xFFFF6B5E)
        level <= 30 -> Color(0xFFFFB84D)
        else -> Color(0xFF6BE08A)
    }
    val description = stringResource(R.string.battery_level, level)
    Row(Modifier.semantics(mergeDescendants = true) { contentDescription = description }, Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Text("%$level", style = LyricStyle)
        Box(Modifier.weight(1f).height(30.dp).clip(RoundedCornerShape(10.dp)).background(Ink.copy(alpha = 0.16f))) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(filled.coerceIn(0.03f, 1f)).background(color, RoundedCornerShape(10.dp)))
        }
        Text(stringResource(R.string.battery), color = Quiet, style = MaterialTheme.typography.labelLarge)
    }
}

/** Telefonun medya sesi. Tuşlarla değişince de kayar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Volume(context: Context) {
    val audio = remember { context.getSystemService(AudioManager::class.java) }
    val max = remember { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    val state = remember { SliderState(audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat(), 0, 0f..max.toFloat()) }
    var dragging by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(300)
            val now = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
            if (!dragging && now != state.value.roundToInt()) state.value = now.toFloat()
        }
    }
    val description = stringResource(R.string.volume)
    val colors = SliderDefaults.colors(activeTrackColor = Ink, inactiveTrackColor = Ink.copy(alpha = 0.22f))
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(R.drawable.ic_volume), null, Modifier.size(24.dp))
        Slider(
            state = state,
            onValueChange = {
                dragging = true
                state.value = it
                val next = it.roundToInt()
                if (next != audio.getStreamVolume(AudioManager.STREAM_MUSIC)) audio.setStreamVolume(AudioManager.STREAM_MUSIC, next, 0)
            },
            onValueChangeFinished = { dragging = false },
            thumb = { Box(Modifier.size(20.dp).background(Solid, CircleShape)) },
            track = { SliderDefaults.Track(it, Modifier.height(8.dp), colors = colors, drawStopIndicator = {}, thumbTrackGapSize = 0.dp) },
            modifier = Modifier.weight(1f).semantics { contentDescription = description },
        )
    }
}

/** Çalan sesin gerçek biçimi. */
@Composable
fun QualityCard(song: PlayableSong, quality: AudioQuality?) = Column(Modifier.fillMaxWidth().padding(26.dp), Arrangement.spacedBy(12.dp)) {
    val label = QualityLabel.of(if (song.online) quality?.codec else song.codec, song.bitrate, quality)
    Text(label?.format ?: stringResource(R.string.online), style = LyricStyle)
    val note = when {
        song.online -> R.string.quality_note_online
        label?.kind == QualityLabel.Kind.HI_RES -> R.string.quality_note_hires
        label?.kind == QualityLabel.Kind.LOSSLESS -> R.string.quality_note_lossless
        else -> R.string.quality_note_lossy
    }
    Text(stringResource(note), color = Quiet, style = MaterialTheme.typography.bodyMedium)
    val locale = LocalLocale.current.platformLocale
    val rows = listOfNotNull(
        song.bitrate?.takeIf { it > 0 }?.let { R.string.quality_bitrate to stringResource(R.string.kbps, (it + 500) / 1000) },
        quality?.sampleRate?.let { R.string.quality_rate to String.format(locale, "%.1f kHz", it / 1000f) },
        quality?.bits?.takeIf { label?.kind != QualityLabel.Kind.LOSSY }?.let { R.string.quality_bits to stringResource(R.string.bits, it) },
        song.sizeBytes.takeIf { it > 0 }?.let { R.string.quality_size to stringResource(R.string.megabytes, String.format(locale, "%.1f", it / 1_000_000.0)) },
        song.album?.let { R.string.quality_album to it },
        song.folder.takeIf { it.isNotEmpty() }?.let { R.string.quality_folder to it },
    )
    rows.forEach { (name, value) ->
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp)) {
            Text(stringResource(name), Modifier.width(110.dp), color = Quiet, style = MaterialTheme.typography.bodyMedium)
            Text(value, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
        }
    }
}

class MenuLine(@param:DrawableRes val icon: Int, val text: String, val onClick: () -> Unit)

@Composable
fun MenuCard(title: String, lines: List<MenuLine>) = Column(Modifier.width(300.dp).verticalScroll(rememberScrollState()).padding(vertical = 18.dp)) {
    Text(title, Modifier.padding(24.dp, 6.dp, 24.dp, 8.dp), style = MaterialTheme.typography.titleMedium, maxLines = 2)
    lines.forEach { line ->
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = line.onClick).heightIn(min = 52.dp).padding(horizontal = 24.dp),
            Arrangement.spacedBy(16.dp),
            Alignment.CenterVertically,
        ) {
            Icon(painterResource(line.icon), null, Modifier.size(22.dp))
            Text(line.text, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun WhiteButton(text: Int, onClick: () -> Unit) = Button(
    onClick, Modifier.fillMaxWidth().height(48.dp), shape = CircleShape, colors = ButtonDefaults.buttonColors(Ink, Color.Black),
) { Text(stringResource(text)) }

private fun OutputKind.label(bluetooth: Boolean): Int = when (this) {
    OutputKind.PHONE -> R.string.output_phone
    OutputKind.WIRED -> R.string.output_wired
    else -> if (bluetooth) R.string.output_bluetooth else R.string.output_other
}
