package com.eren.muzik.download

import com.eren.muzik.core.Clock
import com.eren.muzik.data.DownloadJob
import com.eren.muzik.data.DownloadQuality
import com.eren.muzik.data.DownloadStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.nio.file.Files

private const val BLOCKED = "ERROR: unable to download video data: HTTP Error 403: Forbidden"

@OptIn(ExperimentalCoroutinesApi::class)
class DownloadEngineTest {
    private val cache: File = Files.createTempDirectory("indirme").toFile()
    private fun dir(id: String) = File(cache, "dl/$id")

    @After
    fun clean() {
        cache.deleteRecursively()
    }

    private class Row(val job: DownloadJob, var state: String = "QUEUED", var error: String? = null, var retryAt: Long = 0, var attempt: Int = 0)

    private inner class Store(private val clock: Clock, vararg ids: String) : DownloadStore {
        val rows = ids.map { Row(DownloadJob(it, it.drop(2), "https://$it", "Ad $it", "Kanal", 0)) }.toMutableList()
        fun row(id: String) = rows.first { it.job.id == id }
        fun states() = rows.map { it.state }
        override suspend fun recover() = rows.filter { it.state == "ACTIVE" }.forEach { it.state = "QUEUED" }
        override suspend fun next() = rows.firstOrNull { it.state in setOf("QUEUED", "NETWORK", "RETRY") }?.let { it.job.copy(attempt = it.attempt) }
        override suspend fun waitUntil() = rows.filter { it.state == "RETRY" && it.retryAt > clock.wallMs() }.maxOfOrNull { it.retryAt }
        override suspend fun unfinishedIds() = rows.filter { it.state != "DONE" && it.state != "FAILED" }.map { it.job.id }.toSet()
        override suspend fun started(id: String, mode: String) { row(id).state = "ACTIVE" }
        override suspend fun requeue(id: String) { row(id).state = "QUEUED" }
        override suspend fun waitNetwork(id: String, error: String) = row(id).run { state = "NETWORK"; this.error = error; attempt++; Unit }
        override suspend fun waitRetry(id: String, error: String, until: Long) = row(id).run { state = "RETRY"; this.error = error; retryAt = until }
        override suspend fun fail(id: String, error: String, log: String) = row(id).run { state = "FAILED"; this.error = error }
        override suspend fun done(id: String, songId: Long) { rows.find { it.job.id == id }?.state = "DONE" }
        override suspend fun remove(id: String) { rows.removeAll { it.job.id == id } }
    }

    /** Her çalıştırma [script]'ten sıradaki davranışı alır; bitince hep başarılıdır. */
    private inner class Runner : YtDlpRunner {
        val script = ArrayDeque<suspend (id: String, onLine: (String) -> Unit) -> RunResult>()
        val modes = mutableListOf<String>()
        val targets = mutableListOf<String>()
        var updates = 0
        var updateFails = false
        val cancelled = mutableMapOf<String, CompletableDeferred<Unit>>()
        override suspend fun init() = EngineInfo("1", "3", "1", everUpdated = true)
        override suspend fun update(): EngineInfo {
            updates++
            if (updateFails) throw IOException()
            return init()
        }
        override suspend fun run(args: List<String>, id: String, onLine: (String) -> Unit): RunResult {
            modes += if (args.any { "visionos" in it }) "hizli" else "uyumlu"
            targets += args.last()
            val stop = CompletableDeferred<Unit>()
            cancelled[id] = stop
            return (script.removeFirstOrNull() ?: ::succeed)(id, onLine)
        }
        override suspend fun cancel(id: String) { cancelled[id]?.complete(Unit) }
        override suspend fun liveProcesses() = emptyList<String>()

        suspend fun succeed(id: String, onLine: (String) -> Unit): RunResult {
            onLine("[info] ${id.drop(2)}: Downloading 1 format(s): 140")
            onLine("DL|50|100|3")
            val file = File(dir(id).apply { mkdirs() }, "${id.drop(2)}.m4a").apply { writeText("ses") }
            File(dir(id), "x.info.json").writeText("""{"title":"Sanatçı - Şarkı","duration":10}""")
            onLine("PP|x|EmbedThumbnail|started")
            onLine("FILE|${file.path}")
            return RunResult(0, false)
        }

        fun fail(line: String): suspend (String, (String) -> Unit) -> RunResult = { id, onLine ->
            File(dir(id).apply { mkdirs() }, "yarim.m4a.part").writeText("yarım")
            onLine(line)
            RunResult(1, false)
        }

        /** Öldürülene dek hiçbir şey söylemez. */
        fun hang(first: String? = null): suspend (String, (String) -> Unit) -> RunResult = { id, onLine ->
            File(dir(id).apply { mkdirs() }, "yarim.m4a.part").writeText("yarım")
            first?.let(onLine)
            cancelled.getValue(id).await()
            RunResult(137, true)
        }
    }

