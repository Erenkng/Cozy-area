package com.eren.muzik.catalog

import com.eren.muzik.core.TextKey
import com.eren.muzik.data.CatalogTrack
import com.eren.muzik.net.Http
import com.eren.muzik.net.Json
import com.eren.muzik.net.JsonObject
import java.io.IOException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlin.math.abs
import kotlin.math.ln

/** Sanatçıların kendi yüklediği, ücretsiz dinlenen müzik. Sesi YouTube'dan değil servisin kendisinden gelir. */
enum class FreeSource(val prefix: String) {
    /** Herkes yükleyebildiği için başkasının şarkısını koyan çok; yalnız doğrulanmış sanatçılar alınır. */
    AUDIUS("audius/"),

    /** Serbest lisanslı arşiv; her şarkıda sanatçının indirmeye izin verip vermediği yazar. */
    JAMENDO("jamendo/"),
    ;

    companion object {
        fun of(key: String): FreeSource? = entries.find { key.startsWith(it.prefix) }
    }
}

/** Çalınacak adres. Saklanmaz ve günlüğe yazılmaz. [downloadable] sanatçı indirmeye izin veriyor. */
class FreeAudio(val url: String, val downloadable: Boolean)

/**
 * Audius ve Jamendo. İkisinde de hesap açılmaz. Jamendo, uygulama kimliğini (`client_id`) yalnız adresin içinde kabul eder;
 * bu yüzden adres hiçbir hata iletisine ve günlüğe girmez.
 */
class FreeMusic(
    private val http: Http,
    private val audius: suspend () -> Boolean,
    private val jamendo: suspend () -> String?,
    private val audiusUrl: String = "https://api.audius.co",
    private val jamendoUrl: String = "https://api.jamendo.com",
) {
    /** Biri cevap vermezse ötekinin sonuçları yine gelir. */
    suspend fun search(text: String): List<CatalogTrack> = coroutineScope {
        listOf(async { quietly { onAudius(text) } }, async { quietly { onJamendo(text) } }).awaitAll().flatten()
    }

    /** Adı, sanatçısı ve süresi tutan şarkının anahtarı; emin olunamazsa null. */
    suspend fun match(title: String, artist: String, durationMs: Long): String? {
        if (artist.isBlank() || durationMs <= 0) return null
        return search("$artist $title").firstOrNull {
            TextKey.norm(it.title) == TextKey.norm(title) && TextKey.norm(it.artist) == TextKey.norm(artist) && abs(it.durationMs - durationMs) < 5_000
        }?.key
    }

    /** Servis artık vermiyorsa null. */
    suspend fun audio(key: String): FreeAudio? {
        val id = key.substringAfter('/')
        if (!ID.matches(id)) return null
        return when (FreeSource.of(key)) {
            FreeSource.AUDIUS -> ask("$audiusUrl/v1/tracks/$id?app_name=$APP")?.obj("data")?.takeIf(::plays)?.let {
                FreeAudio("$audiusUrl/v1/tracks/$id/stream?app_name=$APP", it.bool("is_downloadable") && !it.bool("is_download_gated") && it.obj("access")?.bool("download") != false)
            }
            FreeSource.JAMENDO -> {
                val client = jamendo() ?: return null
                val track = ask("$jamendoUrl/v3.0/tracks/?client_id=${Http.encode(client)}&format=json&audioformat=mp32&id=$id")?.objects("results")?.firstOrNull() ?: return null
                val url = track.text("audio")?.takeIf { it.startsWith("https://") } ?: return null
                FreeAudio(url, track.bool("audiodownload_allowed"))
            }
            null -> null
        }
    }

    /** Kimlik çalışıyor mu? Bağlantı yoksa IOException. */
    suspend fun accepts(client: String): Boolean =
        ask("$jamendoUrl/v3.0/tracks/?client_id=${Http.encode(client)}&format=json&limit=1")?.obj("headers")?.text("status") == "success"

    private suspend fun onAudius(text: String): List<CatalogTrack> {
        if (!audius()) return emptyList()
        return ask("$audiusUrl/v1/tracks/search?query=${Http.encode(text)}&limit=50&app_name=$APP")?.objects("data").orEmpty()
            .filter { plays(it) && it.obj("user")?.bool("is_verified") == true }.mapNotNull { track ->
                val art = track.obj("artwork")
                CatalogTrack(
                    FreeSource.AUDIUS.prefix + (track.text("id")?.takeIf(ID::matches) ?: return@mapNotNull null), track.text("title") ?: return@mapNotNull null, track.obj("user")?.text("name") ?: return@mapNotNull null, null,
                    (track.long("duration") ?: 0) * 1_000, art?.text("1000x1000") ?: art?.text("480x480"), rank(track.long("play_count") ?: 0),
                )
            }.take(MOST)
    }

    private suspend fun onJamendo(text: String): List<CatalogTrack> {
        val client = jamendo() ?: return emptyList()
        return ask("$jamendoUrl/v3.0/tracks/?client_id=${Http.encode(client)}&format=json&limit=$MOST&imagesize=600&type=${Http.encode("single albumtrack")}&search=${Http.encode(text)}")?.objects("results").orEmpty().mapIndexedNotNull { i, track ->
            CatalogTrack(
                FreeSource.JAMENDO.prefix + (track.text("id")?.takeIf(ID::matches) ?: return@mapIndexedNotNull null), track.text("name") ?: return@mapIndexedNotNull null, track.text("artist_name") ?: return@mapIndexedNotNull null, track.text("album_name"),
                (track.long("duration") ?: 0) * 1_000, track.text("album_image") ?: track.text("image"), 120_000 - i * 5_000,
            )
        }
    }

    /** Ücretli, gizli ya da kaldırılmış şarkı çalınmaz. */
    private fun plays(track: JsonObject) =
        !track.bool("is_delete") && !track.bool("is_unlisted") && track.bool("is_streamable") && !track.bool("is_stream_gated") && track.obj("access")?.bool("stream") != false && (track.long("duration") ?: 0) > 0

    /** Dinlenmesi katalogdaki ünlü şarkılarla yarışmaz: en çok 250 bin. */
    private fun rank(plays: Long): Int = (ln(1.0 + plays) / ln(1e6) * 250_000).toInt().coerceIn(1, 250_000)

    /** Cevap 200 değilse null; adres hataya yazılmasın diye özgün hata da iletilmez. */
    private suspend fun ask(url: String): JsonObject? {
        val answer = try {
            http.get(url)
        } catch (e: IOException) {
            throw IOException("Ücretsiz müzik servisine ulaşılamadı (${e.javaClass.simpleName})")
        }
        return if (answer.code == 200) Json.parse(answer.text) else null
    }

    private suspend fun quietly(find: suspend () -> List<CatalogTrack>): List<CatalogTrack> = try {
        find()
    } catch (_: IOException) {
        emptyList()
    }

    companion object {
        private const val APP = "Muzik"
        private const val MOST = 12
        private val ID = Regex("[A-Za-z0-9]{1,24}")

        /** Kopyalarken araya giren boşlukları atar; kimlik değilse null. */
        fun client(pasted: String): String? = pasted.filterNot(Char::isWhitespace).takeIf(Regex("[A-Za-z0-9]{6,40}")::matches)
    }
}
