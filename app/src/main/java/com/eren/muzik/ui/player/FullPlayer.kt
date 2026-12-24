package com.eren.muzik.ui.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eren.muzik.R
import com.eren.muzik.data.PlayableSong
import com.eren.muzik.player.NowPlaying
import com.eren.muzik.player.RepeatMode
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.components.IconAction
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.theme.ReadableColor

data class PlayerActions(
    val toggle: () -> Unit,
    val next: () -> Unit,
    val previous: () -> Unit,
    val seek: (Long) -> Unit,
    val like: () -> Unit,
    val shuffle: () -> Unit,
    val repeat: () -> Unit,
    val openQueue: () -> Unit,
    val collapse: () -> Unit,
)

/** Kapak kenardan kenara, zeminin tamamı kapağın renginde. */
@Composable
fun FullPlayer(
    song: PlayableSong,
    now: NowPlaying,
    listName: String,
    positionMs: Long,
    actions: PlayerActions,
    modifier: Modifier = Modifier,
    dragHandle: Modifier = Modifier,
) {
    val base = song.coverColor ?: MaterialTheme.colorScheme.surfaceVariant.toArgb()
    val background by animateColorAsState(Color(ReadableColor.background(base)), Motion.defaultEffects(), label = "zemin")
    CompositionLocalProvider(LocalContentColor provides Color.White) {
        BoxWithConstraints(modifier.fillMaxSize().background(background).then(dragHandle)) {
            // Kısa ekranda ya da büyük yazıda kapak küçülür, düğmeler hep görünür kalır.
            val coverSide = minOf(maxWidth, maxHeight * 0.52f)
            Column(Modifier.fillMaxSize().navigationBarsPadding()) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                    Cover(
                        song.coverKey,
                        song.coverColor,
                        Modifier.size(coverSide).aspectRatio(1f),
                        large = true,
                        shape = RectangleShape,
                    )
                    TopBar(listName, actions)
                }
                Column(
                    Modifier.fillMaxSize().padding(horizontal = 20.dp).padding(bottom = 12.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Spacer(Modifier.size(4.dp))
                    Column {
                        Text(song.title, style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            if (now.waitingForTap) stringResource(R.string.tap_to_play) else song.artist ?: stringResource(R.string.unknown_artist),
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color.White.copy(alpha = ReadableColor.SECONDARY_ALPHA),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    ProgressLine(positionMs, song.durationMs, Color.White, actions.seek)
                    MainControls(now.isPlaying, background, actions)
                    SecondaryControls(song.liked, now, actions)
                }
            }
        }
    }
}

@Composable
private fun TopBar(listName: String, actions: PlayerActions) {
    // Kapak açık renk de olabilir; düğmeler kendi koyu zemininde durur.
    val scrim = Color.Black.copy(alpha = 0.55f)
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconAction(R.drawable.ic_collapse, stringResource(R.string.collapse_player), actions.collapse, Modifier.background(scrim, CircleShape))
        Text(
            listName,
            Modifier.weight(1f, fill = false).background(scrim, CircleShape).padding(horizontal = 12.dp, vertical = 6.dp),
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        IconAction(R.drawable.ic_queue, stringResource(R.string.queue), actions.openQueue, Modifier.background(scrim, CircleShape))
    }
}

@Composable
private fun MainControls(isPlaying: Boolean, background: Color, actions: PlayerActions) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconAction(R.drawable.ic_previous, stringResource(R.string.previous), actions.previous, size = 64.dp, iconSize = 34.dp)
        Box(
            Modifier
                .size(80.dp)
                .clip(CircleShape)
                .background(Color.White)
                .clickable(role = Role.Button, onClick = actions.toggle),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
                stringResource(if (isPlaying) R.string.pause else R.string.play),
                Modifier.size(36.dp),
                tint = background,
            )
        }
        IconAction(R.drawable.ic_next, stringResource(R.string.next), actions.next, size = 64.dp, iconSize = 34.dp)
    }
}

@Composable
private fun SecondaryControls(liked: Boolean, now: NowPlaying, actions: PlayerActions) {
    // Kapalı durum soluk, açık durum tam beyaz; ekran okuyucu durumu adından anlar.
    fun tint(on: Boolean) = Color.White.copy(alpha = if (on) 1f else 0.65f)
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        IconAction(
            if (liked) R.drawable.ic_heart_filled else R.drawable.ic_heart,
            stringResource(if (liked) R.string.unlike else R.string.like),
            actions.like,
            tint = tint(liked),
        )
        IconAction(
            R.drawable.ic_shuffle,
            stringResource(if (now.shuffle) R.string.shuffle_on else R.string.shuffle_off),
            actions.shuffle,
            tint = tint(now.shuffle),
        )
        IconAction(
            if (now.repeat == RepeatMode.ONE) R.drawable.ic_repeat_one else R.drawable.ic_repeat,
            stringResource(
                when (now.repeat) {
                    RepeatMode.OFF -> R.string.repeat_off
                    RepeatMode.ALL -> R.string.repeat_all
                    RepeatMode.ONE -> R.string.repeat_one
                },
            ),
            actions.repeat,
            tint = tint(now.repeat != RepeatMode.OFF),
        )
        IconAction(R.drawable.ic_queue, stringResource(R.string.queue), actions.openQueue, tint = tint(false))
    }
}
