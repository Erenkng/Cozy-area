package com.eren.muzik.download

import java.io.File

/** Her denemenin tam çıktısı. Ekrandaki günlük sonraki denemede silinir; bu dosya kalır. */
class RunJournal(private val file: File, private val maxBytes: Long = 1_000_000) {
    fun append(header: String, lines: List<String>) {
        file.parentFile?.mkdirs()
        if (file.length() > maxBytes) file.delete()
        file.appendText(lines.joinToString("\n", prefix = "=== $header\n", postfix = "\n\n"))
    }

    /** Ölçüm tablosu ve günlükler tek metin dosyasında; hata ayıklamak için paylaşılır. */
    fun writeReport(csv: File, report: File): File {
        report.writeText(listOf(csv, file).filter { it.exists() }.joinToString("\n\n") { it.readText().removePrefix("\uFEFF") })
        return report
    }
}
