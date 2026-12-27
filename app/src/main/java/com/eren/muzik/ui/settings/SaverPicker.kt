package com.eren.muzik.ui.settings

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

/** Veri tasarrufunun dereceleri: çubuklar ne kadar veri kaldığını gösterir. [mobile] mobil veri için seçilen ses kalitesi. */
@Composable
internal fun SaverPicker(level: DataSaver, mobile: OnlineQuality, onChoose: (DataSaver) -> Unit) = Column(
    Modifier.fillMaxWidth().shownWhenFound(stringResource(R.string.saver_title)).background(Color.White.copy(alpha = 0.06f)).padding(14.dp, 16.dp).animateContentSize(), Arrangement.spacedBy(12.dp),
) {
    Row(Modifier.fillMaxWidth().selectableGroup(), Arrangement.spacedBy(6.dp)) {
        DataSaver.entries.forEach { one ->
            val chosen = one == level
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(if (chosen) Color.White else Color.White.copy(alpha = 0.08f))
                    .selectable(chosen, role = Role.RadioButton) { onChoose(one) }.heightIn(min = 72.dp).padding(2.dp, 10.dp),
                Arrangement.spacedBy(8.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
            ) {
                val ink = if (chosen) Color.Black else Color.White
                Row(Modifier.height(20.dp), Arrangement.spacedBy(3.dp), Alignment.Bottom) {
                    repeat(DataSaver.entries.size) { i -> Box(Modifier.width(4.dp).height((6 + i * 3.5f).dp).background(ink.copy(alpha = if (i < DataSaver.entries.size - one.ordinal) 1f else 0.22f), CircleShape)) }
                }
                Text(stringResource(one.label), color = ink, maxLines = 1, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
    Text(stringResource(level.about), style = MaterialTheme.typography.bodyMedium)
    Text(stringResource(R.string.saver_hour, level.quality(mobile).hourMb), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
}

/** Bir saatlik ses, megabayt: 160, 128 ve 60 kbps. */
private val OnlineQuality.hourMb: Int
    get() = when (this) {
        OnlineQuality.HIGH -> 72
        OnlineQuality.NORMAL -> 58
        OnlineQuality.LOW -> 27
    }

private val DataSaver.label: Int
    get() = when (this) {
        DataSaver.OFF -> R.string.saver_off
        DataSaver.LIGHT -> R.string.saver_light
        DataSaver.MEDIUM -> R.string.saver_medium
        DataSaver.STRONG -> R.string.saver_strong
        DataSaver.MOST -> R.string.saver_most
    }

private val DataSaver.about: Int
    get() = when (this) {
        DataSaver.OFF -> R.string.saver_off_about
        DataSaver.LIGHT -> R.string.saver_light_about
        DataSaver.MEDIUM -> R.string.saver_medium_about
        DataSaver.STRONG -> R.string.saver_strong_about
        DataSaver.MOST -> R.string.saver_most_about
    }
