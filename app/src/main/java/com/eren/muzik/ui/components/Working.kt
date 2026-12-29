package com.eren.muzik.ui.components

import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ProgressIndicatorDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.eren.muzik.ui.motion.Motion
import com.eren.muzik.ui.theme.Skin

/** Süren iş, payı belli: düz görünüşte dalgalı çizgi. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun WorkLine(progress: () -> Float, modifier: Modifier = Modifier, color: Color = ProgressIndicatorDefaults.linearColor, trackColor: Color = ProgressIndicatorDefaults.linearTrackColor) =
    if (Skin.flat && Motion.enabled) LinearWavyProgressIndicator(progress, modifier, color, trackColor) else LinearProgressIndicator(progress, modifier, color, trackColor)

/** Süren iş, ne zaman biteceği belli değil. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun WorkLine(modifier: Modifier = Modifier, color: Color = ProgressIndicatorDefaults.linearColor, trackColor: Color = ProgressIndicatorDefaults.linearTrackColor) =
    if (Skin.flat && Motion.enabled) LinearWavyProgressIndicator(modifier, color, trackColor) else LinearProgressIndicator(modifier, color, trackColor)

/** Yuvarlak bekleme; düz görünüşte biçim değiştiren gösterge. */
@Composable
fun WorkSpin(modifier: Modifier = Modifier, color: Color = ProgressIndicatorDefaults.circularColor) = if (Skin.flat && Motion.enabled) Morphing(modifier, color) else CircularProgressIndicator(modifier, color)
