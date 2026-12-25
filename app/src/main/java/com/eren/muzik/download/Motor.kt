package com.eren.muzik.download

import com.eren.muzik.core.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit

/** Motor açılamadı ya da ilk güncellemesi inemedi. */
class MotorException : Exception("Motor hazır değil")

/**
 * yt-dlp'nin hazırlanması ve güncellenmesi. Çevrimiçi çalma ile indirme aynı motoru kullanır; biri çalışırken
 * öteki onu güncelleyemez.
 */
class Motor(
    private val runner: YtDlpRunner,
    private val clock: Clock,
    private val lastUpdate: suspend () -> Long?,
    private val saveUpdate: suspend (Long) -> Unit,
) {
    private val preparing = Mutex()
    private val users = Semaphore(USERS)
    private var ready = false
    private var refreshedAt = Long.MIN_VALUE / 2
    private var updatedAt = Long.MIN_VALUE / 2

    /** İlk kullanımda motoru açar. Paketteki yt-dlp eski olduğu için ilk güncelleme şarttır; haftalık olan değil. */
    suspend fun ready() = preparing.withLock {
        if (ready) return@withLock
        val info = guarded { runner.init() }
        if (!info.everUpdated) {
            update()
        } else if (clock.wallMs() - (lastUpdate() ?: 0) > WEEK_MS) {
            try {
                update()
            } catch (_: MotorException) {
                // Eldekiyle sürer; altı saat sonra yeniden denenir.
            }
        }
        ready = true
    }

    /**
     * Bir iş başarısız olunca: yenisi var mı? Altı saatte bir kez dener. Güncellendiyse, ya da iş [since] anında başladıktan
     * sonra başka bir iş güncellettiyse true.
     */
    suspend fun refresh(since: Long = Long.MAX_VALUE): Boolean = preparing.withLock {
        if (updatedAt >= since) return@withLock true
        if (clock.elapsedMs() - refreshedAt < REFRESH_MS) return@withLock false
        try {
            update()
            true
        } catch (_: MotorException) {
            false
        }
    }

    /** Kullanıcı istedi. */
    suspend fun updateNow(): EngineInfo = preparing.withLock { update() }

    /** Motoru çalıştıran her iş bunun içinde. */
    suspend fun <T> use(action: suspend (YtDlpRunner) -> T): T = users.withPermit { action(runner) }

    /** Yer beklemez: bütün yerler dolu olsa da iptal hemen işler. */
    suspend fun cancel(id: String) = runner.cancel(id)

    private suspend fun update(): EngineInfo {
        refreshedAt = clock.elapsedMs()
        var taken = 0
        try {
            // Çalışan işler bitene dek bekle, yenisi başlamasın.
            repeat(USERS) {
                users.acquire()
                taken++
            }
            return guarded { runner.update() }.also {
                updatedAt = clock.elapsedMs()
                saveUpdate(clock.wallMs())
            }
        } finally {
            repeat(taken) { users.release() }
        }
    }

    private suspend fun <T> guarded(action: suspend () -> T): T = try {
        action()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        // Kütüphane her türden istisna atabiliyor.
        throw MotorException()
    }

    private companion object {
        /** Üç indirme sürerken çevrimiçi çalma ve arama beklemesin. */
        const val USERS = 6
        const val WEEK_MS = 7L * 24 * 60 * 60 * 1000
        const val REFRESH_MS = 6L * 60 * 60 * 1000
    }
}
