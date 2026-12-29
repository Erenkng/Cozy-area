package com.eren.muzik.ui.onboarding

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eren.muzik.R
import com.eren.muzik.data.SongListItem
import com.eren.muzik.ui.motion.Motion

private fun ease(x: Float) = x.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

/** Parmak listeyi aşağı çeker, arama gelir; yazdıkça yalnız o şarkı kalır. */
@Composable
internal fun SeekShow(covers: List<SongListItem>, big: Boolean) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val time = clock(9)
    val wide = minOf(maxWidth * 0.78f, 330.dp)
    val top = maxHeight * (if (big) 0.15f else 0.10f)
    val row = 62.dp
    val field = 54.dp
    fun at() = if (Motion.enabled) time.value else 6f
    // 0,8-1,9 çekilir; 3-4,4 yazılır; 8,2'de kapanır.
    fun pulled() = ease((at() - 0.8f) / 1.1f) * (1 - ease((at() - 8.1f) / 0.6f))
    fun found() = ease((at() - 3.9f) / 0.6f) * (1 - ease((at() - 7.8f) / 0.4f))
    val name = covers.getOrNull(2)?.title ?: stringResource(R.string.news_seek_song)
    val word = name.substringBefore(' ').take(7)
    val typed by remember(word) { derivedStateOf { if (at() !in 3f..7.8f) 0 else ((at() - 3f) / 0.2f).toInt().coerceIn(0, word.length) } }
    Box(Modifier.offset((maxWidth - wide) / 2, top).width(wide)) {
        Row(
            Modifier.fillMaxWidth().height(46.dp).graphicsLayer { alpha = ease((pulled() - 0.3f) / 0.7f); translationY = (pulled() - 1) * 24.dp.toPx() }.background(Color.White.copy(alpha = 0.18f), CircleShape).padding(horizontal = 16.dp),
            Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.ic_search), null, Modifier.size(18.dp), tint = Color.White.copy(alpha = 0.8f))
            Text(if (typed == 0) stringResource(R.string.list_seek) else word.take(typed), color = Color.White.copy(alpha = if (typed == 0) 0.7f else 1f), style = MaterialTheme.typography.bodyLarge, maxLines = 1)
        }
        repeat(if (big) 5 else 3) { i ->
            val song = covers.getOrNull(i)
            Row(
                Modifier.fillMaxWidth().height(row).graphicsLayer {
                    val rise = if (i == 2) found() else 0f
                    translationY = field.toPx() * pulled() + row.toPx() * (i - 2 * rise)
                    alpha = if (i == 2) 1f else 1 - found()
                }.clip(RoundedCornerShape(14.dp)),
                Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
            ) {
                Art(covers, i, Modifier.size(50.dp), 9)
                Column {
                    Text(if (i == 2) name else song?.title.orEmpty(), color = Color.White, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(song?.artist.orEmpty(), color = Color.White.copy(alpha = 0.65f), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
    // Çeken parmak.
    if (Motion.enabled) Canvas(Modifier.fillMaxSize()) {
        val level = ease((at() - 0.4f) / 0.3f) * (1 - ease((at() - 2.1f) / 0.3f))
        val y = (top + row * 0.9f).toPx() + 96.dp.toPx() * ease((at() - 0.8f) / 1.1f)
        drawCircle(Color.White.copy(alpha = 0.22f * level), 26.dp.toPx(), Offset(size.width * 0.66f, y))
        drawCircle(Color.White.copy(alpha = 0.75f * level), 11.dp.toPx(), Offset(size.width * 0.66f, y))
    }
}
