package com.eren.muzik.stream

import com.eren.muzik.core.Likeness
import com.eren.muzik.core.TextKey
import com.eren.muzik.core.TitleRules
import com.eren.muzik.core.WordBook
import com.eren.muzik.data.CatalogTrack
import com.eren.muzik.youtube.YouTubeVideo
import kotlin.math.abs

/** Ekrandaki bütün çevrimiçi satırlar aynı türdendir; katalog şarkısının kimliği "deezer/123" biçimindedir. */
fun CatalogTrack.toVideo() = YouTubeVideo(key, title, artist, coverUrl, durationMs.takeIf { it > 0 }, album = album)

/** Katalog sonuçlarıyla YouTube'dakileri tek listede birleştirir ve arananı başa getirir; aynı şarkı iki kez görünmez. */
object SearchBlend {
    /** Sıra kataloğunkine bırakılmaz: ne kadar tuttuğu, ne kadar dinlendiği ve aslı olup olmadığı burada tartılır. */
    fun merge(query: String, tracks: List<CatalogTrack>, videos: List<YouTubeVideo>, taste: SearchTaste = SearchTaste()): List<YouTubeVideo> = rank(query, tracks, videos, taste).map { it.video }

    /** Puanlarıyla; en iyi sonuç telefondakilerle bununla yarışır. */
    fun rank(query: String, tracks: List<CatalogTrack>, videos: List<YouTubeVideo>, taste: SearchTaste = SearchTaste()): List<Ranked> {
        val catalog = tracks.map { it.toVideo() }
        val fresh = videos.filter { video -> video.available && catalog.none { same(it, video) } }
        val ranked = (tracks.mapIndexed { i, one -> Ranked(catalog[i], SearchRank.score(query, one.title, one.artist, if (one.rank == 0) 0.35 else one.rank / 1_000_000.0, i).liked(taste.bonus(one.title, one.artist)), one) } +
            // Dinlenmesi bilinmez; adı tam tutan video yine de alakasız şarkının önündedir.
            fresh.mapIndexed { i, one -> TitleRules.split(one.title, one.channel.orEmpty()).let { Ranked(one, SearchRank.score(query, it.title, it.artist, 0.30, i, one.title).liked(taste.bonus(it.title, it.artist)), null) } })
            .sortedByDescending { it.score.total }.distinctBy { it.video.id }
            // Aynı kaydın başka albümdeki eşi; en çok dinleneni kalır.
            .distinctBy { one -> one.track?.let { "${TextKey.norm(it.title)}|${TextKey.norm(it.artist)}|${it.durationMs / 6_000}" } ?: one.video.id }
        val (matching, rest) = ranked.partition { it.score.whole }
        // Şarkının adı değil sözü yazılmış: hiçbir ad tutmaz. O zaman katalogun benzer adları değil, YouTube'un bulduğu sıra doğrudur.
        if (matching.isEmpty() && fresh.isNotEmpty() && spoken(query, ranked)) {
            val order = fresh.mapIndexed { i, one -> one.id to i }.toMap()
            return ranked.sortedBy { order[it.video.id] ?: (order.size + 1) }
        }
        // Katalog yazım hatasını düzeltmek için benzer adlar da verir; doğrusu varken onlara gerek yok.
        return if (matching.size >= 3) matching else matching + rest
    }

    /** Yazılan bir şarkı sözüne mi benziyor: en az üç sözcük ve hiçbir sonucun adı yarısını bile karşılamıyor. */
    fun spoken(query: String, ranked: List<Ranked>): Boolean = WordBook.split(TextKey.norm(query)).size >= 3 && ranked.none { it.score.whole || it.score.cover > 0.6 }

    private fun SearchRank.Score.liked(bonus: Double) = if (whole) copy(total = total + bonus) else this

    class Ranked(val video: YouTubeVideo, val score: SearchRank.Score, val track: CatalogTrack?)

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
    data class Score(val total: Double, val whole: Boolean, val exact: Boolean, /** Sözcüklerin ne kadarı tuttu, 0-1. */ val cover: Double = 0.0)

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
        return Score(total, words.indices.all { maxOf(inSinger[it], inTitle[it]) >= 0.7 }, exact, cover)
    }

    /** Yazılan, bu adın kendisi mi? Son sözcüğü yarım olabilir. */
    fun names(query: String, name: String): Boolean = TextKey.norm(name).isNotEmpty() && likeWords(WordBook.split(TextKey.norm(query)), TextKey.norm(name))

    private fun likeWords(words: List<String>, name: String): Boolean {
        val own = name.split(' ')
        return own.size == words.size && own.indices.all { likeness(words[it], own[it], it == own.lastIndex) >= 0.7 } || words.joinToString("") == name.replace(" ", "")
    }

    internal fun likeness(typed: String, word: String, last: Boolean): Double = Likeness.of(typed, word, last)
    internal fun distance(a: String, b: String): Int = Likeness.distance(a, b)
}
