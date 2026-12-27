package com.eren.muzik.transfer

import com.eren.muzik.net.Http
import com.eren.muzik.net.Json
import com.eren.muzik.net.JsonException
import com.eren.muzik.net.JsonObject
import com.eren.muzik.youtube.ApiKeyStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import java.net.URI
import java.net.URLDecoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/** Hesaptaki liste. [id] null ise Beğenilen Şarkılar. [count] bilinmiyorsa -1. */
data class SpotifyList(val id: String?, val name: String, val count: Int, val owner: String?, val coverUrl: String?)

enum class SpotifyProblem {
    /** Client ID yanlış ya da kayıttaki dönüş adresi farklı. */
    BAD_ID,

    /** İzin verilmedi ya da pencere kapatıldı. */
    REFUSED,

    /** İzin altı ayda bir biter ya da Spotify'dan kaldırılmış; yeniden bağlanmak gerekir. */
    EXPIRED,

    /** Premium yok ya da bu listeye izin yok. */
    FORBIDDEN,
    BUSY,
    OFFLINE,
}

class SpotifyException(val problem: SpotifyProblem) : IOException(problem.name)

/**
 * Kullanıcının kendi Spotify hesabı, Spotify'ın resmi giriş yoluyla (PKCE): şifre uygulamaya girmez, gizli anahtar yoktur,
 * yalnız listeleri okuma izni istenir. [id] kullanıcının Spotify'da açtığı kaydın herkese açık numarası, [token] yenileme
 * izni; ikisi de şifreli saklanır, günlüğe, hata metnine ve yedeğe girmez.
 */
