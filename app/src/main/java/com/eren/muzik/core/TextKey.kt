package com.eren.muzik.core

import java.text.Normalizer
import java.util.Locale

/** Arama anahtarı: "IŞIK", "ışık" ve "isik" aynı anahtarı verir. Kaynak: docs/ornek/TextRules.java. */
object TextKey {
    private val MARKS = Regex("\\p{Mn}+")
    private val SEPARATORS = Regex("[^\\p{L}\\p{N}]+")

    fun norm(text: String): String {
        val lower = text.replace('İ', 'i').replace('I', 'ı').lowercase(Locale.ROOT)
        return Normalizer.normalize(lower, Normalizer.Form.NFD)
            .replace(MARKS, "")
            .replace('ı', 'i')
            .replace(SEPARATORS, " ")
            .trim()
    }

    /** FTS sorgusu: her sözcük ön ek olarak aranır. Aranacak harf yoksa null. */
    fun ftsQuery(text: String): String? =
        norm(text).split(' ').filter { it.isNotEmpty() }.joinToString(" ") { "$it*" }.ifEmpty { null }
}
