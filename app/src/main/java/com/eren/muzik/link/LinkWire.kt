package com.eren.muzik.link

import com.eren.muzik.net.Json
import com.eren.muzik.net.JsonException
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.math.BigInteger
import java.security.AlgorithmParameters
import java.security.GeneralSecurityException
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECParameterSpec
import java.security.spec.ECPoint
import java.security.spec.ECPublicKeySpec
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Telefon ile bilgisayarın ev ağındaki şifreli hattı; kuralları `docs/windows/bag.md`. Her bağlantının anahtarı yenidir.
 * Karşıdan gelen her şey sınırlıdır; bozuk, değiştirilmiş ya da başka sırla şifrelenmiş ileti IOException.
 */
class LinkWire(input: InputStream, output: OutputStream) {
    private val input = DataInputStream(input.buffered())
    private val output = DataOutputStream(output.buffered())
    private lateinit var sending: SecretKeySpec
    private lateinit var receiving: SecretKeySpec
    private lateinit var master: ByteArray
    private var sent = 0L
    private var received = 0L

    /** İki ekranda da görünen dört rakam. */
    val code: String get() = (0..3).map { hmac(master, "kod")[it].toInt() and 0xFF }.fold(0L) { all, byte -> all * 256 + byte }.mod(10_000L).toString().padStart(4, '0')

    /** Onaylanınca iki tarafın saklayacağı sır. */
    val lasting: String get() = hmac(master, "sır").joinToString("") { "%02x".format(it) }

    /** Karşının kimliği; [known] ise eşleşilmiş bilgisayar olduğunu söylüyor. Doğruluğu ilk iletinin açılmasıyla anlaşılır. */
    data class Met(val id: String, val known: Boolean)

    /** Telefon tarafı. [secretOf] eşleşilmiş bilgisayarın sırrını verir; tanımıyorsa null. */
    suspend fun greet(id: String, secretOf: suspend (String) -> String?): Met {
        val pair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1"), SecureRandom()) }.generateKeyPair()
        val nonce = ByteArray(32).also(SecureRandom()::nextBytes)
        val mine = """{"v":2,"id":${Json.quote(id)},"key":"${encode(raw(pair.public as ECPublicKey))}","n":"${encode(nonce)}"}""".encodeToByteArray()
        // Önce yalnız özet: bilgisayar anahtarını seçerken telefonunkini bilmez, dört rakam denenerek tutturulamaz.
        frame(MessageDigest.getInstance("SHA-256").digest(mine))
        val theirs = unframe(4_000)
        val hello = try {
            Json.parse(theirs.decodeToString())
        } catch (_: JsonException) {
            throw IOException("Başka bir uygulama")
        }
        if (hello.int("v") != 2) throw IOException("Başka sürüm")
        val met = Met(hello.text("id")?.take(64) ?: throw IOException("Kimliksiz"), hello.bool("known"))
        val secret = if (met.known) secretOf(met.id) ?: throw IOException("Tanınmıyor") else ""
        val shared = try {
            KeyAgreement.getInstance("ECDH").run {
                init(pair.private)
                doPhase(open(Base64.getDecoder().decode(hello.text("key").orEmpty())), true)
                generateSecret()
            }
        } catch (_: GeneralSecurityException) {
            throw IOException("Bozuk anahtar")
        } catch (_: IllegalArgumentException) {
            throw IOException("Bozuk anahtar")
        }
        frame(mine)
        val both = MessageDigest.getInstance("SHA-256").digest(mine + theirs)
        master = Mac.getInstance("HmacSHA256").run { init(SecretKeySpec(shared + secret.encodeToByteArray(), "HmacSHA256")); doFinal(both) }
        sending = SecretKeySpec(hmac(master, "telefondan"), "AES")
        receiving = SecretKeySpec(hmac(master, "bilgisayardan"), "AES")
        return met
    }

    @Synchronized
    fun send(text: String) = frame(cipher(Cipher.ENCRYPT_MODE, sending, sent++).doFinal(text.encodeToByteArray()))

    fun read(): String = try {
        cipher(Cipher.DECRYPT_MODE, receiving, received++).doFinal(unframe(MOST)).decodeToString()
    } catch (_: GeneralSecurityException) {
        throw IOException("Değiştirilmiş ileti")
    }

    private fun frame(bytes: ByteArray) {
        output.writeInt(bytes.size)
        output.write(bytes)
        output.flush()
    }

    private fun unframe(most: Int): ByteArray {
        val length = input.readInt()
        if (length !in 1..most) throw IOException("Bozuk ileti")
        return ByteArray(length).also(input::readFully)
    }

    /** İleti sırası tekrar edilemez: sayaç anahtarla birlikte bir kez kullanılır. */
    private fun cipher(mode: Int, key: SecretKeySpec, number: Long): Cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
        init(mode, key, GCMParameterSpec(128, ByteArray(12) { i -> if (i < 4) 0 else (number ushr (8 * (11 - i))).toByte() }))
    }

    private companion object {
        const val MOST = 32_000_000

        fun hmac(key: ByteArray, what: String): ByteArray = Mac.getInstance("HmacSHA256").run { init(SecretKeySpec(key, "HmacSHA256")); doFinal(what.encodeToByteArray()) }
        fun encode(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)

        fun raw(key: ECPublicKey): ByteArray = byteArrayOf(4) + fixed(key.w.affineX) + fixed(key.w.affineY)
        fun fixed(number: BigInteger): ByteArray = number.toByteArray().let { bytes -> if (bytes.size > 32) bytes.copyOfRange(bytes.size - 32, bytes.size) else ByteArray(32 - bytes.size) + bytes }

        /** Eğrinin üstünde olmayan nokta kabul edilmez; özel anahtar sızdırılamaz. */
        fun open(raw: ByteArray): java.security.PublicKey {
            if (raw.size != 65 || raw[0].toInt() != 4) throw IOException("Bozuk anahtar")
            val curve = AlgorithmParameters.getInstance("EC").apply { init(ECGenParameterSpec("secp256r1")) }.getParameterSpec(ECParameterSpec::class.java)
            val x = BigInteger(1, raw.copyOfRange(1, 33))
            val y = BigInteger(1, raw.copyOfRange(33, 65))
            val p = (curve.curve.field as java.security.spec.ECFieldFp).p
            if (x >= p || y >= p || y.multiply(y).mod(p) != x.pow(3).add(curve.curve.a.multiply(x)).add(curve.curve.b).mod(p)) throw IOException("Bozuk anahtar")
            return KeyFactory.getInstance("EC").generatePublic(ECPublicKeySpec(ECPoint(x, y), curve))
        }
    }
}
