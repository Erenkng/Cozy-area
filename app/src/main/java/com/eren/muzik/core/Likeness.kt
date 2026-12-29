package com.eren.muzik.core

import kotlin.math.abs

/** İki sözcük birbirine ne kadar benziyor; ikisi de [TextKey.norm] edilmiş olmalı. */
object Likeness {
    /** 1 aynı, 0,9 başı tutuyor, 0,75 bir iki harf farklı, 0 başka. Yarım yazılmış olabilen yalnız son sözcüktür. */
    fun of(typed: String, word: String, last: Boolean): Double = when {
        typed == word -> 1.0
        word.startsWith(typed) && (last || typed.length >= 3) -> 0.9
        typed.length < 4 && !(typed.length == 3 && word.length == 3) -> 0.0
        else -> {
            val far = distance(typed, word)
            val near = distance(typed, word.take(typed.length))
            val most = if (typed.length >= 8) 2 else 1
            if (typed.length == 3) (if (far == 1 && typed[0] == word[0]) 0.72 else 0.0) else if (far <= most) 0.78 else if (last && near <= most && typed.length >= 5) 0.72 else 0.0
        }
    }

    /** Harf farkı; yan yana iki harfin yer değiştirmesi tek sayılır. İkiden çoğu önemsizdir. */
    fun distance(a: String, b: String): Int {
        if (abs(a.length - b.length) > 2) return 3
        val d = Array(a.length + 1) { i -> IntArray(b.length + 1) { j -> if (i == 0) j else if (j == 0) i else 0 } }
        for (i in 1..a.length) for (j in 1..b.length) {
            d[i][j] = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) d[i][j] = minOf(d[i][j], d[i - 2][j - 2] + 1)
        }
        return d[a.length][b.length]
    }
}
