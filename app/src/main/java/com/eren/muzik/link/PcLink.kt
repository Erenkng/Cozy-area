package com.eren.muzik.link

import com.eren.muzik.net.Json
import com.eren.muzik.net.JsonException
import com.eren.muzik.net.JsonObject
import com.eren.muzik.youtube.ApiKeyStore
import java.io.IOException
import java.net.Socket
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Eşleşilen bilgisayar. [secret] yalnız ikisinin bildiği sır. */
data class PairedPc(val id: String, val name: String, val secret: String) {
    fun save() = """{"id":${Json.quote(id)},"name":${Json.quote(name)},"secret":${Json.quote(secret)}}"""

    companion object {
        fun restore(text: String?): PairedPc? = try {
            text?.let(Json::parse)?.let { PairedPc(it.text("id") ?: return null, it.text("name").orEmpty(), it.text("secret") ?: return null) }
        } catch (_: JsonException) {
            null
        }
    }
}

/** Bağlanmak isteyen bilgisayar. [code] onun ekranında da yazar. */
data class PcAsk(val id: String, val name: String, val code: String)

data class PcView(
    val ask: PcAsk? = null,
    val paired: PairedPc? = null,
    val connected: Boolean = false,
    /** Az önce onaylandı; ışık kısa süre "Bağlandı" der. */
    val fresh: Boolean = false,
    val syncedAt: Long? = null,
)

/**
 * Telefonun bilgisayarla bağı (`docs/windows/bag.md`). Uygulama ekrandayken ya da müzik çalarken kapı açıktır. Onaylanan
 * bilgisayar sonra sormadan bağlanır; listeler ve beğeniler iki yönde eşitlenir. İnternete çıkmaz.
 */
