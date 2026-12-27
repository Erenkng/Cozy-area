package com.eren.muzik.ui.share

import androidx.compose.ui.graphics.toArgb
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.border
import com.eren.muzik.ui.friends.MyAvatar
import com.eren.muzik.ui.friends.FriendsViewModel
import com.eren.muzik.ui.friends.FindFriends
import com.eren.muzik.ui.friends.Avatar
import android.content.Intent
import android.graphics.BitmapFactory
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eren.muzik.R
import com.eren.muzik.data.PlayableSong
import com.eren.muzik.share.Peer
import com.eren.muzik.share.TogetherKey
import com.eren.muzik.together.Sync
import com.eren.muzik.together.TogetherState
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.components.PlayButton
import com.eren.muzik.ui.gesture.rememberHaptics
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.motion.flowFrame
import com.eren.muzik.ui.player.formatTime
import com.eren.muzik.ui.settings.PageColumn
import com.eren.muzik.ui.theme.Brand
import com.eren.muzik.ui.theme.BrandInk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/** Yan yana iki telefonda aynı anda dinleme. Bağlı değilken nasıl buluşulacağını, bağlıyken çalanı gösterir. */
@Composable
fun TogetherScreen(viewModel: ShareViewModel, friends: FriendsViewModel, playing: PlayableSong?, onBack: () -> Unit, onProfile: () -> Unit) = PageColumn(stringResource(R.string.together_title), onBack) {
    val now by viewModel.together.state.collectAsStateWithLifecycle()
    // Bu sayfadayken buluşan telefonlara "al mı gönder mi" sorulmaz.
    DisposableEffect(Unit) {
        viewModel.meeting.wantsTogether = true
        onDispose { viewModel.meeting.wantsTogether = false }
    }
    now?.let { Live(it, playing, viewModel, friends) } ?: Meet(viewModel, friends, onProfile)
}

