package com.eren.muzik.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.eren.muzik.data.SongListItem
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.motion.lerp

/** "Sıraya ekle"ye basılan satırın kapağı; [from] ekrandaki yeri. */
data class Flight(val id: Int, val song: SongListItem, val from: Offset)

/** Küçük kapak eğri bir yoldan mini oynatıcıya uçar [M11]. */
@Composable
fun FlyingCover(flight: Flight, to: () -> Offset, onLanded: () -> Unit) = key(flight.id) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, Motion.flight())
        onLanded()
    }
    Cover(
        flight.song.coverKey,
        flight.song.coverColor,
        Modifier.size(50.dp).graphicsLayer {
            val t = progress.value
            val target = to()
            translationX = lerp(flight.from.x, target.x, t)
            // Önce hafifçe yükselir, sonra düşer.
            translationY = lerp(flight.from.y, target.y, t * t) - 48.dp.toPx() * 4 * t * (1 - t)
            val scale = lerp(1f, 0.9f, t)
            scaleX = scale
            scaleY = scale
            shadowElevation = 6.dp.toPx()
        },
    )
}
