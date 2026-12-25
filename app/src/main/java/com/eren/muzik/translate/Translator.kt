package com.eren.muzik.translate

import java.io.IOException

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