class PcLink(
    private val scope: CoroutineScope,
    private val store: ApiKeyStore,
    private val shelf: LinkShelf,
    private val id: suspend () -> String,
    private val me: suspend () -> LinkMe,
    private val wallMs: () -> Long,
    /** Uygulama ekranda değilken sorulursa bildirim gösterir; null gelince kaldırır. */
    private val notify: (PcAsk?) -> Unit,
    private val port: Int = LinkDoor.PORT,
    /** Kapı açıkken Wi-Fi'nin yayın paketlerini elememesini sağlar. */
    private val listening: (Boolean) -> Unit = {},
) {
    private val _view = MutableStateFlow(PcView())
    val view: StateFlow<PcView> = _view
    val onScreen = MutableStateFlow(false)
    private val answer = MutableStateFlow<CompletableDeferred<Boolean>?>(null)
    private val turn = Mutex()

    @Volatile private var live: Line? = null

    private class Line(val socket: Socket, val wire: LinkWire) {
        suspend fun send(text: String) = runInterruptible(Dispatchers.IO) { wire.send(text) }

        // Soket okuması iptal edilemez; tek bir okuyucu gelenleri buraya koyar, bekleyen vazgeçebilir.
        private val inbox = Channel<JsonObject>(8)
        suspend fun read(): JsonObject = inbox.receive()
        suspend fun hear() = withContext(Dispatchers.IO) {
            try {
                while (true) inbox.send(Json.parse(wire.read()))
            } catch (e: IOException) {
                inbox.close(e)
            }
        }
    }

    /** [allowed] kullanıcının ayarı, [playing] müzik çalıyor mu. */
    fun start(allowed: Flow<Boolean>, playing: Flow<Boolean>) {
        scope.launch {
            _view.update { it.copy(paired = PairedPc.restore(store.get())) }
            launch { onScreen.collectLatest { on -> if (on) notify(null) else _view.value.ask?.let(notify) } }
            combine(allowed, playing, onScreen) { may, plays, shown -> may && (plays || shown) }.distinctUntilChanged().collectLatest { open -> if (open) keep() }
        }
    }

    private suspend fun keep() {
        val mine = id()
        while (true) {
            try {
                listening(true)
                LinkDoor(mine, port).run(::talk)
            } catch (_: IOException) {
                // Ağ yok ya da izin verilmemiş; birazdan yeniden denenir.
            } catch (_: SecurityException) {
                // Yerel ağ izni yok.
            } finally {
                listening(false)
            }
            delay(5_000)
        }
    }

    private suspend fun talk(socket: Socket) {
        try {
            socket.tcpNoDelay = true
            socket.soTimeout = GREET_MS
            val line = Line(socket, LinkWire(socket.getInputStream(), socket.getOutputStream()))
            val met = withContext(Dispatchers.IO) { line.wire.greet(id()) { pc -> _view.value.paired?.takeIf { it.id == pc }?.secret } }
            socket.soTimeout = QUIET_MS
            coroutineScope {
                val ear = launch { line.hear() }
                val beat = launch { while (true) { delay(15_000); line.send("""{"t":"ping"}""") } }
                try {
                    line.send(me().encode())
                    if (met.known) {
                        // Karşı taraf sırrı biliyorsa cevabı açılır.
                        await(line, "paired")
                        together(line)
                    } else introduce(line, met.id)
                } finally {
                    // Okuyucu ancak soket kapanınca uyanır.
                    socket.close()
                    beat.cancel()
                    ear.cancel()
                }
            }
        } catch (_: IOException) {
            // Bilgisayar kapandı, ağ değişti ya da tanınmadı.
        }
    }

    private suspend fun await(line: Line, type: String): JsonObject {
        while (true) line.read().let { if (it.text("t") == type) return it }
    }

    /** Bilgisayarda bu profil seçilene dek bekler, sonra kullanıcıya sorar. */
    private suspend fun introduce(line: Line, pc: String) {
        while (true) {
            val ask = await(line, "ask").let { PcAsk(pc, it.text("name")?.filter { c -> c >= ' ' }?.trim()?.take(40)?.ifEmpty { null } ?: "Windows", line.wire.code) }
            // Aynı anda tek bilgisayar sorabilir.
            if (!turn.tryLock()) {
                line.send("""{"t":"no"}""")
                continue
            }
            val said = try {
                consent(line, ask)
            } finally {
                turn.unlock()
            }
            if (said != true) {
                if (said == false) line.send("""{"t":"no"}""")
                continue
            }
            line.send("""{"t":"yes"}""")
            await(line, "paired")
            val paired = PairedPc(pc, ask.name, line.wire.lasting)
            store.save(paired.save())
            _view.update { it.copy(paired = paired, fresh = true, syncedAt = null) }
            scope.launch {
                delay(FRESH_MS)
                _view.update { it.copy(fresh = false) }
            }
            together(line)
            return
        }
    }

    /** Onay true, ret false; bilgisayar vazgeçerse null. */
    private suspend fun consent(line: Line, ask: PcAsk): Boolean? = coroutineScope {
        val said = CompletableDeferred<Boolean>()
        answer.value = said
        _view.update { it.copy(ask = ask) }
        if (!onScreen.value) notify(ask)
        val gone = launch { await(line, "never") }
        try {
            select { said.onAwait { it }; gone.onJoin { null } }
        } finally {
            gone.cancel()
            answer.value = null
            _view.update { it.copy(ask = null) }
            notify(null)
        }
    }

    fun approve() { answer.value?.complete(true) }
    fun reject() { answer.value?.complete(false) }

    /** Eşleşilmiş hat: değişiklikler iki yönde akar. */
    @OptIn(FlowPreview::class)
    private suspend fun together(line: Line) {
        live?.socket?.close()
        live = line
        _view.update { it.copy(connected = true) }
        val lock = Mutex()
        var told: List<LinkSong>? = null
        suspend fun tell(state: LinkShelfState) = lock.withLock {
            val songs = shelf.songs()
            line.send(state.encode(songs.takeIf { it != told }))
            told = songs
        }
        try {
            coroutineScope {
                launch { shelf.state.debounce(SETTLE_MS).collectLatest { tell(it) } }
                while (true) {
                    val message = line.read()
                    when (message.text("t")) {
                        "want" -> tell(shelf.now())
                        "do" -> {
                            val rev = message.text("rev").orEmpty()
                            // Bu arada telefonda bir şey değiştiyse uygulanmaz; yeni hal gidince bilgisayar yeniden hesaplar.
                            val same = shelf.now().rev == rev
                            val made = if (same) shelf.apply(LinkOp.read(message)) else emptyMap()
                            line.send("""{"t":"did","rev":${Json.quote(rev)},"ok":$same,"made":${made.entries.joinToString(",", "[", "]") { "[${it.key},${it.value}]" }}}""")
                            if (!same) tell(shelf.now())
                        }
                        "synced" -> _view.update { it.copy(syncedAt = wallMs()) }
                        "forget" -> {
                            drop()
                            throw IOException("Eşleşme kaldırıldı")
                        }
                    }
                }
            }
        } finally {
            if (live === line) {
                live = null
                _view.update { it.copy(connected = false) }
            }
        }
    }

    private suspend fun drop() {
        store.delete()
        _view.update { PcView(ask = it.ask) }
    }

    fun forget() {
        scope.launch {
            val line = live
            try {
                line?.send("""{"t":"forget"}""")
            } catch (_: IOException) {
                // Bilgisayar zaten gitmiş; bir dahaki sefere tanınmaz.
            }
            drop()
            line?.socket?.close()
        }
    }

    private companion object {
        const val QUIET_MS = 45_000
        const val GREET_MS = 6_000
        const val FRESH_MS = 5_000L
        const val SETTLE_MS = 700L
    }
}
