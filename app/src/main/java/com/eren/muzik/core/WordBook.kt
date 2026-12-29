package com.eren.muzik.core

/**
 * Bir yığın metnin sözcükleri, her biri bir numara. Yazılan sözcük metinlerle tek tek değil, bir kez bu dağarcıkla
 * karşılaştırılır: binlerce şarkıda ve bütün sözlerinde yazım hatasını hoş görmek ancak böyle çabuk olur.
 */
class WordBook {
    private val ids = HashMap<String, Int>()
    private val words = ArrayList<String>()

    /** [text] [TextKey.norm] edilmiş olmalı. */
    fun line(text: String): IntArray = split(text).let { parts -> IntArray(parts.size) { i -> ids.getOrPut(parts[i]) { words += parts[i]; words.lastIndex } } }

    /** Hangi sözcükler [typed]'a en az [least] kadar benziyor? [last] ise yarım yazılmış olabilir. */
    fun like(typed: String, last: Boolean, least: Double = LIKE): BooleanArray = BooleanArray(words.size) { Likeness.of(typed, words[it], last) >= least }

    companion object {
        const val LIKE = 0.7
        fun split(text: String): List<String> = text.split(' ').filter { it.isNotEmpty() }
    }
}
