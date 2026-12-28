package com.eren.muzik.ui.wallpaper

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.eren.muzik.AppContainer
import com.eren.muzik.ui.components.CoverPalette
import com.eren.muzik.ui.theme.ReadableColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

/** Duvar kâğıdına giden şarkı: dört rengi ve plağın kapağı. */
class WallSong(val colors: List<Int>, val cover: Bitmap?)

object WallFeed {
    /** Hiç şarkı yokken. */
    val PLAIN = listOf(0xFF3A1D6E, 0xFFB23A7A, 0xFFE8794A, 0xFFF3C98B).map { it.toInt() }

    /** Çalan ya da en son çalan şarkı. Yalnız telefondaki kapağa bakar, ağa çıkmaz. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun songs(container: AppContainer): Flow<WallSong> = flow {
        // Telefon yeni açıldıysa sıra daha diskten okunmamıştır.
        container.playbackQueue.restore()
        emitAll(container.playbackQueue.state)
    }.map { it.current?.songId }.distinctUntilChanged()
        .flatMapLatest { id -> if (id == null) flowOf(null) else container.libraryRepo.song(id) }
        .map { song -> song?.let { it.coverKey to it.coverColor } }.distinctUntilChanged()
        .map { cover ->
            val file = cover?.first?.let(container.coverStore::small)?.takeIf { it.exists() }
            val colors = file?.let(CoverPalette::read)?.map(ReadableColor::behindLyrics) ?: cover?.second?.let { color -> List(4) { ReadableColor.behindLyrics(color) } }
            WallSong(colors ?: PLAIN, file?.let { BitmapFactory.decodeFile(it.path) })
        }.flowOn(Dispatchers.IO)
}
