package com.eren.muzik.pc.link

import com.eren.muzik.backup.Backup
import com.eren.muzik.data.PlayableSong
import com.eren.muzik.link.LinkCommand
import com.eren.muzik.link.LinkFinder
import com.eren.muzik.link.LinkMessage
import com.eren.muzik.link.LinkSong
import com.eren.muzik.link.LinkState
import com.eren.muzik.link.LinkWire
import com.eren.muzik.net.JsonException
import com.eren.muzik.pc.PcContainer
import com.eren.muzik.share.Invite
import com.eren.muzik.youtube.ApiKeyStore
import java.io.IOException
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import kotlin.concurrent.thread
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

/** Telefonun ekrandaki hali. */
data class PhoneView(
    /** Eşleşmiş telefonun adı; eşleşme yoksa null. */
    val name: String? = null,
    val connected: Boolean = false,
    /** Eşleşme kodu ekrandaysa. */
    val code: String? = null,
    val codeUntil: Long = 0,
    val syncing: Boolean = false,
    val syncedAt: Long? = null,
    val songs: Int = 0,
    val lists: Int = 0,
)

/**
 * Telefonun bağlandığı kapı. Yalnız kullanıcı açarsa (eşleşirse) dinler, yalnız ev ağındandır. Aynı anda tek telefon.
 * Kod ekrandayken koduyla, sonrasında kalıcı sırla tanışılır; beş yanlış denemede kod değişir.
 */
class PhoneDoor(private val app: PcContainer, private val secrets: ApiKeyStore, private val scope: CoroutineScope, private val finderPort: Int = LinkFinder.PORT) {
    private val _view = MutableStateFlow(PhoneView())
    val view: StateFlow<PhoneView> = _view
    private var server: ServerSocket? = null
    private var finder: DatagramSocket? = null

    @Volatile private var live: Pair<Socket, LinkWire>? = null
    private var wrong = 0

    /** Açık kapının numarası; kapalıysa null. */
    val port: Int? get() = server?.takeIf { !it.isClosed }?.localPort

    fun start() {
        scope.launch { if (app.pc.phoneAccess.first() && secrets.get() != null) {
            _view.value = _view.value.copy(name = app.pc.phoneName.first())
            open()
        } }
        scope.launch {
            // Çalan değiştikçe, çalarken de iki saniyede bir söylenir.
            combine(app.player.state, app.player.playing, app.player.volume) { a, b, c -> Triple(a, b, c) }.collectLatest { (_, playing, _) ->
                while (true) {
                    tell()
                    if (!playing) break
                    delay(2_000)
                }
            }
        }
    }

    private suspend fun open() {
        if (port != null) return
        val id = app.pc.id()
        withContext(Dispatchers.IO) {
            val door = ServerSocket(0)
            server = door
            thread(name = "telefon-kapısı", isDaemon = true) { accept(door) }
            try {
                finder = LinkFinder.listen(finderPort).also { socket -> thread(name = "telefon-arama", isDaemon = true) { LinkFinder.answer(socket, { NAME }, id, door.localPort) } }
            } catch (_: IOException) {
                // Kapı numarası başkasında; telefon adresiyle yine bağlanabilir.
            }
        }
        app.pc.setPhoneAccess(true)
    }

    private fun shut() {
        server?.close()
        finder?.close()
        live?.first?.close()
        server = null
        finder = null
    }

    /** Ekrana yeni kod koyar; on dakika geçerlidir. */
    fun showCode() {
        scope.launch {
            open()
            wrong = 0
            _view.value = _view.value.copy(code = Invite.newCode(), codeUntil = System.currentTimeMillis() + CODE_MS)
            val shown = _view.value.code
            delay(CODE_MS)
            if (_view.value.code == shown) _view.value = _view.value.copy(code = null)
        }
    }

    fun hideCode() {
        _view.value = _view.value.copy(code = null)
        scope.launch { if (secrets.get() == null) { shut(); app.pc.setPhoneAccess(false) } }
    }

    fun forget() {
        scope.launch {
            withContext(Dispatchers.IO) { try { live?.second?.send(LinkMessage.Forget.encode()) } catch (_: IOException) { } }
            secrets.delete()
            app.pc.setPhoneName(null)
            app.pc.setPhoneAccess(false)
            shut()
            _view.value = PhoneView()
        }
    }

    fun askSync() {
        _view.value = _view.value.copy(syncing = true)
        send(LinkMessage.WantSync)
    }

    private fun accept(door: ServerSocket) {
        while (!door.isClosed) {
            val socket = try {
                door.accept()
            } catch (_: IOException) {
                return
            }
            // İnternetten gelen hiç kabul edilmez.
            if (!socket.inetAddress.isHome()) socket.close() else thread(name = "telefon", isDaemon = true) { talk(socket) }
        }
    }

