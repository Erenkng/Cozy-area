package com.eren.muzik.translate

/** Birden çok dilde söylenen şarkıda her satırın dili. */
object LineLanguages {
    /**
     * [guesses] satır satır tahmin (kısa ya da belirsizse null), [main] sözün tamamının dili. Kısa satırda tahmin
     * yanılabilir; bu yüzden bir dil ancak en az üç ayrı satırda ya da sözün altıda birinde geçiyorsa gerçek sayılır.
     * Belirsiz satır bir öncekinin dilindedir.
     */
    fun assign(lines: List<String>, guesses: List<String?>, main: String?): List<String?> {
        val total = lines.sumOf { it.length }.coerceAtLeast(1)
        val real = lines.indices.filter { lines[it].isNotBlank() && guesses[it] != null }.groupBy { guesses[it]!! }.filter { (language, at) ->
            language == main || at.distinctBy { lines[it].trim().lowercase() }.size >= 3 || at.sumOf { lines[it].length } * 6 >= total
        }
        val common = main ?: real.maxByOrNull { (_, at) -> at.sumOf { lines[it].length } }?.key
        var last = common
        return lines.mapIndexed { i, line ->
            if (line.isBlank()) return@mapIndexed null
            (guesses[i]?.takeIf { it in real } ?: last).also { last = it }
        }
    }
}
