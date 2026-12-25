package com.eren.muzik.pc

import com.eren.muzik.dj.DjSpeaker
import com.eren.muzik.pc.audio.Tools
import java.io.IOException
import java.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/**
 * DJ'in sesi: Windows'un kendi Türkçe seslendirmesi (Microsoft Tolga). İnternete çıkmaz. Yüklü değilse DJ konuşmaz,
 * söylediği ekranda yazar.
 */
class PcVoice : DjSpeaker {
    private val turn = Mutex()
    private val _word = MutableStateFlow(0)
    override val word: StateFlow<Int> = _word
    private var process: Process? = null

    override suspend fun ready(): Boolean = turn.withLock { open() != null }

    /** Açık duran seslendirici; her cümlede yeniden kurulmaz. */
    private suspend fun open(): Process? {
        if (!Tools.WINDOWS) return null
        process?.takeIf { it.isAlive }?.let { return it }
        return runInterruptible(Dispatchers.IO) {
            try {
                val script = Base64.getEncoder().encodeToString(SCRIPT.toByteArray(Charsets.UTF_16LE))
                val fresh = ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-EncodedCommand", script).redirectError(ProcessBuilder.Redirect.DISCARD).start()
                if (fresh.inputStream.bufferedReader().let { reader -> readers[fresh] = reader; reader.readLine() } == "var") fresh else null.also { fresh.destroyForcibly() }
            } catch (_: IOException) {
                null
            }
        }.also { process = it }
    }

    private val readers = java.util.WeakHashMap<Process, java.io.BufferedReader>()

    override suspend fun say(text: String): Unit = turn.withLock {
        val voice = open() ?: return@withLock
        _word.value = 0
        val done = withTimeoutOrNull(LONGEST_MS) {
            runInterruptible(Dispatchers.IO) {
                voice.outputStream.write((Base64.getEncoder().encodeToString(text.encodeToByteArray()) + "\n").encodeToByteArray())
                voice.outputStream.flush()
                val lines = readers.getValue(voice)
                while (true) when (lines.readLine()) {
                    null, "bitti" -> break
                    else -> _word.update { it + 1 }
                }
            }
        }
        if (done == null) close()
    }

    fun close() {
        process?.destroyForcibly()
        process = null
    }

    private companion object {
        const val LONGEST_MS = 20_000L

        /** Türkçe ses varsa "var" der; sonra her satırı (Base64) okuyup söyler, her sözcükte ve sonunda bildirir. */
        val SCRIPT = """
            Add-Type -AssemblyName System.Speech
            ${'$'}s = New-Object System.Speech.Synthesis.SpeechSynthesizer
            ${'$'}v = ${'$'}s.GetInstalledVoices() | Where-Object { ${'$'}_.Enabled -and ${'$'}_.VoiceInfo.Culture.TwoLetterISOLanguageName -eq 'tr' } | Select-Object -First 1
            if (-not ${'$'}v) { [Console]::Out.WriteLine('yok'); exit }
            ${'$'}s.SelectVoice(${'$'}v.VoiceInfo.Name)
            [Console]::Out.WriteLine('var')
            while (${'$'}null -ne (${'$'}line = [Console]::In.ReadLine())) {
                ${'$'}text = [Text.Encoding]::UTF8.GetString([Convert]::FromBase64String(${'$'}line))
                ${'$'}p = ${'$'}s.SpeakAsync(${'$'}text)
                ${'$'}last = -1
                while (-not ${'$'}p.IsCompleted) { Start-Sleep -Milliseconds 130; [Console]::Out.WriteLine('.') }
                [Console]::Out.WriteLine('bitti')
            }
        """.trimIndent()
    }
}