    private inner class Setup(scope: TestScope, vararg ids: String, lanes: Int = 1) {
        var slowed = false
        val clock = object : Clock {
            override fun elapsedMs() = scope.currentTime
            override fun wallMs() = 1_000_000_000L + scope.currentTime
        }
        val store = Store(clock, *ids)
        val runner = Runner()
        val imported = mutableListOf<VideoInfo>()
        var importError: DownloadError? = null
        var paused = false
        var quality = DownloadQuality.COMPATIBLE
        var archive: LosslessFile? = null
        var archiveBroken = false
        var own: SourceSong? = null
        var free: (() -> SourceSong)? = null
        var elsewhere: SourceSong? = null
        val files = mutableListOf<String>()
        val located = mutableMapOf<String, String>()
        var fast = 0 to null as String?
        val engine = DownloadEngine(
            store, Motor(runner, clock, { clock.wallMs() }, {}),
            object : SongImporter {
                override suspend fun import(job: DownloadJob, audio: File, info: VideoInfo, cover: File?): Long {
                    importError?.let { throw ImportException(it) }
                    imported += info
                    files += audio.name
                    return 7
                }
            },
            FastModeMemory(clock, { fast }, { failures, day -> fast = failures to day }),
            clock, cache, { quality }, { paused }, { key -> located[key] ?: throw LocateException(DownloadError.ESLESMEDI) },
            object : PaceMemory {
                override suspend fun careful() = slowed
                override suspend fun slowDown() { slowed = true }
            },
            object : LosslessSource {
                override suspend fun find(wanted: LosslessWanted) = archive
                override suspend fun fetch(file: LosslessFile, to: File, onProgress: (Float) -> Unit) {
                    onProgress(0.5f)
                    if (archiveBroken) throw java.io.IOException("koptu")
                    to.writeBytes(ByteArray(file.size.toInt()))
                }
            },
            { own },
            { LosslessWanted("Şarkı", "Sanatçı", null, 200_000) },
            { free?.invoke() }, { elsewhere },
            lanes, { 5_000 },
        )
        fun leftovers() = File(cache, "dl").listFiles().orEmpty().map { it.name }
    }

    @Test
    fun `kuyruk sirayla iner, arada bekler, gecici dosya kalmaz`() = runTest {
        val s = Setup(this, "d-a", "d-b")
        assertEquals(DrainResult.Idle, s.engine.drain())
        assertEquals(listOf("DONE", "DONE"), s.store.states())
        assertEquals("Şarkı" to "Sanatçı", s.imported[0].title to s.imported[0].artist)
        assertEquals(5_000L, currentTime)
        assertTrue(s.leftovers().isEmpty())
        assertTrue(s.engine.active.value.isEmpty())
    }

    @Test
    fun `kayipsiz varsa o iner, yoksa ya da koparsa youtube`() = runTest {
        suspend fun files(quality: DownloadQuality, archive: LosslessFile?, broken: Boolean = false): Pair<String, Int> {
            val s = Setup(this, "d-a")
            s.quality = quality
            s.archive = archive
            s.archiveBroken = broken
            s.engine.drain()
            assertEquals("DONE", s.store.row("d-a").state)
            assertTrue(s.leftovers().isEmpty())
            return s.files.single().substringAfterLast('.') to s.runner.modes.size
        }
        val flac = LosslessFile("https://x/a.flac", 10, "")
        assertEquals("flac" to 0, files(DownloadQuality.LOSSLESS, flac))
        val plain = files(DownloadQuality.LOSSLESS, null)
        assertEquals(1, plain.second)
        assertEquals(plain, files(DownloadQuality.LOSSLESS, flac, broken = true))
        assertEquals("ayar kapalıyken arşive bakılmaz", 1, files(DownloadQuality.HIGH, flac).second)
    }

