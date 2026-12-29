package com.eren.muzik.ui.library

import com.eren.muzik.ui.theme.Skin
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import com.eren.muzik.R
import com.eren.muzik.data.SmartList
import com.eren.muzik.ui.collection.Collage
import com.eren.muzik.ui.theme.CoverShape

private val SmartList.icon: Int
    get() = when (this) {
        SmartList.DOWNLOADED -> R.drawable.ic_download
        SmartList.TOP -> R.drawable.ic_repeat
        SmartList.MONTH -> R.drawable.ic_add
        SmartList.UNHEARD -> R.drawable.ic_headphones
        SmartList.FORGOTTEN -> R.drawable.ic_heart_filled
        SmartList.LOSSLESS -> R.drawable.ic_quality
    }

/** İndirilenler ve Son eklenenler Kitaplık'taki kutularıyla aynı renkte. */
private val SmartList.tone: Color
    get() = when (this) {
        SmartList.DOWNLOADED -> Color(0xFF2E7D5B)
        SmartList.TOP -> Color(0xFF8A4BC9)
        SmartList.MONTH -> Color(0xFFB5593E)
        SmartList.UNHEARD -> Color(0xFF2C7F96)
        SmartList.FORGOTTEN -> Color(0xFFB83F6B)
        SmartList.LOSSLESS -> Color(0xFF3E5BB5)
    }

/** Akıllı listenin kapağı: içindeki şarkıların kapakları ve köşede ne listesi olduğu. Boşsa yalnız rengi ve simgesi. */
@Composable
internal fun SmartArt(list: SmartList, covers: List<Pair<String, Int?>>, modifier: Modifier, large: Boolean) = BoxWithConstraints(modifier.clip(CoverShape)) {
    if (covers.isEmpty()) {
        Box(Modifier.fillMaxSize().background(Skin.paint?.let { SolidColor(it.secondaryContainer) } ?: Brush.linearGradient(listOf(lerp(list.tone, Color.White, 0.16f), lerp(list.tone, Color.Black, 0.35f)))), Alignment.Center) {
            Icon(painterResource(list.icon), null, Modifier.fillMaxSize(0.42f), tint = Color.White)
        }
        return@BoxWithConstraints
    }
    Collage(covers, Modifier.fillMaxSize(), large, CoverShape)
    val badge = maxWidth * 0.36f
    Box(Modifier.align(Alignment.BottomEnd).padding(maxWidth * 0.05f).size(badge).background(list.tone, CircleShape), Alignment.Center) {
        Icon(painterResource(list.icon), null, Modifier.size(badge * 0.56f), tint = Color.White)
    }
}
