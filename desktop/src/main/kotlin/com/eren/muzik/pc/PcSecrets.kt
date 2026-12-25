package com.eren.muzik.pc

import com.eren.muzik.pc.audio.Tools
import com.eren.muzik.youtube.ApiKeyStore
import com.sun.jna.platform.win32.Crypt32Util
import com.sun.jna.platform.win32.Win32Exception
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * Gizli değer (API anahtarı, eşleşme sırrı). Windows'un kendi kilidiyle (DPAPI) şifrelenir: dosyayı yalnız aynı
 * bilgisayardaki aynı kullanıcı açabilir. Başka sistemde diske hiç yazılmaz, kapanınca unutulur.
 */
class PcSecrets(dir: File, name: String) : ApiKeyStore {
    private val file = File(dir, "$name.kilitli")
    private val value = MutableStateFlow(if (Tools.WINDOWS && file.isFile) read() else null)
    override val hasKey: Flow<Boolean> = value.map { it != null }

    private fun read(): String? = try {
        Crypt32Util.cryptUnprotectData(file.readBytes()).decodeToString()
    } catch (_: Win32Exception) {
        null
    }

    override suspend fun get(): String? = value.value

    override suspend fun save(key: String) = withContext(Dispatchers.IO) {
        if (Tools.WINDOWS) {
            file.parentFile.mkdirs()
            file.writeBytes(Crypt32Util.cryptProtectData(key.encodeToByteArray()))
        }
        value.value = key
    }

    override suspend fun delete() = withContext(Dispatchers.IO) {
        file.delete()
        value.value = null
    }
}
