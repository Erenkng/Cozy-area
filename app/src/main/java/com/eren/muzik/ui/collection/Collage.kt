package com.eren.muzik.ui.collection

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import com.eren.muzik.R
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.theme.CoverShape

/** Dört farklı kapak varsa ikişerli kare, yoksa ilk kapak. */
@Composable
fun Collage(covers: List<Pair<String, Int?>>, modifier: Modifier = Modifier, large: Boolean = false, shape: Shape = CoverShape) {
    if (covers.size < 4) {
        Cover(covers.firstOrNull()?.first, covers.firstOrNull()?.second, modifier, large, shape)
        return
    }
    Column(modifier.clip(shape)) {
        covers.take(4).chunked(2).forEach { pair ->
            Row(Modifier.weight(1f)) {
                pair.forEach { (key, color) -> Cover(key, color, Modifier.weight(1f).fillMaxHeight(), shape = RectangleShape) }
            }
        }
    }
}

/** "Beğendiklerim"in kapağı: kalp. */
@Composable
fun LikedCover(modifier: Modifier = Modifier, shape: Shape = CoverShape) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier.clip(shape).background(Brush.linearGradient(listOf(colors.primary, colors.inversePrimary))),
        contentAlignment = Alignment.Center,
    ) { Icon(painterResource(R.drawable.ic_heart_filled), null, Modifier.fillMaxSize(0.46f), tint = Color.White) }
}
