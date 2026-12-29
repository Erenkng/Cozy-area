package com.eren.muzik.ui.components

import com.eren.muzik.ui.theme.Solid
import com.eren.muzik.ui.theme.Ink
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.eren.muzik.R
import com.eren.muzik.ui.motion.Motion

/** Bir listenin telefondaki hali: [ready] şarkı telefonda, [running] ise kalanlar iniyor. */
data class DownloadLook(val total: Int, val ready: Int, val running: Boolean) {
    val done: Boolean get() = total > 0 && ready >= total
}

/** Liste başındaki düğme: ok, inerken dolan halka, hepsi inince beyaz zeminde tik. Tek başınayken yuvarlak, bitişik düğmelerin sonundayken hücresinin biçiminde. */
@Composable
fun DownloadRound(look: DownloadLook, description: String, ground: Color, modifier: Modifier = Modifier, shape: Shape = CircleShape, onClick: () -> Unit) {
    val back by animateColorAsState(if (look.done) Solid else Ink.copy(alpha = 0.14f), Motion.colorFlow(), label = "indirme zemini")
    val part by animateFloatAsState(if (look.total == 0) 0f else look.ready.toFloat() / look.total, Motion.slowSpatial(), label = "inen")
    Box(
        modifier.then(if (shape == CircleShape) Modifier.size(54.dp).clip(shape).background(back) else Modifier.glass(shape, back)).clickable(look.total > 0, role = Role.Button, onClick = onClick).semantics { contentDescription = description },
        Alignment.Center,
    ) {
        AnimatedContent(
            if (look.done) 2 else if (look.running) 1 else 0,
            transitionSpec = {
                (scaleIn(if (Motion.enabled) spring(dampingRatio = 0.45f, stiffness = 420f) else Motion.fade(), 0.3f) + fadeIn(Motion.fade())) togetherWith (scaleOut(Motion.fade()) + fadeOut(Motion.fade()))
            },
            contentAlignment = Alignment.Center, label = "indirme",
        ) { state ->
            when (state) {
                0 -> Icon(painterResource(R.drawable.ic_download), null, Modifier.size(24.dp), tint = Ink)
                1 -> Box(contentAlignment = Alignment.Center) {
                    CircularProgressIndicator({ part.coerceAtLeast(0.03f) }, Modifier.size(38.dp), Ink, 3.dp, Ink.copy(alpha = 0.2f))
                    Icon(painterResource(R.drawable.ic_download), null, Modifier.size(17.dp), tint = Ink)
                }
                else -> Icon(painterResource(R.drawable.ic_check), null, Modifier.size(26.dp), tint = ground)
            }
        }
    }
}
