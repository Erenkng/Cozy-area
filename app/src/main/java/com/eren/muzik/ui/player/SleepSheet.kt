package com.eren.muzik.ui.player

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.TextButton
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import com.eren.muzik.ui.settings.SwitchItem
import com.eren.muzik.ui.components.SongSheet
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.eren.muzik.R
import com.eren.muzik.player.SleepPlan
import com.eren.muzik.player.SleepTimer
import kotlinx.coroutines.delay

/** Kalan dakika; süre sayacı yoksa null. */
@Composable
fun rememberSleepMinutes(timer: SleepTimer, plan: SleepPlan?): Int? {
    var minutes by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(plan) {
        while (true) {
            minutes = timer.remainingMs()?.let(SleepTimer::minutesLeft)
            if (minutes == null) break
            delay(1_000)
        }
    }
    return minutes
}

@Composable
fun SleepSheet(timer: SleepTimer, plan: SleepPlan?, /** Sonunda ses erisin mi? */ melts: Boolean, onMelts: (Boolean) -> Unit, playing: Boolean, onDismiss: () -> Unit) {
    SongSheet(onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 12.dp)) {
            Text(stringResource(R.string.sleep_timer), Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(if (melts) R.string.sleep_explain_melts else R.string.sleep_explain),
                Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (plan != null) {
                val minutes = rememberSleepMinutes(timer, plan)
                Text(
                    if (minutes == null) stringResource(R.string.sleep_at_song_end) else stringResource(R.string.sleep_left, minutes),
                    Modifier.padding(20.dp, 12.dp),
                    style = MaterialTheme.typography.headlineSmall,
                )
                Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (minutes != null) Button({ timer.extend(15) }) { Text(stringResource(R.string.sleep_extend)) }
                    OutlinedButton({ timer.cancel(); onDismiss() }) { Text(stringResource(R.string.sleep_cancel)) }
                }
            }
            for (minutes in listOf(15, 30, 45, 60)) {
                Choice(stringResource(R.string.minutes, minutes)) { timer.start(minutes, melts); onDismiss() }
            }
            Choice(stringResource(R.string.end_of_song)) { timer.atEndOfSong(); onDismiss() }
            Column(Modifier.padding(16.dp, 10.dp, 16.dp, 0.dp).clip(RoundedCornerShape(24.dp))) {
                SwitchItem(stringResource(R.string.sleep_melts), stringResource(R.string.sleep_melts_note), melts, onMelts)
            }
            val trying by timer.preview.collectAsStateWithLifecycle()
            if (playing) TextButton({ timer.tryMelt() }, Modifier.padding(horizontal = 12.dp), trying == null) { Text(stringResource(if (trying == null) R.string.sleep_try else R.string.sleep_trying)) }
        }
    }
}

@Composable
private fun Choice(text: String, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 52.dp).padding(horizontal = 20.dp),
    verticalAlignment = Alignment.CenterVertically,
) { Text(text, style = MaterialTheme.typography.bodyLarge) }
