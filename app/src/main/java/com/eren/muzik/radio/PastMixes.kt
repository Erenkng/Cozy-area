package com.eren.muzik.radio

/** Daha önce yapılmış mix. [songId] doluysa o şarkıdan, değilse [search] sözünden. */
data class PastMix(val name: String, val songId: Long? = null, val search: String = name) {
    val seed: RadioSeed get() = songId?.let { RadioSeed.Song(it, name) } ?: RadioSeed.Text(name, search)
}

/** Son mixler tek yazıda durur, en yenisi başta: her satır "şarkı|söz", sekme, ad, sekme, kimlik ya da aranan söz. */
object PastMixes {
    private const val MOST = 14

    fun parse(text: String): List<PastMix> = text.lines().mapNotNull { line ->
        val parts = line.split('\t')
        if (parts.size != 3 || parts[1].isBlank()) return@mapNotNull null
        when (parts[0]) {
            "s" -> parts[2].toLongOrNull()?.let { PastMix(parts[1], it) }
            "t" -> PastMix(parts[1], null, parts[2])
            else -> null
        }
    }

    fun add(text: String, mix: PastMix): String {
        fun clean(part: String) = part.replace(Regex("[\\t\\n\\r]+"), " ").trim()
        return (listOf(mix.copy(name = clean(mix.name), search = clean(mix.search))) + parse(text).filterNot { it.name == clean(mix.name) && it.songId == mix.songId }).take(MOST)
            .joinToString("\n") { if (it.songId != null) "s\t${it.name}\t${it.songId}" else "t\t${it.name}\t${it.search}" }
    }
}
