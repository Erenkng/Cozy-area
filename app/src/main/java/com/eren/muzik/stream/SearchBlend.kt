package com.eren.muzik.stream

import com.eren.muzik.core.TextKey
import com.eren.muzik.core.TitleRules
import com.eren.muzik.data.CatalogTrack
import com.eren.muzik.youtube.YouTubeVideo
import kotlin.math.abs

/** Ekrandaki bütün çevrimiçi satırlar aynı türdendir; katalog şarkısının kimliği "deezer/123" biçimindedir. */
fun CatalogTrack.toVideo() = YouTubeVideo(key, title, artist, coverUrl, durationMs.takeIf { it > 0 }, album = album)

/** Katalog sonuçlarıyla YouTube'dakileri tek listede birleştirir ve arananı başa getirir; aynı şarkı iki kez görünmez. */
object SearchBlend {
    /** Sıra kataloğunkine bırakılmaz: ne kadar tuttuğu, ne kadar dinlendiği ve aslı olup olmadığı burada tartılır. */
    fun merge(query: String, tracks: List<CatalogTrack>, videos: List<YouTubeVideo>): List<YouTubeVideo> {
        val catalog = tracks.map { it.toVideo() }
        val fresh = videos.filter { video -> video.available && catalog.none { same(it, video) } }
        val ranked = (tracks.mapIndexed { i, one -> Ranked(catalog[i], SearchRank.score(query, one.title, one.artist, if (one.rank == 0) 0.35 else one.rank / 1_000_000.0, i), one) } +
            // Dinlenmesi bilinmez; adı tam tutan video yine de alakasız şarkının önündedir.
            fresh.mapIndexed { i, one -> TitleRules.split(one.title, one.channel.orEmpty()).let { Ranked(one, SearchRank.score(query, it.title, it.artist, 0.30, i, one.title), null) } })
            .sortedByDescending { it.score.total }.distinctBy { it.video.id }
            // Aynı kaydın başka albümdeki eşi; en çok dinleneni kalır.
            .distinctBy { one -> one.track?.let { "${TextKey.norm(it.title)}|${TextKey.norm(it.artist)}|${it.durationMs / 6_000}" } ?: one.video.id }
        val (matching, rest) = ranked.partition { it.score.whole }
        // Katalog yazım hatasını düzeltmek için benzer adlar da verir; doğrusu varken onlara gerek yok.
        return (if (matching.size >= 3) matching else matching + rest).map { it.video }
    }

    private class Ranked(val video: YouTubeVideo, val score: SearchRank.Score, val track: CatalogTrack?)

    /** Aranan her sözcük adda ya da sanatçıda geçiyor mu? Yazarken son sözcük yarım olabilir: başlangıcı yeter. */
    fun matches(query: String, vararg texts: String?): Boolean {
        val text = " ${TextKey.norm(texts.filterNotNull().joinToString(" "))}"
        return TextKey.norm(query).split(' ').filter { it.isNotEmpty() }.all { " $it" in text }
    }

    private fun same(track: YouTubeVideo, video: YouTubeVideo): Boolean {
        val names = TitleRules.split(video.title, video.channel.orEmpty())
        if (TextKey.norm(names.title) != TextKey.norm(track.title)) return false
        val artist = TextKey.norm(track.channel.orEmpty())
        val fits = artist in TextKey.norm("${names.artist} ${video.channel.orEmpty()}") || TextKey.norm(names.artist) in artist
        val gap = abs((track.durationMs ?: 0) - (video.durationMs ?: 0))
        // Canlı ya da uzatılmış sürüm ayrı şarkıdır.
        return fits && (track.durationMs == null || video.durationMs == null || gap < 30_000)
    }
}

/** Bir sonucun arananla ne kadar tuttuğu. */
object SearchRank {
    /** [whole] aranan her sözcük bir yerde geçiyor; [exact] şarkının ya da sanatçının adı tam o. */
    data class Score(val total: Double, val whole: Boolean, val exact: Boolean)

