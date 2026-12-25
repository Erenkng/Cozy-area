package com.eren.muzik.link

import com.eren.muzik.share.Invite
import com.eren.muzik.youtube.ApiKeyStore
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Eşleşilen bilgisayar; sırrı burada değil, şifreli depodadır. */
data class PairedPc(val id: String, val name: String)

enum class PairProblem { NO_NETWORK, NOT_FOUND, WRONG_CODE, FAILED }

/** Ekranın bildiği. [stateAt] son durumun geldiği an; çalan yer bununla ilerletilir. */
data class PcView(
    val connected: Boolean = false,
    val pairing: Boolean = false,
    val problem: PairProblem? = null,
    val state: LinkState = LinkState(),
    val stateAt: Long = 0,
    val cover: ByteArray? = null,
    val syncing: Boolean = false,
    val synced: LinkMessage.Synced? = null,
)

/**
 * Telefonun bilgisayarla bağı. Uygulama ekrandayken ([keep]) eşleşilen bilgisayarı ev ağında arar, bulunca bağlanır,
 * beğenileri ve listeleri gönderir, kumanda buyruklarını iletir. İnternete çıkmaz.
 */
class PcLink(
    private val paired: Flow<PairedPc?>,
    private val savePaired: suspend (PairedPc?) -> Unit,
    private val secrets: ApiKeyStore,
    /** Yedek biçiminde kitaplığın izi. */
    private val library: suspend () -> String,
    private val name: () -> String,
    private val elapsedMs: () -> Long,
    private val find: suspend () -> List<FoundPc> = { runInterruptible(Dispatchers.IO) { LinkFinder.find() } },
) {
    private val _view = MutableStateFlow(PcView())
    val view: StateFlow<PcView> = _view
    private val turn = Mutex()
    private var wire: LinkWire? = null
    private var socket: Socket? = null
    private var syncedAt = Long.MIN_VALUE / 2

    /** Yazılan kodla eşleşir ve bağlanır; bağlantı [scope] içinde sürer. */
    suspend fun pair(code: String, scope: CoroutineScope) {
        _view.value = PcView(pairing = true)
        disconnect()
        val problem = try {
            val near = find()
            if (near.isEmpty()) PairProblem.NOT_FOUND
            else {
                // Evde birden çok bilgisayar varsa kodu gösteren kabul eder.
                val secret = withContext(Dispatchers.Default) { Invite.ofCode(code).secret }
                var last: PairProblem? = PairProblem.WRONG_CODE
                for (pc in near) {
                    val answer = try {
                        open(pc, secret)
                    } catch (_: LinkWire.WrongSecret) {
                        continue
                    } catch (_: IOException) {
                        continue
                    }
                    val lasting = answer.secret ?: run { disconnect(); last = PairProblem.FAILED; null } ?: continue
                    secrets.save(lasting)
                    savePaired(PairedPc(pc.id, answer.name))
                    last = null
                    break
                }
                last
            }
        } catch (_: IOException) {
            PairProblem.NO_NETWORK
        }
        if (problem != null) _view.value = PcView(problem = problem) else {
            syncedAt = Long.MIN_VALUE / 2
            scope.launch { turn.withLock { talk() } }
        }
    }

    /** Uygulama ekrandayken çalışır; bağlantı koparsa yeniden arar. */
    suspend fun keep() {
        var wait = 2_000L
        try {
            while (true) {
                val pc = paired.first { it != null }!!
                val secret = secrets.get()
                if (secret != null && turn.tryLock()) try {
                    val near = try {
                        find().find { it.id == pc.id }
                    } catch (_: IOException) {
                        null
                    }
                    if (near != null) try {
                        open(near, secret)
                        wait = 2_000
                        talk()
                    } catch (_: IOException) {
                        // Kapanmış ya da eşleşmeyi kaldırmış; aralık açılarak yeniden denenir.
                    }
                } finally {
                    turn.unlock()
                }
                delay(wait)
                wait = (wait * 2).coerceAtMost(30_000)
            }
        } finally {
            disconnect()
        }
    }

    private suspend fun open(pc: FoundPc, secret: String): LinkMessage.Hello = runInterruptible(Dispatchers.IO) {
        val fresh = Socket()
        try {
            fresh.connect(InetSocketAddress(pc.address, pc.port), 4_000)
            fresh.tcpNoDelay = true
            fresh.soTimeout = 12_000
            val talk = LinkWire(fresh.getInputStream(), fresh.getOutputStream(), secret, phone = true)
            talk.greet()
            talk.send(LinkMessage.Hello(name()).encode())
            val answer = LinkMessage.decode(talk.read()) as? LinkMessage.Hello ?: throw IOException("Selam yok")
            socket = fresh
            wire = talk
            answer
        } catch (e: IOException) {
            fresh.close()
            throw e
        }
    }

    /** Bağlantı kopana dek dinler. */
    private suspend fun talk() {
        val now = wire ?: return
        _view.update { it.copy(connected = true, pairing = false, problem = null) }
        try {
            coroutineScope {
                launch { while (true) { delay(15_000); send(LinkMessage.Ping) } }
                launch { if (elapsedMs() - syncedAt > SYNC_MS) sync() }
                while (true) hear(LinkMessage.decode(runInterruptible(Dispatchers.IO) { now.read() }) ?: continue, this)
            }
        } catch (_: IOException) {
            // Bilgisayar kapandı ya da ağ değişti.
        } finally {
            disconnect()
        }
    }

    private suspend fun hear(message: LinkMessage, scope: CoroutineScope) {
        when (message) {
            is LinkMessage.State -> {
                val before = _view.value.state.cover
                _view.update { it.copy(state = message.state, stateAt = elapsedMs(), cover = if (message.state.cover == before) it.cover else null) }
                if (message.state.cover != null && message.state.cover != before) send(LinkMessage.WantCover(message.state.cover))
            }
            is LinkMessage.CoverIs -> _view.update { if (it.state.cover == message.key) it.copy(cover = message.image) else it }
            is LinkMessage.Synced -> {
                syncedAt = elapsedMs()
                _view.update { it.copy(syncing = false, synced = message) }
            }
            LinkMessage.WantSync -> scope.launch { sync() }
            LinkMessage.Forget -> {
                forgetHere()
                throw IOException("Eşleşme kaldırıldı")
            }
            else -> Unit
        }
    }

    suspend fun sync() {
        _view.update { it.copy(syncing = true) }
        send(LinkMessage.Sync(library()))
    }

    /** Buyruğu gönderir; ekran bilgisayarın cevabını beklemeden değişsin diye sonucu hemen gösterir. */
    suspend fun command(command: LinkCommand) {
        _view.update { view ->
            val at = position(view)
            val state = view.state
            val next = when (command) {
                LinkCommand.Toggle -> state.copy(playing = !state.playing, positionMs = at)
                is LinkCommand.Seek -> state.copy(positionMs = command.ms)
                is LinkCommand.Volume -> state.copy(volume = command.value, positionMs = at)
                LinkCommand.Shuffle -> state.copy(shuffle = !state.shuffle, positionMs = at)
                LinkCommand.Repeat -> state.copy(repeat = (state.repeat + 1) % 3, positionMs = at)
                LinkCommand.Like -> state.copy(liked = !state.liked, positionMs = at)
                else -> state.copy(positionMs = at)
            }
            view.copy(state = next, stateAt = elapsedMs())
        }
        send(LinkMessage.Do(command))
    }

    /** Şu an çalan yer. */
    fun position(view: PcView = _view.value): Long = (view.state.positionMs + if (view.state.playing) elapsedMs() - view.stateAt else 0).coerceIn(0, view.state.durationMs.coerceAtLeast(0))

    suspend fun forget() {
        send(LinkMessage.Forget)
        forgetHere()
        disconnect()
    }

    private suspend fun forgetHere() {
        secrets.delete()
        savePaired(null)
        _view.value = PcView()
    }

    private suspend fun send(message: LinkMessage) {
        val now = wire ?: return
        withContext(Dispatchers.IO) {
            try {
                now.send(message.encode())
            } catch (_: IOException) {
                socket?.close()
            }
        }
    }

    private fun disconnect() {
        // Okumakta olan iplik de böyle uyanır.
        socket?.close()
        socket = null
        wire = null
        _view.update { it.copy(connected = false, syncing = false) }
    }

    private companion object {
        const val SYNC_MS = 10 * 60_000L
    }
}
