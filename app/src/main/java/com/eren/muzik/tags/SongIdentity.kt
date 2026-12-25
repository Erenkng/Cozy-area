package com.eren.muzik.tags

import com.eren.muzik.core.TextKey
import com.eren.muzik.core.TitleRules
import com.eren.muzik.data.CatalogTrack
import com.eren.muzik.data.TagTarget
import kotlin.math.abs

/**
 * İnternetten inmiş dosyanın gerçek sanatçısı ve adı. Etikete körü körüne inanılmaz: orada çoğu kez videoyu yükleyen
 * kanal yazar ("Torrin Anderson"), sanatçı ise adın içindedir ("And One - Up & Down"). Ad olası bütün biçimlerde
 * okunur, her okuma katalogla sınanır; kazanan, yazının en çoğunu açıklayan ve süresi tutan şarkıdır. Hiçbiri yeterince
 * açıklamıyorsa cevap yoktur: yanlış etiket, eksik etiketten kötüdür.
 */
object SongIdentity {
    data class Guess(val artist: String?, val title: String)

    /** [track] katalogdaki karşılığı; [artist] ve [title] gösterilecek adlar. [sameLength] süre de tutuyor, albümü ve kapağı da onundur. */
    data class Match(val track: CatalogTrack, val artist: String, val title: String, val sameLength: Boolean)

    private fun rule(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)
    private val TRACK_NUMBER = Regex("^\\s*\\d{1,3}\\s*(?:[-–.]\\s+|\\)\\s*|\\.(?=\\p{L}))(?=.*\\p{L})")
    private val VIDEO_ID = Regex("\\s*[\\[(](?=[A-Za-z0-9_-]*[0-9A-Z_-])[A-Za-z0-9_-]{11}[])]\\s*$")
    private val BRACKETS = Regex("\\s*[(\\[{]([^)\\]}]*)[)\\]}]")
    private val DASH = Regex("\\s+[-–—~]+\\s+|\\s*[|•／]\\s*|\\s+//\\s+|:\\s+")
    private val TIGHT = Regex("(?<=[\\p{L}\\p{N}.)])[-–](?=[\\p{L}\\p{N}(])")
    private val QUOTED = Regex("^(.+?)\\s*[\"“”«»„]([^\"“”«»„]+)[\"“”«»„]")
    private val BY = Regex("^(.+?)\\s+by\\s+(.+)$", RegexOption.IGNORE_CASE)
    private val GUESTS = rule("(?:\\s+|\\s*[(\\[]\\s*)(?:feat\\.?|ft\\.?|featuring)\\s+([^)\\]]+)[)\\]]?")
    private val JOINERS = rule("\\s*[,&/;]\\s*|\\s+(?:x|and|ve|with|feat\\.?|ft\\.?)\\s+")
    private val CHANNEL = rule("\\s*-\\s*Topic$|\\s*VEVO$|\\s+(?:Official|Resmi|Music|TV|Channel|Müzik)$")

    /** Şarkıyı anlatmayan sözcükler; açıklanmasa da olur. */
    private val NOISE = ("official offical video audio music lyric lyrics hd hq uhd 4k 8k 1080p 720p 60fps mv clip klip klibi resmi sarki sozleri sozu soz videosu muzik orijinal original " +
        "visualizer visualiser officiel videoclip remaster remastered remasterd album single version versiyon stereo mono with letra letras tekst full high quality yuksek kalite kbps 320 128 flac mp3 m4a " +
        "topic vevo new yeni ft feat featuring cd rip explicit clean prod the greatest hits best of ost soundtrack").split(' ').toSet()

    /** Bunlar şarkının başka bir kaydıdır: sanatçısı ve albümü asıl kayıttan alınmaz. */
    private val OTHER_SINGER = rule("(?<!\\p{L})(cover|karaoke|nightcore|tribute|parodi|parody|piano version|instrumental|enstrümantal|8d audio|mashup)(?!\\p{L})")

