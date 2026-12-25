package com.eren.muzik.pc.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eren.muzik.R
import com.eren.muzik.data.PlayableSong
import com.eren.muzik.player.DJ
import com.eren.muzik.radio.GenreColors
import com.eren.muzik.ui.components.PlayButton
import com.eren.muzik.ui.dj.DjHorizon
import com.eren.muzik.ui.player.BeatFlow
import com.eren.muzik.ui.theme.BrandInk
import kotlinx.coroutines.launch

/** DJ kartı: dokununca sahnesi açılır, düğmesi hemen çaldırır. */
@Composable
fun DjTile(modifier: Modifier = Modifier) {
    val shell = LocalShell.current
    val app = shell.app
    val queue by app.player.state.collectAsState()
    val on by app.player.playing.collectAsState()
    val state by app.dj.state.collectAsState()
    val talking by app.dj.talking.collectAsState()
    val word by app.speaker.word.collectAsState()
    val song by produceState<PlayableSong?>(null, queue.current?.songId) { value = queue.current?.let { app.library.playable(listOf(it.songId)).firstOrNull() } }
    val active = queue.context == DJ
    Box(modifier.fillMaxHeight().clip(RoundedCornerShape(28.dp)).clickable(role = Role.Button) { shell.open(Place.Dj) }) {
        DjHorizon(song?.coverKey, song?.coverColor, active && on, talking, state.working, word, state.line, remember { BeatFlow() }, Modifier.fillMaxSize(), edge = 2f)
        Row(Modifier.fillMaxSize().padding(26.dp, 22.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                Text(state.title.takeIf { active } ?: stringResource(R.string.dj), style = MaterialTheme.typography.headlineLarge)
                Text((if (active) state.line else null) ?: stringResource(R.string.dj_card), color = Color.White.copy(alpha = 0.9f), style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            PlayButton(active && on, Color.White, BrandInk, 64.dp, { if (active) app.player.togglePlay() else app.scope.launch { app.dj.start() } }, connecting = state.working)
        }
    }
}

/** Mix kartı: üst üste binen iki plak. */
@Composable
fun RadioTile(modifier: Modifier = Modifier) {
    val shell = LocalShell.current
    val (ground, one, two) = GenreColors.of(4)
    Box(
        modifier.fillMaxHeight().clip(RoundedCornerShape(28.dp)).drawBehind {
            drawRect(Color(ground))
            drawCircle(Color(one), size.height * 0.62f, Offset(size.width * 0.72f, size.height * 1.02f), alpha = 0.9f)
            drawCircle(Color(two), size.height * 0.62f, Offset(size.width * 0.98f, size.height * 0.92f), alpha = 0.75f)
        }.clickable(role = Role.Button) { shell.open(Place.Radio) }.padding(26.dp, 22.dp),
    ) {
        Column(Modifier.align(Alignment.CenterStart), Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.radio_title), style = MaterialTheme.typography.headlineLarge)
            Text(stringResource(R.string.radio_hint), color = Color.White.copy(alpha = 0.9f), style = MaterialTheme.typography.bodyLarge)
        }
    }
}
