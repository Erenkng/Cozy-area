package com.eren.muzik.ui.components

import com.eren.muzik.ui.theme.Ink
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** Boş sayfa: ne olduğu simgeden, ne yapılacağı yazıdan anlaşılır. */
@Composable
fun EmptyState(icon: Int, text: String, modifier: Modifier = Modifier) =
    Column(modifier.fillMaxWidth().padding(32.dp, 44.dp), Arrangement.spacedBy(18.dp), Alignment.CenterHorizontally) {
        Box(Modifier.size(76.dp).background(Ink.copy(alpha = 0.09f), CircleShape), Alignment.Center) { Icon(painterResource(icon), null, Modifier.size(32.dp), tint = Ink.copy(alpha = 0.85f)) }
        Text(text, Modifier.widthIn(max = 300.dp), style = MaterialTheme.typography.bodyLarge, color = Ink.copy(alpha = 0.78f), textAlign = TextAlign.Center)
    }
