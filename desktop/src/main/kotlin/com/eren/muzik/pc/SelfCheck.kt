package com.eren.muzik.pc

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import com.eren.muzik.pc.audio.Tools
import com.eren.muzik.pc.ui.PcApp
import com.eren.muzik.pc.ui.Place
import com.eren.muzik.pc.ui.Shell
import com.eren.muzik.player.PlayContext
import java.io.File
import javax.swing.SwingUtilities
import kotlin.system.exitProcess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat

/**
 * Kurulu uygulamanın kendini denemesi: `Muzik --kontrol klasör`. Paketteki araçlar gerçekten çalışıyor mu, şarkı
 * çözülüyor mu, kasa açılıyor mu, ekran çiziliyor mu? İnternete çıkmaz, kullanıcının verisine dokunmaz; sonucu
 * klasördeki sonuc.txt'ye yazar. Kurulum dosyası yayınlanmadan önce bununla denenir (.github/workflows/pc.yml).
 */
internal object SelfCheck {
    fun run(dir: File, toolsDir: File?) {
        val report = StringBuilder()
        var bad = false
        fun step(name: String, action: () -> Any?) {
            val start = System.nanoTime()
            val line = try {
                "geçti  $name: ${action()}"
            } catch (e: Throwable) {
                bad = true
                "KALDI  $name: $e"
            }
            report.appendLine("$line (${(System.nanoTime() - start) / 1_000_000} ms)")
            // Takılırsa nerede takıldığı görülsün diye her adımda yazılır.
            File(dir, "sonuc.txt").writeText(report.toString())
            println(line)
        }
        val tools = Tools(toolsDir)
        val music = File(dir, "müzik ğüşiöç").apply { mkdirs() }
        val song = File(music, "Deneme Şarkısı.mp3")
        fun shell(vararg command: String): String = ProcessBuilder(*command).redirectErrorStream(true).start().let { process ->
            process.outputStream.close()
            process.inputStream.bufferedReader().readText().trim().also { check(process.waitFor() == 0) { it.takeLast(300) } }
        }
        step("araçlar pakette") { listOf(tools.ffmpeg, tools.ffprobe, tools.python, tools.quickJs).onEach { check(File(it).isFile) { "$it yok" } }.size }
        step("ffmpeg") { shell(tools.ffmpeg, "-v", "error", "-y", "-f", "lavfi", "-i", "sine=440:duration=75", "-metadata", "title=Deneme Şarkısı", "-metadata", "artist=İpek Ağı", song.path); song.length() }
        step("çözme") { tools.decode(song, 48_000, 48_000).use { it.readAllBytes().size }.also { check(it > 300_000) { it } } }
        step("quickjs") { shell(tools.quickJs, "-e", "console.log(6*7)").also { check(it == "42") { it } } }
        step("yt-dlp") { shell(tools.python, "-X", "utf8", tools.ytDlp!!.path, "--version") }
        lateinit var app: PcContainer
        step("kitaplık") {
            app = PcContainer(File(dir, "veri"), tools, Dispatchers.Main, finderPort = 0)
            runBlocking {
                app.pc.setFolders(listOf(music))
                app.settings.setCompleteTags(false)
                app.settings.setFindLyrics(false)
                app.rescan().join()
                app.library.songs("").first().single().let { "${it.title}, ${it.artist}" }.also { check(it == "Deneme Şarkısı, İpek Ağı") { it } }
            }
        }
        step("motor") { runBlocking { app.runner.init().ytDlp ?: error("sürüm yok") } }
        step("kasa") {
            runBlocking {
                app.deepLKeys.save("gizli-anahtar-123")
                val kept = PcSecrets(File(dir, "veri"), "deepl").get()
                app.deepLKeys.delete()
                check(kept == "gizli-anahtar-123")
                check(File(dir, "veri").walk().filter { it.isFile }.none { "gizli-anahtar" in it.readText(Charsets.ISO_8859_1) })
            }
            "saklandı ve silindi"
        }
        step("Türkçe ses") { runBlocking { app.speaker.ready() } }
        step("çalma") {
            val id = runBlocking { app.library.songs("").first().single().id }
            SwingUtilities.invokeAndWait { app.player.play(listOf(id), id, PlayContext("songs")) }
            val end = System.nanoTime() + 6_000_000_000
            while (app.player.positionMs < 500 && System.nanoTime() < end) Thread.sleep(50)
            // Ses kartı olmayan makinede (deneme sunucusu) saat yürümeyebilir.
            "${app.player.positionMs} ms"
        }
        listOf(Place.Columns, Place.Home, Place.Settings).forEach { place ->
            step("ekran $place") {
                var bytes = ByteArray(0)
                SwingUtilities.invokeAndWait {
                    val shell = Shell(app).apply { open(place) }
                    val scene = ImageComposeScene(1320, 840, Density(1f)) { PcApp(shell) }
                    repeat(6) { scene.render(it * 200_000_000L) }
                    bytes = scene.render(2_000_000_000L).encodeToData(EncodedImageFormat.PNG)!!.bytes
                    scene.close()
                }
                File(dir, "ekran-${place.toString().substringAfterLast('.').lowercase()}.png").writeBytes(bytes)
                bytes.size.also { check(it > 20_000) { it } }
            }
        }
        exitProcess(if (bad) 1 else 0)
    }
}
