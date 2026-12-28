package com.eren.muzik.catalog

import com.eren.muzik.core.TextKey
import com.eren.muzik.data.CatalogTrack
import com.eren.muzik.lyrics.LyricsCandidate
import com.eren.muzik.lyrics.LyricsSource
import com.eren.muzik.transfer.TransferMatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

enum class CoverKind { STUDIO, ACOUSTIC, LIVE, INSTRUMENTAL, REMIX }

/** Şarkının başkasınca söylenmiş hâli. [sure] değilse yalnız adı tutuyordur. */
data class SongCover(val track: CatalogTrack, val kind: CoverKind, val sure: Boolean)

/** [checking] sözler hâlâ karşılaştırılıyor. [likely] sözü bulunanların çoğu tuttu: bu adda başka şarkı az, kalanlar da büyük ihtimalle aynı beste. */
data class CoverList(val covers: List<SongCover>, val checking: Boolean, val likely: Boolean = false)

/**
 * Bir şarkının başka sanatçılardaki yorumları. Katalogda aynı adlı kayıtlar bulunur; aynı adlı başka şarkılar sözleri
 * karşılaştırılarak elenir: aynı bestenin sözleri neredeyse birebir tutar, başka şarkının tutmaz.
 */
class CoverFinder(private val deezer: DeezerCatalog, private val lyrics: LyricsSource) {
    private val known = ConcurrentHashMap<String, CoverList>()

    /** Önce katalogdakiler, sonra sözleri karşılaştırılmış hâli. Katalog cevap vermezse IOException. */
    fun find(title: String, artist: String?): Flow<CoverList> = flow {
        val key = TransferMatcher.key(title, artist.orEmpty())
        known[key]?.let { return@flow emit(it) }
        val found = coroutineScope {
            listOf(title, "$title cover", "$title akustik").map { TransferMatcher.base(title).let { base -> it.replace(title, base) } }.distinct()
                .mapIndexed { i, text -> async { if (i == 0) deezer.many(text) else try { deezer.many(text) } catch (_: IOException) { emptyList() } } }.awaitAll().flatten()
        }
        val list = CoverRules.gather(title, artist, found)
        emit(CoverList(list, checking = list.any { !it.sure }))
        if (list.none { !it.sure }) return@flow
        val judged = try { judge(title, artist, list) } catch (_: IOException) { null }
        val same = judged.orEmpty().count { it.sure } - list.count { it.sure }
        val last = CoverList(CoverRules.order(judged ?: list), checking = false, likely = judged != null && same >= 3 && same >= 0.7 * (same + list.size - judged.size))
        if (judged != null) known[key] = last
        emit(last)
    }

    private suspend fun judge(title: String, artist: String?, list: List<SongCover>): List<SongCover> {
        val base = TransferMatcher.base(title)
        if (artist == null) return list
        val byName = lyrics.search("$base cover") + lyrics.search("$artist $base") + lyrics.search(base)
        // "Sanatçı - Topic" gibi yazılmış adlar da onundur.
        val own = (lyrics.search(artist, base) + byName).firstOrNull { it.words().size >= CoverRules.ENOUGH && sameSong(it, base) && TextKey.norm(artist) in TextKey.norm(it.artist) }?.words() ?: return list
        // Tek sorguyla gelenler, sonra en çok dinlenenler tek tek.
        val texts = HashMap<String, MutableList<Set<String>>>()
        fun keep(all: List<LyricsCandidate>) = all.forEach { one ->
            if (sameSong(one, base)) one.words().takeIf { it.size >= CoverRules.ENOUGH }?.let { texts.getOrPut(TextKey.norm(one.artist)) { mutableListOf() } += it }
        }
        fun textsOf(name: String) = texts.filterKeys { TransferMatcher.sameArtist(it, name) }.values.flatten()
        keep(byName)
        val missing = list.filter { !it.sure && it.kind != CoverKind.INSTRUMENTAL && textsOf(it.track.artist).isEmpty() }.map { it.track.artist }.distinct().take(MOST_ASKED)
        missing.chunked(4).forEach { part ->
            coroutineScope { part.map { name -> async { try { lyrics.search(name, base) } catch (_: IOException) { emptyList() } } }.awaitAll() }.forEach(::keep)
        }
        return list.mapNotNull { cover ->
            val likeness = textsOf(cover.track.artist).maxOfOrNull { CoverRules.likeness(own, it) }
            when {
                likeness == null -> cover
                likeness >= CoverRules.SAME -> cover.copy(sure = true)
                likeness < CoverRules.OTHER && !cover.sure -> null
                else -> cover
            }
        }
    }

