package com.eren.muzik.friends

import com.eren.muzik.share.Invite
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** Havadan duyulan: [friend] yakında. [call] doluysa birlikte dinlemeye çağırıyor. */
data class Heard(val friend: Friend, val call: Invite?)

/**
 * Bluetooth'la yayılan on bayt. İçinde ad ya da değişmeyen bir kimlik yoktur: arkadaşlar gizli değerden hesaplayıp tanır,
 * başkası için rastgele sayıdır ve on beş dakikada bir değişir, kimse izlenemez. Çağrı da aynı yoldan gider; bağlanılacak
 * ağın adı ve parolası havada geçmez, iki telefon ortak anahtarlarından aynısını çıkarır.
 */
object NearCode {
    private const val HELLO: Byte = 1
    private const val CALL: Byte = 2
    private const val TOKEN = 6
    private const val EPOCH_MS = 15 * 60_000L

    fun epoch(wallMs: Long) = wallMs / EPOCH_MS

    fun hello(mine: Profile, wallMs: Long): ByteArray = byteArrayOf(HELLO) + token(mine.presence, epoch(wallMs))

    /** [turn] her çağrıda başka. */
    fun call(mine: Profile, friend: Friend, wallMs: Long, turn: Byte): ByteArray =
        epoch(wallMs).let { epoch -> byteArrayOf(CALL) + token(mine.presence, epoch) + turn + aim(friend.pair, epoch, turn) }

    fun invite(pair: String, wallMs: Long, turn: Byte): Invite = room(pair, epoch(wallMs), turn)

    private fun room(pair: String, epoch: Long, turn: Byte) = Invite.ofKey(hmac(pair, "oda|$epoch|$turn|1") + hmac(pair, "oda|$epoch|$turn|2"))

    fun read(bytes: ByteArray, friends: List<Friend>, wallMs: Long): Heard? {
        if (bytes.size < 1 + TOKEN) return null
        val token = bytes.copyOfRange(1, 1 + TOKEN)
        // İki telefonun saati biraz farklı olabilir.
        for (epoch in epoch(wallMs) - 1..epoch(wallMs) + 1) for (friend in friends) {
            if (!token(friend.presence, epoch).contentEquals(token)) continue
            if (bytes[0] != CALL || bytes.size < 4 + TOKEN) return Heard(friend, null)
            val turn = bytes[1 + TOKEN]
            // Başka bir arkadaşını çağırıyor olabilir.
            val mine = aim(friend.pair, epoch, turn).contentEquals(bytes.copyOfRange(2 + TOKEN, 4 + TOKEN))
            return Heard(friend, if (mine) room(friend.pair, epoch, turn) else null)
        }
        return null
    }

    private fun token(presence: String, epoch: Long) = hmac(presence, "ben|$epoch").copyOf(TOKEN)
    private fun aim(pair: String, epoch: Long, turn: Byte) = hmac(pair, "sen|$epoch|$turn").copyOf(2)

    private fun hmac(key: String, text: String): ByteArray = Mac.getInstance("HmacSHA256").run {
        init(SecretKeySpec(key.encodeToByteArray(), "HmacSHA256"))
        doFinal(text.encodeToByteArray())
    }
}

/** [close] 0-1: 1 dokunacak kadar yakın. */
data class Near(val friend: Friend, val close: Float)

/** Sinyalin gücünden kimin yakında olduğu. Sinyal çok oynar; yavaş izlenir, açılma ve kapanma sınırı ayrıdır. */
class NearSense {
    private class Track(var friend: Friend, var level: Double, var seenMs: Long, var near: Boolean)

    private val tracks = HashMap<String, Track>()

    fun heard(friend: Friend, rssi: Int, nowMs: Long) {
        val track = tracks[friend.id]
        if (track == null || nowMs - track.seenMs > LOST_MS) tracks[friend.id] = Track(friend, rssi.toDouble(), nowMs, false)
        else {
            track.friend = friend
            // Yaklaşma çabuk, uzaklaşma ağır anlaşılır.
            track.level += (rssi - track.level) * if (rssi > track.level) 0.5 else 0.22
            track.seenMs = nowMs
        }
    }

    /** En yakındaki; yeterince yakın kimse yoksa null. */
    fun nearest(nowMs: Long): Near? {
        tracks.values.removeIf { nowMs - it.seenMs > LOST_MS }
        tracks.values.forEach { it.near = it.level > if (it.near) LEAVE else ENTER }
        return tracks.values.filter { it.near }.maxByOrNull { it.level }?.let { Near(it.friend, ((it.level - LEAVE) / (TOUCH - LEAVE)).toFloat().coerceIn(0f, 1f)) }
    }

    fun clear() = tracks.clear()

    private companion object {
        /** Yaklaşık bir kol boyu. */
        const val ENTER = -62.0
        const val LEAVE = -74.0
        const val TOUCH = -42.0
        const val LOST_MS = 7_000L
    }
}
