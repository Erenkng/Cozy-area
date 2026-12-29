package com.eren.muzik.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.eren.muzik.ui.motion.Motion

/**
 * Material 3 Expressive düğme takımının bir parçası: basılınca genişler ve komşuları daralır, köşesi de biçim değiştirir.
 * [round] durduğu köşe; açık/kapalı düğmeler onunla da belli eder.
 */
@Composable
fun RowScope.GroupKey(color: Color, label: String, share: Float, round: Dp, onClick: () -> Unit, content: @Composable () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val wide by animateFloatAsState(if (pressed) share * 1.22f else share, Motion.fastSpatial(), label = "en")
    val corner by animateDpAsState(if (pressed) 14.dp else round, Motion.fastSpatial(), label = "köşe")
    Box(
        Modifier.weight(wide.coerceAtLeast(0.1f)).fillMaxHeight().clip(RoundedCornerShape(corner.coerceAtLeast(0.dp))).background(color)
            .clickable(source, ripple(), role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        Alignment.Center,
    ) { content() }
}

@Composable
fun RowScope.GroupKey(@DrawableRes icon: Int, label: String, color: Color, ink: Color, share: Float, round: Dp, iconSize: Dp, onClick: () -> Unit) =
    GroupKey(color, label, share, round, onClick) { androidx.compose.material3.Icon(painterResource(icon), null, Modifier.size(iconSize), ink) }

/** Beklerken biçim değiştiren gösterge. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun Morphing(modifier: Modifier, color: Color) = LoadingIndicator(modifier, color)
