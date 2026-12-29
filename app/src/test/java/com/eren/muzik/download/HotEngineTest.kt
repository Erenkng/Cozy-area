package com.eren.muzik.download

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

/** Motorun yerine, aynı dili konuşan küçük bir kabuk betiği. */
class HotEngineTest {
    private val starts = AtomicInteger()

    private fun engine(script: String, idleMs: Long = 60_000) = HotEngine(CoroutineScope(Dispatchers.Default), idleMs) {
        starts.incrementAndGet()
        ProcessBuilder("sh", "-c", script).start()
    }

    private val answer = """
        echo '{"i":"","c":0}'
        while read -r line; do
          id=${"$"}(printf '%s' "${"$"}line" | sed 's/.*"i":"\([^"]*\)".*/\1/')
          printf '{"i":"%s","l":"satir %s"}\n{"i":"%s","c":0}\n' "${"$"}id" "${"$"}id" "${"$"}id"
        done
    """.trimIndent()

    @Test
    fun `isler tek surece sorulur ve satirlar karismaz`() = runBlocking {
        val engine = engine(answer)
        val said = (1..8).map { i -> async(Dispatchers.Default) { ArrayList<String>().also { lines -> assertEquals(0, engine.run(listOf("-f", "a\"b", "hedef"), "is$i") { lines += it }!!.exitCode) } } }.awaitAll()
        assertEquals((1..8).map { listOf("satir is$it") }, said)
        assertEquals(1, starts.get())
        engine.close()
        engine.run(listOf("hedef"), "son") {}
        assertEquals("kapanınca yenisi açılır", 2, starts.get())
        engine.close()
    }

    @Test
    fun `olen ya da acilmayan motor null doner`() = runBlocking {
        assertNull("iş ortasında öldü", engine("echo '{\"i\":\"\",\"c\":0}'; read -r line; exit 3").run(listOf("hedef"), "a") {})
        assertNull("hiç hazır olmadı", engine("exit 1").run(listOf("hedef"), "b") {})
        assertNull(HotEngine(CoroutineScope(Dispatchers.Default)) { throw IOException("yok") }.run(listOf("hedef"), "c") {})
    }

    @Test
    fun `isi yokken dinlenir, isi varken kapanmaz`() = runBlocking {
        val engine = engine(answer)
        engine.run(listOf("hedef"), "a") {}
        engine.rest()
        engine.run(listOf("hedef"), "b") {}
        assertEquals("bellekten çıktı, yeniden açıldı", 2, starts.get())
        engine.close()
        val slow = engine("echo '{\"i\":\"\",\"c\":0}'; read -r line; sleep 1; echo '{\"i\":\"c\",\"c\":0}'; read -r line")
        val work = async(Dispatchers.Default) { slow.run(listOf("hedef"), "c") {} }
        delay(400)
        slow.rest()
        assertEquals("süren iş bitti", 0, work.await()?.exitCode)
        slow.close()
    }

    @Test
    fun `bos durunca kapanir`() = runBlocking {
        val engine = engine(answer, idleMs = 200)
        engine.run(listOf("hedef"), "a") {}
        delay(900)
        engine.run(listOf("hedef"), "b") {}
        assertEquals(2, starts.get())
        engine.close()
        assertTrue(HotEngine.SERVER.startsWith("import sys, json, threading"))
    }
}
