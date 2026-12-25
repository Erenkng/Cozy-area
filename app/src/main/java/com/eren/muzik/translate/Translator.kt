package com.eren.muzik.translate

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.content.Context
import com.google.android.gms.tasks.Task
import com.google.mlkit.common.MlKit
import com.google.mlkit.common.MlKitException
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Telefonda, internetsiz çeviri. Diller iki harfli kodla ("tr"). Olmazsa IOException. */
interface Translator {
    /** Metnin dili; anlaşılmıyorsa ya da çevrilemeyen bir dilse null. */
    suspend fun languageOf(text: String): String?

    /** Bu çeviri için henüz inmemiş diller. */
    suspend fun missing(from: String, to: String): List<String>
    suspend fun download(language: String)
    suspend fun translate(lines: List<String>, from: String, to: String): List<String>
    suspend fun downloaded(): List<String>

    /** İndirilebilen bütün diller. */
    fun all(): List<String>
    suspend fun delete(language: String)
}

/**
 * Google ML Kit. Metin telefondan çıkmaz; yalnız dil paketleri bir kez iner. Kütüphanenin istatistik gönderen
 * servisleri AndroidManifest'te çıkarıldı. İlk kullanımda, arka planda kurulur; ne açılışı ne şarkı geçişini yavaşlatır.
 */
class MlKitTranslator(context: Context) : Translator {
    private val models by lazy {
        MlKit.initialize(context)
        RemoteModelManager.getInstance()
    }
    private val identifier by lazy {
        models
        LanguageIdentification.getClient()
    }

    override suspend fun languageOf(text: String): String? = background {
        identifier.identifyLanguage(text.take(2_000)).await().takeIf { it != "und" }?.let(TranslateLanguage::fromLanguageTag)
    }

    override suspend fun missing(from: String, to: String): List<String> {
        val have = downloaded()
        // Her çeviri İngilizce üzerinden geçer; İngilizce kütüphaneyle gelir.
        return listOf(from, to).distinct().filter { it != TranslateLanguage.ENGLISH && it !in have }
    }

    override suspend fun download(language: String) = background<Unit> {
        models.download(TranslateRemoteModel.Builder(language).build(), DownloadConditions.Builder().build()).await()
    }

    override suspend fun translate(lines: List<String>, from: String, to: String): List<String> = background {
        models
        val client = Translation.getClient(TranslatorOptions.Builder().setSourceLanguage(from).setTargetLanguage(to).build())
        client.use { translator ->
            // Nakarat bir kez çevrilir.
            val done = HashMap<String, String>()
            lines.map { line -> if (line.isBlank()) "" else done.getOrPut(line) { translator.translate(line).await() } }
        }
    }

    override suspend fun downloaded(): List<String> = background {
        models.getDownloadedModels(TranslateRemoteModel::class.java).await().map { it.language }.filter { it != TranslateLanguage.ENGLISH }
    }

    override fun all(): List<String> = TranslateLanguage.getAllLanguages().filter { it != TranslateLanguage.ENGLISH }

    override suspend fun delete(language: String) = background<Unit> {
        models.deleteDownloadedModel(TranslateRemoteModel.Builder(language).build()).await()
    }

    private suspend fun <T> background(work: suspend () -> T): T = withContext(Dispatchers.Default) { work() }

    private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { waiting ->
        // Sonuç ana iş parçacığına uğramadan döner.
        addOnCompleteListener(Runnable::run) { task ->
            val error = task.exception
            when {
                task.isCanceled -> waiting.cancel()
                error is MlKitException -> waiting.resumeWithException(IOException("Çeviri olmadı: ${error.errorCode}"))
                error != null -> waiting.resumeWithException(IOException("Çeviri olmadı"))
                else -> waiting.resume(task.result)
            }
        }
    }
}
