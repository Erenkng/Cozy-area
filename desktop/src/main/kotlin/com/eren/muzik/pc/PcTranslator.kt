package com.eren.muzik.pc

import com.eren.muzik.translate.Translator
import java.io.IOException

/** Bilgisayarda internetsiz çeviri yok (Google'ın paketi yalnız Android'de çalışır); çeviri DeepL anahtarıyla yapılır. */
object PcTranslator : Translator {
    override suspend fun languageOf(text: String): String? = null
    override suspend fun missing(from: String, to: String): List<String> = emptyList()
    override suspend fun download(language: String) = Unit
    override suspend fun translate(lines: List<String>, from: String, to: String): List<String> = throw IOException("Bilgisayarda yok")
    override suspend fun downloaded(): List<String> = emptyList()
    override fun all(): List<String> = emptyList()
    override suspend fun delete(language: String) = Unit
}
