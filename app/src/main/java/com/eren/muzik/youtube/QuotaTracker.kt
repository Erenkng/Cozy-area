package com.eren.muzik.youtube

import com.eren.muzik.core.Clock
import com.eren.muzik.data.db.YouTubeDao
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/** Günde 100 arama. Gün Kaliforniya saatiyle döner; hatalı istek de sayılır. */
class QuotaTracker(private val dao: YouTubeDao, private val clock: Clock) {
    /** Bugün kalan arama hakkı. Gün dönünce yeniden sorulmalı. */
    fun searchesLeft(): Flow<Int> = dao.observeSearches(today()).map { (DAILY_SEARCHES - (it ?: 0)).coerceAtLeast(0) }

    suspend fun countSearch() = dao.count(today(), searches = 1, units = 0)

    suspend fun countUnits(units: Int) = dao.count(today(), searches = 0, units = units)

    /** YouTube "bitti" dedi: anahtar başka yerde de kullanılmış olabilir, sayacı ona uydur. */
    suspend fun exhausted() = dao.exhaust(today(), DAILY_SEARCHES)

    /** Hakkın yenileneceği an, telefonun saatinde: Türkiye'de kışın 11.00, yazın 10.00. */
    fun resetTime(local: ZoneId = ZoneId.systemDefault()): LocalTime =
        now().toLocalDate().plusDays(1).atStartOfDay(PACIFIC).withZoneSameInstant(local).toLocalTime()

    internal fun today(): String = now().toLocalDate().toString()

    private fun now() = Instant.ofEpochMilli(clock.wallMs()).atZone(PACIFIC)

    companion object {
        const val DAILY_SEARCHES = 100
        private val PACIFIC = ZoneId.of("America/Los_Angeles")
    }
}
