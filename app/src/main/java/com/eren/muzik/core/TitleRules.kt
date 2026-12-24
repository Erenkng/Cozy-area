package com.eren.muzik.core

/**
 * "(Official Video)" gibi ekleri atar; remix, canlı, akustik gibi anlamlı ekleri korur.
 * Kaynak: docs/ornek/TextRules.java.
 *
 * Java masaüstünde büyük-küçük harf ayırmadan ararken ı, İ ve i'yi bir sayar; Android'in kural motoru saymaz.
 * İki yerde de aynı sonuç çıksın diye arama, ı ve İ'nin i'ye çevrildiği kopyada yapılır (uzunluk değişmez) ve
 * kalıplar "i" ile yazılır.
 */
object TitleRules {
    data class Split(val artist: String, val title: String)

    private fun rule(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)
    private fun fold(text: String) = text.replace('ı', 'i').replace('İ', 'i')

    private val KEEP = rule(
        "remix|live|canli|akustik|acoustic|cover|sped up|slowed|feat|ft\\.|demo|versiyon|version|edit|" +
            "remaster(?!ed in 4k)",
    )

    /** Sırayla uygulanır: kalıp ve yerine konacak metin. */
    private val CLEANERS = listOf(
        rule(
            "\\s*[(\\[]\\s*(?:the\\s+)?(?:official|offical|resmi)?\\s*" +
                "(?:music|lyrics?|audio|video|klip|clip|visualizer|performance)*\\s*" +
                "(?:official|video|audio|klip|clip|lyrics?|visualizer|şarki sözleri|sözleri)\\s*" +
                "(?:video|klip|clip|hd|4k)?\\s*[)\\]]",
        ) to "",
        rule("\\s*[(\\[]\\s*(?:hd|hq|4k|1080p|60\\s?fps|remastered in 4k)\\s*[)\\]]") to "",
        rule("\\s*[|•]\\s*(?:official|resmi|lyrics?|şarki sözleri|sözleri).*$") to "",
        rule("^[\\s\"“”']+|[\\s\"“”']+$") to "",
        rule("\\s{2,}") to " ",
    )

    private val CHANNEL_SUFFIX = rule("\\s*-\\s*Topic$|VEVO$|\\s+(?:Official|Resmi)$")
    private val DASH = Regex("\\s+[-–—]\\s+")
    private val QUOTES = Regex("^[ \"“”]+|[ \"“”]+$")

    fun clean(title: String): String =
        CLEANERS.fold(title) { text, (pattern, replacement) -> text.removeUnlessKept(pattern, replacement) }.trim()

    /** "Sanatçı - Şarkı" ayrılır; ayrılamıyorsa sanatçı kanal adıdır. */
    fun split(title: String, channel: String): Split {
        val cleaned = clean(title)
        val owner = channel.removeUnlessKept(CHANNEL_SUFFIX, "", keep = null).trim()
        val parts = cleaned.split(DASH, limit = 2)
        if (parts.size < 2) return Split(owner, cleaned)
        val left = parts[0].trim()
        val right = parts[1].replace(QUOTES, "")
        // "Şarkı - Sanatçı" sırası: sağ taraf kanalın kendisiyse ters yazılmıştır.
        return if (TextKey.norm(right) == TextKey.norm(owner)) Split(right, left) else Split(left, right)
    }

    private fun String.removeUnlessKept(pattern: Regex, replacement: String, keep: Regex? = KEEP): String {
        val out = StringBuilder()
        var position = 0
        for (match in pattern.findAll(fold(this))) {
            out.append(this, position, match.range.first)
            val original = substring(match.range)
            out.append(if (keep != null && keep.containsMatchIn(match.value)) original else replacement)
            position = match.range.last + 1
        }
        return out.append(this, position, length).toString()
    }
}
