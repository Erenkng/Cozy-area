package com.eren.muzik.pc.ui

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.BoxWithConstraints
import com.eren.muzik.ui.components.mixIndex
import com.eren.muzik.ui.components.GlowPill
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.eren.muzik.R
import com.eren.muzik.data.PlayableSong
import com.eren.muzik.data.ShuffleMode
import com.eren.muzik.player.RepeatMode
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.components.LikeButton
import com.eren.muzik.ui.components.PlayButton
import com.eren.muzik.ui.player.BeatFlow
import com.eren.muzik.ui.player.Liquid
import com.eren.muzik.ui.player.LocalMixing
import com.eren.muzik.ui.player.MixingShort
import com.eren.muzik.ui.player.rememberMeshColors
import com.eren.muzik.ui.theme.BrandInk
import kotlinx.coroutines.delay

val BarHeight = 76.dp

/** Bundan genişi bir bakışta görülmez; pencere ne kadar büyük olursa olsun oynatıcı ortada toplu durur. */
private val BarWidth = 800.dp

/** Altta, ortada yüzen toplu oynatıcı: içinde sözlerin zeminindeki sıvı akar. Dar yerde ses ve uyku gizlenir. */
@Composable
internal fun PlayerBar(song: PlayableSong?, clock: State<Float>, beat: BeatFlow, modifier: Modifier = Modifier) = BoxWithConstraints(modifier.widthIn(max = BarWidth).fillMaxWidth()) {
    val shell = LocalShell.current
    val roomy = maxWidth >= 700.dp
    val colors = rememberMeshColors(song?.coverKey, song?.coverColor, exact = true)
    val liquid = remember { Liquid() }
    val radio by shell.app.radio.state.collectAsState()
    Row(
        Modifier.fillMaxWidth().height(BarHeight).shadow(30.dp, RoundedCornerShape(26.dp), ambientColor = Color.Black, spotColor = Color.Black).clip(RoundedCornerShape(26.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .drawBehind { if (song != null) liquid.draw(this, Rect(0f, 0f, size.width, size.height), 26.dp.toPx(), colors, clock.value, beat, alpha = 0.92f) }
            .padding(horizontal = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f), Arrangement.spacedBy(11.dp), Alignment.CenterVertically) {
            if (song != null) {
                Cover(song.coverKey, song.coverColor, Modifier.size(54.dp).clip(RoundedCornerShape(15.dp)).clickable(role = Role.Button, onClickLabel = stringResource(R.string.pc_stage)) { shell.stage = !shell.stage }, shape = RoundedCornerShape(15.dp))
                Column(Modifier.weight(1f, fill = false), Arrangement.spacedBy(1.dp)) {
                    Text(song.title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val mixing = LocalMixing.current
                    if (mixing.on) MixingShort(mixing, MaterialTheme.typography.bodySmall)
                    else Text(
                        song.artist ?: stringResource(R.string.unknown_artist), Modifier.clip(RoundedCornerShape(6.dp)).clickable { shell.openArtistOf(song.id) },
                        color = Color.White.copy(alpha = 0.82f), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                LikeButton(song.id, song.liked, Color.White, { shell.like(song.id) }, Modifier.size(36.dp))
            }
        }
        Column(Modifier.width(if (roomy) 312.dp else 236.dp), Arrangement.spacedBy(0.dp), Alignment.CenterHorizontally) {
            Controls(song != null, 40.dp, 2.dp)
            SeekLine(song)
        }
        Row(Modifier.weight(1f), Arrangement.End, Alignment.CenterVertically) {
            if (roomy) SleepButton()
            IconAction(R.drawable.ic_lyrics, stringResource(R.string.lyrics_open), { shell.stage = !shell.stage }, size = 36.dp, iconSize = 18.dp)
            IconAction(R.drawable.ic_queue, stringResource(R.string.queue), { shell.queueOpen = !shell.queueOpen }, Modifier.clip(CircleShape).background(Color.White.copy(alpha = if (shell.queueOpen) 0.2f else 0f)), size = 36.dp, iconSize = 18.dp)
            IconAction(R.drawable.ic_computer, stringResource(R.string.pc_mini), { shell.mini = true }, size = 36.dp, iconSize = 18.dp)
            if (roomy) VolumeLine(Modifier.padding(start = 2.dp, end = 4.dp).width(92.dp))
        }
    }
    // Mix hazırlanırken oynatıcının üstünde ışır; düğmelere yer kalır.
    radio.working?.let { GlowPill(stringResource(R.string.mix_making), mixIndex(it), Modifier.align(Alignment.TopCenter).offset(y = (-38).dp)) }
}

/** Karıştır, önceki, çal, sonraki, tekrar. */
@Composable
internal fun Controls(enabled: Boolean, playSize: Dp, spacing: Dp = 6.dp) {
    val shell = LocalShell.current
    val player = shell.app.player
    val state by player.state.collectAsState()
    val on by player.playing.collectAsState()
    val waiting by player.buffering.collectAsState()
    Row(horizontalArrangement = Arrangement.spacedBy(spacing), verticalAlignment = Alignment.CenterVertically) {
        ShuffleButton(state.shuffle)
        IconAction(R.drawable.ic_previous, stringResource(R.string.previous), player::previous, size = 44.dp, iconSize = 26.dp)
        PlayButton(on, Color.White, BrandInk, playSize, { if (enabled) player.togglePlay() }, connecting = waiting)
        IconAction(R.drawable.ic_next, stringResource(R.string.next), player::next, size = 44.dp, iconSize = 26.dp)
        val repeat = state.repeat
        IconAction(
            if (repeat == RepeatMode.ONE) R.drawable.ic_repeat_one else R.drawable.ic_repeat,
            stringResource(when (repeat) { RepeatMode.OFF -> R.string.repeat_off; RepeatMode.ALL -> R.string.repeat_all; RepeatMode.ONE -> R.string.repeat_one }),
            player::cycleRepeat, tint = Color.White.copy(alpha = if (repeat == RepeatMode.OFF) 0.5f else 1f),
        )
    }
}

/** Dokununca açar kapatır; sağ tıklayınca karıştırma biçimi seçilir. */
@Composable
private fun ShuffleButton(on: Boolean) {
    val shell = LocalShell.current
    WithMenu({
        listOf(ShuffleMode.SMART to R.string.shuffle_smart, ShuffleMode.PURE to R.string.shuffle_pure, ShuffleMode.DISCOVER to R.string.shuffle_discover, ShuffleMode.FAVORITES to R.string.shuffle_favorites, ShuffleMode.FRESH to R.string.shuffle_fresh)
            .map { (mode, name) -> Choice(R.drawable.ic_shuffle, shell.text(name)) { shell.app.player.shuffleAs(mode) } } + Choice(R.drawable.ic_list, shell.text(R.string.shuffle_none)) { shell.app.player.shuffleAs(null) }
    }) {
        IconAction(R.drawable.ic_shuffle, stringResource(if (on) R.string.shuffle_on else R.string.shuffle_off), shell.app.player::toggleShuffle, tint = Color.White.copy(alpha = if (on) 1f else 0.5f))
    }
}

/** Duyulan yer; yalnız ekranda gerektiği sıklıkta sorulur. */
@Composable
internal fun rememberPosition(): State<Long> {
    val player = LocalShell.current.app.player
    val on by player.playing.collectAsState()
    val item by player.state.collectAsState()
    val position = remember { mutableLongStateOf(player.positionMs) }
    LaunchedEffect(on, item.current?.id) {
        while (true) {
            position.longValue = player.positionMs
            delay(if (on) 200 else 500)
        }
    }
    return position
}

@Composable
internal fun SeekLine(song: PlayableSong?, modifier: Modifier = Modifier) {
    val shell = LocalShell.current
    val position by rememberPosition()
    var aimed by remember { mutableStateOf<Float?>(null) }
    val length = song?.durationMs?.coerceAtLeast(1) ?: 1L
    val shown = aimed?.let { (it * length).toLong() } ?: position
    Row(modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        val digits = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum")
        Text(if (song == null) "" else time(shown), Modifier.width(42.dp), Color.White.copy(alpha = 0.8f), style = digits, textAlign = androidx.compose.ui.text.style.TextAlign.End)
        Track((shown.toFloat() / length).coerceIn(0f, 1f), song != null, stringResource(R.string.seek), Modifier.weight(1f), onAim = { aimed = it }) {
            aimed = null
            shell.app.player.seekTo((it * length).toLong())
        }
        Text(if (song == null) "" else "-" + time(length - shown), Modifier.width(42.dp), Color.White.copy(alpha = 0.8f), style = digits)
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun VolumeLine(modifier: Modifier) {
    val player = LocalShell.current.app.player
    val volume by player.volume.collectAsState()
    var before by remember { mutableFloatStateOf(0.6f) }
    Row(modifier.onPointerEvent(PointerEventType.Scroll) { event -> player.volume.value = (player.volume.value - event.changes.first().scrollDelta.y * 0.04f).coerceIn(0f, 1f) }, Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
        IconAction(
            R.drawable.ic_volume, stringResource(if (volume > 0f) R.string.pc_mute else R.string.pc_unmute),
            { if (volume > 0f) { before = volume; player.volume.value = 0f } else player.volume.value = before }, size = 34.dp, iconSize = 18.dp, tint = Color.White.copy(alpha = if (volume > 0f) 1f else 0.4f),
        )
        Track(volume, true, stringResource(R.string.pc_volume), Modifier.weight(1f), onAim = { player.volume.value = it }) { player.volume.value = it }
    }
}

/** İnce kaydırıcı: üstüne gelince kalınlaşır, topuzu belirir. Tıklanan yere gider, sürüklenir. */
@Composable
fun Track(value: Float, enabled: Boolean, name: String, modifier: Modifier = Modifier, onAim: (Float) -> Unit, onSet: (Float) -> Unit) {
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val aim by rememberUpdatedState(onAim)
    val set by rememberUpdatedState(onSet)
    Box(
        modifier.height(22.dp).hoverable(source).semantics {
            contentDescription = name
            progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..1f)
            setProgress { set(it); true }
        }.then(
            if (!enabled) Modifier else Modifier.pointerInput(Unit) { detectTapGestures { set((it.x / size.width).coerceIn(0f, 1f)) } }.pointerInput(Unit) {
                var last = 0f
                detectDragGestures(onDragEnd = { set(last) }, onDragCancel = { set(last) }) { change, _ ->
                    last = (change.position.x / size.width).coerceIn(0f, 1f)
                    aim(last)
                }
            },
        ).drawBehind {
            val thick = (if (hovered && enabled) 6.dp else 4.dp).toPx()
            val top = (size.height - thick) / 2
            val round = CornerRadius(thick / 2)
            drawRoundRect(Color.White.copy(alpha = 0.24f), Offset(0f, top), Size(size.width, thick), round)
            drawRoundRect(Color.White, Offset(0f, top), Size(size.width * value, thick), round)
            if (hovered && enabled) drawCircle(Color.White, 7.dp.toPx(), Offset(size.width * value, size.height / 2))
        },
    )
}

@Composable
private fun SleepButton() {
    val shell = LocalShell.current
    val timer = shell.app.sleep
    val plan by timer.plan.collectAsState()
    var open by remember { mutableStateOf(false) }
    Box {
        IconAction(if (plan == null) R.drawable.ic_moon else R.drawable.ic_moon_filled, stringResource(R.string.sleep_timer), { open = true })
        DropdownMenu(open, { open = false }, shape = RoundedCornerShape(18.dp), containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
            @Composable fun line(text: String, act: () -> Unit) = DropdownMenuItem({ Text(text, style = MaterialTheme.typography.bodyMedium) }, { open = false; act() })
            listOf(15, 30, 45, 60, 90).forEach { minutes -> line(stringResource(R.string.minutes, minutes)) { timer.start(minutes) } }
            line(stringResource(R.string.song_end_short)) { timer.atEndOfSong() }
            if (plan != null) line(stringResource(R.string.sleep_cancel)) { timer.cancel() }
        }
    }
}