    /** Şarkının kendisi olmayanlar: biri açıkça yazmadıkça aşağıda kalır. */
    private val COPIES = listOf("karaoke", "instrumental", "enstrumantal", "emulation", "originally performed", "made famous", "tribute", "lullaby", "in the style of", "ringtone", "8 bit", "16 bit", "music box", "tabata", "workout", "nightcore", "backing track", "cover version", "as made", "piano version", "ninni")
    private val VERSIONS = listOf("live", "canli", "konser", "remix", "mix", "edit", "acoustic", "akustik", "sped up", "slowed", "speed up", "demo", "version", "versiyon", "remaster", "remastered", "reverb", "extended", "a cappella", "acapella", "radio", "lyrics", "8d", "hour", "saat")
    private val ASIDE_PLAIN = listOf(" feat ", " ft ", " with ")
    private val ASIDE = Regex("\\s*[(\\[].*?[)\\]]|\\s+-\\s+.*$|\\s+(feat|ft)\\.? .*$", RegexOption.IGNORE_CASE)

    /** [fame] ne kadar dinlendiği, 0-1. [place] kataloğun verdiği sıra. [full] adın ayıklanmamış hali. */
    fun score(query: String, title: String, artist: String, fame: Double, place: Int = 0, full: String = title): Score {
        val words = TextKey.norm(query).split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty()) return Score(0.0, whole = false, exact = false)
        val whole = TextKey.norm(full)
        val name = TextKey.norm(title.replace(ASIDE, "").ifBlank { title })
        val names = whole.split(' ')
        val singer = TextKey.norm(artist).split(' ').filter { it.isNotEmpty() }
        fun close(word: String, last: Boolean, among: List<String>) = among.maxOfOrNull { likeness(word, it, last) } ?: 0.0
        val inSinger = words.mapIndexed { i, word -> close(word, i == words.lastIndex, singer) }
        val inTitle = words.mapIndexed { i, word -> close(word, i == words.lastIndex, names) }
        val cover = words.indices.sumOf { maxOf(inSinger[it], inTitle[it]) } / words.size
        // Sanatçının adına düşenler çıkınca kalan, şarkının adı mı?
        val rest = words.filterIndexed { i, _ -> inSinger[i] < 0.7 || inTitle[i] > inSinger[i] }
        // Yalnız sanatçının adı yazılmış: onun şarkıları, adı böyle olan bir şarkıyla en az aynı yerden yarışır.
        val person = likeWords(words, singer.joinToString(" "))
        val named = likeWords(words, name) || rest.isNotEmpty() && rest.size < words.size && likeWords(rest, name)
        val exact = named || person
        val known = singer.count { part -> words.withIndex().any { (i, word) -> likeness(word, part, i == words.lastIndex) >= 0.7 } } / singer.size.coerceAtLeast(1).toDouble()
        val asked = " ${words.joinToString(" ")} "
        val all = " $whole ${TextKey.norm(artist)} "
        var total = 100 * cover + (if (named) 34.0 else if (person) 34 * minOf(1.0, fame / 0.25) else 0.0) + 14 * known * (if (person && !named) minOf(1.0, fame / 0.25) else 1.0) + 46 * fame.coerceIn(0.0, 1.0) - 0.25 * place
        // "Nobody" yazana önce "Nobody", sonra "Nobody (Make Me Feel)".
        if (named && TextKey.norm(title) != name && ASIDE_PLAIN.none { it in " ${TextKey.norm(title)} " }) total -= 6
        if (COPIES.any { " $it " in all && " $it " !in asked }) total -= 60
        if (VERSIONS.any { " $it " in " $whole " && " $it " !in asked }) total -= 13
        return Score(total, words.indices.all { maxOf(inSinger[it], inTitle[it]) >= 0.7 }, exact)
    }

    private fun likeWords(words: List<String>, name: String): Boolean {
        val own = name.split(' ')
        return own.size == words.size && own.indices.all { likeness(words[it], own[it], it == own.lastIndex) >= 0.7 } || words.joinToString("") == name.replace(" ", "")
    }

    /** 1 aynı, 0,9 başı tutuyor, 0,75 bir iki harf farklı, 0 başka. Yarım yazılmış olabilen yalnız son sözcüktür. */
    internal fun likeness(typed: String, word: String, last: Boolean): Double = when {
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
    internal fun distance(a: String, b: String): Int {
        if (abs(a.length - b.length) > 2) return 3
        val d = Array(a.length + 1) { i -> IntArray(b.length + 1) { j -> if (i == 0) j else if (j == 0) i else 0 } }
        for (i in 1..a.length) for (j in 1..b.length) {
            d[i][j] = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) d[i][j] = minOf(d[i][j], d[i - 2][j - 2] + 1)
        }
        return d[a.length][b.length]
    }
}
