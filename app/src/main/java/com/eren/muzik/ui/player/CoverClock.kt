package com.eren.muzik.ui.player

import com.eren.muzik.ui.motion.flowFrame
import com.eren.muzik.ui.components.LocalDepth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import com.eren.muzik.ui.motion.Motion

/**
 * Çalarken işleyen saat, saniye. Durunca donar, yeniden çalınca kaldığı yerden sürer ki akan zemin sıçramasın. [restMs] iki
 * adım arasındaki bekleme: ağır akan küçük yüzey ekranın her karesinde yeniden çizilmesin.
 */
@Composable
internal fun rememberCoverClock(running: Boolean, restMs: Long = 0): State<Float> {
    val seconds = remember { mutableFloatStateOf(0f) }
    val depth = LocalDepth.current
    LaunchedEffect(running) {
        if (!running || !Motion.enabled) return@LaunchedEffect
        var last = withFrameMillis { it }
        while (true) {
            if (depth.open > 0) {
                depth.clear()
                last = withFrameMillis { it }
            }
            flowFrame(restMs) { now ->
                seconds.floatValue += (now - last) / 1000f
                last = now
            }
        }
    }
    return seconds
}
