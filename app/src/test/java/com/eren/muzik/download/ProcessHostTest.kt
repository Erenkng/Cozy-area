package com.eren.muzik.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/** Gerçek süreçlerle çalışır; /proc olmayan bilgisayarda (Windows, macOS) atlanır. */
class ProcessHostTest {
    private val tree = ProcessTree(signal = { pid, signal ->
        ProcessBuilder("kill", "-$signal", "$pid").redirectErrorStream(true).start().waitFor()
    })
    private val host = ProcessHost(tree::killTree)

    @Before
    fun needsProc() = assumeTrue(File("/proc/self/stat").exists())

    private fun sh(script: String) = listOf("sh", "-c", script)

    @Test
    fun `iki akisin satirlari ve cikis kodu gelir`() {
        val lines = Collections.synchronizedList(mutableListOf<String>())
        // "üç" UTF-8 baytlarıyla yazılıyor; bilgisayarın yerel ayarından etkilenmez.
        val script = "echo bir; echo iki >&2; printf '\\303\\274\\303\\247\\n'; echo \$DENEME; exit 3"
        val result = host.run(sh(script), mapOf("DENEME" to "dort"), "a") { lines += it }
        assertEquals(RunResult(3, cancelled = false), result)
        assertEquals(setOf("bir", "iki", "üç", "dort"), lines.toSet())
    }

    @Test
    fun `iptal alt surecleri de oldurur`() {
        val marker = "98${System.nanoTime() % 1_000_000}"
        val started = CountDownLatch(1)
        var result: RunResult? = null
        // Kök -> ara kabuk -> sleep: python -> QuickJS / ffmpeg zincirinin benzeri.
        val worker = thread {
            result = host.run(sh("sh -c 'sleep $marker; true' & echo hazir; wait"), emptyMap(), "b") { started.countDown() }
        }
        assertTrue(started.await(5, TimeUnit.SECONDS))
        while (tree.alive().none { it.command == "sleep $marker" }) Thread.sleep(10)

        host.cancel("b")
        worker.join(3_000)
        assertFalse("iptalden 3 sn sonra iş bitmedi", worker.isAlive)
        assertEquals(true, result?.cancelled)
        assertEquals(emptyList<String>(), tree.alive().map { it.command }.filter { marker in it })
    }

    @Test
    fun `bitmis ya da bilinmeyen isi iptal etmek zararsiz`() {
        host.run(sh("true"), emptyMap(), "c") {}
        host.cancel("c")
        host.cancel("yok")
        assertEquals(RunResult(0, cancelled = false), host.run(sh("true"), emptyMap(), "c") {})
    }
}