    /** Adda kalması gereken ekler. */
    private val KEPT = rule("(?<!\\p{L})(live|canlı|canli|akustik|acoustic|remix|mix|edit|demo|unplugged|sped up|slowed|reverb|session|konser|instrumental|enstrümantal|cover|karaoke|nightcore)(?!\\p{L})")

    private fun key(text: String) = TextKey.norm(text.replace('ø', 'o').replace('Ø', 'O').replace("ß", "ss").replace('đ', 'd').replace('ł', 'l'))
    private fun base(title: String) = title.replace(BRACKETS, " ").replace(rule("\\s+-\\s+(?:.*(?:remaster|version|edit|mix|live|mono|stereo)\\S*.*)$"), "").trim().ifEmpty { title }

    /** Sıra numarası, video kimliği, alt çizgi ve süs ekleri atılmış yazı. */
    fun tidy(text: String): String {
        val spaced = if (' ' in text.trim()) text else text.replace('_', ' ')
        val plain = spaced.replace(VIDEO_ID, "").replace(TRACK_NUMBER, "")
        val cleaned = plain.replace(BRACKETS) { found ->
            val words = key(found.groupValues[1]).split(' ')
            if (words.all { it in NOISE || it.length == 4 && it.toIntOrNull() in 1900..2099 } && !KEPT.containsMatchIn(found.value)) "" else found.value
        }
        // Sonda parantezsiz duran "official video HD lyrics".
        val words = cleaned.trim().split(Regex("\\s+")).toMutableList()
        val floor = 1
        while (words.size > floor && (key(words.last()).isEmpty() || key(words.last()) in TAIL)) {
            words.removeAt(words.lastIndex)
            if (words.size > floor && key(words.last()) == "with") words.removeAt(words.lastIndex)
        }
        return TitleRules.clean(words.joinToString(" ")).trim(' ', '-', '–', '|', '_', ',').ifEmpty { text.trim() }
    }

    private val TAIL = "official video audio lyric lyrics hd hq 4k mv clip klip klibi resmi sozleri videosu visualizer officiel".split(' ').toSet()

    /** Kanal adının süsü atılmış hali: "MaviKediVEVO" → "MaviKedi", "Mavi Kedi - Topic" → "Mavi Kedi". */
    fun owner(artist: String?): String? = artist?.let { CHANNEL.replace(it, "").trim().ifEmpty { it } }

    /** Yazının bütün okunuşları; en olası önce. */
    fun guesses(title: String, artist: String?): List<Guess> {
        val text = tidy(title)
        val owner = owner(artist)
        val out = LinkedHashSet<Guess>()
        fun add(who: String?, what: String) {
            val name = what.trim(' ', '"', '“', '”', '-')
            if (name.any(Char::isLetterOrDigit) && (who == null || who.any(Char::isLetterOrDigit))) out += Guess(who?.trim(' ', '"', '“', '”', '-'), name)
        }
        var parts = text.split(DASH).filter { it.any(Char::isLetterOrDigit) }
        if (parts.size < 2) QUOTED.find(text)?.let { add(it.groupValues[1], it.groupValues[2]) }
        if (parts.size < 2) TIGHT.split(text).takeIf { it.size == 2 }?.let { parts = it }
        when {
            parts.size == 2 -> { add(parts[0], parts[1]); add(parts[1], parts[0]) }
            parts.size > 2 -> {
                add(parts[0], parts.last()); add(parts[0], parts[1]); add(parts.last(), parts[0]); add(parts[1], parts.last()); add(parts[0], parts.drop(1).joinToString(" - "))
            }
        }
        BY.find(text)?.let { add(it.groupValues[2], it.groupValues[1]) }
        if (owner != null) add(owner, text)
        add(null, text)
        return out.toList()
    }

