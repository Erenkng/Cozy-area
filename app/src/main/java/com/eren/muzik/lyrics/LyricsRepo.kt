package com.eren.muzik.lyrics

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import com.eren.muzik.core.Clock
import com.eren.muzik.data.Lyrics
import com.eren.muzik.data.LyricsState
import com.eren.muzik.data.SongLyrics
import com.eren.muzik.data.db.LyricsDao
import com.eren.muzik.data.db.LyricsEntity
import com.eren.muzik.translate.LyricsTranslation
import com.eren.muzik.data.db.LyricsTarget
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException

/** Sözler: önce telefonda kayıtlı olan, yoksa internetten bir kez alınıp saklanan. */
class LyricsRepo(
    private val dao: LyricsDao,
    private val source: LyricsSource,
    private val clock: Clock,
    /** Kullanıcı internetten aramaya izin veriyor mu? */
    private val allowed: suspend () -> Boolean,
) {
    private val turn = Mutex()

    /** null: henüz aranmadı. */
    fun lyrics(songId: Long): Flow<SongLyrics?> = dao.observe(songId).map { row ->
        val state = LyricsState.entries.find { it.dbName == row?.state }
        if (row == null || state == null) null
        else SongLyrics(state, row.content?.let(Lyrics::parse), row.offsetMs, row.source == FILE, row.translation?.split('\n'), row.translationSource, row.translationEdited)
    }.flowOn(Dispatchers.Default)

    /** Gerekiyorsa arar. Bağlantı yoksa IOException; kayıtlı söz bozulmaz. [force] kullanıcı istediyse. */
    suspend fun fetch(songId: Long, force: Boolean = false) = turn.withLock {
        val saved = dao.get(songId)
        if (!force && saved != null) {
            val retry = saved.state == LyricsState.NONE.dbName && clock.wallMs() - saved.fetchedAt > RETRY_MS
            if (!retry) return@withLock
        }
        if (!force && !allowed()) return@withLock
        dao.target(songId)?.let { search(it) }
        Unit
    }

    /** Aynı şarkının başka zamanlanmış sözü. Başka yoksa false. */
    suspend fun nextVersion(songId: Long): Boolean = turn.withLock {
        val target = dao.target(songId) ?: return@withLock false
        val choices = LyricsMatcher.rank(target, candidates(target))
        if (choices.size < 2) return@withLock false
        val current = dao.get(songId)?.sourceId
        val next = choices[(choices.indexOfFirst { it.sourceId == current } + 1) % choices.size]
        store(songId, next)
        true
    }

    suspend fun hide(songId: Long) = dao.save(LyricsEntity(songId, LyricsState.HIDDEN.dbName, NET, fetchedAt = clock.wallMs()))

    /** [offsetMs] söz bu kadar erken gelsin. */
    suspend fun setOffset(songId: Long, offsetMs: Long) = dao.setOffset(songId, offsetMs)

    /** Kullanıcının seçtiği dosya; bulunan sözün yerine geçer. Söz değilse false. */
    suspend fun load(songId: Long, text: String): Boolean = turn.withLock {
        val lyrics = Lyrics.parse(text) ?: return@withLock false
        put(LyricsEntity(songId, LyricsState.FOUND.dbName, FILE, content = lyrics.toText(), fetchedAt = clock.wallMs()))
        true
    }

    /** Dosyanın etiketinden çıkan söz. İnternetten bulunan zamanlı söz, etiketteki düz metinden iyidir. */
    suspend fun saveEmbedded(songId: Long, text: String) = turn.withLock {
        val lyrics = Lyrics.parse(text) ?: return@withLock
        val saved = dao.get(songId)
        val keep = saved?.state == LyricsState.HIDDEN.dbName || saved?.source == FILE ||
            saved?.state == LyricsState.FOUND.dbName && !(lyrics.timed && Lyrics.parse(saved.content.orEmpty())?.timed != true)
        if (!keep) put(LyricsEntity(songId, LyricsState.FOUND.dbName, FILE, content = lyrics.toText(), fetchedAt = clock.wallMs()))
    }

    /** Kütüphanenin sözlerini azar azar toplar ki internetsiz de olsun. Servis yavaşla derse ya da bağlantı koparsa durur. */
    suspend fun fill(limit: Int) {
        if (!allowed()) return
        for (target in dao.unsearched(limit)) {
            try {
                turn.withLock { if (dao.get(target.id) == null) search(target) }
            } catch (_: IOException) {
                return
            }
            delay(GAP_MS)
        }
    }

    private suspend fun search(target: LyricsTarget) {
        val best = LyricsMatcher.rank(target, candidates(target)).firstOrNull()
        if (best != null) store(target.id, best)
        else dao.save(LyricsEntity(target.id, LyricsState.NONE.dbName, NET, fetchedAt = clock.wallMs()))
    }

    private suspend fun candidates(target: LyricsTarget): List<LyricsCandidate> {
        val artist = target.artist
        val exact = if (artist == null) emptyList() else source.search(artist, target.title)
        if (LyricsMatcher.rank(target, exact).any { it.lyrics?.timed == true }) return exact
        // Ad biraz farklı yazılmış olabilir; geniş arama, eşleştirme kuralı aynı.
        return (exact + source.search(listOfNotNull(artist, target.title).joinToString(" "))).distinctBy { it.id }
    }

    /** Söz değişse de aynı kalan satırların çevirisi durur. */
    private suspend fun put(fresh: LyricsEntity) = dao.save(LyricsTranslation.carry(dao.get(fresh.songId), fresh))

    private suspend fun store(songId: Long, choice: LyricsMatcher.Choice) = put(
        LyricsEntity(
            songId,
            (if (choice.instrumental) LyricsState.INSTRUMENTAL else LyricsState.FOUND).dbName,
            NET,
            choice.sourceId,
            choice.lyrics?.toText(),
            fetchedAt = clock.wallMs(),
        ),
    )

    private companion object {
        const val FILE = "file"
        const val NET = "lrclib"
        const val RETRY_MS = 14L * 24 * 60 * 60 * 1000
        const val GAP_MS = 1_200L
    }
}
