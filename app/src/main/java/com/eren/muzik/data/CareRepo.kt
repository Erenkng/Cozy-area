package com.eren.muzik.data

import com.eren.muzik.core.TextKey
import com.eren.muzik.data.db.CareDao
import com.eren.muzik.data.db.CareSong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.lang.ref.SoftReference
import kotlin.math.abs

/** Aynı şarkının telefondaki kopyaları. [keep] en iyisi, [extras] fazlalıklar. */
data class TwinGroup(val keep: CareSong, val extras: List<CareSong>)

/** Sözünde aranan geçen şarkı ve geçtiği satır. */
data class LyricHit(val songId: Long, val line: String)

class CareRepo(private val dao: CareDao) {
    suspend fun twins(): List<TwinGroup> {
        val songs = dao.songs()
        return withContext(Dispatchers.Default) { Twins.find(songs) }
    }

    /** Fazlalıkların dosyası silindikten sonra: listeler ve geçmiş kalan şarkıya geçer. */
    suspend fun merged(extras: List<Pair<Long, Long>>) = extras.forEach { (from, to) -> dao.merge(from, to) }

    suspend fun forget(ids: List<Long>) = dao.delete(ids)

    private class Page(val songId: Long, val lines: List<String>, val keys: List<String>)

    private var book = SoftReference<Pair<String, List<Page>>>(null)

    /** En az üç harf. Şarkı başına ilk geçtiği satır; satır başında geçenler önce. */
    suspend fun lyrics(query: String, most: Int = 20): List<LyricHit> {
        val wanted = TextKey.norm(query)
        if (wanted.length < 3) return emptyList()
        val mark = dao.lyricsMark()
        val pages = book.get()?.takeIf { it.first == mark }?.second ?: dao.lyrics().let { all ->
            withContext(Dispatchers.Default) {
                all.mapNotNull { row ->
                    val lines = Lyrics.parse(row.content)?.lines?.map { it.text }?.filter { it.isNotBlank() } ?: return@mapNotNull null
                    Page(row.songId, lines, lines.map(TextKey::norm))
                }
            }
        }.also { book = SoftReference(mark to it) }
        return withContext(Dispatchers.Default) {
            pages.mapNotNull { page ->
                // Sözcüğün ortasından değil başından eşleşsin.
                val at = page.keys.indexOfFirst { " $it".contains(" $wanted") }
                if (at < 0) null else page.keys[at].startsWith(wanted) to LyricHit(page.songId, page.lines[at])
            }.sortedByDescending { it.first }.take(most).map { it.second }
        }
    }
}

object Twins {
    private const val SAME_MS = 2_500

    /** Kayıpsız olanlar, sonra bit hızı yüksek olan, sonra çok dinlenen kalır. Remix, canlı kayıt gibi adı ya da süresi farklı olan kopya sayılmaz. */
    fun find(songs: List<CareSong>): List<TwinGroup> = songs
        .filter { OnlineUri.key(it.mediaUri) == null && !it.missing && it.artist != null }
        .groupBy { TextKey.norm(it.title) + "|" + TextKey.norm(it.artist.orEmpty()) }.values
        .flatMap(::near).filter { it.size > 1 }
        .map { group ->
            val best = group.sortedWith(compareByDescending<CareSong> { it.lossless }.thenByDescending { it.bitrate ?: 0 }.thenByDescending { it.playCount }.thenBy { it.id })
            TwinGroup(best.first(), best.drop(1))
        }.sortedByDescending { group -> group.extras.sumOf { it.sizeBytes } }

    private fun near(songs: List<CareSong>): List<List<CareSong>> {
        val groups = ArrayList<MutableList<CareSong>>()
        songs.sortedBy { it.durationMs }.forEach { song ->
            val last = groups.lastOrNull()
            if (last != null && abs(song.durationMs - last.first().durationMs) < SAME_MS) last += song else groups += mutableListOf(song)
        }
        return groups
    }

    private val CareSong.lossless get() = codec?.lowercase()?.let { "flac" in it || "wav" in it || "alac" in it } == true
}
