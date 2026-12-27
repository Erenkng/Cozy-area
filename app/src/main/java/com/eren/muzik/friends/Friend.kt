package com.eren.muzik.friends

import com.eren.muzik.youtube.ApiKeyStore
import com.eren.muzik.net.Json
import com.eren.muzik.net.JsonException
import com.eren.muzik.net.JsonObject
import com.eren.muzik.share.ShareMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom

/** Bu telefonun sahibi. Hesap değildir: yalnız telefonda durur, yalnız buluşulan arkadaşa gider. */
data class Profile(
    /** Rastgele; cihazı ya da kişiyi tanıtmaz. */
    val id: String,
    /** Boşsa telefonun adı görünür. */
    val name: String,
    val color: Int,
    /** Arkadaşların bunu görünce tanıdığı gizli değer; havada kendisi gitmez ([NearCode]). */
    val presence: String,
) {
    fun save() = """{"id":${Json.quote(id)},"name":${Json.quote(name)},"color":$color,"key":${Json.quote(presence)}}"""

    companion object {
        val COLORS = listOf(0xFFFF9AC4, 0xFFFFC36B, 0xFF7BE0A4, 0xFF6FD6FF, 0xFFB79BFF, 0xFFFF8A5C, 0xFFF6F1E7).map { it.toInt() }

        fun fresh(random: SecureRandom = SecureRandom()) = Profile(random.hex(8), "", COLORS[random.nextInt(COLORS.size)], random.hex(32))

        fun restore(text: String): Profile? = parse(text)?.let { Profile(it.text("id") ?: return null, it.text("name").orEmpty(), it.int("color") ?: return null, it.text("key") ?: return null) }
    }
}

/** Bir kez birlikte dinlenen kişi. [pair] yalnız iki telefonun bildiği anahtar: yakındayken kod yazmadan bağlanılır. */
data class Friend(val id: String, val name: String, val color: Int, val presence: String, val pair: String, val metAt: Long)

internal fun parse(text: String): JsonObject? = try {
    Json.parse(text)
} catch (_: JsonException) {
    null
}

internal fun SecureRandom.hex(bytes: Int): String = ByteArray(bytes).also(::nextBytes).hex()
internal fun ByteArray.hex(): String = joinToString("") { "%02x".format(it) }

/** Profil ve arkadaşlar. Anahtarlar içinde olduğundan hepsi Keystore'la şifreli saklanır; yedeğe girmez. */
class FriendBook(private val profileStore: ApiKeyStore, private val friendStore: ApiKeyStore, private val folder: File, private val scope: CoroutineScope, private val nowMs: () -> Long, private val phoneName: () -> String) {
    private val _profile = MutableStateFlow<Profile?>(null)
    val profile: StateFlow<Profile?> = _profile

    private val _friends = MutableStateFlow<List<Friend>>(emptyList())

    /** Son görüşülen başta. */
    val friends: StateFlow<List<Friend>> = _friends

    /** Fotoğraf değişince artar; dosyanın adı aynı kalır. */
    private val _photos = MutableStateFlow(0)
    val photos: StateFlow<Int> = _photos

    private val lock = Mutex()

    init {
        scope.launch { ready() }
    }

    private suspend fun ready(): Profile = lock.withLock {
        _profile.value ?: run {
            _friends.value = friendStore.get()?.let(::readFriends).orEmpty()
            val known = profileStore.get()?.let(Profile::restore)
            val mine = known ?: Profile.fresh().also { profileStore.save(it.save()) }
            _profile.value = mine
            mine
        }
    }

    /** Başkasının göreceği ad. */
    fun shownName(): String = _profile.value?.name?.ifBlank { null } ?: phoneName()

    fun photo(id: String): File = File(folder, "$id.jpg")
    fun myPhoto(): File = File(folder, MINE)

    fun rename(name: String) = change { it.copy(name = name.filter { c -> c >= ' ' }.trim().take(24)) }
    fun paint(color: Int) = change { it.copy(color = color) }

    private fun change(edit: (Profile) -> Profile) {
        scope.launch {
            ready()
            lock.withLock {
                val next = edit(_profile.value ?: return@withLock)
                _profile.value = next
                profileStore.save(next.save())
            }
        }
    }

    /** [jpeg] null ise fotoğraf kalkar. */
    fun setPhoto(jpeg: ByteArray?) {
        scope.launch {
            withContext(Dispatchers.IO) {
                folder.mkdirs()
                if (jpeg == null) myPhoto().delete() else myPhoto().writeBytes(jpeg)
            }
            _photos.value++
        }
    }

    /** Birlikte dinlemeye başlayınca karşıya giden kart. */
    suspend fun card(): ShareMessage.Card {
        val mine = ready()
        val photo = withContext(Dispatchers.IO) { myPhoto().takeIf { it.length() in 1..ShareMessage.Card.MOST_PHOTO }?.readBytes() }
        return ShareMessage.Card(mine.id, shownName(), mine.color, mine.presence, SecureRandom().hex(32), photo)
    }

    /** Karşının kartı geldi. [mine] ona giden kart; anahtar ikisinin yarısından çıkar. Kendi kartıysa null. */
    suspend fun meet(theirs: ShareMessage.Card, mine: ShareMessage.Card): Friend? {
        if (theirs.id == mine.id) return null
        val halves = listOf(theirs.half, mine.half).sorted()
        val pair = MessageDigest.getInstance("SHA-256").digest(halves.joinToString("|").encodeToByteArray()).hex()
        val friend = Friend(theirs.id, theirs.name, theirs.color, theirs.presence, pair, nowMs())
        ready()
        lock.withLock {
            _friends.value = (listOf(friend) + _friends.value.filter { it.id != friend.id }).take(MOST)
            friendStore.save(write(_friends.value))
        }
        withContext(Dispatchers.IO) {
            folder.mkdirs()
            theirs.photo?.let { photo(friend.id).writeBytes(it) } ?: photo(friend.id).delete()
        }
        _photos.value++
        return friend
    }

    fun forget(id: String) {
        scope.launch {
            lock.withLock {
                _friends.value = _friends.value.filter { it.id != id }
                friendStore.save(write(_friends.value))
            }
            withContext(Dispatchers.IO) { photo(id).delete() }
        }
    }

    private companion object {
        const val MINE = "ben.jpg"
        const val MOST = 50

        fun write(friends: List<Friend>) = friends.joinToString(",", """{"f":[""", "]}") {
            """{"id":${Json.quote(it.id)},"name":${Json.quote(it.name)},"color":${it.color},"key":${Json.quote(it.presence)},"pair":${Json.quote(it.pair)},"at":${it.metAt}}"""
        }

        fun readFriends(text: String): List<Friend> = parse(text)?.objects("f").orEmpty().mapNotNull {
            Friend(it.text("id") ?: return@mapNotNull null, it.text("name").orEmpty(), it.int("color") ?: 0, it.text("key") ?: return@mapNotNull null, it.text("pair") ?: return@mapNotNull null, it.long("at") ?: 0)
        }
    }
}
