package com.eren.muzik.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eren.muzik.R
import com.eren.muzik.data.SongListItem
import com.eren.muzik.ui.motion.Motion

private const val TURN = 8f
private val TIMES = listOf("21:48", "21:44", "21:40", "21:37")

private fun ease(x: Float) = x.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

/** Sıra panelinin küçüğü: seçim Sıra’dan Geçmiş’e kayar, çalınanlar saatleriyle gelir. */
@Composable
internal fun PastShow(covers: List<SongListItem>, big: Boolean) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val time = clock(TURN.toInt())
    val wide = minOf(maxWidth - 56.dp, 340.dp)

    /** 0 sıra, 1 geçmiş. */
    fun side(): Float { val at = if (Motion.enabled) time.value else TURN / 2; return ease((at - 1.8f) / 0.5f) * (1 - ease((at - 7f) / 0.5f)) }
    Column(
        Modifier.align(Alignment.TopCenter).offset(y = maxHeight * (if (big) 0.12f else 0.08f)).width(wide).clip(RoundedCornerShape(30.dp)).background(Color.Black.copy(alpha = 0.30f)).padding(16.dp),
        Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.fillMaxWidth().height(44.dp).background(Color.White.copy(alpha = 0.14f), CircleShape)) {
            val half = (wide - 32.dp) / 2
            Box(Modifier.width(half).fillMaxHeight().graphicsLayer { translationX = size.width * side() }.background(Color.White, CircleShape))
            Row(Modifier.fillMaxSize()) {
                for ((i, label) in listOf(R.string.queue, R.string.past).withIndex()) Box(Modifier.weight(1f).fillMaxHeight(), Alignment.Center) {
                    // Yazı hapın altındayken koyu.
                    Text(stringResource(label), Modifier.graphicsLayer { alpha = if (i == 0) side() else 1 - side() }, Color.White, style = MaterialTheme.typography.labelLarge)
                    Text(stringResource(label), Modifier.graphicsLayer { alpha = if (i == 0) 1 - side() else side() }, Color.Black, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        Box {
            for (page in 0..1) Column(Modifier.graphicsLayer { val on = if (page == 0) 1 - side() else side(); alpha = on; translationX = (1 - on) * (if (page == 0) -40 else 40).dp.toPx() }, Arrangement.spacedBy(10.dp)) {
                for (i in 0..3) Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    // Geçmişte aynı kapaklar sondan başlar; az şarkıda da ikilenmez.
                    val song = if (page == 0) covers.getOrNull(i) else covers.asReversed().getOrNull(i)
                    Art(listOfNotNull(song), if (song == null) page * 4 + i else 0, Modifier.size(42.dp), 12)
                    Column(Modifier.weight(1f)) {
                        Text(song?.title.orEmpty(), color = Color.White, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(listOfNotNull(song?.artist, TIMES[i].takeIf { page == 1 }).joinToString(" · "), color = Color.White.copy(alpha = 0.66f), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Icon(painterResource(if (page == 1) R.drawable.ic_queue_add else R.drawable.ic_drag), null, Modifier.size(20.dp), Color.White.copy(alpha = 0.6f))
                }
            }
        }
    }
}
