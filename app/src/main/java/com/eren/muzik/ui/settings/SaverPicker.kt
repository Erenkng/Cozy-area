package com.eren.muzik.ui.settings

import com.eren.muzik.ui.theme.Solid
import com.eren.muzik.ui.theme.Ink
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.eren.muzik.R
import com.eren.muzik.data.OnlineQuality
import com.eren.muzik.net.DataSaver
import com.eren.muzik.settings.BatterySaver

/** Veri tasarrufunun dereceleri. [mobile] mobil veri için seçilen ses kalitesi. */
@Composable
internal fun SaverPicker(level: DataSaver, mobile: OnlineQuality, onChoose: (DataSaver) -> Unit) =
    LevelPicker(R.string.saver_title, level.ordinal, level.about, stringResource(R.string.saver_hour, level.quality(mobile).hourMb)) { onChoose(DataSaver.entries[it]) }

/** Pil tasarrufunun dereceleri. [now] şu an geçerli olan: şarjdayken kapalı olabilir. */
@Composable
internal fun BatteryPicker(level: BatterySaver, now: BatterySaver, onChoose: (BatterySaver) -> Unit) =
    LevelPicker(R.string.battery_title, level.ordinal, level.about, if (level != now) stringResource(R.string.battery_charging) else null) { onChoose(BatterySaver.entries[it]) }

/** Kapalı ve dört derece yan yana; çubuklar azaldıkça daha çok kısılır. */
@Composable
private fun LevelPicker(title: Int, chosen: Int, about: Int, line: String?, onChoose: (Int) -> Unit) = Column(
    Modifier.fillMaxWidth().shownWhenFound(stringResource(title)).background(Ink.copy(alpha = 0.06f)).padding(14.dp, 16.dp).animateContentSize(), Arrangement.spacedBy(12.dp),
) {
    Row(Modifier.fillMaxWidth().selectableGroup(), Arrangement.spacedBy(6.dp)) {
        LEVELS.forEachIndexed { at, name ->
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(if (at == chosen) Solid else Ink.copy(alpha = 0.08f))
                    .selectable(at == chosen, role = Role.RadioButton) { onChoose(at) }.heightIn(min = 72.dp).padding(2.dp, 10.dp),
                Arrangement.spacedBy(8.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
            ) {
                val ink = if (at == chosen) Color.Black else Ink
                Row(Modifier.height(20.dp), Arrangement.spacedBy(3.dp), Alignment.Bottom) {
                    repeat(LEVELS.size) { i -> Box(Modifier.width(4.dp).height((6 + i * 3.5f).dp).background(ink.copy(alpha = if (i < LEVELS.size - at) 1f else 0.22f), CircleShape)) }
                }
                Text(stringResource(name), color = ink, maxLines = 1, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
    Text(stringResource(about), style = MaterialTheme.typography.bodyMedium)
    if (line != null) Text(line, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
}

private val LEVELS = listOf(R.string.saver_off, R.string.saver_light, R.string.saver_medium, R.string.saver_strong, R.string.saver_most)

/** Bir saatlik ses, megabayt: 160, 128 ve 60 kbps. */
private val OnlineQuality.hourMb: Int
    get() = when (this) {
        OnlineQuality.HIGH -> 72
        OnlineQuality.NORMAL -> 58
        OnlineQuality.LOW -> 27
    }

private val BatterySaver.about: Int
    get() = when (this) {
        BatterySaver.OFF -> R.string.battery_off_about
        BatterySaver.LIGHT -> R.string.battery_light_about
        BatterySaver.MEDIUM -> R.string.battery_medium_about
        BatterySaver.STRONG -> R.string.battery_strong_about
        BatterySaver.MOST -> R.string.battery_most_about
    }

private val DataSaver.about: Int
    get() = when (this) {
        DataSaver.OFF -> R.string.saver_off_about
        DataSaver.LIGHT -> R.string.saver_light_about
        DataSaver.MEDIUM -> R.string.saver_medium_about
        DataSaver.STRONG -> R.string.saver_strong_about
        DataSaver.MOST -> R.string.saver_most_about
    }