    @Test
    fun `kendi kaynaginda varsa her kalitede once oradan iner`() = runTest {
        val s = Setup(this, "d-a", "d-b")
        s.archive = LosslessFile("https://x/a.flac", 10, "")
        s.own = SourceSong("mp3", 3) { to, _ -> to.writeBytes(ByteArray(3)) }
        s.engine.drain()
        assertEquals(listOf("kaynak.mp3", "kaynak.mp3"), s.files)
        assertTrue(s.runner.modes.isEmpty())
    }

    @Test
    fun `ucretsiz muzik servisten iner, izin yoksa durur, youtube'a sorulmaz`() = runTest {
        val s = Setup(this, "d-audius/a")
        s.free = { SourceSong("mp3", 0) { to, _ -> to.writeBytes(ByteArray(3)) } }
        s.engine.drain()
        assertEquals("DONE", s.store.row("d-audius/a").state)
        val closed = Setup(this, "d-jamendo/1")
        closed.engine.drain()
        assertEquals("FAILED", closed.store.row("d-jamendo/1").state)
        val away = Setup(this, "d-audius/b")
        away.free = { throw IOException("kopuk") }
        assertTrue(away.engine.drain() is DrainResult.Again)
        assertTrue((s.runner.modes + closed.runner.modes + away.runner.modes).isEmpty())
    }

    @Test
    fun `youtube vermeyince oteki servisten iner`() = runTest {
        val s = Setup(this, "d-a")
        s.elsewhere = SourceSong("mp3", 0) { to, _ -> to.writeBytes(ByteArray(3)) }
        repeat(4) { s.runner.script += s.runner.fail(BLOCKED) }
        s.engine.drain()
        assertEquals("DONE", s.store.row("d-a").state)
        assertEquals(listOf("kaynak.mp3"), s.files)
        assertTrue("önce YouTube denenir", s.runner.modes.isNotEmpty())
    }

    @Test
    fun `hizli bozulunca uyumlu, o da olmazsa guncelleyip yeniden`() = runTest {
        val s = Setup(this, "d-a")
        s.runner.script += listOf(s.runner.fail(BLOCKED), s.runner.fail(BLOCKED))
        s.engine.drain()
        assertEquals(listOf("hizli", "uyumlu", "hizli"), s.runner.modes)
        assertEquals(1, s.runner.updates)
        assertEquals("DONE", s.store.row("d-a").state)
    }

    @Test
    fun `hicbiri olmazsa neden yazilir ve sonrakine gecilir`() = runTest {
        val s = Setup(this, "d-a", "d-b")
        s.runner.updateFails = true
        s.runner.script += listOf(s.runner.fail(BLOCKED), s.runner.fail(BLOCKED))
        s.engine.drain()
        assertEquals(listOf("FAILED", "DONE"), s.store.states())
        assertEquals("HTTP_403", s.store.row("d-a").error)
        assertTrue(s.leftovers().isEmpty())
    }

    @Test
    fun `yalniz video varsa inmez`() = runTest {
        val s = Setup(this, "d-a")
        s.runner.updateFails = true
        repeat(2) { s.runner.script += s.runner.fail("ERROR: [youtube] a: Requested format is not available") }
        s.engine.drain()
        assertEquals("FORMAT_YOK", s.store.row("d-a").error)
        assertTrue(s.imported.isEmpty())
    }

    @Test
    fun `cozum uzarsa zaman asimiyla uyumluya gecer`() = runTest {
        val s = Setup(this, "d-a")
        s.runner.script += s.runner.hang()
        s.engine.drain()
        assertEquals(listOf("hizli", "uyumlu"), s.runner.modes)
        assertTrue(currentTime in 25_000..30_000)
    }

