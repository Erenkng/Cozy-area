package com.eren.muzik.download

import com.eren.muzik.core.Clock
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.ZoneId

/** Hızlı mod arka arkaya beş kez olmazsa o gün Uyumlu ile başlanır; ertesi gün yeniden Hızlı denenir. */
class FastModeMemory(
    private val clock: Clock,
    private val read: suspend () -> Pair<Int, String?>,
    private val write: suspend (failures: Int, compatDay: String?) -> Unit,
) : ModeMemory {
    /** Aynı anda biten iki iş sayacı ezmesin. */
    private val counting = Mutex()

    override suspend fun startMode(): ResolveMode = if (read().second == today()) ResolveMode.COMPAT else ResolveMode.FAST

    override suspend fun record(mode: ResolveMode, success: Boolean) = counting.withLock {
        if (mode != ResolveMode.FAST) return@withLock
        val (failures, day) = read()
        if (success) {
            if (failures > 0 || day != null) write(0, null)
        } else if (failures + 1 >= LIMIT) {
            write(0, today())
        } else {
            write(failures + 1, day)
        }
    }

    private fun today() = Instant.ofEpochMilli(clock.wallMs()).atZone(ZoneId.systemDefault()).toLocalDate().toString()

    private companion object {
        const val LIMIT = 5
    }
}
