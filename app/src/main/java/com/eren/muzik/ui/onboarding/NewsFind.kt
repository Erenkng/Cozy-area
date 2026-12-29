package com.eren.muzik.ui.onboarding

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eren.muzik.R
import com.eren.muzik.core.TextKey
import com.eren.muzik.data.SongListItem
import com.eren.muzik.ui.motion.Motion

private const val EACH = 5f
private fun ease(x: Float) = x.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

/** Üç arama sırayla: yanlış yazılmış ad, yarım kalmış ad, akılda kalan söz. Her birinde aranan şarkı kartıyla belirir. */
@Composable
internal fun FindShow(covers: List<SongListItem>, big: Boolean) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val said = stringArrayResource(R.array.news_find_queries)
    // İlk ikisi gösterilen şarkının kendi adından: bir harfi eksik, sonra bitişik.
    val asked = remember(covers, said) {
        said.mapIndexed { i, text ->
            val name = covers.getOrNull(i)?.title?.let(TextKey::norm)?.takeIf { it.length > 5 } ?: return@mapIndexed text
            when (i) { 0 -> name.removeRange(3, 4); 1 -> name.replace(" ", ""); else -> text }
        }
    }
    val why = stringArrayResource(R.array.news_find_why)
    val time = clock((EACH * asked.size).toInt())
    fun at() = if (Motion.enabled) time.value else EACH - 1.5f
    val turn by remember { derivedStateOf { (at() / EACH).toInt().coerceIn(0, asked.size - 1) } }
    fun part() = at() - turn * EACH
    val typed by remember { derivedStateOf { ((part() - 0.3f) / 0.07f).toInt().coerceIn(0, asked[turn].length) } }
    fun found() = ease((part() - 0.3f - asked[turn].length * 0.07f - 0.25f) / 0.45f) * (1 - ease((part() - EACH + 0.4f) / 0.4f))
    val wide = minOf(maxWidth - 48.dp, 344.dp)
    Column(Modifier.align(Alignment.TopCenter).offset(y = maxHeight * (if (big) 0.15f else 0.10f)).width(wide), Arrangement.spacedBy(14.dp)) {
        Row(Modifier.fillMaxWidth().height(54.dp).background(Color.White.copy(alpha = 0.16f), CircleShape).padding(horizontal = 18.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_search), null, Modifier.size(20.dp), Color.White.copy(alpha = 0.8f))
            Text(asked[turn].take(typed), color = Color.White, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.StartEllipsis)
        }
        Row(
            Modifier.fillMaxWidth().graphicsLayer { val on = found(); alpha = on; translationY = (1 - on) * 28.dp.toPx(); scaleX = 0.94f + 0.06f * on; scaleY = scaleX }
                .background(Color.Black.copy(alpha = 0.34f), RoundedCornerShape(24.dp)).padding(12.dp),
            Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
        ) {
            Art(covers, turn, Modifier.size(96.dp), 14)
            Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
                Text(why[turn], color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(covers.getOrNull(turn)?.title.orEmpty(), color = Color.White, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(covers.getOrNull(turn)?.artist.orEmpty(), color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box(Modifier.size(44.dp).background(Color.White, CircleShape), Alignment.Center) { Icon(painterResource(R.drawable.ic_play), null, Modifier.size(22.dp), Color.Black) }
        }
        Row(Modifier.graphicsLayer { alpha = found() }, Arrangement.spacedBy(8.dp)) {
            for (label in listOf(R.string.part_all, R.string.part_phone, R.string.part_words)) {
                val on = label == (if (turn == 2) R.string.part_words else R.string.part_all)
                Text(stringResource(label), Modifier.background(if (on) Color.White else Color.White.copy(alpha = 0.16f), CircleShape).padding(14.dp, 9.dp), if (on) Color.Black else Color.White, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
