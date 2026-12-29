package com.eren.muzik.dj

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.ModelDownloadListener
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Sesle istemenin hali. */
sealed interface Hearing {
    data object Idle : Hearing

    /** Dinliyor; [text] şimdiye dek anlaşılan. */
    data class Listening(val text: String = "") : Hearing

    /** Türkçe konuşma paketi iniyor; yüzdesi biliniyorsa [percent]. */
    data class Fetching(val percent: Int? = null) : Hearing
    data class Failed(val why: Why) : Hearing

    enum class Why {
        /** Telefonda internetsiz tanıma ya da Türkçesi yok. */
        MISSING,

        /** Bir şey duyulmadı ya da anlaşılmadı. */
        SILENCE,
    }
}

/**
 * DJ'e sesle istek. Yalnız telefonun kendi, internetsiz konuşma tanıması kullanılır: ses telefondan çıkmaz, saklanmaz.
 * Mikrofon ancak düğmeye basılınca açılır, susunca kapanır. Bütün çağrılar ana iş parçacığındandır.
 */
class DjEars(private val context: Context) {
    private val _state = MutableStateFlow<Hearing>(Hearing.Idle)
    val state: StateFlow<Hearing> = _state
    private var recognizer: SpeechRecognizer? = null
    val allowed get() = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private val ask = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_LANGUAGE, LANGUAGE)
        .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true).putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)

    /** [onHeard] söylenen, bir kez. */
    fun listen(onHeard: (String) -> Unit) {
        stop()
        if (!allowed) return
        if (!SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) return fail(Hearing.Why.MISSING)
        val ears = SpeechRecognizer.createOnDeviceSpeechRecognizer(context).also { recognizer = it }
        _state.value = Hearing.Listening()
        ears.checkRecognitionSupport(ask, context.mainExecutor, object : RecognitionSupportCallback {
            override fun onSupportResult(support: RecognitionSupport) {
                if (ears !== recognizer) return
                fun List<String>.turkish() = any { it.startsWith("tr") }
                when {
                    support.installedOnDeviceLanguages.turkish() -> start(ears, onHeard)
                    support.supportedOnDeviceLanguages.turkish() || support.pendingOnDeviceLanguages.turkish() -> fetch(ears, onHeard)
                    else -> fail(Hearing.Why.MISSING)
                }
            }

            // Bazı telefonlar neyi desteklediğini söylemez; denenir, olmazsa hata gelir.
            override fun onError(error: Int) { if (ears === recognizer) start(ears, onHeard) }
        })
    }

    private fun fetch(ears: SpeechRecognizer, onHeard: (String) -> Unit) {
        _state.value = Hearing.Fetching()
        ears.triggerModelDownload(ask, context.mainExecutor, object : ModelDownloadListener {
            override fun onProgress(completedPercent: Int) { if (ears === recognizer) _state.value = Hearing.Fetching(completedPercent) }
            override fun onSuccess() { if (ears === recognizer) start(ears, onHeard) }

            // İndirme sıraya alındı; ne zaman biteceği belli değil, sonra yeniden denenir.
            override fun onScheduled() = Unit
            override fun onError(error: Int) { if (ears === recognizer) fail(Hearing.Why.MISSING) }
        })
    }

    private fun start(ears: SpeechRecognizer, onHeard: (String) -> Unit) {
        _state.value = Hearing.Listening()
        ears.setRecognitionListener(object : RecognitionListener {
            override fun onPartialResults(results: Bundle) { if (ears === recognizer) results.best()?.let { _state.value = Hearing.Listening(it) } }
            override fun onResults(results: Bundle) {
                if (ears !== recognizer) return
                val said = results.best()
                stop()
                if (said == null) _state.value = Hearing.Failed(Hearing.Why.SILENCE) else onHeard(said)
            }

            override fun onError(error: Int) {
                if (ears !== recognizer) return
                fail(if (error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED || error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE) Hearing.Why.MISSING else Hearing.Why.SILENCE)
            }

            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
        ears.startListening(ask)
    }

    private fun Bundle.best() = getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }

    private fun fail(why: Hearing.Why) {
        stop()
        _state.value = Hearing.Failed(why)
    }

    fun stop() {
        recognizer?.destroy()
        recognizer = null
        _state.value = Hearing.Idle
    }

    private companion object {
        const val LANGUAGE = "tr-TR"
    }
}
