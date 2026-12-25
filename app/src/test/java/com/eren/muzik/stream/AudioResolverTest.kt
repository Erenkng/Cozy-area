package com.eren.muzik.stream

import com.eren.muzik.core.Clock
import com.eren.muzik.data.OnlineQuality
import com.eren.muzik.download.EngineInfo
import com.eren.muzik.download.Motor
import com.eren.muzik.download.RunResult
import com.eren.muzik.download.YtDlpRunner
import com.eren.muzik.player.OnlineAudioException
import com.eren.muzik.player.ProblemKind
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException

private const val NOW = 1_800_000_000_000L

class AudioResolverTest {
    private val clock = object : Clock {
        var now = NOW
        override fun elapsedMs() = now
        override fun wallMs() = now
    }
    private val runner = object : YtDlpRunner {
        var updatedBefore = true
        var updateFails = false
        var updates = 0

        /** Her çalıştırmanın çıktısı; "hizli" ya da "uyumlu" olarak kaydedilir. */
        val answers = ArrayDeque<String>()
        val modes = mutableListOf<String>()
        override suspend fun init() = EngineInfo("1", "3", "1", updatedBefore)
        override suspend fun update(): EngineInfo {
            updates++
            if (updateFails) throw IOException("yok")
            return init()
        }
        override suspend fun run(args: List<String>, id: String, onLine: (String) -> Unit): RunResult {
            modes += if (args.any { it.contains("visionos") }) "hizli" else "uyumlu"
            onLine(answers.removeFirst())
            return RunResult(0, false)
        }
        override suspend fun cancel(id: String) = Unit
        override suspend fun liveProcesses() = emptyList<String>()
    }
    private val resolver = AudioResolver(Motor(runner, clock, { clock.now }, {}), clock, File("/tmp"))

    private fun found(name: String) =
        """ADRES|{"url": "https://ses/$name?expire=${NOW / 1000 + 21600}&x=1", "format_id": "140", "http_headers": {"User-Agent": "UA", "Accept": "*/*"}}"""

    private fun resolve(rejected: AudioAddress? = null) = runBlocking { resolver.resolve("video", OnlineQuality.HIGH, rejected) }
    private fun problem() = assertThrows(OnlineAudioException::class.java) { resolve() }.kind

    @Test
    fun `adres okunur ve suresi dolana dek yeniden sorulmaz`() {
        runner.answers += listOf(found("a"), found("b"))
        val first = resolve()
        assertEquals("UA" to "140", first.userAgent to first.format)
        assertSame(first, resolve())
        clock.now += 6 * 60 * 60 * 1000L
        assertNotSame(first, resolve())
        assertEquals(listOf("hizli", "hizli"), runner.modes)
    }

    @Test
    fun `hizli olmazsa uyumlu, geri cevrilen adreste dogrudan uyumlu`() {
        runner.answers += listOf("ERROR: HTTP Error 403: Forbidden", found("a"), found("b"))
        val first = resolve()
        val second = resolve(rejected = first)
        assertTrue(second.url.contains("/b"))
        assertEquals(listOf("hizli", "uyumlu", "uyumlu"), runner.modes)
    }

    @Test
    fun `iki mod da olmazsa motor bir kez guncellenir`() {
        runner.answers += listOf("ERROR: x", "ERROR: x", found("a"))
        assertTrue(resolve().url.contains("/a"))
        assertEquals(1, runner.updates)
    }

    @Test
    fun `yavasla denince on dakika istek gitmez`() {
        runner.answers += "ERROR: This content isn't available, rate-limited by YouTube for up to an hour"
        assertEquals(ProblemKind.ONLINE_BUSY, problem())
        assertEquals(ProblemKind.ONLINE_BUSY, problem())
        assertEquals(1, runner.modes.size)
        clock.now += 11 * 60 * 1000
        runner.answers += found("a")
        resolve()
        assertEquals(0, runner.updates)
    }

    @Test
    fun `kaldirilmis video ve internetsizlik icin bosuna denenmez`() {
        runner.answers += listOf("ERROR: [youtube] x: Private video", "ERROR: Failed to resolve 'www.youtube.com'")
        assertEquals(ProblemKind.ONLINE_GONE, problem())
        assertEquals(ProblemKind.OFFLINE, problem())
        assertEquals(2, runner.modes.size)
    }

    @Test
    fun `hic guncellenmemis motor once guncellenir`() {
        runner.updatedBefore = false
        runner.updateFails = true
        assertEquals(ProblemKind.ONLINE_ENGINE, problem())
        runner.updateFails = false
        runner.answers += found("a")
        resolve()
        assertEquals(2, runner.updates)
    }

    @Test
    fun `anlasilmayan ya da guvensiz adres kabul edilmez`() {
        listOf("ADRES|çöp", "ADRES|{}", "ADRES|{\"url\":\"http://x\"}", "başka").forEach { assertEquals(null, AudioResolver.parse(listOf(it), NOW)) }
    }
}
