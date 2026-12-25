package com.eren.muzik.ui.components

import kotlinx.coroutines.flow.first
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

/** Açık panel sayısı; sıfır değilse arkadaki ekran bulanıklaşır, cam paneller onun üstünde durur. */
@Stable
class Depth {
    var open by mutableIntStateOf(0)

    /** Panel açıkken bekler; kapanınca hemen döner. Arkada akan her şey bununla durur, panel bütün işlemciyi alır. */
    suspend fun clear() {
        if (open > 0) snapshotFlow { open }.first { it == 0 }
    }
}

val LocalDepth = staticCompositionLocalOf { Depth() }

/** Bu öğe ekrandayken arkası derine çekilir. */
@Composable
fun SinkBehind() {
    val depth = LocalDepth.current
    DisposableEffect(depth) {
        depth.open++
        onDispose { depth.open-- }
    }
}
