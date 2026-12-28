package com.eren.muzik.ui.share

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.eren.muzik.R
import com.eren.muzik.data.PlayableSong
import com.eren.muzik.friends.Friend
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.components.LocalBottomSpace
import com.eren.muzik.ui.friends.Avatar
import com.eren.muzik.ui.friends.FindFriends
import com.eren.muzik.ui.friends.FriendsViewModel
import com.eren.muzik.ui.friends.MyAvatar
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.player.rememberCoverClock
import com.eren.muzik.ui.theme.Brand
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Yan yana iki telefonda aynı anda dinleme. Bağlı değilken nasıl buluşulacağını, bağlıyken çalanı ve ortak sırayı gösterir. */
@Composable
fun TogetherScreen(viewModel: ShareViewModel, friends: FriendsViewModel, playing: PlayableSong?, onBack: () -> Unit, onProfile: () -> Unit) {
    val now by viewModel.together.state.collectAsStateWithLifecycle()
    // Bu sayfadayken buluşan telefonlara "al mı gönder mi" sorulmaz.
    DisposableEffect(Unit) {
        viewModel.meeting.wantsTogether = true
        onDispose { viewModel.meeting.wantsTogether = false }
    }
    AnimatedContent(now, contentKey = { it != null }, transitionSpec = { fadeIn(Motion.colorFlow()) togetherWith fadeOut(Motion.fade()) }, label = "birlikte") { live ->
        if (live != null) TogetherLive(live, playing, viewModel, friends, onBack) else Meet(viewModel, friends, onBack, onProfile)
    }
}

@Composable
private fun Meet(viewModel: ShareViewModel, friends: FriendsViewModel, onBack: () -> Unit, onProfile: () -> Unit) {
    val known by friends.book.friends.collectAsStateWithLifecycle()
    val near by friends.nearby.near.collectAsStateWithLifecycle()
    val profile by friends.book.profile.collectAsStateWithLifecycle()
    DisposableEffect(Unit) {
        viewModel.radar.search(true)
        friends.nearby.searching.value = true
        onDispose {
            viewModel.radar.search(false)
            friends.nearby.searching.value = false
        }
    }
    val mine = discColors(profile?.color, Brand)[0]
    Box(Modifier.fillMaxSize().background(Color(0xFF111113)).background(Brush.radialGradient(listOf(mine.copy(alpha = 0.55f), Color.Transparent), Offset(540f, 620f), 1500f))) {
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(bottom = 28.dp + LocalBottomSpace.current), horizontalAlignment = Alignment.CenterHorizontally) {
            item("top") {
                Row(Modifier.fillMaxWidth().padding(12.dp, 6.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    IconAction(R.drawable.ic_back, stringResource(R.string.back), onBack, Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.12f)), size = 48.dp)
                    Row(Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.12f)).clickable(role = Role.Button, onClick = onProfile).heightIn(min = 48.dp).padding(16.dp, 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(profile?.name?.ifBlank { null } ?: stringResource(R.string.profile_make), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            item("sky") { Around(known, near?.friend?.id, friends, Modifier.padding(horizontal = 12.dp).widthIn(max = 440.dp).fillMaxWidth()) }
            item("words") {
                Column(Modifier.widthIn(max = 460.dp).padding(28.dp, 0.dp, 28.dp, 18.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.together_title), style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center)
                    Text(stringResource(if (known.isEmpty()) R.string.together_lead else R.string.friends_call_note), color = Color.White.copy(alpha = 0.74f), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                    if (known.isNotEmpty()) FindFriends(friends)
                }
            }
            item("ways") {
                Column(Modifier.widthIn(max = 560.dp).padding(horizontal = 16.dp), Arrangement.spacedBy(12.dp)) {
                    Touch(viewModel)
                    Card { ByCode(viewModel) }
                    How()
                }
            }
        }
    }
}

@Composable
private fun Card(content: @Composable () -> Unit) = Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Color.White.copy(alpha = 0.08f)).padding(18.dp, 14.dp, 18.dp, 18.dp)) { content() }

/** Ortada sen, çevrende arkadaşların; yanında olan yaklaşır ve parlar. Dokununca çağrılır. */
@Composable
private fun Around(known: List<Friend>, near: String?, friends: FriendsViewModel, modifier: Modifier) = BoxWithConstraints(modifier.aspectRatio(1.08f), Alignment.Center) {
    val clock = rememberCoverClock(true, restMs = 24)
    Canvas(Modifier.fillMaxSize()) {
        val least = 52.dp.toPx()
        val most = size.width * 0.56f
        repeat(4) { i ->
            // Halkalar senden dışarı yayılır.
            val t = ((clock.value * 0.16f + i / 4f) % 1f)
            drawCircle(Color.White.copy(alpha = 0.20f * (1f - t)), lerp(least, most, t), style = Stroke(1.5.dp.toPx()))
        }
    }
    val room = maxWidth
    known.take(MOST_AROUND).forEachIndexed { i, friend ->
        val here = friend.id == near
        val far by animateFloatAsState(if (here) 0.27f else 0.375f, Motion.slowSpatial(), label = "uzaklık")
        Column(
            Modifier.graphicsLayer {
                val angle = (i.toFloat() / known.size.coerceAtMost(MOST_AROUND) - 0.25f + clock.value * 0.008f) * 2 * PI.toFloat()
                translationX = cos(angle) * room.toPx() * far
                translationY = sin(angle) * room.toPx() * far * 0.92f
            }.clip(RoundedCornerShape(24.dp)).clickable(onClickLabel = stringResource(R.string.together_call), role = Role.Button) { friends.call(friend) }.padding(6.dp),
            Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally,
        ) {
            Avatar(friend, friends, if (here) 74.dp else 62.dp, if (here) Modifier.border(3.dp, Color.White, CircleShape) else Modifier)
            Text(friend.name, Modifier.widthIn(max = 84.dp), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (here) Text(stringResource(R.string.together_beside), color = Color.White.copy(alpha = 0.74f), style = MaterialTheme.typography.labelSmall)
        }
    }
    MyAvatar(friends, 96.dp, Modifier.border(4.dp, Color.White.copy(alpha = 0.9f), CircleShape))
}

/** Telefonları değdirme; olmuyorsa ne yapılacağı. */
@Composable
private fun Touch(viewModel: ShareViewModel) {
    val context = LocalContext.current
    val open by viewModel.radar.open.collectAsStateWithLifecycle()
    val allowed by viewModel.allowed.collectAsStateWithLifecycle()
    Card {
        when {
            !viewModel.radar.supported -> Text(stringResource(R.string.share_no_nfc), style = MaterialTheme.typography.titleMedium)
            !allowed -> Missing(R.string.share_off, R.string.share_turn_on) { viewModel.setAllowed(true) }
            !open -> Missing(R.string.share_nfc_off, R.string.share_nfc_on) { context.startActivity(Intent(Settings.Panel.ACTION_NFC)) }
            else -> Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                Phones(true, Modifier.size(112.dp, 96.dp))
                Text(stringResource(R.string.together_near), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun How() {
    var open by rememberSaveable { mutableStateOf(false) }
    Card {
        Column(Modifier.animateContentSize()) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button) { open = !open }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.together_how_title), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Icon(painterResource(if (open) R.drawable.ic_close else R.drawable.ic_add), null, Modifier.size(20.dp))
            }
            if (open) listOf(R.string.together_lead, R.string.together_how, R.string.together_needs).forEach {
                Text(stringResource(it), Modifier.padding(top = 8.dp), color = Color.White.copy(alpha = 0.74f), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

private const val MOST_AROUND = 7
