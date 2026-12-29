package com.eren.muzik.ui.components

import com.eren.muzik.ui.theme.Solid
import com.eren.muzik.ui.theme.Ink
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.eren.muzik.R
import com.eren.muzik.ui.gesture.rememberHaptics
import kotlin.math.roundToInt

/** Adı ve yüzdesi yazan kaydırıcı; beşer beşer ilerler. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PercentSlider(title: String, percent: Int, onChange: (Int) -> Unit, modifier: Modifier = Modifier) {
    val haptics = rememberHaptics()
    val state = remember { SliderState(percent.toFloat(), 19, 0f..100f) }
    val shown = (state.value / 5).roundToInt() * 5
    val colors = SliderDefaults.colors(
        activeTrackColor = Ink, inactiveTrackColor = Ink.copy(alpha = 0.2f), activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent,
    )
    Column(modifier) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Text(stringResource(R.string.percent, shown), style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"))
        }
        Slider(
            state = state,
            onValueChange = {
                val before = (state.value / 5).roundToInt()
                state.value = it
                if ((it / 5).roundToInt() != before) haptics.tick()
            },
            onValueChangeFinished = { onChange((state.value / 5).roundToInt() * 5) },
            thumb = { Box(Modifier.size(20.dp).background(Solid, CircleShape)) },
            track = { SliderDefaults.Track(it, Modifier.height(8.dp), colors = colors, drawStopIndicator = {}, thumbTrackGapSize = 0.dp) },
            modifier = Modifier.semantics { contentDescription = title },
        )
    }
}