@Composable
private fun Meet(viewModel: ShareViewModel, friends: FriendsViewModel, onProfile: () -> Unit) {
    val known by friends.book.friends.collectAsStateWithLifecycle()
    val near by friends.nearby.near.collectAsStateWithLifecycle()
    val profile by friends.book.profile.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val open by viewModel.radar.open.collectAsStateWithLifecycle()
    val allowed by viewModel.allowed.collectAsStateWithLifecycle()
    DisposableEffect(Unit) {
        viewModel.radar.search(true)
        friends.nearby.searching.value = true
        onDispose {
            viewModel.radar.search(false)
            friends.nearby.searching.value = false
        }
    }
    Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(14.dp)) {
        Row(
            Modifier.fillMaxWidth().clip(CircleShape).background(Color.White.copy(alpha = 0.10f)).clickable(role = Role.Button, onClick = onProfile).padding(8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
        ) {
            MyAvatar(friends, 40.dp)
            Text(
                profile?.name?.ifBlank { null }?.let { stringResource(R.string.together_as, it) } ?: stringResource(R.string.profile_make), Modifier.weight(1f).padding(end = 12.dp),
                style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (known.isNotEmpty()) {
            Text(stringResource(R.string.friends_title), style = MaterialTheme.typography.titleMedium)
            FindFriends(friends)
            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(14.dp)) {
                known.forEach { friend ->
                    val here = near?.friend?.id == friend.id
                    Column(
                        Modifier.widthIn(max = 84.dp).clip(RoundedCornerShape(20.dp)).clickable(role = Role.Button) { friends.call(friend) }.padding(6.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally,
                    ) {
                        Avatar(friend, friends, 60.dp, if (here) Modifier.border(3.dp, Color.White, CircleShape) else Modifier)
                        Text(friend.name, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Text(stringResource(R.string.friends_call_note), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
        Phones(open, Modifier.fillMaxWidth().height(230.dp))
        when {
            !viewModel.radar.supported -> Text(stringResource(R.string.share_no_nfc), style = MaterialTheme.typography.titleMedium)
            !allowed -> Missing(R.string.share_off, R.string.share_turn_on) { viewModel.setAllowed(true) }
            !open -> Missing(R.string.share_nfc_off, R.string.share_nfc_on) { context.startActivity(Intent(Settings.Panel.ACTION_NFC)) }
            else -> Text(stringResource(R.string.together_near), style = MaterialTheme.typography.titleMedium)
        }
        Text(stringResource(R.string.together_lead), style = MaterialTheme.typography.bodyLarge)
        Text(stringResource(R.string.together_how), color = MaterialTheme.colorScheme.onSurfaceVariant)
        ByCode(viewModel)
        Text(stringResource(R.string.together_needs), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Live(now: TogetherState, playing: PlayableSong?, viewModel: ShareViewModel, friends: FriendsViewModel) = Column(
    Modifier.fillMaxWidth().padding(horizontal = 20.dp), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally,
) {
    val together = viewModel.together
    val haptics = rememberHaptics()
    val shape = RoundedCornerShape(32.dp)
    LaunchedEffect(now.sync) { if (now.sync == Sync.TOGETHER) haptics.confirm() }
    Box(Modifier.widthIn(max = 360.dp).fillMaxWidth().aspectRatio(1f).clip(shape)) {
        if (now.leads) Cover(playing?.coverKey, playing?.coverColor, Modifier.fillMaxSize(), large = true, shape = shape)
        else {
            val image by produceState<ImageBitmap?>(null, now.cover) {
                value = now.cover?.let { bytes -> withContext(Dispatchers.Default) { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() } }
            }
            Box(Modifier.fillMaxSize().background(discColors(now.peer.color, Brand)[0]), Alignment.Center) {
                Icon(painterResource(R.drawable.ic_note), null, Modifier.size(72.dp), Color.White.copy(alpha = 0.6f))
                image?.let { Image(it, null, Modifier.fillMaxSize()) }
            }
        }
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        val title = if (now.leads) playing?.title else now.song?.title
        Text(title ?: stringResource(R.string.together_nothing), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        (if (now.leads) playing?.artist else now.song?.artist)?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
    Pair(now, friends)
    Text(said(now), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
    if (!now.leads) Place(now, viewModel)
    Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
        fun key(key: TogetherKey): () -> Unit = { haptics.click(); together.press(key) }
        IconAction(R.drawable.ic_previous, stringResource(R.string.previous), key(TogetherKey.PREVIOUS), size = 64.dp, iconSize = 40.dp)
        PlayButton(now.playing && !now.held, Color.Transparent, Color.White, 76.dp, key(TogetherKey.TOGGLE))
        IconAction(R.drawable.ic_next, stringResource(R.string.next), key(TogetherKey.NEXT), size = 64.dp, iconSize = 40.dp)
    }
    if (!now.leads) Delay(now.delayMs, together::setDelay)
    Text(
        stringResource(if (now.leads) R.string.together_you_lead else R.string.together_they_lead, now.peer.name),
        color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
    )
    Button({ haptics.click(); viewModel.meeting.end() }, Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = CircleShape, colors = ButtonDefaults.buttonColors(Color.White.copy(alpha = 0.14f), Color.White)) {
        Text(stringResource(R.string.together_end), style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun said(now: TogetherState): String = when {
    now.held -> stringResource(R.string.together_held)
    now.missing -> stringResource(R.string.together_missing)
    now.arriving != null -> stringResource(R.string.together_arriving, (now.arriving * 100).roundToInt())
    !now.playing -> stringResource(R.string.together_paused)
    now.sync == Sync.TOGETHER -> stringResource(R.string.together_on)
    now.sync == Sync.TUNING -> stringResource(R.string.together_tuning)
    else -> stringResource(R.string.together_waiting)
}

/** İki telefon ve aralarındaki dalga: eşlenirken iki dalga ayrı akar, eşlenince üst üste biner. */
@Composable
private fun Pair(now: TogetherState, friends: FriendsViewModel) {
    val profile by friends.book.profile.collectAsStateWithLifecycle()
    val mine = discColors(profile?.color, Brand)[0]
    val theirs = discColors(now.friend?.color ?: now.peer.color, Color(0xFFB9B2A6))[0]
    val same by animateFloatAsState(if (now.sync == Sync.TOGETHER) 1f else 0f, Motion.slowSpatial(), label = "eş")
    val loud by animateFloatAsState(if (now.playing && !now.held) 1f else 0.12f, Motion.slowSpatial(), label = "ses")
    var time by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(now.playing) {
        var last = 0L
        while (now.playing && Motion.enabled) flowFrame { at ->
            if (last != 0L) time += (at - last).coerceIn(0, 50) / 1_000f
            last = at
        }
    }
    Row(Modifier.widthIn(max = 420.dp).fillMaxWidth().clearAndSetSemantics { }, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Name(stringResource(R.string.together_me), Modifier.weight(1f)) { MyAvatar(friends, 46.dp) }
        Canvas(Modifier.weight(1.4f).height(44.dp)) {
            fun wave(shift: Float, ink: Color) = drawPath(
                Path().apply {
                    for (i in 0..60) {
                        val t = i / 60f
                        val high = sin(t * PI.toFloat()) * size.height * 0.36f * loud
                        val at = Offset(t * size.width, size.height / 2 + high * sin(t * 13f - time * 5f + shift))
                        if (i == 0) moveTo(at.x, at.y) else lineTo(at.x, at.y)
                    }
                },
                ink, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round),
            )
            wave(0f, lerp(theirs, Color.White, same))
            wave((1f - same) * 2.4f, lerp(mine, Color.White, same))
        }
        Name(now.friend?.name ?: now.peer.name, Modifier.weight(1f)) {
            now.friend?.let { Avatar(it, friends, 46.dp) } ?: Avatar(now.peer.name, now.peer.color ?: Color(0xFFB9B2A6).toArgb(), null, 0, 46.dp)
        }
    }
}

@Composable
private fun Name(name: String, modifier: Modifier, picture: @Composable () -> Unit) = Column(modifier, Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
    picture()
    Text(name, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** Konuğun gördüğü süre; sarmak önderin işidir. */
@Composable
private fun Place(now: TogetherState, viewModel: ShareViewModel) {
    val duration = now.song?.durationMs?.takeIf { it > 0 } ?: return
    var at by remember { mutableLongStateOf(0L) }
    LaunchedEffect(now.song) {
        while (true) {
            at = viewModel.together.positionMs.coerceIn(0, duration)
            delay(250)
        }
    }
    Column(Modifier.widthIn(max = 420.dp).fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
        Canvas(Modifier.fillMaxWidth().height(4.dp)) {
            drawLine(Color.White.copy(alpha = 0.24f), Offset(0f, center.y), Offset(size.width, center.y), size.height, StrokeCap.Round)
            drawLine(Color.White, Offset(0f, center.y), Offset(size.width * at / duration, center.y), size.height, StrokeCap.Round)
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            val digits = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
            Text(formatTime(at), style = digits)
            Text(formatTime(duration), style = digits)
        }
    }
}

/** Bluetooth kulaklık sesi geç verir; telefon bunu her zaman bilmez. */
@Composable
private fun Delay(ms: Int, onChange: (Int) -> Unit) = Column(Modifier.widthIn(max = 420.dp).fillMaxWidth()) {
    val label = stringResource(R.string.together_delay)
    val value = stringResource(R.string.together_delay_ms, ms)
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Text(value, style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"))
    }
    Slider(
        ms.toFloat(), { onChange((it / 10).roundToInt() * 10) }, Modifier.semantics { contentDescription = label; stateDescription = value }, valueRange = -500f..500f, steps = 99,
        colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White, inactiveTrackColor = Color.White.copy(alpha = 0.2f), activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent),
    )
    Text(stringResource(R.string.together_delay_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Birlikte dinlerken başka sayfada da görünen küçük hap; dokununca sayfasına döner. */
@Composable
internal fun TogetherPill(peer: Peer, sync: Sync, modifier: Modifier, onClick: () -> Unit) = Row(
    modifier.clip(CircleShape).background(BrandInk.copy(alpha = 0.92f)).clickable(onClickLabel = stringResource(R.string.together_title), role = Role.Button, onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 18.dp),
    Arrangement.spacedBy(9.dp), Alignment.CenterVertically,
) {
    val ready by animateFloatAsState(if (sync == Sync.TOGETHER) 1f else 0.4f, Motion.defaultEffects(), label = "hap")
    Icon(painterResource(R.drawable.ic_together), null, Modifier.size(20.dp), Color.White.copy(alpha = ready))
    AnimatedContent(peer.name, transitionSpec = { fadeIn(Motion.fade()) togetherWith fadeOut(Motion.fade()) }, label = "ad") {
        Text(stringResource(R.string.together_with, it), color = Color.White, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