    private fun InetAddress.isHome() = isSiteLocalAddress || isLinkLocalAddress || isLoopbackAddress || address.size == 16 && (address[0].toInt() and 0xFE) == 0xFC

    private fun talk(socket: Socket) {
        val before = _view.value
        try {
            socket.tcpNoDelay = true
            socket.soTimeout = 12_000
            val known = runBlocking { secrets.get() }
            val code = before.code?.takeIf { System.currentTimeMillis() < before.codeUntil }
            // Kod ekrandayken gelen yeni telefondur; değilken bilinen.
            val secret = (if (code != null) Invite.ofCode(code).secret else known) ?: return
            val wire = LinkWire(socket.getInputStream(), socket.getOutputStream(), secret, phone = false)
            try {
                wire.greet()
            } catch (e: LinkWire.WrongSecret) {
                if (code != null && ++wrong >= 5) showCode()
                throw e
            }
            val hello = LinkMessage.decode(wire.read()) as? LinkMessage.Hello ?: return
            val fresh = if (code != null) ByteArray(32).also(SecureRandom()::nextBytes).joinToString("") { "%02x".format(it) } else null
            wire.send(LinkMessage.Hello(NAME, fresh).encode())
            runBlocking {
                if (fresh != null) secrets.save(fresh)
                app.pc.setPhoneName(hello.name)
            }
            live?.first?.close()
            live = socket to wire
            _view.value = _view.value.copy(name = hello.name, connected = true, code = null)
            tell()
            // Telefon en geç yirmi saniyede bir ses verir.
            socket.soTimeout = 45_000
            while (true) LinkMessage.decode(wire.read())?.let { hear(it) }
        } catch (_: IOException) {
            // Telefon gitti ya da tanınmadı.
        } finally {
            socket.close()
            if (live?.first === socket) {
                live = null
                _view.value = _view.value.copy(connected = false, syncing = false)
            }
        }
    }

    private fun hear(message: LinkMessage) {
        when (message) {
            is LinkMessage.Do -> scope.launch { obey(message.command) }
            is LinkMessage.WantCover -> app.coverStore.small(message.key).takeIf { it.isFile }?.let { send(LinkMessage.CoverIs(message.key, it.readBytes())) }
            is LinkMessage.Sync -> {
                val backup = try {
                    Backup.parse(message.backup)
                } catch (_: JsonException) {
                    return
                }
                _view.value = _view.value.copy(syncing = true)
                // Telefonun ayarları telefonundur; buradakilere dokunulmaz.
                val result = runBlocking { app.backup.restore(backup.copy(settings = emptyMap())) }
                _view.value = _view.value.copy(syncing = false, syncedAt = System.currentTimeMillis(), songs = result.songs, lists = result.lists)
                send(LinkMessage.Synced(result.songs, result.lists))
            }
            LinkMessage.Forget -> forget()
            else -> Unit
        }
    }

    private suspend fun obey(command: LinkCommand) {
        val player = app.player
        when (command) {
            LinkCommand.Toggle -> player.togglePlay()
            LinkCommand.Next -> player.next()
            LinkCommand.Previous -> player.previous()
            LinkCommand.Shuffle -> player.toggleShuffle()
            LinkCommand.Repeat -> player.cycleRepeat()
            LinkCommand.Like -> player.state.value.current?.let { app.library.toggleLiked(it.songId); tell() }
            is LinkCommand.Seek -> { player.seekTo(command.ms); delay(120); tell() }
            is LinkCommand.Volume -> player.volume.value = command.value
            is LinkCommand.Jump -> player.jumpTo(command.item)
        }
    }

    private fun tell() {
        if (live == null) return
        scope.launch {
            val state = app.player.state.value
            val rows = state.items.drop(state.currentIndex.coerceAtLeast(0)).take(60)
            val songs = app.library.playable(rows.map { it.songId }.distinct()).associateBy(PlayableSong::id)
            val song = state.current?.let { songs[it.songId] }
            send(
                LinkMessage.State(
                    LinkState(
                        song?.title, song?.artist, app.player.playing.value, app.player.positionMs, song?.durationMs ?: 0, app.player.volume.value, state.shuffle, state.repeat.ordinal, song?.liked == true, song?.coverKey, song?.coverColor,
                        rows.mapNotNull { row -> songs[row.songId]?.let { LinkSong(row.id, it.title, it.artist) } },
                    ),
                ),
            )
        }
    }

    private fun send(message: LinkMessage) {
        val wire = live?.second ?: return
        scope.launch(Dispatchers.IO) {
            try {
                wire.send(message.encode())
            } catch (_: IOException) {
                live?.first?.close()
            }
        }
    }

    fun close() = shut()

    companion object {
        private const val CODE_MS = 10 * 60_000L
        val NAME: String = (System.getenv("COMPUTERNAME") ?: "Bilgisayar").take(40)
    }
}
