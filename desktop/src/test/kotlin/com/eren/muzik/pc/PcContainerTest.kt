package com.eren.muzik.pc

import com.eren.muzik.data.CollectionType
import com.eren.muzik.mix.MixMode
import com.eren.muzik.pc.audio.SoundOut
import com.eren.muzik.pc.audio.Tools
import com.eren.muzik.player.PlayContext
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.File
import java.util.concurrent.Executors
import javax.imageio.ImageIO
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Bütün parçalar bir arada: gerçek dosyalar, gerçek veritabanı, gerçek ffmpeg; yalnız hoparlör yerine sayaç var. */
class PcContainerTest {
    @get:Rule val folder = TemporaryFolder()

    /** Gerçek zamandan 40 kat hızlı akan hoparlör. */
    private class FastOut : SoundOut {
        private var frames = 0L
        var total = 0L
        override fun open() = true
        override fun write(sound: FloatArray, frames: Int): Int {
            this.frames += frames
            total += frames
            if (total % (480L * 40) == 0L) Thread.sleep(10)
            return frames
        }
        override val heard get() = frames
        override fun pause() = Unit
        override fun resume() = Unit
        override fun flush() { frames = 0 }
        override fun close() = Unit
    }

    private val ui = Executors.newSingleThreadExecutor()
    private val out = FastOut()
    private lateinit var app: PcContainer
    private lateinit var music: File

    private fun song(name: String, title: String, artist: String, hz: Int, seconds: Int = 34) {
        val code = ProcessBuilder(
            "ffmpeg", "-v", "error", "-y", "-f", "lavfi", "-i", "sine=f=$hz:d=$seconds,tremolo=f=2:d=0.9", "-i", File(folder.root, "kapak.png").path, "-map", "0:a", "-map", "1:v", "-c:v", "mjpeg", "-disposition:v", "attached_pic",
            "-metadata", "title=$title", "-metadata", "artist=$artist", "-metadata", "album=Raylar", "-metadata", "track=3/9", "-metadata", "date=2024", File(music, name).path,
        ).inheritIO().start().waitFor()
        assertEquals(0, code)
    }

    @Before fun build() = runBlocking {
        music = folder.newFolder("Müzik")
        val image = BufferedImage(600, 600, BufferedImage.TYPE_INT_RGB).apply { createGraphics().apply { color = Color(0xF2, 0x65, 0x3C); fillRect(0, 0, 600, 600); dispose() } }
        ImageIO.write(image, "png", File(folder.root, "kapak.png"))
        song("1.mp3", "Gece Treni", "Mavi Kedi", 220)
        song("2.mp3", "Yağmurdan Sonra", "Kum Saati", 330)
        song("3.flac", "Ses", "Mavi Kedi", 440, seconds = 5)
        app = PcContainer(folder.newFolder("veri"), Tools(null), ui.asCoroutineDispatcher(), out)
        app.pc.setFolders(listOf(music))
        app.settings.setMixMode(MixMode.OFF)
        app.settings.setCompleteTags(false)
        app.settings.setFindLyrics(false)
        app.rescan().join()
    }

    @After fun close() = runBlocking { app.close(); ui.shutdown(); Unit }

    private suspend fun until(done: suspend () -> Boolean) = withTimeout(25_000) { while (!done()) delay(20) }

    @Test fun `klasor taranir ve kisa ses kitapliga girmez`() = runBlocking {
        val songs = app.library.songs("").first().sortedBy { it.title }
        assertEquals(listOf("Gece Treni", "Yağmurdan Sonra"), songs.map { it.title })
        assertEquals("Raylar", songs[0].album)
        assertNotNull(songs[0].coverKey)
        assertTrue(app.coverStore.large(songs[0].coverKey!!).isFile)
        // Turuncu kapak: kırmızısı en yüksek.
        assertTrue((songs[0].coverColor!! shr 16 and 0xFF) > 200)
        // Değişmeyen klasör yeniden taranınca hiçbir şey değişmez; silinen dosya "eksik" olur, satırı kalır.
        app.rescan().join()
        assertEquals(songs, app.library.songs("").first().sortedBy { it.title })
        File(music, "1.mp3").delete()
        app.rescan().join()
        assertTrue(app.library.songs("").first().single { it.title == "Gece Treni" }.missing)
    }

    @Test fun `calar sirayla gecer dinleme gecmisine yazar ve kaldigi yeri hatirlar`() = runBlocking {
        val ids = app.library.songs("").first().sortedBy { it.title }.map { it.id }
        app.player.play(ids, ids[0], PlayContext("all"))
        until { app.player.state.value.currentIndex == 1 && app.player.playing.value }
        until { !app.player.playing.value }
        // Liste bitince başa döner ve bekler.
        until { app.player.state.value.currentIndex == 0 }
        until { app.backup.make().plays.size == 2 }
        assertTrue(app.backup.make().plays.all { it.reason == "completed" })
        app.player.seekTo(12_000)
        until { app.player.positionMs == 12_000L }
        until { app.queueRepo.load()?.positionMs == 12_000L }
    }

    @Test fun `iki sarki birbirine karisir`() = runBlocking {
        app.settings.setMixMode(MixMode.ALWAYS)
        val ids = app.library.songs("").first().sortedBy { it.title }.map { it.id }
        app.soundScan.measure(ids)
        val shapes = app.songDao.shapes(ids).first()
        assertEquals(2, shapes.size)
        app.player.play(ids, ids[0], PlayContext("dj"))
        until { app.player.playing.value }
        until { app.player.state.value.currentIndex == 1 }
        println("karışım: " + app.player.engine.mixing.value)
    }

    @Test fun `liste ve begeni`() = runBlocking {
        val ids = app.library.songs("").first().map { it.id }
        app.library.toggleLiked(ids[0])
        val list = app.collections.create("Yol")
        app.collections.add(list, ids)
        assertEquals(1, app.collections.songs(CollectionType.LIKED, "").first().size)
        assertEquals(2, app.collections.songs(CollectionType.PLAYLIST, "$list").first().size)
        val backup = app.backup.make()
        assertEquals(1, backup.lists.size)
    }
}
