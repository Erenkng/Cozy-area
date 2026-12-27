package com.eren.muzik.ui.collection

import com.eren.muzik.ui.components.LocalReadyCovers
import com.eren.muzik.ui.components.ReadyArt
import com.eren.muzik.ui.theme.Brand
import com.eren.muzik.ui.theme.BrandInk
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import com.eren.muzik.R
import com.eren.muzik.ui.components.Cover
import com.eren.muzik.ui.theme.CoverShape

/**
 * Çalma listesinin kapağı: kendi seçtiği ([own]), yoksa adından çıkan hazır kapak. Hazır kapaklar kapalıysa dört farklı
 * şarkı kapağından ikişerli kare. [large] kare hareket eder.
 */
@Composable
fun Collage(name: String, own: Boolean, covers: List<Pair<String, Int?>>, modifier: Modifier = Modifier, large: Boolean = false, shape: Shape = CoverShape) {
    if (!own && LocalReadyCovers.current) return ReadyArt(name, modifier, shape, moving = large)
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