    private fun sameSong(one: LyricsCandidate, base: String) = TextKey.norm(TransferMatcher.base(one.title)) == TextKey.norm(base)

    private fun LyricsCandidate.words(): Set<String> = CoverRules.words(plain ?: lyrics?.lines?.joinToString("\n") { it.text } ?: lyrics?.plain.orEmpty())

    private companion object { const val MOST_ASKED = 24 }
}

internal object CoverRules {
    /** Karşılaştırmaya yeten ayrı sözcük sayısı. */
    const val ENOUGH = 12
    const val SAME = 0.6
    const val OTHER = 0.42

    private val LIVE = setOf("live", "canli", "konser", "concert", "sahne", "session", "sessions")
    private val ACOUSTIC = setOf("acoustic", "akustik", "unplugged")
    private val PLAYED = setOf(
        "instrumental", "enstrumantal", "enstrumental", "karaoke", "piano", "piyano", "guitar", "gitar", "fingerstyle", "violin", "keman", "saz", "baglama", "ney", "cello", "orchestra", "orkestra", "8d", "lullaby",
    )
    private val REMIX = setOf("remix", "mix", "edit", "sped", "slowed", "speed", "nightcore", "bootleg", "mashup")
    private val COVER = setOf("cover", "coverlari", "covers", "tribute")
    private val FILLER = setOf("version", "versiyon", "versiyonu", "up", "reverb", "the", "a", "of", "by", "ver") + LIVE + ACOUSTIC + PLAYED + REMIX + COVER

    fun kind(title: String): CoverKind {
        val words = TextKey.norm(title).split(' ').toSet()
        return when {
            words.any { it in PLAYED } -> CoverKind.INSTRUMENTAL
            words.any { it in REMIX } -> CoverKind.REMIX
            words.any { it in LIVE } -> CoverKind.LIVE
            words.any { it in ACOUSTIC } -> CoverKind.ACOUSTIC
            else -> CoverKind.STUDIO
        }
    }

    /** Adı aranan şarkının adı mı; "Firuze", "Firuze (Akustik)" ve "Firuze Gitar Cover" olur, "Firuzeler" olmaz. */
    fun sameTitle(wanted: String, shown: String): Boolean {
        val base = TextKey.norm(TransferMatcher.base(wanted))
        if (TextKey.norm(TransferMatcher.base(shown)) == base) return true
        val words = TextKey.norm(shown)
        return " $words ".contains(" $base ") && words.replaceFirst(base, " ").split(' ').all { it.isEmpty() || it in FILLER }
    }

    fun gather(title: String, artist: String?, found: List<CatalogTrack>): List<SongCover> {
        // Arayan zaten bir yorumsa ("Firuze (Akustik)") adındaki sözcükler kanıt sayılmaz.
        val own = artist?.let(TextKey::norm).orEmpty()
        return order(
            found.asSequence().filter { sameTitle(title, it.title) && (artist == null || !TransferMatcher.sameArtist(it.artist, artist)) }
                .map { track ->
                    val shown = " ${TextKey.norm(track.title)} "
                    val says = shown.split(' ').any { it in COVER } || own.length >= 3 && " $own " in shown
                    SongCover(track, kind(track.title), says)
                }
                .sortedByDescending { it.track.rank }
                .distinctBy { TextKey.norm(it.track.artist) to it.kind }.toList(),
        )
    }

    fun order(all: List<SongCover>) = all.sortedWith(compareByDescending<SongCover> { it.sure }.thenByDescending { it.track.rank })

    fun words(text: String): Set<String> = TextKey.norm(text.replace(Regex("\\[[^\\]]*]|<[^>]*>"), " ")).split(' ').filterTo(HashSet()) { it.length > 2 }

    /** Kısa olanın sözcüklerinin ne kadarı ötekinde geçiyor, 0-1. */
    fun likeness(a: Set<String>, b: Set<String>): Double = if (a.isEmpty() || b.isEmpty()) 0.0 else a.count { it in b }.toDouble() / minOf(a.size, b.size)
}
