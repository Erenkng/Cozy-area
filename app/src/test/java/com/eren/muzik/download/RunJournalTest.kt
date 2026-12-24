package com.eren.muzik.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class RunJournalTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `rapor olcumleri ve tum gunlukleri icerir`() {
        val csv = File(folder.root, "o.csv").apply { writeText("\uFEFFzaman,islem\r\n") }
        val journal = RunJournal(File(folder.root, "olcum/g.txt"))
        journal.append("bir", listOf("a", "b"))
        journal.append("iki", listOf("c"))
        val report = journal.writeReport(csv, File(folder.root, "r.txt")).readText()
        assertEquals("zaman,islem\r\n\n\n=== bir\na\nb\n\n=== iki\nc\n\n", report)
    }

    @Test
    fun `gunluk sinirsiz buyumez`() {
        val file = File(folder.root, "g.txt")
        val journal = RunJournal(file, maxBytes = 10)
        journal.append("eski", listOf("uzun bir satır"))
        journal.append("yeni", listOf("x"))
        assertFalse("eski" in file.readText())
    }
}
