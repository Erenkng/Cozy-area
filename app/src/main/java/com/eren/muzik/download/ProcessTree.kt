package com.eren.muzik.download

import java.io.File
import java.io.IOException

/**
 * /proc üzerinden süreç ağacı. youtubedl-android'in iptali yalnız python'u hedefliyor: alt süreçleri bulmak
 * için süreç numarası yerine bizim verdiğimiz kimliği kullanıyor, QuickJS ve ffmpeg arkada kalıyor [Q16].
 */
class ProcessTree(
    private val signal: (pid: Int, signal: Int) -> Unit,
    private val procRoot: File = File("/proc"),
) {
    data class Entry(val pid: Int, val parent: Int, val state: Char, val command: String)

    /** Görebildiğimiz süreçler; Android'de yalnız uygulamanın kendisininkiler. */
    fun all(): List<Entry> = procRoot.listFiles().orEmpty().mapNotNull { dir ->
        val pid = dir.name.toIntOrNull() ?: return@mapNotNull null
        try {
            // "12 (ad (x)) S 1 ..." : ad parantez içerebilir, son parantezden sonrası güvenli.
            val stat = File(dir, "stat").readText().substringAfterLast(')').trim().split(' ')
            val command = File(dir, "cmdline").readText().replace('\u0000', ' ').trim()
            Entry(pid, stat[1].toInt(), stat[0].first(), command)
        } catch (_: IOException) {
            null // Süreç biz okurken bitti ya da bize kapalı.
        }
    }

    /** Ölmüş ama henüz toplanmamış (Z) süreçler sayılmaz. */
    fun alive(): List<Entry> = all().filter { it.state != 'Z' && it.state != 'X' }

    fun killTree(root: Int) {
        // Önce kökü dondur ki biz ağacı okurken yeni alt süreç başlatmasın.
        signal(root, SIGSTOP)
        val children = alive().groupBy { it.parent }
        val doomed = mutableListOf(root)
        var next = 0
        while (next < doomed.size) {
            doomed += children[doomed[next++]].orEmpty().map { it.pid }
        }
        doomed.forEach { signal(it, SIGKILL) }
    }

    private companion object {
        const val SIGKILL = 9
        const val SIGSTOP = 19
    }
}
