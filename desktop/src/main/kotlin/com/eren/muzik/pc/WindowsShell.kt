package com.eren.muzik.pc

import com.eren.muzik.pc.audio.Tools
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef.HWND
import com.sun.jna.platform.win32.WinUser
import com.sun.jna.ptr.IntByReference
import java.awt.Window
import kotlin.concurrent.thread

/** Windows'a özgü küçük işler: koyu başlık çubuğu ve klavyedeki medya tuşları. Başka sistemde hiçbir şey yapmaz. */
object WindowsShell {
    @Suppress("FunctionName")
    private interface Dwm : Library {
        fun DwmSetWindowAttribute(window: HWND, attribute: Int, value: Pointer, size: Int): Int
    }

    private val dwm: Dwm? by lazy {
        try {
            if (Tools.WINDOWS) Native.load("dwmapi", Dwm::class.java) else null
        } catch (_: UnsatisfiedLinkError) {
            null
        }
    }

    /** Başlık çubuğu uygulamanın zemininde ([rgb]) olur; pencere tek parça görünür. */
    fun darken(window: Window, rgb: Int) {
        val dwm = dwm ?: return
        val handle = HWND(Native.getWindowPointer(window))
        fun set(attribute: Int, value: Int) {
            dwm.DwmSetWindowAttribute(handle, attribute, IntByReference(value).pointer, 4)
        }
        set(DARK_MODE, 1)
        // Windows rengi ters sırada ister: mavi, yeşil, kırmızı.
        set(CAPTION_COLOR, (rgb and 0xFF shl 16) or (rgb and 0xFF00) or (rgb shr 16 and 0xFF))
    }

    enum class MediaKey { TOGGLE, NEXT, PREVIOUS }

    /** Klavyenin ve kulaklığın çal, sonraki, önceki tuşları; pencere arkadayken de çalışır. */
    fun listenKeys(onKey: (MediaKey) -> Unit) {
        if (!Tools.WINDOWS) return
        thread(name = "medya-tuşları", isDaemon = true) {
            val user = User32.INSTANCE
            // Başka uygulama aldıysa sessizce geçilir.
            user.RegisterHotKey(null, 1, 0, VK_PLAY)
            user.RegisterHotKey(null, 2, 0, VK_NEXT)
            user.RegisterHotKey(null, 3, 0, VK_PREVIOUS)
            val message = WinUser.MSG()
            while (user.GetMessage(message, null, 0, 0) > 0) if (message.message == WinUser.WM_HOTKEY) when (message.wParam.toInt()) {
                1 -> onKey(MediaKey.TOGGLE)
                2 -> onKey(MediaKey.NEXT)
                3 -> onKey(MediaKey.PREVIOUS)
            }
        }
    }

    private const val DARK_MODE = 20
    private const val CAPTION_COLOR = 35
    private const val VK_NEXT = 0xB0
    private const val VK_PREVIOUS = 0xB1
    private const val VK_PLAY = 0xB3
}
