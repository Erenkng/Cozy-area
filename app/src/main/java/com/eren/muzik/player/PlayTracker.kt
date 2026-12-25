package com.eren.muzik.player

import com.eren.muzik.core.Clock

enum class EndReason(val dbName: String) { COMPLETED("completed"), SKIPPED("skipped"), STOPPED("stopped") }

data class PlayResult(
    val songId: Long,
    val startedAt: Long,
    val listenedMs: Long,
    val reason: EndReason,
    /** 30 saniyeden ya da şarkının yarısından fazla dinlendi. */
    val counts: Boolean,
)

/** Bir şarkının gerçekten kaç saniye dinlendiğini ölçer; duraklamalar sayılmaz. */
class PlayTracker(private val clock: Clock) {
    private var songId: Long? = null
    private var durationMs = 0L
    private var startedAt = 0L
    private var listenedMs = 0L
    private var playingSince: Long? = null

    val active get() = songId != null

    fun start(songId: Long, durationMs: Long, playing: Boolean) {
        this.songId = songId
        this.durationMs = durationMs
        startedAt = clock.wallMs()
        listenedMs = 0
        playingSince = if (playing) clock.elapsedMs() else null
    }

    fun setPlaying(playing: Boolean) {
        val now = clock.elapsedMs()
        playingSince?.let { listenedMs += now - it }
        playingSince = if (playing) now else null
    }

    /** [completed] şarkı kendiliğinden bitti. Hiç çalmadıysa null. */
    fun finish(completed: Boolean): PlayResult? {
        val id = songId ?: return null
        setPlaying(false)
        songId = null
        if (listenedMs == 0L) return null
        val reason = when {
            completed -> EndReason.COMPLETED
            listenedMs < SKIP_MS -> EndReason.SKIPPED
            else -> EndReason.STOPPED
        }
        val counts = listenedMs > COUNT_MS || (durationMs > 0 && listenedMs > durationMs / 2)
        return PlayResult(id, startedAt, listenedMs, reason, counts)
    }

    private companion object {
        const val SKIP_MS = 5_000L
        const val COUNT_MS = 30_000L
    }
}