    /** Katalogda aranacaklar, en umutlu önce. İlki tutarsa ötekilere bakılmaz. */
    fun queries(song: TagTarget): List<String> {
        val text = tidy(song.titleRaw.ifEmpty { song.title }).let { raw -> if (key(raw).length >= key(song.title).length) raw else tidy(song.title) }
        val owner = owner(song.artist)
        val plain = text.replace(GUESTS, " ")
        val parts = plain.split(DASH).filter { it.isNotBlank() }
        val bare = base(plain)
        val named = owner != null && key(owner).replace(" ", "") !in key(plain).replace(" ", "")
        // "m.A.A.d city" tek sözcüktür.
        fun words(text: String) = text.replace(Regex("(?<=(?<!\\p{L})\\p{L})\\.(?=\\p{L}(?!\\p{L}))"), "").replace(Regex("[_\\-–—.,()\\[\\]{}|\"“”«»•:;!?~/]+"), " ").replace(Regex("\\s+"), " ").trim()
        return buildList {
            if (parts.size < 2 && named) add("$owner $bare")
            add(words(bare))
            if (parts.size > 2) add(words("${parts.first()} ${parts.last()}"))
            BY.find(bare)?.let { add(words("${it.groupValues[2]} ${it.groupValues[1]}")) }
            if (parts.size >= 2 && named) add(words("$owner $bare"))
            if (parts.size >= 2) add(words("${base(parts[1])} ${base(parts[0])}"))
        }.map(::words).filter { it.length >= 3 }.distinctBy(::key).take(4)
    }

    /** [found] içinden doğru olan; emin olunamazsa null. */
    fun pick(song: TagTarget, found: List<CatalogTrack>): Match? {
        val text = tidy(song.titleRaw.ifEmpty { song.title }).let { raw -> if (key(raw).length >= key(song.title).length) raw else tidy(song.title) }
        if (OTHER_SINGER.containsMatchIn(text)) return null
        val owner = owner(song.artist)
        val ownerKey = owner?.let(::key).orEmpty()
        val spoken = " ${key(text)} "
        val joined = spoken.replace(" ", "")
        val guesses = guesses(text, song.artist)
        val ranked = found.mapNotNull { track ->
            val names = names(track.artist)
            // Sanatçı yazıda mı, etikette mi?
            val inText = names.filter { says(spoken, joined, it) }.maxByOrNull { it.length }
            val inTag = ownerKey.isNotEmpty() && names.any { it == ownerKey || it.replace(" ", "") == ownerKey.replace(" ", "") || like(it, ownerKey) >= 0.9 }
            val name = key(base(track.title))
            if (name.isEmpty()) return@mapNotNull null
            val away = abs(track.durationMs - song.durationMs)
            // Sanatçının sözcükleri adınkilerle örtüşebilir ("Queen - Killer Queen"); ikisi ayrı ayrı bulunmalı.
            val rest = if (inText != null && !inTag) without(spoken, inText) else spoken
            val titled = says(rest, rest.replace(" ", ""), name) || guesses.any { like(key(base(it.title)), name) >= 0.88 }
            if (!titled) return@mapNotNull null
            val whole = spoken.trim().split(' ')
            val told = (name.split(' ') + key(track.title).split(' ') + inText.orEmpty().split(' ') + names.flatMap { it.split(' ') } + ownerKey.split(' ')).toSet()
            val left = whole.filterNot { word -> word in told || word in NOISE || word.length == 4 && word.toIntOrNull() in 1900..2099 || told.any { it.length > 4 && like(it, word) >= 0.8 } }
            val glued = whole.size <= 2 && joined.length > 8
            val told01 = if (glued) (name.replace(" ", "").length + inText.orEmpty().replace(" ", "").length).toDouble() / joined.length.coerceAtLeast(1) else 1.0 - left.sumOf { it.length }.toDouble() / whole.sumOf { it.length }.coerceAtLeast(1)
            val exact = guesses.any { key(base(it.title)) == name }
            val sure = when {
                inText != null && (exact || told01 >= 0.8) -> told01 >= 0.6 && away <= VIDEO_MS
                inTag && exact -> away <= VIDEO_MS
                inTag -> told01 >= 0.75 && away <= VIDEO_MS
                // Yalnız ad var: başka adaylarla birlikte aşağıda bakılır.
                owner == null && inText == null && exact -> away <= 2_500
                else -> false
            }
            if (!sure) return@mapNotNull null
            val score = 4 * told01.coerceAtMost(1.0) + (if (inText != null) 1.5 else 0.0) + (if (inTag) 1.6 else 0.0) + (if (exact) 1.0 else 0.0) + 1.5 * (1 - away / VIDEO_MS.toDouble()) + (if (away <= SAME_MS) 0.8 else 0.0) + minOf(name.length, 24) / 40.0
            Ranked(track, score, inText != null || inTag, away)
        }.sortedByDescending { it.score }
        val best = ranked.firstOrNull { it.named } ?: ranked.firstOrNull()?.takeIf { only ->
            // Adı aynı, sanatçısı bilinmeyen: o süredeki herkes aynı kişi olmalı.
            ranked.map { key(it.track.artist) }.distinct().size == 1 && key(only.track.title).length >= 4
        } ?: return null
        return Match(best.track, best.track.artist, shown(text, best.track), best.away <= SAME_MS)
    }

