package com.eren.muzik.download

import com.eren.muzik.net.Json
import com.eren.muzik.net.JsonException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlin.concurrent.thread

/**
 * Açık duran motor. yt-dlp her çağrıda baştan başlatılınca telefonda saniyeler python'un ve modüllerin yüklenmesine gider;
 * burada tek süreç açık kalır, kısa işler (arama, ses adresi) ona satır satır sorulur ve yan yana çalışır.
 *
 * Bir süre iş gelmezse kapanır ki bellekte boşuna durmasın. Açılamazsa ya da ölürse [run] null döner; çağıran işi eski
 * yolla, ayrı süreçte yapar.
 */
class HotEngine(private val scope: CoroutineScope, private val idleMs: Long = 10 * 60_000L, private val start: () -> Process) {
    private class Task(val onLine: (String) -> Unit) {
        val done = CompletableDeferred<Int?>()
    }

    private class Live(val process: Process) {
        val tasks = ConcurrentHashMap<String, Task>()
        val ready = CompletableDeferred<Boolean>()

        fun ask(line: String) = synchronized(process) {
            process.outputStream.write((line + "\n").toByteArray())
            process.outputStream.flush()
        }
    }

    private val opening = Mutex()
    private var live: Live? = null
    private var closing: Job? = null

    /** Son öğesi hedef olan komut. Motor çalışmıyorsa null. */
    suspend fun run(args: List<String>, id: String, onLine: (String) -> Unit): RunResult? = withContext(Dispatchers.IO) {
        val engine = open() ?: return@withContext null
        val task = Task(onLine)
        engine.tasks[id] = task
        try {
            engine.ask("""{"i":${quote(id)},"a":${list(args.dropLast(1))},"u":${quote(args.last())}}""")
            // Süreç tam bu arada öldüyse beklenmesin.
            if (!engine.process.isAlive) return@withContext null
            task.done.await()?.let { RunResult(it, cancelled = false) }
        } catch (_: IOException) {
            null
        } finally {
            engine.tasks.remove(id)
        }
    }

    /** Motoru ve bu komutların nesnelerini önden kurar; ilk istek beklemez. */
    suspend fun warm(commands: List<List<String>>) = withContext(Dispatchers.IO) {
        val engine = open() ?: return@withContext
        try {
            commands.forEach { engine.ask("""{"a":${list(it)}}""") }
        } catch (_: IOException) {
            // İlk iş yeniden açar.
        }
    }

    suspend fun close() = opening.withLock { shut() }

    /** Süren işi yoksa kapanır. */
    suspend fun rest() = opening.withLock { if (live?.tasks?.isEmpty() == true) shut() }

    private fun shut() {
        closing?.cancel()
        live?.process?.destroyForcibly()
        live = null
    }

    private suspend fun open(): Live? = opening.withLock {
        closing?.cancel()
        closing = scope.launch {
            delay(idleMs)
            opening.withLock { if (live?.tasks?.isEmpty() == true) shut() }
        }
        live?.takeIf { it.process.isAlive }?.let { return@withLock it }
        live = null
        val fresh = try {
            Live(start())
        } catch (_: IOException) {
            return@withLock null
        }
        thread(name = "motor-acik", isDaemon = true) { listen(fresh) }
        if (withTimeoutOrNull(OPEN_MS) { fresh.ready.await() } != true) {
            fresh.process.destroyForcibly()
            return@withLock null
        }
        live = fresh
        fresh
    }

    private fun listen(engine: Live) {
        try {
            engine.process.inputStream.bufferedReader().useLines { lines -> lines.forEach { hear(engine, it) } }
        } catch (_: IOException) {
            // Süreç kapanınca akış okurken kesilebilir.
        }
        engine.ready.complete(false)
        engine.tasks.values.forEach { it.done.complete(null) }
    }

    private fun hear(engine: Live, line: String) {
        val said = try {
            Json.parse(line)
        } catch (_: JsonException) {
            return
        }
        val id = said.text("i").orEmpty()
        val code = said.int("c")
        if (id.isEmpty()) {
            engine.ready.complete(true)
            return
        }
        val task = engine.tasks[id] ?: return
        said.text("l")?.let(task.onLine)
        if (code != null) task.done.complete(code)
    }

    companion object {
        private const val OPEN_MS = 25_000L

        private fun list(items: List<String>) = items.joinToString(",", "[", "]", transform = ::quote)

        private fun quote(text: String): String = buildString {
            append('"')
            for (c in text) if (c == '"' || c == '\\') append('\\').append(c) else if (c < ' ') append("\\u%04x".format(c.code)) else append(c)
            append('"')
        }

        /** Komutun ilk değişkeni yt-dlp'nin klasörü ya da zip'i. Her iş kendi ipliğinde; bitince kurulu nesnesi sonrakine kalır. */
        val SERVER = """
import sys, json, threading
sys.path.insert(0, sys.argv[1])
import yt_dlp, yt_dlp.extractor.youtube
real, gate, idle = sys.stdout, threading.Lock(), {}
def send(**line):
    with gate:
        real.write(json.dumps(line) + '\n')
        real.flush()
class Lines:
    encoding = 'utf-8'
    def __init__(self, job):
        self.job, self.rest = job, ''
    def write(self, text):
        if isinstance(text, bytes):
            text = text.decode('utf-8', 'replace')
        *whole, self.rest = (self.rest + text).split('\n')
        for line in whole:
            send(i=self.job, l=line)
    def flush(self):
        pass
    def isatty(self):
        return False
def work(job, args, url):
    out, code, key = Lines(job), 1, tuple(args)
    try:
        with gate:
            ydl = idle[key].pop() if idle.get(key) else None
        if ydl is None:
            ydl = yt_dlp.YoutubeDL(yt_dlp.parse_options(args).ydl_opts)
        files = ydl._out_files
        files.out = files.error = files.screen = out
        files.console = None
        ydl.cookiejar.clear()
        ydl._download_retcode = 0
        code = ydl.download([url])
        with gate:
            idle.setdefault(key, []).append(ydl)
    except yt_dlp.utils.DownloadError:
        pass
    except BaseException as e:
        out.write('ERROR: %s: %s\n' % (type(e).__name__, e))
    if out.rest:
        out.write('\n')
    send(i=job, c=code or 0)
def warm(args):
    try:
        ydl = yt_dlp.YoutubeDL(yt_dlp.parse_options(args).ydl_opts)
        with gate:
            idle.setdefault(tuple(args), []).append(ydl)
    except BaseException:
        pass
send(i='', c=0)
for line in sys.stdin:
    ask = json.loads(line)
    task = (work, (ask['i'], ask['a'], ask['u'])) if 'u' in ask else (warm, (ask['a'],))
    threading.Thread(target=task[0], args=task[1], daemon=True).start()
""".trim()
    }
}
