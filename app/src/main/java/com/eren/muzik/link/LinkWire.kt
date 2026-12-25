package com.eren.muzik.link

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.SocketException
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Telefon ile bilgisayarın ev ağındaki şifreli hattı. İki taraf önce aynı sırrı bildiğini kanıtlar; sır hiç gönderilmez.
 * Sonra her yön kendi anahtarıyla (AES-GCM) konuşur, anahtar her bağlantıda yenidir. İletiler sıkıştırılır. Karşıdan
 * gelen her şey sınırlıdır; bozuk ya da değiştirilmiş ileti IOException.
 */
class LinkWire(input: InputStream, output: OutputStream, private val secret: String, private val phone: Boolean) {
    private val input = DataInputStream(input.buffered())
    private val output = DataOutputStream(output.buffered())
    private lateinit var sending: SecretKeySpec
    private lateinit var receiving: SecretKeySpec
    private var sent = 0L
    private var received = 0L

    fun greet() {
        val mine = ByteArray(NONCE).also(SecureRandom()::nextBytes)
        output.write(MAGIC)
        output.write(mine)
        output.flush()
        val magic = ByteArray(MAGIC.size).also(input::readFully)
        if (!magic.contentEquals(MAGIC)) throw IOException("Başka bir uygulama")
        val theirs = ByteArray(NONCE).also(input::readFully)
        val both = if (phone) mine + theirs else theirs + mine
        fun prove() {
            output.write(derive(if (phone) "kanıt telefon" else "kanıt bilgisayar", both))
            output.flush()
        }
        // Önce bağlanan kanıtlar: kapıyı çalan yabancı, bilgisayardan kodu denemeye yarayacak hiçbir şey alamaz.
        if (phone) prove()
        val proof = ByteArray(32).also { if (phone) readProof(it) else input.readFully(it) }
        if (!MessageDigest.isEqual(proof, derive(if (phone) "kanıt bilgisayar" else "kanıt telefon", both))) throw WrongSecret()
        if (!phone) prove()
        val up = SecretKeySpec(derive("telefondan", both), "AES")
        val down = SecretKeySpec(derive("bilgisayardan", both), "AES")
        sending = if (phone) up else down
        receiving = if (phone) down else up
    }

    /** Sır tutmazsa bilgisayar cevap vermeden kapatır. */
    private fun readProof(to: ByteArray) = try {
        input.readFully(to)
    } catch (_: EOFException) {
        throw WrongSecret()
    } catch (_: SocketException) {
        throw WrongSecret()
    }

    private fun derive(what: String, both: ByteArray): ByteArray = Mac.getInstance("HmacSHA256").run {
        init(SecretKeySpec(secret.encodeToByteArray(), "HmacSHA256"))
        update(what.encodeToByteArray())
        doFinal(both)
    }

    @Synchronized
    fun send(text: String) {
        val packed = java.io.ByteArrayOutputStream().also { bytes -> GZIPOutputStream(bytes).use { it.write(text.encodeToByteArray()) } }.toByteArray()
        val sealed = cipher(Cipher.ENCRYPT_MODE, sending, sent++).doFinal(packed)
        output.writeInt(sealed.size)
        output.write(sealed)
        output.flush()
    }

    fun read(): String {
        val length = input.readInt()
        if (length !in 16..MOST) throw IOException("Bozuk ileti")
        val sealed = ByteArray(length).also(input::readFully)
        val packed = try {
            cipher(Cipher.DECRYPT_MODE, receiving, received++).doFinal(sealed)
        } catch (_: GeneralSecurityException) {
            throw IOException("Değiştirilmiş ileti")
        }
        // Küçük paketin içinden dev metin çıkmasın.
        val text = GZIPInputStream(packed.inputStream()).use { from ->
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = from.read(buffer)
                if (count < 0) break
                out.write(buffer, 0, count)
                if (out.size() > MOST_TEXT) throw IOException("Çok büyük ileti")
            }
            out.toByteArray()
        }
        return text.decodeToString()
    }

    /** İleti sırası tekrar edilemez: sayaç anahtarla birlikte bir kez kullanılır. */
    private fun cipher(mode: Int, key: SecretKeySpec, number: Long): Cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
        init(mode, key, GCMParameterSpec(128, ByteArray(12) { i -> if (i < 4) 0 else (number ushr (8 * (11 - i))).toByte() }))
    }

    /** Karşıdaki aynı sırrı bilmiyor: kod yanlış ya da eşleşme kaldırılmış. */
    class WrongSecret : IOException("Sır tutmuyor")

    private companion object {
        const val NONCE = 24
        const val MOST = 24_000_000
        const val MOST_TEXT = 60_000_000
        val MAGIC = "MUZIK-BAG/1\n".encodeToByteArray()
    }
}
