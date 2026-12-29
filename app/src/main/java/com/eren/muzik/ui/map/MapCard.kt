package com.eren.muzik.ui.map

import com.eren.muzik.ui.theme.Skin
import com.eren.muzik.ui.theme.Ink
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.eren.muzik.R
import com.eren.muzik.ui.components.pressScale
import com.eren.muzik.ui.components.snowy
import kotlin.random.Random

/** Ana sayfada haritaya açılan kapı: küçük bir gökyüzü parçası. */
@Composable
fun MapCard(onOpen: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val stars = remember { Random(11).let { dice -> List(46) { Triple(dice.nextFloat(), dice.nextFloat(), dice.nextFloat()) } } }
    Row(
        Modifier.padding(16.dp, 12.dp, 16.dp, 0.dp).fillMaxWidth().pressScale(source, 0.98f).snowy(42, 28.dp, 11.dp).clip(RoundedCornerShape(28.dp)).drawBehind { sky(stars) }
            .clickable(source, null, role = Role.Button, onClick = onOpen).padding(20.dp, 16.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Text(stringResource(R.string.map_title), color = Ink, style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.map_card), color = Ink.copy(alpha = 0.88f), style = MaterialTheme.typography.bodyMedium)
        }
        Icon(painterResource(R.drawable.ic_map), null, Modifier.size(30.dp), Ink)
    }
}

private fun DrawScope.sky(stars: List<Triple<Float, Float, Float>>) {
    Skin.paint?.let { return drawRect(it.surfaceContainerHigh) }
    drawRect(Brush.horizontalGradient(listOf(Color(0xFF0E3A4C), Color(0xFF1B1B45), Color(0xFF5A2143))))
    stars.forEach { (x, y, big) -> drawCircle(Ink, (0.6f + 1.3f * big * big).dp.toPx(), Offset(size.width * x, size.height * y), alpha = 0.20f + 0.45f * big) }
}
