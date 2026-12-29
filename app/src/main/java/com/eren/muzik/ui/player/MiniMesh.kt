package com.eren.muzik.ui.player

import androidx.compose.runtime.mutableStateOf
import com.eren.muzik.ui.theme.Skin
import android.util.LruCache
import androidx.compose.animation.core.snap
import android.graphics.BitmapFactory
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import com.eren.muzik.ui.components.CoverPalette
import com.eren.muzik.ui.components.LocalCovers
import com.eren.muzik.ui.components.MeshColors
import com.eren.muzik.ui.theme.ReadableColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Son okunan kapakların renkleri: aynı kapak yeniden açılınca renkler baştan gelir, sonradan değişmez. */
private val MESHES = LruCache<String, List<Int>>(40)

/** Çalan kapağın ağ renkleri; şarkı değişince birbirine akar. [exact] kapağın renkleri olduğu gibi: sözlerin zemini. */
@Composable
internal fun rememberMeshColors(coverKey: String?, coverColor: Int?, exact: Boolean = false, /** Geçişi çizen kendisi yapıyorsa renkler akmadan değişir. */ atOnce: Boolean = false): List<State<Color>> {
    // Düz görünüşte renk kapaktan değil temadan gelir ve akmaz.
    Skin.paint?.let { paint -> val plain = if (exact) paint.surfaceContainerHigh else paint.secondaryContainer; return remember(plain) { List(4) { mutableStateOf(plain) } } }
    val covers = LocalCovers.current
    val plain = remember(coverColor) { (coverColor ?: 0xFF4A4946.toInt()).let { color -> List(4) { if (exact) ReadableColor.behindLyrics(color) else ReadableColor.background(color) } } }
    val known = remember { "$exact|$coverKey".let(MESHES::get) }
    val colors by produceState(known ?: plain, coverKey, plain) {
        value = "$exact|$coverKey".let(MESHES::get) ?: (if (coverKey == null) null else withContext(Dispatchers.IO) { covers.small(coverKey).let { if (exact) CoverPalette.read(it)?.map(ReadableColor::behindLyrics) else read(it.path) } })?.also { MESHES.put("$exact|$coverKey", it) } ?: plain
    }
    return List(4) { animateColorAsState(Color(colors[it]), if (atOnce) snap() else tween(900), label = "ağ rengi") }
}

private fun read(path: String): List<Int>? {
    val bitmap = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = 8 }) ?: return null
    val pixels = IntArray(bitmap.width * bitmap.height)
    bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
    val size = bitmap.width to bitmap.height
    bitmap.recycle()
    return if (size.first < 2 || size.second < 2) null else MeshColors.of(pixels, size.first, size.second)
}