    @Test
    fun `ag kesilince inen kisim durur ve bekleme uzar`() = runTest {
        val s = Setup(this, "d-a", "d-b")
        val noNetwork = "ERROR: unable to download video data: Failed to resolve 'x'"
        s.runner.script += listOf(s.runner.fail(noNetwork), s.runner.fail(noNetwork))
        assertEquals(DrainResult.Again(30_000), s.engine.drain())
        assertEquals("NETWORK", s.store.row("d-a").state)
        assertTrue(File(dir("d-a"), "yarim.m4a.part").exists())
        assertEquals(DrainResult.Again(60_000), s.engine.drain())
        s.engine.drain()
        assertEquals(listOf("DONE", "DONE"), s.store.states())
    }

    @Test
    fun `indirme donarsa ag sorunu sayilir`() = runTest {
        val s = Setup(this, "d-a")
        s.runner.script += s.runner.hang("DL|10|100|3")
        assertEquals(DrainResult.Again(30_000), s.engine.drain())
        assertEquals("AG_YOK", s.store.row("d-a").error)
    }

    @Test
    fun `hiz siniri butun kuyrugu bir saat bekletir`() = runTest {
        val s = Setup(this, "d-a", "d-b")
        s.runner.script += s.runner.fail("ERROR: Video unavailable. The current session has been rate-limited by YouTube for up to an hour.")
        assertEquals(DrainResult.Again(3_600_000), s.engine.drain())
        assertEquals(DrainResult.Again(3_600_000), s.engine.drain())
        assertEquals(1, s.runner.modes.size)
        testScheduler.advanceTimeBy(3_600_001)
        s.engine.drain()
        assertEquals(listOf("DONE", "DONE"), s.store.states())
    }

    @Test
    fun `inerken iptal sureci oldurur, satiri ve dosyayi siler, kuyruk surer`() = runTest {
        val s = Setup(this, "d-a", "d-b")
        s.runner.script += s.runner.hang("DL|10|100|3")
        val work = launch { s.engine.drain() }
        testScheduler.advanceTimeBy(2_000)
        assertEquals(DownloadStep.DOWNLOADING, s.engine.active.value.single().step)
        s.engine.cancel("d-a")
        work.join()
        assertEquals(listOf("d-b" to "DONE"), s.store.rows.map { it.job.id to it.state })
        assertFalse(dir("d-a").exists())
    }

    @Test
    fun `sistem durdurursa satir sirasina doner, inen kisim kalir`() = runTest {
        val s = Setup(this, "d-a")
        s.runner.script += s.runner.hang("DL|10|100|3")
        val work = launch { s.engine.drain() }
        testScheduler.advanceTimeBy(2_000)
        work.cancel()
        work.join()
        assertEquals("QUEUED", s.store.row("d-a").state)
        assertTrue(File(dir("d-a"), "yarim.m4a.part").exists())
        s.engine.drain()
        assertEquals("DONE", s.store.row("d-a").state)
    }

    @Test
    fun `uygulama oldurulduyse yarim is surer, sahipsiz klasor silinir, deneme ekranininki kalir`() = runTest {
        val s = Setup(this, "d-a")
        s.store.row("d-a").state = "ACTIVE"
        dir("d-eski").mkdirs()
        dir("d1234").mkdirs()
        s.engine.drain()
        assertEquals("DONE", s.store.row("d-a").state)
        assertEquals(listOf("d1234"), s.leftovers())
    }

    @Test
    fun `yer kalmayinca durur, sonraki denenmez, yarim dosya silinir`() = runTest {
        val s = Setup(this, "d-a", "d-b")
        s.importError = DownloadError.YER_YOK
        assertEquals(DrainResult.Idle, s.engine.drain())
        assertEquals(listOf("FAILED", "QUEUED"), s.store.states())
        assertTrue(s.leftovers().isEmpty())
    }

