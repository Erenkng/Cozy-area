package com.eren.muzik.backup

import com.eren.muzik.net.JsonException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class BackupTest {
    private val backup = Backup(
        5_000,
        listOf(BackupSong("Işık \"1\"", "isik.mp3", "Mavi Kedi", null, 200_000, null, liked = true, plays = 4, lastPlayedAt = 9), BackupSong("Yol", "Yol", null, "Gece", 100_000, "deezer/5", neverPlay = true, edited = true)),
        listOf(BackupList("Sabah", 7, listOf(1, 0), mix = true, choices = listOf(BackupMix(1, 0, "ECHO", 16, 181.25, 12.5), BackupMix(0, 1, "NONE", 0, 0.0, 3.0))), BackupList("Boş", 8, emptyList())),
        listOf(BackupPlay(0, 1_700_000_000_123, 60_000, "completed")),
        listOf(BackupFollow("Mavi Kedi", null, 3)),
        mapOf("swipe_rows" to false, "beat" to 25L, "ad" to "x"),
    )

    @Test
    fun `yazilan yedek aynen okunur`() = assertEquals(backup, Backup.parse(backup.toJson()))

    @Test
    fun `baska dosya yedek sayilmaz, bozuk satir atlanir`() {
        for (bad in listOf("{}", "[1]", "merhaba", """{"app":"muzik","version":99}""")) assertThrows(JsonException::class.java) { Backup.parse(bad) }
        val read = Backup.parse("""{"app":"muzik","version":1,"songs":[{"t":"A"}],"lists":[{"name":"L","songs":[0,7,"x"]},{}],"plays":[[0,1,2,"completed"],[9,1,2,"completed"],[0,1,2,"bilinmeyen"],3]}""")
        assertEquals(listOf(0), read.lists.single().songs)
        assertEquals(1, read.plays.size)
        // Eski yedekte mix yoktur; bozuk geçiş atlanır.
        assertEquals(false, read.lists.single().mix)
        val mixed = Backup.parse("""{"app":"muzik","version":1,"songs":[{"t":"A"},{"t":"B"}],"lists":[{"name":"L","songs":[0,1],"mix":true,"mixes":[[0,1,"FADE",8,1.5,2],[0,9,"FADE",8,1,2],[0,1,"FADE"],"x"]}]}""")
        assertEquals(listOf(BackupMix(0, 1, "FADE", 8, 1.5, 2.0)), mixed.lists.single().choices)
    }

    @Test
    fun `sarki once anahtar sonra ad ve sureyle bulunur`() {
        val matcher = BackupMatcher(
            listOf(
                HaveSong(1, "Başka", "x", null, 5, "abc"), HaveSong(2, "ISIK", "ISIK", "mavi kedi", 201_000, null), HaveSong(3, "Işık", "Işık", "Biri", 200_000, null),
                HaveSong(4, "01 kayit", "01 kayit", null, 90_000, null), HaveSong(5, "Yol", "Yol", "A", 100_000, null),
            ),
        )
        fun find(title: String, artist: String?, ms: Long, key: String? = null, raw: String = title, edited: Boolean = false) = matcher.find(BackupSong(title, raw, artist, null, ms, key, edited = edited))
        assertEquals(1L, find("Hiç", "Yok", 1, key = "abc"))
        assertEquals(2L, find("Işık", "Mavi Kedi", 200_000))
        assertEquals(4L, find("Güzel Ad", "Bilinen", 90_500, raw = "01 kayit", edited = true))
        // Aynı adlı başka sanatçının şarkısı ya da başka uzunluktaki kayıt o değildir.
        assertNull(find("Yol", "B", 100_000))
        assertNull(find("Yol", "A", 160_000))
    }
}
