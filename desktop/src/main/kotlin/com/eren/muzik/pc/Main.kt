package com.eren.muzik.pc

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.eren.muzik.R
import com.eren.muzik.pc.audio.Tools
import com.eren.muzik.pc.ui.PcApp
import com.eren.muzik.pc.ui.Shell
import java.awt.Dimension
import java.io.File
import java.io.RandomAccessFile
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

private val LARGE = DpSize(1320.dp, 840.dp)
private val MINI = DpSize(372.dp, 760.dp)

/** Ayarların ve kitaplığın durduğu klasör. */
fun dataDir(): File = System.getProperty("muzik.data")?.let(::File) ?: (if (Tools.WINDOWS) File(System.getenv("LOCALAPPDATA") ?: System.getProperty("user.home"), "Muzik") else File(System.getProperty("user.home"), ".local/share/muzik")).apply { mkdirs() }

/** Kurulumla gelen araçların klasörü. */
private fun toolsDir(): File? = System.getProperty("compose.application.resources.dir")?.let(::File)?.takeIf { it.isDirectory }

@OptIn(FlowPreview::class)
fun main() {
    val dir = dataDir()
    // İki kez açılırsa aynı veritabanını iki uygulama yazmasın.
    val lock = RandomAccessFile(File(dir, "acik.kilit").apply { parentFile.mkdirs() }, "rw").channel.tryLock() ?: return
    val app = runBlocking(kotlinx.coroutines.Dispatchers.Main) { PcContainer(dir, Tools(toolsDir())).also { it.start() } }
    val shell = Shell(app)
    WindowsShell.listenKeys {
        when (it) {
            WindowsShell.MediaKey.TOGGLE -> app.player.togglePlay()
            WindowsShell.MediaKey.NEXT -> app.player.next()
            WindowsShell.MediaKey.PREVIOUS -> app.player.previous()
        }
    }
    val saved = runBlocking { app.pc.window.first() }
    application(exitProcessOnExit = true) {
        var visible by remember { mutableStateOf(true) }
        val tray by app.pc.closeToTray.collectAsState(false)
        fun quit() {
            runBlocking { app.close() }
            lock.release()
            exitApplication()
        }
        val state = rememberWindowState(size = saved?.let { DpSize(it.first.dp, it.second.dp) } ?: LARGE, position = WindowPosition.PlatformDefault)
        if (!visible) Tray(Record, tooltip = app.resources.getString(R.string.app_name), onAction = { visible = true }) {
            Item(app.resources.getString(R.string.pc_tray_show)) { visible = true }
            Item(app.resources.getString(R.string.pc_quit)) { quit() }
        }
        Window(
            onCloseRequest = { if (tray) visible = false else quit() }, state = state, visible = visible, title = app.resources.getString(R.string.app_name), icon = Record,
            alwaysOnTop = shell.mini && shell.onTop, onPreviewKeyEvent = { shortcut(shell, it) }, onKeyEvent = { plain(shell, it) },
        ) {
            LaunchedEffect(Unit) {
                window.minimumSize = Dimension(340, 460)
                WindowsShell.darken(window, 0x121214)
            }
            // Yan pencereye geçince büyük boy saklanır, dönünce geri gelir.
            var large by remember { mutableStateOf(state.size) }
            LaunchedEffect(shell.mini) {
                if (shell.mini) {
                    if (state.size.width > 560.dp) large = state.size
                    state.placement = WindowPlacement.Floating
                    state.size = MINI
                } else if (state.size.width < 560.dp) state.size = if (large.width > 560.dp) large else LARGE
            }
            LaunchedEffect(Unit) { snapshotFlow { state.size to state.placement }.debounce(800).collect { (size, placement) -> if (placement == WindowPlacement.Floating && size.width > 560.dp) app.pc.setWindow(size.width.value.toInt(), size.height.value.toInt()) } }
            PcApp(shell)
        }
    }
}

/** Yazı yazarken de çalışan kısayollar. */
private fun shortcut(shell: Shell, event: KeyEvent): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    val player = shell.app.player
    when {
        event.isCtrlPressed && (event.key == Key.F || event.key == Key.K) -> shell.find()
        event.isCtrlPressed && event.key == Key.DirectionRight -> player.next()
        event.isCtrlPressed && event.key == Key.DirectionLeft -> player.previous()
        event.isCtrlPressed && event.key == Key.DirectionUp -> player.volume.value = (player.volume.value + 0.05f).coerceAtMost(1f)
        event.isCtrlPressed && event.key == Key.DirectionDown -> player.volume.value = (player.volume.value - 0.05f).coerceAtLeast(0f)
        event.isAltPressed && event.key == Key.DirectionLeft -> shell.back()
        event.isAltPressed && event.key == Key.DirectionRight -> shell.forward()
        event.key == Key.Escape && shell.stage && !shell.finding -> shell.stage = false
        else -> return false
    }
    return true
}

/** Yazı kutusu ya da sütunlar almadıysa çalışan tek tuşlar. */
private fun plain(shell: Shell, event: KeyEvent): Boolean {
    if (event.type != KeyEventType.KeyDown || event.isCtrlPressed || event.isAltPressed) return false
    val player = shell.app.player
    when (event.key) {
        Key.Spacebar -> player.togglePlay()
        Key.DirectionRight -> player.seekTo(player.positionMs + 10_000)
        Key.DirectionLeft -> player.seekTo((player.positionMs - 10_000).coerceAtLeast(0))
        Key.F -> shell.stage = !shell.stage
        Key.Q -> shell.queueOpen = !shell.queueOpen
        Key.L -> player.state.value.current?.let { shell.like(it.songId) }
        else -> return false
    }
    return true
}

/** Logo: gece zeminde krem yarım plak (docs/tasarim.md). */
private object Record : Painter() {
    override val intrinsicSize = Size(256f, 256f)
    override fun DrawScope.onDraw() {
        val side = size.minDimension
        drawRoundRect(Color(0xFF1D1D1F), size = Size(side, side), cornerRadius = androidx.compose.ui.geometry.CornerRadius(side * 0.22f))
        val center = Offset(side / 2, side / 2)
        drawCircle(Color(0xFFF6F1E7), side * 0.34f, center)
        for (i in 1..3) drawArc(Color(0xFF1D1D1F), -78f, 156f, false, center - Offset(side * (0.13f + i * 0.045f), side * (0.13f + i * 0.045f)), Size(side * (0.26f + i * 0.09f), side * (0.26f + i * 0.09f)), style = androidx.compose.ui.graphics.drawscope.Stroke(side * 0.014f))
        drawCircle(Color(0xFF1D1D1F), side * 0.05f, center)
    }
}
