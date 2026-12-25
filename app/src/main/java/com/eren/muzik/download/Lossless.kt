package com.eren.muzik.download

import com.eren.muzik.core.TextKey
import com.eren.muzik.net.Http
import com.eren.muzik.net.Json
import com.eren.muzik.net.JsonObject
import com.eren.muzik.transfer.TransferMatcher
import java.io.File
import java.io.IOException
import kotlin.math.abs

/** Kayıpsızı aranan şarkı. */
data class LosslessWanted(val title: String, val artist: String, val album: String?, val durationMs: Long)

data class LosslessFile(val url: String, val size: Long, val sha1: String)

/** Şarkının gerçek kayıpsız kaydı. Çevrilmiş (YouTube'dan FLAC yapılmış) dosya bu değildir. */
interface LosslessSource {
    /** Emin olunan kayıt yoksa null. Bağlantı yoksa IOException. */
    suspend fun find(wanted: LosslessWanted): LosslessFile?

    /** Eksik ya da bozuk inerse IOException. */
    suspend fun fetch(file: LosslessFile, to: File, onProgress: (Float) -> Unit)
}

/**
 * Internet Archive'daki FLAC'ler; hesap ve anahtar gerekmez. Yalnız arşivin denetlediği iki koleksiyon: kendi müziğini
 * ücretsiz yayınlayan netlabel'ler ve sanatçının izin verdiği konser kayıtları. Herkesin yükleyebildiği yerdeki "açık
 * lisans" etiketine güvenilmez: orada telifli albümler sahte lisansla duruyor (25.12.2026'da denendi).
 */
class ArchiveLossless(private val http: Http, private val base: String = "https://archive.org") : LosslessSource {
    override suspend fun find(wanted: LosslessWanted): LosslessFile? {
        val artist = wanted.artist.words()
        val title = TransferMatcher.base(wanted.title).words()
        // Süresi bilinmeyen şarkıda doğru kayıt olduğundan emin olunamaz.
        if (artist.isEmpty() || title.isEmpty() || wanted.durationMs <= 0) return null
        val near = listOfNotNull("title:(\"$title\")", "description:(\"$title\")", wanted.album?.words()?.ifEmpty { null }?.let { "title:(\"$it\")" }).joinToString(" OR ", "(", ")")
        val seen = HashSet<String>()
        // Önce adı geçen kayıtlar, sonra sanatçının en çok indirilenleri.
        for (extra in listOf(" AND $near", "")) {
            for (id in search("creator:(\"$artist\")$extra", wanted).filter(seen::add)) match(id, wanted)?.let { return it }
        }
        return null
    }

    override suspend fun fetch(file: LosslessFile, to: File, onProgress: (Float) -> Unit) {
        val digest = http.download(file.url, to, file.size, "SHA-1") { onProgress(it.toFloat() / file.size) }
        if (digest != file.sha1) throw IOException("Dosya bozuk indi")
    }

