package com.eren.muzik.dj

import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import android.content.Context
import android.media.AudioAttributes
import android.speech.tts.TextToSpeech
import android.speech.tts.TextToSpeech.Engine
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Konuşan. Testte sahtesi kullanılır. */
interface DjSpeaker {
    /** Türkçe ses var mı? İlk çağrıda motor açılır. */
    suspend fun ready(): Boolean

    /** Söylenen sözcük sayısı; ekrandaki plak bununla kıpırdar. */
    val word: StateFlow<Int>

    /** Cümle bitince ya da iptal edilince döner. */
    suspend fun say(text: String)
}

/** Telefonun kendi seslendirmesi. Yalnız internetsiz çalışan Türkçe ses: söylenen hiçbir şey dışarı gitmez. */
class DjVoice(private val context: Context) : DjSpeaker {
    private val turn = Mutex()
    private var engine: TextToSpeech? = null
    private var voice: Voice? = null
    private val _word = MutableStateFlow(0)
    override val word: StateFlow<Int> = _word

    override suspend fun ready(): Boolean = turn.withLock { withContext(Dispatchers.Main) { voice() != null } }

    private suspend fun voice(): Voice? {
        voice?.let { return it }
        val tts = engine ?: run {
            val opened = CompletableDeferred<Boolean>()
            val made = TextToSpeech(context) { opened.complete(it == TextToSpeech.SUCCESS) }
            if (withTimeoutOrNull(OPEN_MS) { opened.await() } != true) {
                made.shutdown()
                return null
            }
            made.also { engine = it }
        }
        // Ses paketi sonradan yüklenmiş olabilir; bulunana dek her seferinde bakılır.
        return tts.voices.orEmpty().filter { it.locale.language == "tr" && !it.isNetworkConnectionRequired && Engine.KEY_FEATURE_NOT_INSTALLED !in it.features }.maxByOrNull { it.quality }?.also { found ->
            tts.voice = found
            tts.setSpeechRate(1.02f)
            tts.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            voice = found
        }
    }

    override suspend fun say(text: String) = turn.withLock {
        withContext(Dispatchers.Main) {
            if (voice() == null) return@withContext
            val tts = engine ?: return@withContext
            val done = CompletableDeferred<Unit>()
            tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) = Unit
                override fun onRangeStart(id: String?, start: Int, end: Int, frame: Int) { _word.update { it + 1 } }
                override fun onDone(id: String?) { done.complete(Unit) }
                override fun onStop(id: String?, interrupted: Boolean) { done.complete(Unit) }
                @Deprecated("Android çağırmıyor, ama soyut")
                override fun onError(id: String?) { done.complete(Unit) }
                override fun onError(id: String?, code: Int) { done.complete(Unit) }
            })
            try {
                if (tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "dj") == TextToSpeech.SUCCESS) withTimeoutOrNull(LONGEST_MS) { done.await() }
            } finally {
                tts.stop()
            }
        }
        Unit
    }

    private companion object {
        const val OPEN_MS = 6_000L
        const val LONGEST_MS = 20_000L
    }
}
