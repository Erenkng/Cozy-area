package com.eren.muzik.story

import com.eren.muzik.core.Clock
import com.eren.muzik.core.TextKey
import com.eren.muzik.data.db.SongStoryDao
import com.eren.muzik.data.db.SongStoryEntity
import com.eren.muzik.net.Http
import com.eren.muzik.net.Json
import com.eren.muzik.net.JsonObject
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException

/** [text] maddenin ilk cümleleri, olduğu gibi; [url] maddenin adresi. */
data class SongStory(val text: String, val url: String)

/** Testte sahtesi kullanılır. Bağlantı yoksa IOException; madde yoksa null. */
fun interface StorySource {
    suspend fun find(title: String, artist: String): SongStory?
}

/**
 * Çalan şarkının Türkçe Vikipedi'deki maddesi. Uydurma söz söylenmez: metin maddenin kendi cümlesidir ve kaynağıyla
 * gösterilir. Bir kez bulununca telefonda kalır; bulunamayana üç ay sonra yeniden bakılır.
 */
class SongStories(private val dao: SongStoryDao, private val source: StorySource, private val wanted: Flow<Boolean>, private val online: suspend () -> Boolean, private val clock: Clock) {
    private val turn = Mutex()

    fun story(songId: Long): Flow<SongStory?> = dao.observe(songId).map { it?.told() }
    suspend fun known(songId: Long): SongStory? = if (wanted.first()) dao.get(songId)?.told() else null

    /** Yoksa bakar. Bağlantı yoksa ya da ayar kapalıysa hiçbir şey olmaz. */
    suspend fun look(songId: Long, title: String, artist: String?) = turn.withLock {
        if (artist == null || !wanted.first() || !online()) return@withLock
        val row = dao.get(songId)
        if (row != null && (row.text != null || clock.wallMs() - row.fetchedAt < AGAIN_MS)) return@withLock
        // Ardı ardına geçilen şarkılar için sorulmaz; geçilince çağıran iptal olur.
        delay(CALM_MS)
        val found = try {
            source.find(title, artist)
        } catch (_: IOException) {
            return@withLock
        }
        dao.save(SongStoryEntity(songId, found?.text, found?.url, clock.wallMs()))
    }

    private fun SongStoryEntity.told(): SongStory? = SongStory(text ?: return null, url ?: return null)

    private companion object {
        const val AGAIN_MS = 90 * 24 * 60 * 60_000L
        const val CALM_MS = 1_500L
    }
}

/** Türkçe Vikipedi. Dışarı yalnız şarkının ve sanatçının adı gider. */
class WikiStorySource(private val http: Http) : StorySource {
    override suspend fun find(title: String, artist: String): SongStory? {
        val name = bare(title).ifEmpty { return null }
        val query = Http.encode("\"${name.replace("\"", "")}\" ${artist.replace("\"", "")}")
        val answer = http.get("$URL&gsrsearch=$query", limit = 1_000_000)
        if (answer.code != 200) throw IOException("Sunucu cevabı: ${answer.code}")
        return pick(Json.parse(answer.body.decodeToString()), name, artist)
    }

    companion object {
        private const val URL = "https://tr.wikipedia.org/w/api.php?action=query&generator=search&gsrlimit=5&prop=extracts%7Cinfo&exintro=1&explaintext=1&exlimit=5&inprop=url&format=json&formatversion=2"
        private val EXTRA = Regex("""\s*[(\[].*?[)\]]""")
        private val SONG = Regex("""\b(sarki|tekli|single|parca|turku|beste)""")
        private val END = Regex("""(?<=[^\s.]{3}[.!?])\s+(?=[A-ZÇĞİÖŞÜ"“])""")
        private const val MOST = 260

        internal fun bare(title: String) = title.replace(EXTRA, "").trim()

        /**
         * Madde gerçekten bu şarkının mı? Adı birebir tutmalı ve ilk paragraf hem sanatçıyı hem şarkı olduğunu söylemeli; "Duman"
         * maddesi dumanı, aynı adlı film maddesi filmi anlatır.
         */
        internal fun pick(answer: JsonObject, title: String, artist: String): SongStory? {
            val name = TextKey.norm(title)
            val singer = TextKey.norm(artist)
            val page = answer.obj("query")?.objects("pages").orEmpty().sortedBy { it.int("index") ?: 99 }.firstOrNull { page ->
                val about = TextKey.norm(page.text("extract").orEmpty().take(700))
                TextKey.norm(bare(page.text("title").orEmpty())) == name && " $singer" in " $about" && SONG.containsMatchIn(about)
            } ?: return null
            val url = page.text("fullurl")?.takeIf { it.startsWith("https://tr.wikipedia.org/") } ?: return null
            return shorten(page.text("extract").orEmpty())?.let { SongStory(it, url) }
        }

        /** Söylenecek kadar kısa ilk cümle. */
        fun first(text: String): String? = text.split(END).first().takeIf { it.length <= 190 }?.replace(EXTRA, "")

        /** İlk bir iki cümle, bölünmeden. */
        internal fun shorten(text: String): String? {
            val clean = text.lineSequence().firstOrNull { it.length > 40 }?.replace(Regex("""\s+"""), " ")?.trim() ?: return null
            val sentences = clean.split(END)
            var out = sentences.first()
            for (next in sentences.drop(1)) if (out.length + next.length < MOST) out += " $next" else break
            return out.takeIf { it.length in 40..420 }
        }
    }
}
