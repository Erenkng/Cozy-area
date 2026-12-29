package com.eren.muzik.ui.player

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.eren.muzik.R
import com.eren.muzik.core.clockAfter
import com.eren.muzik.data.PastDay
import com.eren.muzik.ui.components.IconAction
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Çalınanlar, güne göre. Dokunulan hemen çalar, sıra bozulmaz; yanındaki düğme sıraya ekler. [days] okunana dek null. */
@Composable
fun PastList(days: List<PastDay>?, playing: Long?, isPlaying: Boolean, onPlay: (Long) -> Unit, onAdd: (Long) -> Unit, modifier: Modifier) {
    val today = LocalDate.now()
    LazyColumn(modifier.fillMaxWidth()) {
        if (days?.isEmpty() == true) item("empty") { Text(stringResource(R.string.past_empty), Modifier.padding(20.dp), MaterialTheme.colorScheme.onSurfaceVariant) }
        days?.forEach { day ->
            heading("d${day.date}") {
                when (day.date) {
                    today -> stringResource(R.string.past_today)
                    today.minusDays(1) -> stringResource(R.string.past_yesterday)
                    else -> (if (day.date.year == today.year) DAY else OLD_DAY).format(day.date)
                }
            }
            items(day.plays, key = { "p${it.startedAt}-${it.songId}" }) { play ->
                val unknown = stringResource(R.string.unknown_artist)
                SongLine(play.coverKey, play.coverColor, play.title, "${play.artist ?: unknown} · ${clockAfter(0, play.startedAt)}", play.songId == playing, isPlaying, { onPlay(play.songId) }) {
                    IconAction(R.drawable.ic_queue_add, stringResource(R.string.past_add, play.title), { onAdd(play.songId) }, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

private val DAY = DateTimeFormatter.ofPattern("d MMMM EEEE", Locale.forLanguageTag("tr"))
private val OLD_DAY = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.forLanguageTag("tr"))