    /** Gösterilecek adlar. Dosyadaki sanatçı doğruysa onun yazılışı kalır, ad da yalnız gerekiyorsa değişir. */
    fun settle(song: TagTarget, match: Match): NameCleaner.Names {
        val owner = owner(song.artist)
        val right = owner != null && names(match.track.artist).any { it == key(owner) }
        val artist = if (right) owner else match.artist
        val same = key(base(song.title)) == key(base(match.track.title)) && ' ' in "${song.title.trim()} " && song.title.any(Char::isUpperCase)
        return NameCleaner.Names(if (same) song.title else match.title, artist)
    }

    private class Ranked(val track: CatalogTrack, val score: Double, val named: Boolean, val away: Long)

    /** Katalogdaki yazılış ve yazıdaki anlamlı ek: "Gece Treni (Canlı)". */
    private fun shown(text: String, track: CatalogTrack): String {
        val name = track.title.replace(BRACKETS) { if (says(" ${key(text)} ", "", key(it.groupValues[1]))) it.value else "" }.let { if (it.isBlank()) track.title else it }.let { cut -> if (" - " in cut) base(cut) else cut }.trim()
        val extra = BRACKETS.findAll(text).map { it.value.trim() }.filter { KEPT.containsMatchIn(it) && key(it) !in key(name) }.firstOrNull()
        return if (extra == null) name else "$name $extra"
    }

    /** Sanatçının bütün yazılışları: tam ad, "The"sız, ortaklardan her biri. */
    private fun names(artist: String): List<String> {
        val whole = key(artist)
        val parts = artist.split(JOINERS).map(::key).filter { it.length >= 3 }
        return (listOf(whole, whole.removePrefix("the ")) + (if (parts.size > 1) parts else emptyList())).filter { it.isNotEmpty() }.distinct()
    }

    /** Bitişik yazılmış dosya adları da var: "barismanco-gulpembe". */
    private fun says(spaced: String, joined: String, key: String): Boolean = key.isNotEmpty() && (" $key " in spaced || key.length > 5 && key.replace(" ", "") in joined)

    private fun without(spaced: String, key: String): String {
        val at = spaced.indexOf(" $key ")
        return if (at < 0) spaced.replace(" ", "").let { all -> all.replaceFirst(key.replace(" ", ""), " ") } else spaced.removeRange(at, at + key.length + 1)
    }

    /** 0..1: harf harf yakınlık; küçük yazım yanlışları için. */
    internal fun like(a: String, b: String): Double {
        if (a == b) return 1.0
        val longer = maxOf(a.length, b.length)
        if (longer == 0 || abs(a.length - b.length) > longer * 0.3) return 0.0
        var before = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val now = IntArray(b.length + 1)
            now[0] = i
            for (j in 1..b.length) now[j] = minOf(before[j] + 1, now[j - 1] + 1, before[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            before = now
        }
        return 1.0 - before[b.length].toDouble() / longer
    }

    private const val SAME_MS = 5_000L

    /** Videoda baştaki ve sondaki fazlalık. */
    private const val VIDEO_MS = 35_000L
}
