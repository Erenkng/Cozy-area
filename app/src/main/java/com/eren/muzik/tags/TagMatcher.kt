package com.eren.muzik.tags

import com.eren.muzik.core.TextKey
import com.eren.muzik.data.CatalogTrack
import com.eren.muzik.data.TagTarget
import kotlin.math.abs

/** Etiketsiz dosyanın katalogdaki karşılığı. Emin değilse hiçbiri: yanlış etiket, eksik etiketten kötüdür. */
object TagMatcher {
    private val BRACKETS = Regex("[(\\[][^)\\]]*[)\\]]")

    fun pick(song: TagTarget, found: List<CatalogTrack>): CatalogTrack? {
        val raw = " ${TextKey.norm(listOfNotNull(song.title, song.titleRaw, song.artist).joinToString(" "))} "
        val joined = raw.replace(" ", "")
        fun contains(text: String): Boolean {
            val key = TextKey.norm(text)
            // Bitişik yazılmış dosya adları da var: "barismanco-gulpembe".
            return key.isNotEmpty() && (" $key " in raw || key.length > 5 && key.replace(" ", "") in joined)
        }
        fun base(title: String) = title.replace(BRACKETS, " ").trim().ifEmpty { title }
        val near = found.filter { contains(base(it.title)) && abs(it.durationMs - song.durationMs) <= SAME_LENGTH_MS }
        // Sanatçının adı da dosyada geçiyorsa kesindir.
        near.filter { contains(it.artist) }.minByOrNull { abs(it.durationMs - song.durationMs) }?.let { return it }
        if (song.artist != null) return null
        // Yalnız şarkının adı var: ad birebir tutmalı ve o ad ile sürede tek bir sanatçı olmalı.
        val exact = near.filter { TextKey.norm(base(it.title)) == TextKey.norm(base(song.title)) && abs(it.durationMs - song.durationMs) <= 2_000 }
        return exact.firstOrNull()?.takeIf { exact.map { track -> TextKey.norm(track.artist) }.distinct().size == 1 }
    }

    private const val SAME_LENGTH_MS = 4_000
}