    private suspend fun search(query: String, wanted: LosslessWanted): List<String> {
        // Konser kaydı, istenen stüdyo kaydı değildir.
        val open = if (wanted.live) "(collection:(etree) OR collection:(netlabels))" else "collection:(netlabels) AND NOT collection:(etree)"
        val url = "$base/advancedsearch.php?q=${Http.encode("$query AND $open AND NOT collection:(stream_only) AND format:(Flac OR \"24bit Flac\")")}" +
            "&fl[]=identifier&sort[]=${Http.encode("downloads desc")}&rows=$ITEMS&page=1&output=json"
        val answer = http.get(url)
        if (answer.code != 200) throw IOException("Cevap ${answer.code}")
        return Json.parse(answer.text).obj("response")?.objects("docs").orEmpty().mapNotNull { it.text("identifier")?.takeIf(ID::matches) }
    }

    private suspend fun match(id: String, wanted: LosslessWanted): LosslessFile? {
        val answer = http.get("$base/metadata/$id", limit = 8_000_000)
        return if (answer.code == 200) pick(id, Json.parse(answer.text), wanted, base) else null
    }

    companion object {
        private const val ITEMS = 5
        private const val SAME_MS = 2_500
        private const val MOST_BYTES = 600_000_000L
        private val ID = Regex("[A-Za-z0-9._-]{1,120}")
        private val SHA1 = Regex("[0-9a-f]{40}")
        private val LEADING = Regex("^\\s*(?:\\d{1,3}|[a-dA-D]\\d)[\\s._-]+")
        private val LIVE = listOf("live", "canli", "konser", "concert")

        private val LosslessWanted.live get() = (" " + TextKey.norm("$title ${album.orEmpty()}") + " ").let { text -> LIVE.any { " $it " in text } }

        /** Arama dilinin işaretleri çıkar. */
        private fun String.words() = replace(Regex("[^\\p{L}\\p{N}' ]+"), " ").replace(Regex("\\s+"), " ").trim().take(120)

        /** Tek değer de liste de olabilir. */
        private fun JsonObject.texts(name: String): List<String> = text(name)?.let(::listOf) ?: list(name).filterIsInstance<String>()

        internal fun pick(id: String, json: JsonObject, wanted: LosslessWanted, base: String): LosslessFile? {
            val about = json.obj("metadata") ?: return null
            val collections = about.texts("collection")
            // Aramanın dediğine güvenilmez; izin burada yeniden denetlenir.
            val allowed = "netlabels" in collections || wanted.live && "etree" in collections
            if (!allowed || "stream_only" in collections || json.bool("is_dark") || about.text("access-restricted-item") == "true") return null
            val title = TextKey.norm(TransferMatcher.base(wanted.title))
            val artist = TextKey.norm(wanted.artist)
            return json.objects("files").mapNotNull { file ->
                val format = file.text("format").orEmpty()
                val name = file.text("name") ?: return@mapNotNull null
                if (format != "Flac" && format != "24bit Flac" || !name.endsWith(".flac") || file.text("source") != "original" || file.text("private") == "true") return@mapNotNull null
                val shown = file.text("title") ?: name.substringAfterLast('/').removeSuffix(".flac")
                val keys = listOf(shown, shown.replace(LEADING, "")).map { text ->
                    // "Sanatçı - Ad" yazılmışsa yalnız ad.
                    val rest = text.substringAfter(" - ", "").takeIf { TextKey.norm(text.substringBefore(" - ")) == artist && it.isNotBlank() }
                    TextKey.norm(TransferMatcher.base(rest ?: text))
                }
                if (title !in keys || !TransferMatcher.sameVersion(wanted.title, shown) || extras(shown) - extras(wanted.title) != emptySet<String>()) return@mapNotNull null
                val length = seconds(file.text("length")) ?: return@mapNotNull null
                val gap = abs(length * 1000 - wanted.durationMs)
                val size = file.text("size")?.toLongOrNull()?.takeIf { it in 1..MOST_BYTES }
                val sha1 = file.text("sha1")?.takeIf(SHA1::matches)
                if (gap > SAME_MS || size == null || sha1 == null) return@mapNotNull null
                Triple(LosslessFile("$base/download/$id/" + name.split('/').joinToString("/", transform = Http::encode), size, sha1), format, gap)
            }.minWithOrNull(compareBy({ it.second != "24bit Flac" }, { it.third }))?.first
        }

        /** Parantez içindeki sürüm notları ("Drumless Edition"); konuk sanatçı ve yeniden basım başka sürüm değildir. */
        private fun extras(title: String): Set<String> = BRACKET.findAll(title).map { TextKey.norm(it.groupValues[1]) }.filterNot { note -> SAME.any { note.startsWith(it) || note.endsWith(it) } }.toSet()

        private val BRACKET = Regex("[(\\[]([^)\\]]*)[)\\]]")
        private val SAME = listOf("feat", "ft ", "with ", "remaster", "remastered", "album version", "original mix", "explicit")

        /** "168.83" ya da "02:48". */
        private fun seconds(text: String?): Double? = text?.split(':')?.fold(0.0 as Double?) { sum, part -> part.toDoubleOrNull()?.let { (sum ?: return null) * 60 + it } }
    }
}
