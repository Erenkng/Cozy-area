package com.eren.muzik.youtube

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.util.Base64
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Kullanıcının kendi API anahtarı. Anahtarın kendisi yalnız istek başlığına konur; ekrana, günlüğe, hataya yazılmaz. */
interface ApiKeyStore {
    val hasKey: Flow<Boolean>
    suspend fun get(): String?
    suspend fun save(key: String)
    suspend fun delete()

    companion object {
        /** Kopyalarken araya giren boşluk ve satır sonlarını atar. */
        fun clean(pasted: String): String = pasted.filterNot { it.isWhitespace() || it == '\u200B' || it == '\uFEFF' }

        /** Ekranda gösterilecek hali: yalnız son dört harf. */
        fun mask(key: String): String = "••••••••" + key.takeLast(4)
    }
}

private val Context.keyData by preferencesDataStore("anahtar")

/** Anahtar, telefonun güvenli donanımındaki AES anahtarıyla şifrelenmiş olarak saklanır. */
class KeystoreApiKeyStore(private val context: Context, name: String = "youtube") : ApiKeyStore {
    private val saved = stringPreferencesKey(name)
    private val alias = "$name-api"

    override val hasKey: Flow<Boolean> = context.keyData.data.map { it[saved] != null }

    override suspend fun get(): String? {
        val stored = context.keyData.data.first()[saved] ?: return null
        return try {
            withContext(Dispatchers.IO) { decrypt(Base64.getDecoder().decode(stored)) }
        } catch (_: AEADBadTagException) {
            // Donanım anahtarı değişmiş: eskisi bir daha okunamaz, yeniden istenir.
            delete()
            null
        } catch (_: GeneralSecurityException) {
            // Geçici olabilir; kayıtlı anahtar silinmez.
            null
        }
    }

    override suspend fun save(key: String) {
        val encrypted = withContext(Dispatchers.IO) { Base64.getEncoder().encodeToString(encrypt(key)) }
        context.keyData.edit { it[saved] = encrypted }
    }

    override suspend fun delete() {
        context.keyData.edit { it.remove(saved) }
    }

    private fun encrypt(text: String): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORM).apply { init(Cipher.ENCRYPT_MODE, secret()) }
        return cipher.iv + cipher.doFinal(text.encodeToByteArray())
    }

    private fun decrypt(bytes: ByteArray): String {
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.DECRYPT_MODE, secret(), GCMParameterSpec(128, bytes, 0, IV_SIZE))
        return cipher.doFinal(bytes, IV_SIZE, bytes.size - IV_SIZE).decodeToString()
    }

    private fun secret(): SecretKey {
        val store = KeyStore.getInstance(PROVIDER).apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        val spec = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER).apply { init(spec) }.generateKey()
    }

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
        const val TRANSFORM = "AES/GCM/NoPadding"
        const val IV_SIZE = 12
    }
}
