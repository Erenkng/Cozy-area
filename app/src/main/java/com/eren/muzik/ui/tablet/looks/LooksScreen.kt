package com.eren.muzik.ui.tablet.looks

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.eren.muzik.R
import com.eren.muzik.data.PlayableSong
import com.eren.muzik.ui.settings.PageColumn
import com.eren.muzik.ui.tablet.LargeLook

@Composable
internal fun LooksScreen(chosen: LargeLook, song: PlayableSong?, onChoose: (LargeLook) -> Unit, onBack: () -> Unit) = PageColumn(stringResource(R.string.look_title), onBack) {
    Column(Modifier.padding(16.dp)) { LargeLook.entries.forEach { Text(stringResource(it.label)) } }
}