    @Test
    fun `kapak adimi bozulsa da ses alinir`() = runTest {
        val s = Setup(this, "d-a")
        s.runner.script += { id, onLine ->
            s.runner.succeed(id) { if (!it.startsWith("FILE|")) onLine(it) }
            onLine("ERROR: Postprocessing: Conversion failed!")
            RunResult(1, false)
        }
        s.engine.drain()
        assertEquals("DONE", s.store.row("d-a").state)
    }

    @Test
    fun `katalog sarkisinin once videosu bulunur, bulunamazsa sonrakine gecilir`() = runTest {
        val s = Setup(this, "d-a", "d-b")
        s.store.rows.replaceAll { Row(it.job.copy(videoId = "deezer/${it.job.id}", url = "")) }
        s.located["deezer/d-b"] = "VIDEO_B"
        s.engine.drain()
        assertEquals("ESLESMEDI", s.store.row("d-a").error)
        assertEquals("DONE", s.store.row("d-b").state)
        assertEquals(listOf("https://www.youtube.com/watch?v=VIDEO_B"), s.runner.targets)
    }

    @Test
    fun `duraklatilmissa baslamaz`() = runTest {
        val s = Setup(this, "d-a")
        s.paused = true
        s.engine.drain()
        assertTrue(s.runner.modes.isEmpty())
    }

    @Test
    fun `uc sarki birlikte iner, dorduncu yer acilinca baslar, iptal yalniz birini durdurur`() = runTest {
        val s = Setup(this, "d-a", "d-b", "d-c", "d-d", lanes = 3)
        repeat(3) { s.runner.script += s.runner.hang("DL|10|100|3") }
        val work = launch { s.engine.drain() }
        testScheduler.advanceTimeBy(12_000)
        assertEquals(listOf("d-a", "d-b", "d-c"), s.engine.active.value.map { it.id })
        assertEquals(listOf("ACTIVE", "ACTIVE", "ACTIVE", "QUEUED"), s.store.states())
        s.engine.cancel("d-b")
        testScheduler.advanceTimeBy(1)
        assertEquals(listOf("ACTIVE", "ACTIVE"), listOf("d-a", "d-c").map { s.store.row(it).state })
        s.engine.cancel("d-a")
        s.engine.cancel("d-c")
        work.join()
        assertEquals(listOf("d-d" to "DONE"), s.store.rows.map { it.job.id to it.state })
        assertTrue(s.leftovers().isEmpty())
    }

    @Test
    fun `uc seritte de herkes bir kez iner, inerken eklenen de`() = runTest {
        val s = Setup(this, *Array(9) { "d-$it" }, lanes = 3)
        val work = launch { s.engine.drain() }
        testScheduler.advanceTimeBy(6_000)
        s.store.rows += Row(DownloadJob("d-yeni", "yeni", "https://yeni", "Yeni", null, 0))
        work.join()
        assertEquals(List(10) { "DONE" }, s.store.states())
        assertEquals(10, s.runner.targets.distinct().size)
        assertEquals(10, s.runner.targets.size)
    }

    @Test
    fun `sinir gelince sonraki gun boyunca tek tek iner`() = runTest {
        val s = Setup(this, "d-a", "d-b", lanes = 3)
        s.runner.script += s.runner.fail("ERROR: The current session has been rate-limited by YouTube for up to an hour.")
        s.engine.drain()
        assertTrue(s.slowed)
        testScheduler.advanceTimeBy(3_600_001)
        s.runner.script += List(2) { s.runner.hang("DL|10|100|3") }
        val work = launch { s.engine.drain() }
        testScheduler.advanceTimeBy(20_000)
        assertEquals(1, s.engine.active.value.size)
        work.cancel()
    }

    @Test
    fun `hizli mod bes kez bozulursa o gun uyumluyla baslanir`() = runTest {
        val s = Setup(this, "d-a", "d-b", "d-c", "d-d", "d-e", "d-f")
        // Hızlı hep bozuk, Uyumlu hep çalışıyor.
        repeat(5) { s.runner.script += listOf(s.runner.fail(BLOCKED), s.runner::succeed) }
        s.engine.drain()
        assertEquals(List(5) { listOf("hizli", "uyumlu") }.flatten() + "uyumlu", s.runner.modes)
    }
}