class SpotifyAccount(
    private val http: Http, private val id: ApiKeyStore, private val token: ApiKeyStore,
    /** Tarayıcıdayken uygulama kapanırsa kaybolmasın: beklenen cevabın sırrı. */
    private val waiting: ApiKeyStore,
    private val now: () -> Long,
    private val accounts: String = "https://accounts.spotify.com", private val api: String = "https://api.spotify.com",
) {
    val connected = token.hasKey
    private val turn = Mutex()
    private var access: String? = null
    private var until = 0L

    suspend fun clientId(): String? = id.get()

    /** Tarayıcıda açılacak izin sayfası; [client] numaraya benzemiyorsa [SpotifyProblem.BAD_ID]. */
    suspend fun begin(client: String): String {
        val clean = client.trim()
        if (!CLIENT.matches(clean)) throw SpotifyException(SpotifyProblem.BAD_ID)
        id.save(clean)
        val verifier = random(64)
        val state = random(16)
        waiting.save("$state|$verifier")
        return "$accounts/authorize?" + form(
            "client_id" to clean, "response_type" to "code", "redirect_uri" to REDIRECT, "scope" to SCOPES, "state" to state,
            "code_challenge_method" to "S256", "code_challenge" to challenge(verifier),
        )
    }

    /** Spotify'ın geri getirdiği adres. Beklenmeyen ya da başkasının gönderdiği adres sayılmaz (false). */
    suspend fun finish(address: String): Boolean {
        if (!address.startsWith(REDIRECT)) return false
        val (state, verifier) = waiting.get()?.split('|')?.takeIf { it.size == 2 } ?: return false
        val answer = address.substringAfter('?', "").substringBefore('#').split('&').associate { it.substringBefore('=') to URLDecoder.decode(it.substringAfter('=', ""), "UTF-8") }
        if (answer["state"] != state) return false
        waiting.delete()
        val code = answer["code"] ?: throw SpotifyException(SpotifyProblem.REFUSED)
        take("client_id" to client(), "grant_type" to "authorization_code", "code" to code, "redirect_uri" to REDIRECT, "code_verifier" to verifier)
        return true
    }

    /** Bağlantıyı bu telefondan siler; Client ID kalır ki yeniden bağlanmak kolay olsun. */
    suspend fun forget() {
        access = null
        token.delete()
    }

    private suspend fun client() = id.get() ?: throw SpotifyException(SpotifyProblem.BAD_ID)

    private suspend fun take(vararg fields: Pair<String, String>) {
        val answer = online { http.postForm("$accounts/api/token", form(*fields)) }
        val json = try { Json.parse(answer.text) } catch (_: JsonException) { null }
        if (answer.code != 200 || json == null) throw SpotifyException(
            when {
                json?.text("error") == "invalid_grant" -> SpotifyProblem.EXPIRED.also { forget() }
                answer.code == 429 || answer.code >= 500 -> SpotifyProblem.BUSY
                else -> SpotifyProblem.BAD_ID
            },
        )
        access = json.text("access_token") ?: throw SpotifyException(SpotifyProblem.BUSY)
        until = now() + ((json.long("expires_in") ?: 3_600) - 60) * 1_000
        // Yenisi gelmediyse eldeki geçerliliğini korur.
        json.text("refresh_token")?.let { token.save(it) }
    }

    private suspend fun bearer(): String = turn.withLock {
        access?.takeIf { now() < until }?.let { return@withLock it }
        val kept = token.get() ?: throw SpotifyException(SpotifyProblem.EXPIRED)
        take("client_id" to client(), "grant_type" to "refresh_token", "refresh_token" to kept)
        access!!
    }

    private suspend fun ask(url: String): JsonObject {
        var renewed = false
        var wait = 1_500L
        while (true) {
            val answer = online { http.get(url, mapOf("Authorization" to "Bearer ${bearer()}"), limit = 8_000_000) }
            when {
                answer.code == 200 -> return try { Json.parse(answer.text) } catch (_: JsonException) { throw SpotifyException(SpotifyProblem.BUSY) }
                answer.code == 401 && !renewed -> { access = null; renewed = true }
                answer.code == 401 -> { forget(); throw SpotifyException(SpotifyProblem.EXPIRED) }
                answer.code == 403 || answer.code == 404 -> throw SpotifyException(SpotifyProblem.FORBIDDEN)
                wait > 25_000 -> throw SpotifyException(SpotifyProblem.BUSY)
                // Çok sorulunca beklemek gerekir.
                else -> { delay(wait); wait *= 2 }
            }
        }
    }

    /** Sayfa sayfa gelen cevabın bütün satırları. */
    private suspend fun all(path: String, most: Int, onPage: (Int, Int) -> Unit = { _, _ -> }): List<JsonObject> {
        val rows = ArrayList<JsonObject>()
        var next: String? = "$api$path"
        while (next != null && rows.size < most) {
            val page = ask(next)
            rows += page.objects("items")
            onPage(rows.size, page.int("total") ?: rows.size)
            // İzin yalnız Spotify'ın kendi adresine gider.
            next = page.text("next")?.takeIf { URI(it).host == URI(api).host }
        }
        return rows
    }

    /** Beğenilenler ve hesabın bütün listeleri, Spotify'daki sırasıyla. */
    suspend fun lists(liked: String): List<SpotifyList> {
        val mine = all("/v1/me/playlists?limit=50", 1_000).mapNotNull { one ->
            // Şarkı sayısı Şubat 2026'dan beri "items" altında; eskisi "tracks" idi.
            val songs = one.obj("items") ?: one.obj("tracks")
            SpotifyList(one.text("id") ?: return@mapNotNull null, one.text("name") ?: return@mapNotNull null, songs?.int("total") ?: -1, one.obj("owner")?.text("display_name"), one.objects("images").firstOrNull()?.text("url"))
        }
        return listOf(SpotifyList(null, liked, -1, null, null)) + mine
    }

    suspend fun songs(list: SpotifyList, onPage: (done: Int, total: Int) -> Unit = { _, _ -> }): List<TransferTrack> =
        all(if (list.id == null) "/v1/me/tracks?limit=50" else "/v1/playlists/${list.id}/items?limit=50", MOST, onPage).mapNotNull(::song)

    companion object {
        /** Spotify kaydına yazılacak dönüş adresi. */
        const val REDIRECT = "muzik-spotify://callback"
        private const val SCOPES = "playlist-read-private playlist-read-collaborative user-library-read"
        private const val MOST = 10_000
        private val CLIENT = Regex("[0-9a-fA-F]{32}")

        internal fun challenge(verifier: String): String =
            Base64.getUrlEncoder().withoutPadding().encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.encodeToByteArray()))

        private fun random(bytes: Int) = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(bytes).also(SecureRandom()::nextBytes))
        private fun form(vararg fields: Pair<String, String>) = fields.joinToString("&") { (name, value) -> name + "=" + Http.encode(value) }

        /** Satırın içindeki şarkı; podcast bölümü ve kaldırılmış şarkı null. */
        internal fun song(row: JsonObject): TransferTrack? {
            val song = row.obj("item") ?: row.obj("track") ?: return null
            if (song.text("type") == "episode") return null
            return TransferTrack(song.text("name") ?: return null, song.objects("artists").mapNotNull { it.text("name") }.joinToString(", "), song.long("duration_ms") ?: 0)
        }

        private suspend fun <T> online(ask: suspend () -> T): T = try {
            ask()
        } catch (e: SpotifyException) {
            throw e
        } catch (_: IOException) {
            throw SpotifyException(SpotifyProblem.OFFLINE)
        }
    }
}
