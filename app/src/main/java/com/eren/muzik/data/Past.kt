package com.eren.muzik.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Geçmişin bir günü; [plays] en yenisi başta. */
data class PastDay(val date: LocalDate, val plays: List<PlayRow>)

/**
 * Dinlemeler günlere bölünür, en yeni gün başta. [rows] en yeniden eskiye gelir. Üst üste çalınan aynı şarkı bir kez yazılır:
 * tek şarkı tekrarı geçmişi doldurmasın.
 */
fun pastDays(rows: List<PlayRow>, zone: ZoneId = ZoneId.systemDefault()): List<PastDay> =
    rows.filterIndexed { i, row -> rows.getOrNull(i - 1)?.songId != row.songId }
        // Ekrandaki satırın kimliği bu ikisi; birleştirilen yedekte aynı kayıt iki kez olabilir.
        .distinctBy { it.startedAt to it.songId }
        .groupBy { Instant.ofEpochMilli(it.startedAt).atZone(zone).toLocalDate() }
        .map { (date, plays) -> PastDay(date, plays) }
