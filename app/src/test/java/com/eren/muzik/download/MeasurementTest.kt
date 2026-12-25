package com.eren.muzik.download

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class MeasurementTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun sample(
        mode: ResolveMode = ResolveMode.FAST,
        resolveMs: Long? = 4_000,
        error: String? = null,
        note: String? = null,
        action: Measurement.Action = Measurement.Action.DOWNLOAD,
        title: String? = "Şarkı, \"canlı\"\nikinci satır",
    ) = Measurement(
        "2026-12-24 12:00:00", action, mode, "wifi", "abcdefghijk", resolveMs, 9_000, "140", 3_400_000, 0, error,
        "2026.12.12", "m4a", "720x720", title, "Kanal", 213_000, null, note,
    )

    @Test
    fun `csv yazilip ayni okunur`() {
        val log = MeasurementLog(File(folder.root, "olcum/olcumler.csv"))
        assertEquals(emptyList<Measurement>(), log.load())
        val rows = listOf(sample(), sample(ResolveMode.COMPAT, null, "HTTP_403", title = null))
        rows.forEach(log::append)
        assertEquals(rows, log.load())
    }

    @Test
    fun `ozet iptali cozmeyi ve eski motoru saymaz`() {
        val rows = listOf(
            sample(resolveMs = 2_000),
            sample(resolveMs = 4_000),
            sample(resolveMs = 9_000),
            sample(resolveMs = 10_000),
            sample(resolveMs = null, error = "HTTP_403"),
            sample(resolveMs = 1, error = Measurement.CANCELLED),
            sample(resolveMs = 1, note = Measurement.NOTE_OLD_ENGINE),
            sample(resolveMs = 1, action = Measurement.Action.RESOLVE),
            sample(ResolveMode.COMPAT, 18_000),
        )
        assertEquals(ModeSummary(4, 5, 6_500), ModeSummary.of(rows, ResolveMode.FAST))
        assertEquals(ModeSummary(1, 1, 18_000), ModeSummary.of(rows, ResolveMode.COMPAT))
        assertEquals(ModeSummary(0, 0, null), ModeSummary.of(emptyList(), ResolveMode.FAST))
    }
}
