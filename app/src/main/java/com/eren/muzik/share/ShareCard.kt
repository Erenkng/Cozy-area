package com.eren.muzik.share

import javax.crypto.spec.PBEKeySpec
import javax.crypto.SecretKeyFactory
import com.eren.muzik.net.Json
import com.eren.muzik.net.JsonException
import com.eren.muzik.net.JsonObject
import java.security.SecureRandom

/** Karşıdaki telefon: adı ve o an çalan kapağının rengi. */
data class Peer(val name: String, val color: Int?)

/** Dokunuşta okuyan telefonun verdiği anahtar: kuracağı ağ, parolası ve iki telefonun birbirini tanıyacağı gizli değer. Bir kez kullanılır. */
data class Invite(val network: String, val pass: String, val secret: String) {
    companion object {
        /** Karıştırılan harf ve rakamlar (0, O, 1, I, L) yok. */
        private const val CODE = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
        const val CODE_LENGTH = 8

        /** NFC'siz tanışma: biri gösterir, öteki yazar. */
        fun newCode(random: SecureRandom = SecureRandom()) = String(CharArray(CODE_LENGTH) { CODE[random.nextInt(CODE.length)] })

        /** Yazılanın kod olabilecek harfleri. */
        fun cleanCode(typed: String) = typed.uppercase(java.util.Locale.ROOT).filter { it in CODE }.take(CODE_LENGTH)

        /**
         * İki telefon aynı koddan aynı anahtarı çıkarır; kodun kendisi hiçbir yere gönderilmez. Hesap bilerek yavaştır
         * ki ağı uzaktan dinleyen biri kodları tek tek deneyemesin.
         */
        fun ofCode(code: String): Invite {
            require(code.length == CODE_LENGTH)
            val key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(code.toCharArray(), "Muzik paylas 1".encodeToByteArray(), 150_000, 60 * 8)).encoded
            return ofKey(key)
        }

        /** En az 60 baytlık ortak anahtardan. */
        fun ofKey(key: ByteArray): Invite {
            fun word(from: Int, length: Int) = String(CharArray(length) { LETTERS[(key[from + it].toInt() and 0xFF) % LETTERS.length] })
            return Invite("DIRECT-${word(0, 2)}-Muzik${word(2, 6)}", word(8, 20), word(28, 32))
        }

        private const val LETTERS = "abcdefghjkmnpqrstuvwxyzABCDEFGHJKMNPQRSTUVWXYZ23456789"

        fun random(random: SecureRandom = SecureRandom()): Invite {
            fun word(length: Int) = String(CharArray(length) { LETTERS[random.nextInt(LETTERS.length)] })
            // Wi-Fi Direct adı bu biçimde olmak zorunda.
            return Invite("DIRECT-${word(2)}-Muzik${word(6)}", word(20), word(32))
        }
    }
}

/** İki telefonun NFC'de konuştuğu dil. Biri kart okuyucudur, öteki kart; toplam iki soru ve iki cevap. */
object ShareCard {
    /** res/xml/share_card.xml ile aynı. */
    private val AID = byteArrayOf(0xF0.toByte(), 0x4D, 0x55, 0x5A, 0x49, 0x4B, 0x01)
    private val HELLO = "MUZIK1".encodeToByteArray()
    private val OK = byteArrayOf(0x90.toByte(), 0x00)
    val BUSY = byteArrayOf(0x69, 0x85.toByte())
    val UNKNOWN = byteArrayOf(0x6A, 0x82.toByte())

    val select: ByteArray = byteArrayOf(0x00, 0xA4.toByte(), 0x04, 0x00, AID.size.toByte()) + AID + 0x00
    val hello: ByteArray = HELLO + OK

    fun isSelect(command: ByteArray): Boolean = command.size >= 5 + AID.size && command.copyOfRange(0, 5 + AID.size).contentEquals(select.copyOfRange(0, 5 + AID.size))

    fun isHello(answer: ByteArray): Boolean = answer.contentEquals(hello)

    fun invite(invite: Invite, me: Peer): ByteArray {
        val body = """{"n":${Json.quote(invite.network)},"p":${Json.quote(invite.pass)},"s":${Json.quote(invite.secret)},${me.fields()}}""".encodeToByteArray()
        check(body.size <= 255)
        return byteArrayOf(0x80.toByte(), 0x10, 0x00, 0x00, body.size.toByte()) + body + 0x00
    }

    fun readInvite(command: ByteArray): Pair<Invite, Peer>? {
        if (command.size < 6 || command[0] != 0x80.toByte() || command[1] != 0x10.toByte()) return null
        val length = command[4].toInt() and 0xFF
        if (command.size < 5 + length) return null
        val json = parse(command.copyOfRange(5, 5 + length)) ?: return null
        val invite = Invite(json.text("n") ?: return null, json.text("p") ?: return null, json.text("s") ?: return null)
        if (!NETWORK.matches(invite.network) || invite.pass.length !in 12..63 || invite.secret.length !in 24..64) return null
        return invite to json.peer()
    }

    fun answer(me: Peer): ByteArray = "{${me.fields()}}".encodeToByteArray() + OK

    fun readAnswer(answer: ByteArray): Peer? {
        if (answer.size < 2 || !answer.copyOfRange(answer.size - 2, answer.size).contentEquals(OK)) return null
        return parse(answer.copyOfRange(0, answer.size - 2))?.peer()
    }

    private fun Peer.fields() = """"a":${Json.quote(name.shorten())},"c":${color ?: "null"}"""

    private fun JsonObject.peer() = Peer(text("a")?.filter { it >= ' ' }?.take(40) ?: "Telefon", int("c"))

    private fun parse(bytes: ByteArray): JsonObject? = try {
        Json.parse(bytes.decodeToString())
    } catch (_: JsonException) {
        null
    }

    /** NFC cevabı 255 baytı geçemez; ad en çok 48 bayt, harfin ortasından kesilmez. */
    private fun String.shorten(): String {
        var text = replace(Regex("[\"\\\\\\p{Cntrl}]"), "").trim()
        while (text.encodeToByteArray().size > 48) text = text.dropLast(if (text.last().isLowSurrogate()) 2 else 1)
        return text
    }

    private val NETWORK = Regex("DIRECT-[a-zA-Z0-9]{2}-[a-zA-Z0-9]{1,20}")
}
