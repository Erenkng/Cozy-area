package com.eren.muzik.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.eren.muzik.R
import com.eren.muzik.ui.components.LocalDepth
import com.eren.muzik.ui.components.SheetLine
import com.eren.muzik.ui.components.SinkBehind
import com.eren.muzik.ui.components.glass
import com.eren.muzik.ui.components.pressScale
import com.eren.muzik.ui.gesture.rememberHaptics
import com.eren.muzik.ui.motion.Motion

/**
 * Ana ekranın hızlı düğmesi: dokununca arkası bulanıklaşır, seçenekler yukarı doğru saçılır, düğme çarpıya döner.
 * [bottom] alt çubukların boyu; [visible] değilse yerinde küçülüp kaybolur.
 */
@Composable
internal fun QuickActions(visible: Boolean, bottom: Dp, lines: List<SheetLine>) {
    var open by remember { mutableStateOf(false) }
    val haptics = rememberHaptics()
    if (!visible && open) open = false
    // Başka bir panel açıkken arkada kalan düğme bulanık ekranın üstünde net durmasın.
    val shown = visible && (open || LocalDepth.current.open == 0)
    if (open) {
        SinkBehind()
        BackHandler { open = false }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.22f)).pointerInput(Unit) { detectTapGestures { open = false } })
    }
    Box(Modifier.fillMaxSize().padding(end = 16.dp, bottom = bottom + 14.dp), Alignment.BottomEnd) {
        Column(Modifier.padding(bottom = 72.dp), Arrangement.spacedBy(8.dp), Alignment.End) {
            lines.forEachIndexed { i, line ->
                AnimatedVisibility(
                    open, enter = fadeIn(Motion.defaultEffects()) + scaleIn(Motion.fastSpatial(), 0.3f, TransformOrigin(1f, 1f + (lines.lastIndex - i) * 0.9f)),
                    exit = fadeOut(Motion.fade()) + scaleOut(Motion.fade(), 0.6f, TransformOrigin(1f, 1f)),
                ) {
                    Row(
                        Modifier.clip(RoundedCornerShape(29.dp)).glass(29.dp).clickable(role = Role.Button) { haptics.click(); open = false; line.onClick() }.height(58.dp).padding(horizontal = 20.dp),
                        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
                    ) {
                        Icon(painterResource(line.icon), null, Modifier.size(24.dp), tint = Color.White)
                        Text(line.text, color = Color.White, style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
        AnimatedVisibility(shown, enter = fadeIn(Motion.defaultEffects()) + scaleIn(Motion.fastSpatial(), 0.4f), exit = fadeOut(Motion.fade()) + scaleOut(Motion.defaultEffects(), 0.4f)) {
            val corner by animateDpAsState(if (open) 30.dp else 20.dp, Motion.fastSpatial(), label = "köşe")
            val turn by animateFloatAsState(if (open) 45f else 0f, Motion.fastSpatial(), label = "çarpı")
            val label = stringResource(if (open) R.string.dismiss else R.string.quick_actions)
            val source = remember { MutableInteractionSource() }
            Box(
                Modifier.pressScale(source, 0.92f).size(60.dp).clip(RoundedCornerShape(corner)).background(MaterialTheme.colorScheme.primary)
                    .clickable(source, null, role = Role.Button) { haptics.click(); open = !open }.semantics { contentDescription = label },
                Alignment.Center,
            ) { Icon(painterResource(R.drawable.ic_add), null, Modifier.size(28.dp).graphicsLayer { rotationZ = turn }, tint = MaterialTheme.colorScheme.onPrimary) }
        }
    }
}
